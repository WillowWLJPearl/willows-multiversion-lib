package dev.willow.multiversionlib.render.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import org.joml.Vector4f;
import dev.willow.multiversionlib.render.GpuGlWorldFrame;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class WorldLightingMixin {
    @Inject(method="renderLevel",at=@At("RETURN"))
    private void wml$worldLighting(GraphicsResourceAllocator resources,DeltaTracker ticks,
                                  boolean outline,Camera camera,
                                  Matrix4f view,Matrix4f basicProjection, Matrix4f projection,
                                  GpuBufferSlice fog,Vector4f fogColor,boolean sky,CallbackInfo ci){
        Vec3 pos=camera.getPosition();
        GpuGlWorldFrame.render(Minecraft.getInstance().getMainRenderTarget(),pos.x,pos.y,pos.z,view,projection,false);
    }
}
