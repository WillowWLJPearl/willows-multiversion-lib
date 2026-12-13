package dev.willow.multiversionlib.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.lwjgl.opengl.GL11;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

public final class WorldLightingHooks {
    public static void register(){MinecraftForge.EVENT_BUS.register(new WorldLightingHooks());}
    @SubscribeEvent public void onWorld(RenderWorldLastEvent event){
        if(!WorldLighting.active())return;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null)return;
        ActiveRenderInfo camera=mc.gameRenderer.getMainCamera();
        if(camera==null||!camera.isInitialized())return;
        IntBuffer vp=Renderer.allocate(64).asIntBuffer();
        GL11.glGetIntegerv(GL11.GL_VIEWPORT,vp);
        int width=vp.get(2),height=vp.get(3);
        if(width<=0||height<=0)return;
        FloatBuffer buffer=Renderer.allocate(64).asFloatBuffer();
        float[] projection=new float[16],view=new float[16];
        event.getProjectionMatrix().store(buffer);
        for(int i=0;i<16;i++)projection[i]=buffer.get(i);
        buffer.clear();
        event.getMatrixStack().last().pose().store(buffer);
        for(int i=0;i<16;i++)view[i]=buffer.get(i);
        VolumetricLighting.Frame frame=CameraMatrices.frame(width,height,camera.getPosition().x,
                camera.getPosition().y,camera.getPosition().z,view,projection);
        if(frame==null)return;
        WorldLighting.renderWorld(frame,(x,y,z)->{
            BlockPos pos=new BlockPos(x,y,z);
            return y>=0&&y<256&&mc.level.hasChunkAt(pos)&&mc.level.getBlockState(pos).isSolidRender(mc.level,pos);
        });
    }
}
