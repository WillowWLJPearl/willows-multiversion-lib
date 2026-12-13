package dev.willow.multiversionlib.render.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.willow.multiversionlib.render.VolumetricLighting;
import dev.willow.multiversionlib.render.WorldLighting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class WorldLightingMixin {
    @Unique private final float[] wml$projection = new float[16];
    @Unique private boolean wml$worldProjection;
    @Inject(method="renderLevel",at=@At("HEAD"))
    private void wml$resetProjection(CallbackInfo ci){wml$worldProjection=false;}
    @ModifyArg(method="renderLevel",at=@At(value="INVOKE",
            target="Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private Matrix4f wml$saveProjection(Matrix4f projection){
        projection.get(wml$projection);
        wml$worldProjection=true;
        return projection;
    }
    @Inject(method="render3dHud",at=@At("HEAD"))
    private void wml$drawWorldLights(CameraRenderState camera,PlayerRenderState player,
                                    OptionsRenderState options,boolean renderHand,CallbackInfo ci){
        if(!wml$worldProjection||!WorldLighting.active())return;
        wml$worldProjection=false;
        Minecraft mc=Minecraft.getInstance();
        ClientLevel world=mc.level;
        if(world==null)return;
        RenderTarget target=mc.gameRenderer.mainRenderTarget();
        if(target.width<=0||target.height<=0)return;
        VolumetricLighting.Frame frame=VolumetricLighting.Frame.fromCamera(
                target.width,target.height,camera.pos.x,camera.pos.y,camera.pos.z,
                camera.yRot,camera.xRot,wml$projection,
                RenderSystem.getDevice().getDeviceInfo().isZZeroToOne(),true,false,96,
                VolumetricLighting.Quality.MEDIUM);
        WorldLighting.renderWorld(frame,(x,y,z)->{
            BlockPos p=new BlockPos(x,y,z);
            return y>=world.getMinY()&&y<world.getMaxY()&&world.hasChunkAt(p)
                    &&world.getBlockState(p).isSolidRender();
        });
    }
    @Inject(method="close",at=@At("HEAD"))
    private void wml$closeWorldLighting(CallbackInfo ci){WorldLighting.release();}
}
