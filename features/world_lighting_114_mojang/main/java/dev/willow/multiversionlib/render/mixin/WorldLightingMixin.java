package dev.willow.multiversionlib.render.mixin;

import dev.willow.multiversionlib.render.FixedWorldFrame;
import dev.willow.multiversionlib.render.WorldLighting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class WorldLightingMixin {
    @Inject(method="renderLevel",at=@At(value="INVOKE",
        target="Lcom/mojang/blaze3d/platform/GlStateManager;clear(IZ)V",ordinal=1))
    private void wml$worldLighting(float partial,long finish,CallbackInfo ci){
        if(!WorldLighting.active())return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null)return;
        Camera camera=mc.gameRenderer.getMainCamera();
        if(camera==null||!camera.isInitialized())return;
        Vec3 pos=camera.getPosition();
        FixedWorldFrame.render(pos.x,pos.y,pos.z,(x,y,z)->{
            BlockPos p=new BlockPos(x,y,z);
            return y>=0&&y<256&&mc.level.hasChunkAt(p) && mc.level.getBlockState(p).isSolidRender(mc.level,p);
        });
    }
}
