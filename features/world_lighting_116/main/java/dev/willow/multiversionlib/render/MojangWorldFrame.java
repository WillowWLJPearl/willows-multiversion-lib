package dev.willow.multiversionlib.render;

import org.lwjgl.opengl.GL11;
import java.nio.IntBuffer;
import com.mojang.math.Matrix4f;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.nio.FloatBuffer;

public final class MojangWorldFrame {
    private MojangWorldFrame() {}
    public static void render(Camera camera,Matrix4f view,Matrix4f projection) {
        if(!WorldLighting.active()) return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null) return;
        IntBuffer viewport=Renderer.allocate(64).asIntBuffer();
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        int width=viewport.get(2),height=viewport.get(3);
        if(width<=0 || height<=0)return;
        Vec3 pos=camera.getPosition();
        VolumetricLighting.Frame frame=CameraMatrices.frame(width,height,pos.x,pos.y,pos.z,
                array(view),array(projection));
        if(frame==null) return;
        WorldLighting.renderWorld(frame,(x,y,z)->{
            BlockPos block=new BlockPos(x,y,z);
            return mc.level.hasChunkAt(block) && mc.level.getBlockState(block).isSolidRender(mc.level,block);
        });
    }
    private static float[] array(Matrix4f matrix) {
        FloatBuffer buffer=Renderer.allocate(64).asFloatBuffer();
        matrix.store(buffer);
        float[] out=new float[16];
        buffer.position(0);
        buffer.get(out);
        return out;
    }
}
