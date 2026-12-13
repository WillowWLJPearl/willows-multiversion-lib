package dev.willow.multiversionlib.render;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import org.lwjgl.opengl.GL11;

/** Fixed-function GL world matrices on LWJGL 3 (1.13–1.14). */
public final class FixedWorldFrame {
    private FixedWorldFrame(){}
    public static void render(double x,double y,double z,BlockOcclusion.World blocks){
        if(!WorldLighting.active())return;
        FloatBuffer model=Renderer.allocate(64).asFloatBuffer(),projection=Renderer.allocate(64).asFloatBuffer();
        IntBuffer viewport=Renderer.allocate(64).asIntBuffer();
        GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX,model);
        GL11.glGetFloatv(GL11.GL_PROJECTION_MATRIX,projection);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        if(viewport.get(2)<=0||viewport.get(3)<=0)return;
        float[] m=new float[16],p=new float[16];
        model.get(m);projection.get(p);
        VolumetricLighting.Frame frame=CameraMatrices.frame(viewport.get(2),viewport.get(3),x,y,z,m,p);
        if(frame!=null)WorldLighting.renderWorld(frame,blocks);
    }
}
