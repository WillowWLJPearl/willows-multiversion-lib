package dev.willow.multiversionlib.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import java.util.function.BiConsumer;

/** Uses Minecraft's active RenderPearl device, including on Vulkan. */
public final class NativeBackend implements Backend {
    private final GpuDevice device;
    private final Supplier<RenderTarget> scene;

    public NativeBackend() {
        this(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft == null ? null : minecraft.gameRenderer.mainRenderTarget();
        });
    }

    NativeBackend(Supplier<RenderTarget> scene) {
        RenderSystem.assertOnRenderThread();
        device = RenderSystem.getDevice();
        this.scene = scene;
    }

    @Override public String name() { return device.getDeviceInfo().backendName(); }

    @Override public Handle compile(Renderer.PipelineSpec spec) { return new NativePipeline(device, spec); }

    @Override public Handle mesh(ByteBuffer vertices, ByteBuffer indices) {
        GpuBuffer vertex = device.createBuffer(() -> "WML vertices", GpuBuffer.USAGE_VERTEX, vertices);
        try {
            GpuBuffer index = indices == null ? null : device.createBuffer(() -> "WML indices", GpuBuffer.USAGE_INDEX, indices);
            return new Mesh(vertex, index);
        } catch (RuntimeException | Error failure) {
            vertex.close();
            throw failure;
        }
    }

    @Override public Handle image(int width, int height, ByteBuffer pixels, boolean target, boolean depth) {
        int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST;
        if (target) usage |= GpuTexture.USAGE_RENDER_ATTACHMENT;
        GpuTexture colorTexture = device.createTexture("WML color", usage, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
        GpuTextureView color = null;
        GpuTexture depthTexture = null;
        GpuTextureView depthView = null;
        try {
            color = device.createTextureView(colorTexture);
            if (depth) {
                depthTexture = device.createTexture("WML depth", GpuTexture.USAGE_RENDER_ATTACHMENT,
                        GpuFormat.D32_FLOAT, width, height, 1, 1);
                depthView = device.createTextureView(depthTexture);
            }
            if (pixels != null) {
                CommandEncoder encoder = device.createCommandEncoder();
                encoder.writeToTexture(colorTexture, pixels, 0, 0, 0, 0, width, height);
                encoder.submit();
            }
            return new Image(color, depthView);
        } catch (RuntimeException | Error failure) {
            if (depthView != null) depthView.close();
            if (depthTexture != null) depthTexture.close();
            if (color != null) color.close();
            colorTexture.close();
            throw failure;
        }
    }

    @Override public boolean supportsSceneColorCapture() { return true; }

    @Override public boolean captureSceneColor(Renderer.Image target) {
        RenderTarget main = scene.get();
        return main != null && copyScene(main.getColorTexture(), target);
    }

    @Override public boolean supportsSceneDepthCapture() { return true; }

    @Override public Handle depthSnapshot(int width, int height) {
        GpuTexture texture = device.createTexture("WML scene depth",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                GpuFormat.D32_FLOAT, width, height, 1, 1);
        try {
            return new Image(device.createTextureView(texture), null);
        } catch (RuntimeException | Error failure) {
            texture.close();
            throw failure;
        }
    }

    @Override public boolean captureSceneDepth(Renderer.Image target) {
        RenderTarget main = scene.get();
        return main != null && copyScene(main.getDepthTexture(), target);
    }

    private boolean copyScene(GpuTexture source, Renderer.Image target) {
        GpuTexture destination = ((Image) target.handle).color().texture();
        if (source == null || source == destination || source.isClosed()
                || source.getFormat() != destination.getFormat()
                || (source.usage() & GpuTexture.USAGE_COPY_SRC) == 0
                || source.getWidth(0) != target.width || source.getHeight(0) != target.height) {
            return false;
        }
        CommandEncoder encoder = device.createCommandEncoder();
        encoder.copyTextureToTexture(source, destination, 0, 0, 0, 0, 0, target.width, target.height);
        encoder.submit();
        return true;
    }

    @Override public void pass(Renderer.Image target, Renderer.Clear clear, BiConsumer<Boolean, Draw> commands) {
        GpuTextureView color;
        GpuTextureView depth;
        if (target == null) {
            RenderTarget main = scene.get();
            if (main == null) throw new IllegalStateException("Minecraft's main render target is unavailable");
            color = main.getColorTextureView();
            depth = main.getDepthTextureView();
        } else {
            Image image = (Image) target.handle;
            color = image.color();
            depth = image.depth();
        }
        if (depth == null && clear.depth != null) throw new IllegalArgumentException("The target lacks a depth attachment");
        Optional<Vector4fc> colorClear = clear.rgba == null ? Optional.empty()
                : Optional.of(new Vector4f(clear.color(24), clear.color(16), clear.color(8), clear.color(0)));
        OptionalDouble depthClear = clear.depth == null ? OptionalDouble.empty() : OptionalDouble.of(1 - clear.depth);
        CommandEncoder encoder = device.createCommandEncoder();
        try (RenderPass pass = NativePipeline.begin(encoder, color, depth, colorClear, depthClear)) {
            commands.accept(depth != null, (pipeline, mesh, uniforms, textures) ->
                    draw(encoder, pass, color.texture().getFormat(), pipeline, mesh, uniforms, textures));
        } finally {
            encoder.submit();
        }
    }

    private void draw(CommandEncoder encoder, RenderPass pass, GpuFormat format, Renderer.Pipeline pipeline,
                      Renderer.Mesh mesh, Map<String, float[]> uniforms, Map<String, Renderer.Image> textures) {
        pass.setPipeline(((NativePipeline) pipeline.handle).get(pass, format));
        Mesh buffers = (Mesh) mesh.handle;
        pass.setVertexBuffer(0, buffers.vertex().slice());

        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        pipeline.spec.blocks.forEach((name, length) -> {
            ByteBuffer data = Renderer.allocate(length * 16);
            data.asFloatBuffer().put(uniforms.get(name));
            pass.setUniform(name, encoder.transientMemory().uploadGpu(data, alignment, GpuBuffer.USAGE_UNIFORM));
        });
        pipeline.spec.samplers.forEach((name, filter) -> {
            Image image = (Image) textures.get(name).handle;
            FilterMode mode = filter == Renderer.Filter.NEAREST ? FilterMode.NEAREST : FilterMode.LINEAR;
            pass.setUniform(name, image.color(), RenderSystem.getSamplerCache().getClampToEdge(mode));
        });
        if (mesh.indices != 0) {
            pass.setIndexBuffer(buffers.index(), IndexType.INT);
            pass.drawIndexed(mesh.indices, 1, 0, 0, 0);
        } else {
            pass.draw(mesh.vertices, 1, 0, 0);
        }
    }

    static GpuFormat attribute(Renderer.Attribute attribute) {
        return switch (attribute) {
            case FLOAT -> GpuFormat.R32_FLOAT;
            case FLOAT2 -> GpuFormat.RG32_FLOAT;
            case FLOAT3 -> GpuFormat.RGB32_FLOAT;
            case FLOAT4 -> GpuFormat.RGBA32_FLOAT;
            case RGBA8 -> GpuFormat.RGBA8_UNORM;
        };
    }

    static PrimitiveTopology primitive(Renderer.Topology topology) {
        // Vanilla's LINES expands lines to quads and expects special vertex attributes.
        return topology == Renderer.Topology.LINES ? PrimitiveTopology.DEBUG_LINES : PrimitiveTopology.valueOf(topology.name());
    }

    static Optional<BlendFunction> blend(Renderer.Blend blend) {
        return Optional.ofNullable(switch (blend) {
            case OPAQUE -> null;
            case ALPHA -> new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
                    BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA);
            case ADDITIVE -> new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE);
        });
    }

    static Optional<DepthStencilState> depth(Renderer.Depth depth) {
        return depth == Renderer.Depth.OFF ? Optional.empty()
                : Optional.of(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, depth == Renderer.Depth.WRITE));
    }

    static BindGroupLayout bindings(Renderer.PipelineSpec spec) {
        BindGroupLayout.Builder builder = BindGroupLayout.builder();
        spec.blocks.keySet().forEach(name -> builder.withUniform(name, UniformType.UNIFORM_BUFFER));
        spec.samplers.keySet().forEach(name -> builder.withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER));
        return builder.build();
    }

    private record Mesh(GpuBuffer vertex, GpuBuffer index) implements Handle {
        @Override public void close() {
            try { vertex.close(); }
            finally { if (index != null) index.close(); }
        }
    }

    private record Image(GpuTextureView color, GpuTextureView depth) implements Handle {
        @Override public void close() {
            try { closeAttachment(color); }
            finally { if (depth != null) closeAttachment(depth); }
        }

        private static void closeAttachment(GpuTextureView view) {
            GpuTexture texture = view.texture();
            try { view.close(); }
            finally { texture.close(); }
        }
    }
}
