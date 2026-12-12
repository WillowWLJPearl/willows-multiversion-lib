package dev.willow.multiversionlib.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.Identifier;
import org.joml.Vector4fc;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

final class NativePipeline implements Backend.Handle {
    private final Renderer.PipelineSpec spec;
    private final VertexFormat layout;
    private final Map<RenderPassLayout.Subpass, CompiledRenderPipeline> compiled = new HashMap<>();

    NativePipeline(GpuDevice device, Renderer.PipelineSpec spec) {
        this.spec = spec;
        VertexFormat.Builder builder = VertexFormat.builder(0);
        spec.layout.attributes.forEach((name, type) -> builder.addAttribute(name, NativeBackend.attribute(type)));
        layout = builder.build();
    }

    static RenderPass begin(CommandEncoder encoder, GpuTextureView color, GpuTextureView depth,
                            Optional<Vector4fc> clear, OptionalDouble clearDepth) {
        GpuFormat format = color.texture().getFormat();
        RenderPassLayout layout = depth == null ? RenderPassLayout.simple("WML draw", format, 1)
                : RenderPassLayout.simple("WML draw", format, 1, depth.texture().getFormat());
        return depth == null ? encoder.createRenderPass(() -> "WML draw", layout, color, clear)
                : encoder.createRenderPass(() -> "WML draw", layout, color, clear, depth, clearDepth);
    }

    CompiledRenderPipeline get(RenderPass pass, GpuFormat format) {
        return compiled.computeIfAbsent(pass.activeSubpass(), this::compile);
    }

    private CompiledRenderPipeline compile(RenderPassLayout.Subpass subpass) {
        Identifier id = Identifier.parse(spec.id);
        RenderPipeline pipeline = RenderPipeline.builder()
                .withLocation(id).withVertexShader(id).withFragmentShader(id)
                .withVertexBinding(0, layout).withPrimitiveTopology(NativeBackend.primitive(spec.topology))
                .withBindGroupLayout(NativeBackend.bindings(spec)).withCull(spec.cull)
                .withColorTargetState(new ColorTargetState(NativeBackend.blend(spec.blend), ColorTargetState.WRITE_ALL))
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
            CompiledRenderPipeline result = RenderSystem.getPipelineBuilder().compilePipeline(pipeline, subpass, source).finishCompile();
            if (result == null) throw new IllegalArgumentException("Could not compile pipeline " + spec.id);
            return result;
        }
    }

    @Override public void close() {
        compiled.values().forEach(CompiledRenderPipeline::close);
        compiled.clear();
    }
}
