package dev.willow.multiversionlib.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Client drawing API. Create, draw and close resources on the render thread. */
public final class Renderer {
    private static Renderer current;
    private final Backend backend;
    private final Thread thread = Thread.currentThread();
    private boolean drawing;

    private Renderer(Backend backend) { this.backend = backend; }

    /** Call from a client render callback with the game renderer initialized. */
    public static Renderer get() {
        if (current == null) current = new Renderer(Backend.open());
        current.checkThread();
        return current;
    }

    public String backendName() { return backend.name(); }

    public enum Topology { TRIANGLES, TRIANGLE_STRIP, LINES, POINTS }
    public enum Blend { OPAQUE, ALPHA, ADDITIVE }
    public enum Depth { OFF, READ, WRITE }
    public enum Filter { NEAREST, LINEAR }
    public enum Attribute {
        FLOAT(1, 4), FLOAT2(2, 8), FLOAT3(3, 12), FLOAT4(4, 16), RGBA8(4, 4);
        final int components;
        final int bytes;
        Attribute(int components, int bytes) { this.components = components; this.bytes = bytes; }
    }

    /** Interleaved vertex attributes in declaration order. Offsets are tightly packed. */
    public static final class Layout {
        final Map<String, Attribute> attributes;
        private final int stride;
        final List<String> names;

        public Layout(Map<String, Attribute> attributes) {
            this.attributes = copy(attributes);
            if (attributes.isEmpty() || attributes.size() > 16) {
                throw new IllegalArgumentException("Expected between 1 and 16 vertex attributes");
            }
            names = Collections.unmodifiableList(new ArrayList<>(this.attributes.keySet()));
            stride = this.attributes.values().stream().mapToInt(a -> a.bytes).sum();
        }

        public int stride() { return stride; }
    }

    /** Supply GLSL for both backends. Uniform blocks use legacy vec4 arrays of the same name. */
    public static final class Shaders {
        final String modernVertex, modernFragment, legacyVertex, legacyFragment;
        final Map<String, String> includes;

        public Shaders(String modernVertex, String modernFragment, String legacyVertex, String legacyFragment) {
            this(modernVertex, modernFragment, legacyVertex, legacyFragment, Collections.emptyMap());
        }

        /** Modern #include sources keyed by their namespaced identifiers. */
        public Shaders(String modernVertex, String modernFragment, String legacyVertex, String legacyFragment,
                       Map<String, String> includes) {
            this.modernVertex = Objects.requireNonNull(modernVertex);
            this.modernFragment = Objects.requireNonNull(modernFragment);
            this.legacyVertex = Objects.requireNonNull(legacyVertex);
            this.legacyFragment = Objects.requireNonNull(legacyFragment);
            Map<String, String> sources = new LinkedHashMap<>();
            includes.forEach((id, source) -> {
                verifyId(id);
                sources.put(id, Objects.requireNonNull(source));
            });
            this.includes = Collections.unmodifiableMap(sources);
        }
    }

    /** Names and lengths (in vec4s) of each block plus sampler names and fixed pipeline state. */
    public static final class PipelineSpec {
        final String id;
        final Shaders shaders;
        final Layout layout;
        final Topology topology;
        final Blend blend;
        final Depth depth;
        final boolean cull;
        final Map<String, Integer> blocks;
        final Map<String, Filter> samplers;

        public PipelineSpec(String id, Shaders shaders, Layout layout, Topology topology,
                            Blend blend, Depth depth, boolean cull, Map<String, Integer> blocks,
                            Map<String, Filter> samplers) {
            verifyId(id);
            this.id = id;
            this.shaders = Objects.requireNonNull(shaders);
            this.layout = Objects.requireNonNull(layout);
            this.topology = Objects.requireNonNull(topology);
            this.blend = Objects.requireNonNull(blend);
            this.depth = Objects.requireNonNull(depth);
            this.cull = cull;
            this.blocks = copy(blocks);
            this.samplers = copy(samplers);
            this.blocks.forEach((name, length) -> {
                if (length < 1 || length > 4096 || this.samplers.containsKey(name)) {
                    throw new IllegalArgumentException("Invalid uniform block: " + name);
                }
            });
        }
    }

    public static final class Clear {
        public static final Clear LOAD = new Clear(null, null);
        final Integer rgba;
        final Double depth;

        /** Color is 0xRRGGBBAA and depth is 0 (near) to 1 (far). null loads existing data. */
        public Clear(Integer rgba, Double depth) {
            if (depth != null && !(depth >= 0 && depth <= 1)) {
                throw new IllegalArgumentException("Clear depth must be in [0, 1]");
            }
            this.rgba = rgba;
            this.depth = depth;
        }

        float color(int shift) { return ((rgba >>> shift) & 255) / 255f; }
    }

    public abstract static class Resource implements AutoCloseable {
        final Renderer renderer;
        final Backend.Handle handle;
        private boolean closed;

        Resource(Renderer renderer, Backend.Handle handle) {
            this.renderer = renderer;
            this.handle = handle;
        }

        final void verify(Renderer expected) {
            if (renderer != expected || closed) throw new IllegalStateException("GPU resource is closed or belongs to another renderer");
        }

        @Override public final void close() {
            renderer.checkIdle();
            if (!closed) {
                closed = true;
                handle.close();
            }
        }
    }

    public static final class Pipeline extends Resource {
        final PipelineSpec spec;
        private Pipeline(Renderer renderer, Backend.Handle handle, PipelineSpec spec) {
            super(renderer, handle);
            this.spec = spec;
        }
    }

    public static final class Mesh extends Resource {
        final Layout layout;
        final int vertices, indices;
        private Mesh(Renderer renderer, Backend.Handle handle, Layout layout, int vertices, int indices) {
            super(renderer, handle);
            this.layout = layout;
            this.vertices = vertices;
            this.indices = indices;
        }
    }

    /** An RGBA8 texture or the color attachment of an off-screen render target. */
    public static final class Image extends Resource {
        public final int width, height;
        final boolean target, depth;

        private Image(Renderer renderer, Backend.Handle handle, int width, int height, boolean target, boolean depth) {
            super(renderer, handle);
            this.width = width;
            this.height = height;
            this.target = target;
            this.depth = depth;
        }
    }

    public static final class Pass {
        private final Renderer renderer;
        private final Image target;
        private final boolean hasDepth;
        private final Backend.Draw draw;
        private boolean open = true;

        private Pass(Renderer renderer, Image target, boolean hasDepth, Backend.Draw draw) {
            this.renderer = renderer;
            this.target = target;
            this.hasDepth = hasDepth;
            this.draw = draw;
        }

        /** All bindings declared in the pipeline must be supplied for each draw. */
        public void draw(Pipeline pipeline, Mesh mesh, Map<String, float[]> uniforms, Map<String, Image> textures) {
            renderer.checkThread();
            if (!open) throw new IllegalStateException("Render pass has ended");
            pipeline.verify(renderer);
            mesh.verify(renderer);
            if (!pipeline.spec.layout.attributes.equals(mesh.layout.attributes)
                    || !pipeline.spec.layout.names.equals(mesh.layout.names)) {
                throw new IllegalArgumentException("Mesh layout differs from the pipeline layout");
            }
            if (!hasDepth && pipeline.spec.depth != Depth.OFF) {
                throw new IllegalArgumentException("The pipeline requires a depth attachment");
            }
            if (!uniforms.keySet().equals(pipeline.spec.blocks.keySet())
                    || !textures.keySet().equals(pipeline.spec.samplers.keySet())) {
                throw new IllegalArgumentException("Draw bindings differ from the pipeline bindings");
            }
            pipeline.spec.blocks.forEach((name, length) -> {
                if (uniforms.get(name).length != length * 4) {
                    throw new IllegalArgumentException("Wrong vec4 count for " + name);
                }
            });
            Map<Image, Filter> filters = new IdentityHashMap<>();
            pipeline.spec.samplers.forEach((name, filter) -> {
                Image image = textures.get(name);
                image.verify(renderer);
                if (image == target) throw new IllegalArgumentException("Cannot sample the active color attachment");
                Filter previous = filters.put(image, filter);
                if (previous != null && previous != filter) {
                    throw new IllegalArgumentException("An image must use one filter per draw for OpenGL 2 compatibility");
                }
            });
            draw.draw(pipeline, mesh, uniforms, textures);
        }
    }

    public Pipeline createPipeline(PipelineSpec spec) {
        checkIdle();
        return new Pipeline(this, backend.compile(spec), spec);
    }

    /** Upload native-order vertex data and optional unsigned 32-bit indices. */
    public Mesh createMesh(Layout layout, ByteBuffer vertices, int[] indices) {
        checkIdle();
        ByteBuffer data = direct(vertices);
        if (data.remaining() == 0 || data.remaining() % layout.stride != 0) {
            throw new IllegalArgumentException("Vertex data must contain a whole number of vertices");
        }
        int count = data.remaining() / layout.stride;
        ByteBuffer indexData = null;
        if (indices != null) {
            if (indices.length == 0) throw new IllegalArgumentException("Empty index array");
            indexData = allocate(Math.multiplyExact(indices.length, 4));
            for (int index : indices) {
                if (index < 0 || index >= count) throw new IllegalArgumentException("Index is outside the mesh: " + index);
                indexData.putInt(index);
            }
            indexData.flip();
        }
        return new Mesh(this, backend.mesh(data, indexData), layout, count, indices == null ? 0 : indices.length);
    }

    public Image createTexture(int width, int height, ByteBuffer rgba) {
        checkIdle();
        validateSize(width, height);
        if (rgba.remaining() != (long) width * height * 4) throw new IllegalArgumentException("Expected RGBA8 pixels");
        return new Image(this, backend.image(width, height, direct(rgba), false, false), width, height, false, false);
    }

    public Image createTarget(int width, int height, boolean depth) {
        checkIdle();
        validateSize(width, height);
        return new Image(this, backend.image(width, height, null, true, depth), width, height, true, depth);
    }

    /** Whether the backend implements a GPU-side copy of the active scene color. */
    public boolean supportsSceneColorCapture() {
        checkIdle();
        return backend.supportsSceneColorCapture();
    }

    /**
     * Copy the game scene into an independent color target. RenderPearl uses the main target,
     * while legacy OpenGL uses the bound draw framebuffer's viewport.
     * Call between passes, after world rendering and before overlays. The target must
     * match the viewport dimensions; this API never reads pixels back to the CPU.
     * Returns false if capture is unavailable or the dimensions do not match.
     */
    public boolean captureSceneColor(Image target) {
        checkIdle();
        Objects.requireNonNull(target).verify(this);
        if (!target.target) throw new IllegalArgumentException("Expected an off-screen render target");
        return backend.captureSceneColor(target);
    }

    /** Whether the backend implements GPU-side capture of scene depth. */
    public boolean supportsSceneDepthCapture() {
        checkIdle();
        return backend.supportsSceneDepthCapture();
    }

    /** Create an independent, sampleable depth texture (not a render attachment). */
    public Image createDepthSnapshot(int width, int height) {
        checkIdle();
        validateSize(width, height);
        return new Image(this, backend.depthSnapshot(width, height), width, height, false, true);
    }

    /**
     * Capture the game scene's depth between passes without CPU readback.
     * The sampled texture stores the source window depth unchanged. RenderPearl's
     * main target uses reversed depth (near=1, far=0).
     */
    public boolean captureSceneDepth(Image snapshot) {
        checkIdle();
        Objects.requireNonNull(snapshot).verify(this);
        if (snapshot.target || !snapshot.depth) throw new IllegalArgumentException("Expected a depth snapshot");
        return backend.captureSceneDepth(snapshot);
    }

    /** Draw into an off-screen target. Pass null to draw to the game's framebuffer. */
    public void renderPass(Image target, Clear clear, Consumer<Pass> commands) {
        checkIdle();
        Objects.requireNonNull(clear);
        Objects.requireNonNull(commands);
        if (target != null) {
            target.verify(this);
            if (!target.target || (clear.depth != null && !target.depth)) {
                throw new IllegalArgumentException("The image lacks the requested render attachments");
            }
        }
        drawing = true;
        try {
            backend.pass(target, clear, (hasDepth, draw) -> {
                Pass pass = new Pass(this, target, hasDepth, draw);
                try { commands.accept(pass); }
                finally { pass.open = false; }
            });
        } finally {
            drawing = false;
        }
    }

    public static ByteBuffer allocate(int bytes) {
        return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
    }

    private static ByteBuffer direct(ByteBuffer source) {
        ByteBuffer input = source.slice();
        if (input.isDirect()) return input;
        ByteBuffer result = allocate(input.remaining());
        result.put(input);
        result.flip();
        return result;
    }

    private static void validateSize(int width, int height) {
        if (width < 1 || height < 1 || (long) width * height > Integer.MAX_VALUE / 4) {
            throw new IllegalArgumentException("Invalid image dimensions");
        }
    }

    private void checkThread() {
        if (Thread.currentThread() != thread) throw new IllegalStateException("Rendering requires the owning render thread");
    }

    private void checkIdle() {
        checkThread();
        if (drawing) throw new IllegalStateException("Close the render pass before changing GPU resources");
    }

    private static void verifyId(String id) {
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Expected a namespaced identifier: " + id);
        }
    }

    private static <T> Map<String, T> copy(Map<String, T> map) {
        Map<String, T> result = new LinkedHashMap<>();
        map.forEach((name, value) -> {
            if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) throw new IllegalArgumentException("Invalid shader name: " + name);
            result.put(name, Objects.requireNonNull(value));
        });
        return Collections.unmodifiableMap(result);
    }
}
