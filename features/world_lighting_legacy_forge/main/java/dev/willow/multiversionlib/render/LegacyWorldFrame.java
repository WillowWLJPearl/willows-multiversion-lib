package dev.willow.multiversionlib.render;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import org.lwjgl.opengl.GL11;

/** Legacy OpenGL world pass. All matrices come from the same active world view. */
final class LegacyWorldFrame {
    private LegacyWorldFrame() {}
    static VolumetricLighting.Frame capture(double originX,double originY,double originZ) {
        FloatBuffer model=Renderer.allocate(64).asFloatBuffer(),projection=Renderer.allocate(64).asFloatBuffer();
        IntBuffer viewport=Renderer.allocate(64).asIntBuffer();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX,model);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX,projection);
        GL11.glGetInteger(GL11.GL_VIEWPORT,viewport);
        if(viewport.get(2)<=0 || viewport.get(3)<=0) return null;
        float[] m=new float[16],p=new float[16];
        model.get(m); projection.get(p);
        return CameraMatrices.frame(viewport.get(2),viewport.get(3),originX,originY,originZ,m,p);
    }
}
