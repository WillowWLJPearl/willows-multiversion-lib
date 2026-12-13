package dev.willow.multiversionlib.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** OpenGL game renderer adapter using the same JOML matrices as the world pass. */
public final class JomlWorldFrame {
    private JomlWorldFrame() {}
    public static void render(Camera camera,Matrix4f view,Matrix4f projection) {
        if(!WorldLighting.active()) return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null) return;
        RenderTarget target=mc.getMainRenderTarget();
        if(target.width<=0 || target.height<=0) return;
        Matrix4f rotation=new Matrix4f(view);
        if(Math.abs(rotation.determinant())<1e-10f) return;
        Vector3f eye=new Matrix4f(rotation).invert().transformPosition(new Vector3f());
        rotation.m30(0).m31(0).m32(0);
        Matrix4f vp=new Matrix4f(projection).mul(rotation);
        if(Math.abs(vp.determinant())<1e-10f) return;
        float[] inverse=vp.invert().get(new float[16]);
        Vec3 pos=camera.getPosition();
        VolumetricLighting.Frame frame=new VolumetricLighting.Frame(target.width,target.height,
                pos.x+eye.x,pos.y+eye.y,pos.z+eye.z,inverse,false,false,false,96,
                VolumetricLighting.Quality.MEDIUM);
        target.bindWrite(true);
        BlockPos.MutableBlockPos block=new BlockPos.MutableBlockPos();
        WorldLighting.renderWorld(frame,(x,y,z)->{
            block.set(x,y,z);
            return mc.level.hasChunkAt(block) && mc.level.getBlockState(block).isSolidRender(mc.level,block);
        });
    }
}
