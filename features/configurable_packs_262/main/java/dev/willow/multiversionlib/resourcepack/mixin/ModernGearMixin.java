package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(targets="net.minecraft.client.gui.screens.packs.TransferableSelectionList$PackEntry")
public abstract class ModernGearMixin implements PackGearTarget{
    @Unique private int wml$gearX,wml$gearY;
    @Unique private boolean wml$positioned;
    @Shadow public abstract String getPackId();
    @Unique private LayoutElement wml$row(){return (LayoutElement)(Object)this;}

    @Group(name="wmlGear",min=1,max=1)
    @Inject(method="extractContent(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIZF)V",at=@At("TAIL"),require=0)
    private void wml$legacyGear(GuiGraphicsExtractor g,int mx,int my,boolean hovered,float partial,CallbackInfo ci){
        wml$drawGear(g,mx,my,hovered);
    }

    @Group(name="wmlGear",min=1,max=1)
    @Inject(method="extractContent(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Z)V",at=@At("TAIL"),require=0)
    private void wml$modernGear(GuiGraphicsExtractor g,boolean hovered,CallbackInfo ci){
        Minecraft mc=Minecraft.getInstance();
        wml$drawGear(g,(int)mc.mouseHandler.getScaledXPos(mc.getWindow()),
                (int)mc.mouseHandler.getScaledYPos(mc.getWindow()),hovered);
    }

    @Unique private void wml$drawGear(GuiGraphicsExtractor g,int mx,int my,boolean hovered){
        int x=(wml$row().getX()+2),y=(wml$row().getY()+2);
        wml$gearX=x+19;wml$gearY=y+1;wml$positioned=true;
        if(mx<x||mx>=x+32||my<y||my>=y+32||ModernPackHooks.config(getPackId())==null)return;
        int gx=wml$gearX,gy=wml$gearY,c=mx>=gx&&my>=gy&&my<gy+13?0xFFFFFFFF:0xFFBBBBBB;
        g.fill(gx,gy,gx+13,gy+13,0xE0202020);
        g.fill(gx+4,gy+2,gx+9,gy+11,c);g.fill(gx+2,gy+4,gx+11,gy+9,c);
        g.fill(gx+3,gy+3,gx+5,gy+5,c);g.fill(gx+8,gy+3,gx+10,gy+5,c);
        g.fill(gx+3,gy+8,gx+5,gy+10,c);g.fill(gx+8,gy+8,gx+10,gy+10,c);
        g.fill(gx+5,gy+5,gx+8,gy+8,0xFF202020);
    }
    @Override public boolean wml$tryOpen(double mx,double my,int button){
        if(!wml$positioned||button!=InputConstants.MOUSE_BUTTON_LEFT||mx<wml$gearX||mx>=wml$gearX+13||my<wml$gearY||my>=wml$gearY+13)return false;
        // A scrolled or rebuilt row must never consume the previous row's click.
        if(wml$gearX!=wml$row().getX()+21||wml$gearY!=wml$row().getY()+3)return false;
        PackConfiguration config=ModernPackHooks.config(getPackId());if(config==null)return false;
        Minecraft mc=Minecraft.getInstance();
        mc.gui.setScreen(new ModernPackScreen(mc.gui.screen(),getPackId(),config));
        return true;
    }
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)
    private void wml$click(MouseButtonEvent event,boolean twice,CallbackInfoReturnable<Boolean> ci){
        if(wml$tryOpen(event.x(),event.y(),event.button()))ci.setReturnValue(true);
    }
}
