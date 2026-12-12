package dev.willow.multiversionlib.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.resources.Identifier;
import org.joml.Vector4fc;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

final class NativePipeline implements Backend.Handle {
    private final GpuDevice device;
    private final Renderer.PipelineSpec spec;
    private final VertexFormat layout;
    private final Map<GpuFormat, CompiledRenderPipeline> compiled = new HashMap<>();

    NativePipeline(GpuDevice device, Renderer.PipelineSpec spec) {
        this.device = device;
        this.spec = spec;
        VertexFormat.Builder builder = VertexFormat.builder(0);
        spec.layout.attributes.forEach((name, type) -> builder.addAttribute(name, NativeBackend.attribute(type)));
        layout = builder.build();
    }

    static RenderPass begin(CommandEncoder encoder, GpuTextureView color, GpuTextureView depth,
                            Optional<Vector4fc> clear, OptionalDouble clearDepth) {
        return depth == null ? encoder.createRenderPass(() -> "WML draw", color, clear)
                : encoder.createRenderPass(() -> "WML draw", color, clear, depth, clearDepth);
    }

    CompiledRenderPipeline get(RenderPass pass, GpuFormat format) {
        return compiled.computeIfAbsent(format, this::compile);
    }

    private CompiledRenderPipeline compile(GpuFormat format) {
        Identifier id = Identifier.parse(spec.id);
        RenderPipeline pipeline = RenderPipeline.builder()
                .withLocation(id).withVertexShader(id).withFragmentShader(id)
                .withVertexBinding(0, layout).withPrimitiveTopology(NativeBackend.primitive(spec.topology))
                .withBindGroupLayout(NativeBackend.bindings(spec)).withCull(spec.cull)
                .withColorTargetState(new ColorTargetState(NativeBackend.blend(spec.blend), format, ColorTargetState.WRITE_ALL))
                .withDepthStencilState(NativeBackend.depth(spec.depth)).build();
        try (ShaderSource source = new ShaderSource() {
            private final Map<Identifier, CachedIncludeSource> includes = new HashMap<>();

            @Override public String getShader(Identifier id, ShaderType type) {
                return type == ShaderType.VERTEX ? spec.shaders.modernVertex : spec.shaders.modernFragment;
            }

            @Override public CachedIncludeSource getInclude(Identifier id) {
                return includes.computeIfAbsent(id, name -> {
                    String source = spec.shaders.includes.get(name.toString());
                    return source == null ? CachedIncludeSource.createError("Missing WML shader include " + name)
                            : CachedIncludeSource.create(name, source);
                });
            }

            @Override public void close() {
                includes.values().forEach(CachedIncludeSource::close);
            }
        }) {
            CompiledRenderPipeline result = device.compilePipeline(pipeline, source, Runnable::run).join().finishCompile();
            if (result == null) throw new IllegalArgumentException("Could not compile pipeline " + spec.id);
            return result;
        }
    }

    @Override public void close() {
        compiled.values().forEach(CompiledRenderPipeline::close);
        compiled.clear();
    }
}
