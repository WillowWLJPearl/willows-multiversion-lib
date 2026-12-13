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
        float[] inv=inverse(m);
        if(inv==null || Math.abs(inv[15])<1e-8f) return null;
        // The entity interpolation is the world render origin, not necessarily
        // the eye. Undo the model-view translation, including third-person offset.
        double x=originX+inv[12]/inv[15],y=originY+inv[13]/inv[15],z=originZ+inv[14]/inv[15];
        m[12]=m[13]=m[14]=0;
        float[] vp=inverse(multiply(p,m));
        if(vp==null) return null;
        return new VolumetricLighting.Frame(viewport.get(2),viewport.get(3),x,y,z,vp,
                false,false,false,96,VolumetricLighting.Quality.MEDIUM);
    }
    static float[] multiply(float[] a,float[] b) {
        float[] out=new float[16];
        for(int col=0;col<4;col++) for(int row=0;row<4;row++)
            for(int k=0;k<4;k++) out[col*4+row]+=a[k*4+row]*b[col*4+k];
        return out;
    }
    static float[] inverse(float[] a) {
        double[][] m=new double[4][8];
        for(int r=0;r<4;r++) {
            for(int c=0;c<4;c++) m[r][c]=a[c*4+r];
            m[r][r+4]=1;
        }
        for(int c=0;c<4;c++) {
            int best=c;
            for(int r=c+1;r<4;r++) if(Math.abs(m[r][c])>Math.abs(m[best][c])) best=r;
            if(Math.abs(m[best][c])<1e-12 || !Double.isFinite(m[best][c])) return null;
            double[] tmp=m[c]; m[c]=m[best]; m[best]=tmp;
            double scale=m[c][c];
            for(int j=0;j<8;j++) m[c][j]/=scale;
            for(int r=0;r<4;r++) if(r!=c) {
                double f=m[r][c];
                for(int j=0;j<8;j++) m[r][j]-=f*m[c][j];
            }
        }
        float[] out=new float[16];
        for(int r=0;r<4;r++) for(int c=0;c<4;c++) {
            out[c*4+r]=(float)m[r][c+4];
            if(!Float.isFinite(out[c*4+r])) return null;
        }
        return out;
    }
}
