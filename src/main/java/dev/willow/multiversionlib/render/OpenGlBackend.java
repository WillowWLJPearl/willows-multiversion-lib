package dev.willow.multiversionlib.render;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Map;
import java.util.function.BiConsumer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.*;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL33.GL_SAMPLER_BINDING;
import static org.lwjgl.opengl.GL33.glBindSampler;

/** OpenGL backend for both LWJGL generations. Every borrowed GL binding is restored. */
final class OpenGlBackend implements Backend {
    private final int textureUnits;
    private final boolean samplerObjects;

    OpenGlBackend() {
        String version = glGetString(GL_VERSION);
        if (version == null || !Character.isDigit(version.charAt(0))) {
            throw new IllegalStateException("An active desktop OpenGL context is required");
        }
        String[] numbers = version.split("[. ]", 3);
        int major = Integer.parseInt(numbers[0]);
        int minor = Integer.parseInt(numbers[1]);
        samplerObjects = major > 3 || (major == 3 && minor >= 3);
        if (major < 3) {
            String extensions = " " + glGetString(GL_EXTENSIONS) + " ";
            if (major < 2 || !extensions.contains(" GL_ARB_vertex_array_object ")
                    || !extensions.contains(" GL_ARB_framebuffer_object ")
                    || !extensions.contains(" GL_ARB_pixel_buffer_object ")) {
                throw new UnsupportedOperationException("WML rendering needs OpenGL 3.0 or OpenGL 2.x with ARB framebuffers, vertex arrays and pixel buffers");
            }
        }
        textureUnits = glGetInteger(GL_MAX_TEXTURE_IMAGE_UNITS);
    }

    @Override public String name() { return "OpenGL"; }

    static final class Program implements Handle {
        final int id;
        Program(int id) { this.id = id; }
        @Override public void close() { glDeleteProgram(id); }
    }

    private static final class Mesh implements Handle {
        final int vertex, index;
        Mesh(int vertex, int index) { this.vertex = vertex; this.index = index; }
        @Override public void close() {
            glDeleteBuffers(vertex);
            if (index != 0) glDeleteBuffers(index);
        }
    }

    private static final class Image implements Handle {
        final int color, depth, framebuffer;
        Image(int color, int depth, int framebuffer) {
            this.color = color;
            this.depth = depth;
            this.framebuffer = framebuffer;
        }
        @Override public void close() {
            if (framebuffer != 0) glDeleteFramebuffers(framebuffer);
            if (depth != 0) glDeleteRenderbuffers(depth);
            glDeleteTextures(color);
        }
    }

    @Override public Handle compile(Renderer.PipelineSpec spec) {
        if (spec.samplers.size() > textureUnits) {
            throw new UnsupportedOperationException("Too many fragment textures for this OpenGL device");
        }
        return link(spec.id, spec.shaders.legacyVertex, spec.shaders.legacyFragment, spec.layout.attributes.keySet());
    }

    static Program link(String id, String vertexSource, String fragmentSource, Iterable<String> attributes) {
        int vertex = shader(GL_VERTEX_SHADER, vertexSource, id);
        int fragment = 0;
        int program = 0;
        try {
            fragment = shader(GL_FRAGMENT_SHADER, fragmentSource, id);
            program = glCreateProgram();
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            int location = 0;
            for (String attribute : attributes) glBindAttribLocation(program, location++, attribute);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalArgumentException(id + ": " + glGetProgramInfoLog(program, 8192));
            }
            glDetachShader(program, vertex);
            glDetachShader(program, fragment);
            return new Program(program);
        } catch (RuntimeException | Error failure) {
            if (program != 0) glDeleteProgram(program);
            throw failure;
        } finally {
            glDeleteShader(vertex);
            if (fragment != 0) glDeleteShader(fragment);
        }
    }

    private static int shader(int type, String source, String name) {
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
                throw new IllegalArgumentException(name + ": " + glGetShaderInfoLog(shader, 8192));
            }
            return shader;
        } catch (RuntimeException | Error failure) {
            glDeleteShader(shader);
            throw failure;
        }
    }

    @Override public Handle mesh(ByteBuffer vertices, ByteBuffer indices) {
        int previous = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        int vertex = glGenBuffers();
        int index = 0;
        try {
            glBindBuffer(GL_ARRAY_BUFFER, vertex);
            glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
            if (indices != null) {
                index = glGenBuffers();
                // Buffer storage is independent of the target used for its upload.
                glBindBuffer(GL_ARRAY_BUFFER, index);
                glBufferData(GL_ARRAY_BUFFER, indices, GL_STATIC_DRAW);
            }
            return new Mesh(vertex, index);
        } catch (RuntimeException | Error failure) {
            new Mesh(vertex, index).close();
            throw failure;
        } finally {
            glBindBuffer(GL_ARRAY_BUFFER, previous);
        }
    }

    @Override public Handle image(int width, int height, ByteBuffer pixels, boolean target, boolean depth) {
        int limit = glGetInteger(GL_MAX_TEXTURE_SIZE);
        if (width > limit || height > limit) throw new IllegalArgumentException("Image exceeds GL_MAX_TEXTURE_SIZE");
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        int previousUnpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int previousDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int previousRenderbuffer = glGetInteger(GL_RENDERBUFFER_BINDING);
        int[] pixelStore = { GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_ROWS, GL_UNPACK_SKIP_PIXELS };
        int[] previousPixelStore = new int[pixelStore.length];
        for (int i = 0; i < pixelStore.length; i++) previousPixelStore[i] = glGetInteger(pixelStore[i]);
        int color = glGenTextures();
        int depthBuffer = 0;
        int framebuffer = 0;
        try {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            for (int parameter : pixelStore) glPixelStorei(parameter, parameter == GL_UNPACK_ALIGNMENT ? 1 : 0);
            glBindTexture(GL_TEXTURE_2D, color);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            filter(GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            if (target) {
                framebuffer = glGenFramebuffers();
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
                if (depth) {
                    depthBuffer = glGenRenderbuffers();
                    glBindRenderbuffer(GL_RENDERBUFFER, depthBuffer);
                    glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, width, height);
                    glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depthBuffer);
                }
                int status = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER);
                if (status != GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("Incomplete OpenGL framebuffer: 0x" + Integer.toHexString(status));
                }
            }
            return new Image(color, depthBuffer, framebuffer);
        } catch (RuntimeException | Error failure) {
            new Image(color, depthBuffer, framebuffer).close();
            throw failure;
        } finally {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, previousDraw);
            glBindRenderbuffer(GL_RENDERBUFFER, previousRenderbuffer);
            glBindTexture(GL_TEXTURE_2D, previousTexture);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, previousUnpack);
            for (int i = 0; i < pixelStore.length; i++) glPixelStorei(pixelStore[i], previousPixelStore[i]);
        }
    }

    @Override public boolean supportsSceneDepthCapture() { return true; }

    @Override public Handle depthSnapshot(int width, int height) {
        int limit = glGetInteger(GL_MAX_TEXTURE_SIZE);
        if (width > limit || height > limit) throw new IllegalArgumentException("Depth snapshot exceeds GL_MAX_TEXTURE_SIZE");
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        int previousUnpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int texture = glGenTextures();
        try {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);
            filter(GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, width, height, 0, GL_DEPTH_COMPONENT,
                    GL_UNSIGNED_INT, (ByteBuffer) null);
            return new Image(texture, 0, 0);
        } catch (RuntimeException | Error failure) {
            glDeleteTextures(texture);
            throw failure;
        } finally {
            glBindTexture(GL_TEXTURE_2D, previousTexture);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, previousUnpack);
        }
    }

    @Override public boolean captureSceneDepth(Renderer.Image target) {
        IntBuffer viewport = Renderer.allocate(64).asIntBuffer();
        LwjglCalls.invoke(LwjglCalls.INTEGER, GL_VIEWPORT, viewport);
        if (viewport.get(2) != target.width || viewport.get(3) != target.height ||
                glGetInteger(GL_DEPTH_BITS) == 0 || glGetInteger(GL_SAMPLES) > 1) return false;
        int previousRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int source = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, source);
            if (glCheckFramebufferStatus(GL_READ_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return false;
            glBindTexture(GL_TEXTURE_2D, ((Image) target.handle).color);
            glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, viewport.get(0), viewport.get(1), target.width, target.height);
            return true;
        } finally {
            glBindTexture(GL_TEXTURE_2D, previousTexture);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, previousRead);
        }
    }

    @Override public boolean supportsSceneColorCapture() { return true; }

    @Override public boolean captureSceneColor(Renderer.Image target) {
        IntBuffer viewport = Renderer.allocate(64).asIntBuffer();
        LwjglCalls.invoke(LwjglCalls.INTEGER, GL_VIEWPORT, viewport);
        int x = viewport.get(0), y = viewport.get(1);
        int width = viewport.get(2), height = viewport.get(3);
        if (width != target.width || height != target.height || width <= 0 || height <= 0) return false;
        int previousDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int previousRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int destination = ((Image) target.handle).framebuffer;
        if (previousDraw == destination) return false;
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        int sourceReadBuffer = -1;
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, previousDraw);
            sourceReadBuffer = glGetInteger(GL_READ_BUFFER);
            // The currently selected draw attachment is the scene's source.
            glReadBuffer(previousDraw == 0 ? glGetInteger(GL_DRAW_BUFFER) : glGetInteger(GL_DRAW_BUFFER0));
            if (glGetInteger(GL_READ_BUFFER) == GL_NONE ||
                    glCheckFramebufferStatus(GL_READ_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return false;
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, destination);
            glDisable(GL_SCISSOR_TEST);
            glBlitFramebuffer(x, y, x + width, y + height, 0, 0, width, height,
                    GL_COLOR_BUFFER_BIT, GL_NEAREST);
            return true;
        } finally {
            if (sourceReadBuffer != -1) glReadBuffer(sourceReadBuffer);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, previousRead);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, previousDraw);
            toggle(GL_SCISSOR_TEST, scissor);
        }
    }

    @Override public void pass(Renderer.Image target, Renderer.Clear clear, BiConsumer<Boolean, Draw> commands) {
        State state = new State();
        int vao = glGenVertexArrays();
        try {
            if (target != null) {
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, ((Image) target.handle).framebuffer);
                glViewport(0, 0, target.width, target.height);
            }
            glBindVertexArray(vao);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_STENCIL_TEST);
            glFrontFace(GL_CCW);
            glCullFace(GL_BACK);
            glColorMask(true, true, true, true);
            clear(clear);
            // Query depth on the currently bound draw framebuffer, including the window framebuffer.
            commands.accept(target != null ? target.depth : glGetInteger(GL_DEPTH_BITS) > 0, this::draw);
        } finally {
            state.restore();
            glDeleteVertexArrays(vao);
        }
    }

    private static void clear(Renderer.Clear clear) {
        int mask = 0;
        if (clear.rgba != null) {
            glClearColor(clear.color(24), clear.color(16), clear.color(8), clear.color(0));
            mask |= GL_COLOR_BUFFER_BIT;
        }
        if (clear.depth != null) {
            glDepthMask(true);
            glClearDepth(clear.depth);
            mask |= GL_DEPTH_BUFFER_BIT;
        }
        if (mask != 0) glClear(mask);
    }

    private void draw(Renderer.Pipeline pipeline, Renderer.Mesh mesh, Map<String, float[]> uniforms,
                      Map<String, Renderer.Image> textures) {
        Renderer.PipelineSpec spec = pipeline.spec;
        int program = ((Program) pipeline.handle).id;
        Mesh buffers = (Mesh) mesh.handle;
        glUseProgram(program);
        toggle(GL_CULL_FACE, spec.cull);
        toggle(GL_BLEND, spec.blend != Renderer.Blend.OPAQUE);
        toggle(GL_DEPTH_TEST, spec.depth != Renderer.Depth.OFF);
        glDepthMask(spec.depth == Renderer.Depth.WRITE);
        glDepthFunc(GL_LEQUAL);
        glBlendEquationSeparate(GL_FUNC_ADD, GL_FUNC_ADD);
        if (spec.blend == Renderer.Blend.ADDITIVE) {
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_ONE, GL_ONE);
        } else {
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        }

        glBindBuffer(GL_ARRAY_BUFFER, buffers.vertex);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers.index);
        int attribute = 0;
        int offset = 0;
        for (Renderer.Attribute type : spec.layout.attributes.values()) {
            glEnableVertexAttribArray(attribute);
            boolean packed = type == Renderer.Attribute.RGBA8;
            glVertexAttribPointer(attribute++, type.components, packed ? GL_UNSIGNED_BYTE : GL_FLOAT,
                    packed, spec.layout.stride(), (long) offset);
            offset += type.bytes;
        }

        int[] previous = new int[spec.samplers.size()];
        int[] samplers = samplerObjects ? new int[previous.length] : null;
        int unit = 0;
        int active = glGetInteger(GL_ACTIVE_TEXTURE);
        try {
            spec.blocks.forEach((name, length) -> {
                int location = glGetUniformLocation(program, name + "[0]");
                if (location >= 0) {
                    float[] values = uniforms.get(name);
                    FloatBuffer buffer = Renderer.allocate(values.length * 4).asFloatBuffer();
                    buffer.put(values);
                    buffer.flip();
                    LwjglCalls.invoke(LwjglCalls.UNIFORM, location, buffer);
                }
            });
            for (Map.Entry<String, Renderer.Filter> binding : spec.samplers.entrySet()) {
                glActiveTexture(GL_TEXTURE0 + unit);
                previous[unit] = glGetInteger(GL_TEXTURE_BINDING_2D);
                if (samplerObjects) {
                    samplers[unit] = glGetInteger(GL_SAMPLER_BINDING);
                    glBindSampler(unit, 0);
                }
                int location = glGetUniformLocation(program, binding.getKey());
                if (location >= 0) glUniform1i(location, unit);
                unit++;
                glBindTexture(GL_TEXTURE_2D, ((Image) textures.get(binding.getKey()).handle).color);
                filter(binding.getValue() == Renderer.Filter.NEAREST ? GL_NEAREST : GL_LINEAR);
            }
            int mode = primitive(spec.topology);
            if (mesh.indices != 0) glDrawElements(mode, mesh.indices, GL_UNSIGNED_INT, 0L);
            else glDrawArrays(mode, 0, mesh.vertices);
        } finally {
            for (int i = unit - 1; i >= 0; i--) {
                glActiveTexture(GL_TEXTURE0 + i);
                filter(GL_NEAREST);
                glBindTexture(GL_TEXTURE_2D, previous[i]);
                if (samplerObjects) glBindSampler(i, samplers[i]);
            }
            glActiveTexture(active);
            for (int i = 0; i < attribute; i++) glDisableVertexAttribArray(i);
        }
    }

    private static int primitive(Renderer.Topology topology) {
        switch (topology) {
            case TRIANGLES: return GL_TRIANGLES;
            case TRIANGLE_STRIP: return GL_TRIANGLE_STRIP;
            case LINES: return GL_LINES;
            case POINTS: return GL_POINTS;
            default: throw new AssertionError(topology);
        }
    }

    private static void filter(int filter) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
    }

    private static void toggle(int capability, boolean enabled) {
        if (enabled) glEnable(capability);
        else glDisable(capability);
    }

    private static final class State {
        private final int framebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        private final int program = glGetInteger(GL_CURRENT_PROGRAM);
        private final int vertexArray = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        private final int arrayBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        private final int frontFace = glGetInteger(GL_FRONT_FACE);
        private final int cullFace = glGetInteger(GL_CULL_FACE_MODE);
        private final int depthFunction = glGetInteger(GL_DEPTH_FUNC);
        private final int srcColor = glGetInteger(GL_BLEND_SRC_RGB);
        private final int dstColor = glGetInteger(GL_BLEND_DST_RGB);
        private final int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA);
        private final int dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        private final int blendRGB = glGetInteger(GL_BLEND_EQUATION_RGB);
        private final int blendAlpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
        private final boolean depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
        private final boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        private final boolean stencil = glIsEnabled(GL_STENCIL_TEST);
        private final boolean depth = glIsEnabled(GL_DEPTH_TEST);
        private final boolean blend = glIsEnabled(GL_BLEND);
        private final boolean cull = glIsEnabled(GL_CULL_FACE);
        private final double clearDepth = glGetDouble(GL_DEPTH_CLEAR_VALUE);
        // LWJGL 2 checks for 16 slots even for four-component queries.
        private final IntBuffer viewport = Renderer.allocate(64).asIntBuffer();
        private final FloatBuffer clearColor = Renderer.allocate(64).asFloatBuffer();
        private final ByteBuffer colorMask = Renderer.allocate(16);

        State() {
            LwjglCalls.invoke(LwjglCalls.INTEGER, GL_VIEWPORT, viewport);
            LwjglCalls.invoke(LwjglCalls.FLOAT, GL_COLOR_CLEAR_VALUE, clearColor);
            LwjglCalls.invoke(LwjglCalls.BOOLEAN, GL_COLOR_WRITEMASK, colorMask);
        }

        void restore() {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            glUseProgram(program);
            glBindVertexArray(vertexArray);
            glBindBuffer(GL_ARRAY_BUFFER, arrayBuffer);
            glFrontFace(frontFace);
            glCullFace(cullFace);
            glDepthFunc(depthFunction);
            glBlendFuncSeparate(srcColor, dstColor, srcAlpha, dstAlpha);
            glBlendEquationSeparate(blendRGB, blendAlpha);
            glDepthMask(depthMask);
            toggle(GL_SCISSOR_TEST, scissor);
            toggle(GL_STENCIL_TEST, stencil);
            toggle(GL_DEPTH_TEST, depth);
            toggle(GL_BLEND, blend);
            toggle(GL_CULL_FACE, cull);
            glClearDepth(clearDepth);
            glClearColor(clearColor.get(0), clearColor.get(1), clearColor.get(2), clearColor.get(3));
            glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0, colorMask.get(2) != 0, colorMask.get(3) != 0);
        }
    }

    /** Only buffer overloads with different LWJGL 2/3 names pass through this adapter. */
    private static final class LwjglCalls {
        static final Method INTEGER = method(org.lwjgl.opengl.GL11.class, "glGetIntegerv", "glGetInteger", IntBuffer.class);
        static final Method FLOAT = method(org.lwjgl.opengl.GL11.class, "glGetFloatv", "glGetFloat", FloatBuffer.class);
        static final Method BOOLEAN = method(org.lwjgl.opengl.GL11.class, "glGetBooleanv", "glGetBoolean", ByteBuffer.class);
        static final Method UNIFORM = method(org.lwjgl.opengl.GL20.class, "glUniform4fv", "glUniform4", FloatBuffer.class);

        private static Method method(Class<?> owner, String current, String legacy, Class<?> buffer) {
            try {
                try { return owner.getMethod(current, int.class, buffer); }
                catch (NoSuchMethodException ignored) { return owner.getMethod(legacy, int.class, buffer); }
            } catch (NoSuchMethodException error) {
                throw new IllegalStateException("Missing LWJGL entry point: " + current, error);
            }
        }

        static void invoke(Method method, int name, Object buffer) {
            try { method.invoke(null, name, buffer); }
            catch (IllegalAccessException error) { throw new IllegalStateException(error); }
            catch (InvocationTargetException error) {
                Throwable cause = error.getCause();
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                if (cause instanceof Error) throw (Error) cause;
                throw new IllegalStateException(cause);
            }
        }
    }
}
