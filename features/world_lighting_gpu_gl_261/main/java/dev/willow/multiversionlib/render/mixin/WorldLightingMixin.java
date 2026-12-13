package dev.willow.multiversionlib.render.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.willow.multiversionlib.render.GpuGlWorldFrame;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class WorldLightingMixin {
    @Inject(method="renderLevel",at=@At("RETURN"))
    private void wml$worldLighting(GraphicsResourceAllocator resources,DeltaTracker ticks,
                                  boolean outline,CameraRenderState camera,Matrix4fc view,
                                  GpuBufferSlice fog,Vector4f fogColor,boolean sky,
                                  ChunkSectionsToRender sections,CallbackInfo ci){
        Minecraft mc=Minecraft.getInstance();
        GpuGlWorldFrame.render(mc.getMainRenderTarget(),
                camera.pos.x,camera.pos.y,camera.pos.z,view,camera.projectionMatrix,false);
    }
}
