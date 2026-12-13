package dev.willow.multiversionlib.render.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.willow.multiversionlib.render.JomlWorldFrame;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.*;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class WorldLightingMixin {
    @Inject(method="renderLevel",at=@At("RETURN"))
    private void wml$worldLighting(GraphicsResourceAllocator resources,DeltaTracker ticks,
                                  boolean outline,Camera camera,GameRenderer game,LightTexture light,
                                  Matrix4f view,Matrix4f projection,CallbackInfo ci) {
        JomlWorldFrame.render(camera,view,projection);
    }
}
