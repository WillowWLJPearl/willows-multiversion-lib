package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ResourcePackScreen;
import net.minecraft.client.gui.screen.resourcepack.ResourcePackWidget;
import net.minecraft.client.render.Tessellator;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ResourcePackWidget.class)
public abstract class FabricLegacyGearMixin {
    @Shadow protected abstract String getName();
    @Shadow @Final protected MinecraftClient client;
    @Shadow @Final protected ResourcePackScreen screen;
    @Inject(method="method_6700(IIIIILnet/minecraft/client/render/Tessellator;IIZ)V",at=@At("TAIL"),require=0)
    private void wml$render17(int index,int x,int y,int width,int height,Tessellator tess,int mx,int my,boolean selected,CallbackInfo ci){
        wml$gear(x,y,mx,my);
    }
    @Inject(method="method_6700(IIIIIIIZ)V",at=@At("TAIL"),require=0)
    private void wml$render18(int index,int x,int y,int width,int height,int mx,int my,boolean selected,CallbackInfo ci){
        wml$gear(x,y,mx,my);
    }
    @Inject(method="method_6700(IIIIIIIZF)V",at=@At("TAIL"),require=0)
    private void wml$render112(int index,int x,int y,int width,int height,int mx,int my,boolean selected,float tick,CallbackInfo ci){
        wml$gear(x,y,mx,my);
    }
    @Inject(method="method_6699(IIIIII)Z",at=@At("HEAD"),cancellable=true,require=0)
    private void wml$click(int index,int mx,int my,int button,int x,int y,CallbackInfoReturnable<Boolean> ci){
        if(button!=0||x<19||x>=32||y<1||y>=14)return;
        PackConfiguration cfg=FabricLegacyPackHooks.config(getName());
        if(cfg==null)return;
        client.setScreen(new FabricLegacyPackScreen(screen,getName(),cfg));
        ci.setReturnValue(true);
    }
    @Unique private void wml$gear(int x,int y,int mx,int my){
        if(mx<x||mx>=x+32||my<y||my>=y+32||FabricLegacyPackHooks.config(getName())==null)return;
        int gx=x+19,gy=y+1;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_COLOR_BUFFER_BIT|GL11.GL_CURRENT_BIT);
        try{
            GL11.glDisable(GL11.GL_TEXTURE_2D);GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
            wml$rect(gx,gy,gx+13,gy+13,.125F,.88F);
            float c=mx>=gx&&my<gy+13?1F:.73F;
            wml$rect(gx+4,gy+2,gx+9,gy+11,c,1);wml$rect(gx+2,gy+4,gx+11,gy+9,c,1);
            wml$rect(gx+3,gy+3,gx+5,gy+5,c,1);wml$rect(gx+8,gy+3,gx+10,gy+5,c,1);
            wml$rect(gx+3,gy+8,gx+5,gy+10,c,1);wml$rect(gx+8,gy+8,gx+10,gy+10,c,1);
            wml$rect(gx+5,gy+5,gx+8,gy+8,.125F,1);
        }finally{GL11.glPopAttrib();}
    }
    @Unique private static void wml$rect(int x,int y,int X,int Y,float c,float a){
        GL11.glColor4f(c,c,c,a);GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2i(x,Y);GL11.glVertex2i(X,Y);GL11.glVertex2i(X,y);GL11.glVertex2i(x,y);GL11.glEnd();
    }
}
