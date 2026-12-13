package dev.willow.multiversionlib.render.mixin;

import dev.willow.multiversionlib.render.FixedWorldFrame;
import dev.willow.multiversionlib.render.WorldLighting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class WorldLightingMixin {
    @Inject(method="renderWorld",at=@At(value="INVOKE",
        target="Lcom/mojang/blaze3d/platform/GlStateManager;clear(IZ)V",ordinal=1))
    private void wml$worldLighting(float partial,long finish,CallbackInfo ci){
        if(!WorldLighting.active())return;
        MinecraftClient mc=MinecraftClient.getInstance();
        if(mc.world==null)return;
        Camera camera=mc.gameRenderer.getCamera();
        if(camera==null||!camera.isReady())return;
        Vec3d pos=camera.getPos();
        FixedWorldFrame.render(pos.x,pos.y,pos.z,(x,y,z)->{
            BlockPos p=new BlockPos(x,y,z);
            return y>=0&&y<256&&mc.world.isChunkLoaded(p) && mc.world.getBlockState(p).isFullOpaque(mc.world,p);
        });
    }
}
