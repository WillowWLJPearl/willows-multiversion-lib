package dev.willow.multiversionlib.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Attach the actual game-owned textures to a transient FBO; never assume the last GL pass left the main framebuffer bound. */
public final class GpuGlWorldFrame {
    private GpuGlWorldFrame(){}
    public static void render(RenderTarget target,double x,double y,double z,Matrix4fc view,Matrix4fc projection,boolean reversed){
        if(!WorldLighting.active()||target==null||target.width<=0||target.height<=0)return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null || !(target.getColorTexture() instanceof GlTexture)
                || !(target.getDepthTexture() instanceof GlTexture))return;
        Matrix4f rotation=new Matrix4f(view);
        if(Math.abs(rotation.determinant())<1e-10f)return;
        Vector3f eye=new Matrix4f(rotation).invert().transformPosition(new Vector3f());
        rotation.m30(0).m31(0).m32(0);
        Matrix4f vp=new Matrix4f(projection).mul(rotation);
        if(Math.abs(vp.determinant())<1e-10f)return;
        // The GL world projection may use either clip range. Inspect the active clip
        // convention only on drivers exposing GL 4.5 / ARB_clip_control.
        org.lwjgl.opengl.GLCapabilities caps=org.lwjgl.opengl.GL.getCapabilities();
        boolean zeroToOne=(caps.OpenGL45||caps.GL_ARB_clip_control)&&GL11.glGetInteger(0x935D)==0x935F;
        boolean upperLeft=(caps.OpenGL45||caps.GL_ARB_clip_control)&&GL11.glGetInteger(0x935C)==0x8CA2;
        VolumetricLighting.Frame frame=new VolumetricLighting.Frame(target.width,target.height,
                x+eye.x,y+eye.y,z+eye.z,vp.invert().get(new float[16]),zeroToOne,reversed,upperLeft,96,
                VolumetricLighting.Quality.MEDIUM);
        int draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        java.nio.IntBuffer viewport=Renderer.allocate(64).asIntBuffer();
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        int fbo=GL30.glGenFramebuffers();
        try{
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,fbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL11.GL_TEXTURE_2D,
                    ((GlTexture)target.getColorTexture()).getGlId(),0);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL11.GL_TEXTURE_2D,
                    ((GlTexture)target.getDepthTexture()).getGlId(),0);
            if(GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER)!=GL30.GL_FRAMEBUFFER_COMPLETE)return;
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL11.glViewport(0,0,target.width,target.height);
            WorldLighting.renderWorld(frame,(bx,by,bz)->{
                BlockPos p=new BlockPos(bx,by,bz);
                return mc.level.hasChunkAt(p)&&mc.level.getBlockState(p).isSolidRender();
            });
        }finally{
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);
            GL11.glViewport(viewport.get(0),viewport.get(1),viewport.get(2),viewport.get(3));
            GL30.glDeleteFramebuffers(fbo);
        }
    }
}
