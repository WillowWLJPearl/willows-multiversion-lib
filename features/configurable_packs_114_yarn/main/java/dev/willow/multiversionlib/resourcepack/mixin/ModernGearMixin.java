package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(targets="net.minecraft.client.gui.screen.resourcepack.ResourcePackListWidget$ResourcePackEntry")
public abstract class ModernGearMixin{
    @Unique private String wml$packId(){return ModernPackHooks.entryId(this);}
    @Unique private int wml$left,wml$top;
    @Unique private boolean wml$visible;
    @Inject(method="render",at=@At("TAIL"))
    private void wml$gear(int index,int y,int x,int width,int height,int mx,int my,boolean hovered,float partial,CallbackInfo ci){
        wml$left=x;wml$top=y;wml$visible=hovered;
        if(!hovered)return;
        if(mx<x||mx>=x+32||my<y||my>=y+32||ModernPackHooks.config(wml$packId())==null)return;
        int gx=x+19,gy=y+1,c=mx>=gx&&my<gy+13?0xFFFFFFFF:0xFFBBBBBB;
        DrawableHelper.fill(gx,gy,gx+13,gy+13,0xE0202020);
        DrawableHelper.fill(gx+4,gy+2,gx+9,gy+11,c);DrawableHelper.fill(gx+2,gy+4,gx+11,gy+9,c);
        DrawableHelper.fill(gx+3,gy+3,gx+5,gy+5,c);DrawableHelper.fill(gx+8,gy+3,gx+10,gy+5,c);
        DrawableHelper.fill(gx+3,gy+8,gx+5,gy+10,c);DrawableHelper.fill(gx+8,gy+8,gx+10,gy+10,c);
        DrawableHelper.fill(gx+5,gy+5,gx+8,gy+8,0xFF202020);
    }
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)
    private void wml$click(double mx,double my,int button,CallbackInfoReturnable<Boolean> ci){
        double x=mx-wml$left,y=my-wml$top;
        if(!wml$visible||button!=0||x<19||x>=32||y<1||y>=14)return;
        PackConfiguration config=ModernPackHooks.config(wml$packId());if(config==null)return;
        MinecraftClient mc=MinecraftClient.getInstance();
        mc.openScreen(new ModernPackScreen(mc.currentScreen,wml$packId(),config));ci.setReturnValue(true);
    }
}
