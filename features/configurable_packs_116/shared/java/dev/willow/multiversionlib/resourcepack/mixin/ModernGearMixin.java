package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.*;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(targets="net.minecraft.client.gui.screens.packs.TransferableSelectionList$PackEntry")
public abstract class ModernGearMixin{
    @Unique private String wml$packId(){return ModernPackHooks.entryId(this);}
    @Unique private int wml$left,wml$top;
    @Unique private boolean wml$visible;
    @Inject(method="render",at=@At("TAIL"))
    private void wml$gear(PoseStack g,int index,int y,int x,int width,int height,int mx,int my,boolean hovered,float partial,CallbackInfo ci){
        wml$left=x;wml$top=y;wml$visible=hovered;
        if(!hovered)return;
        if(mx<x||mx>=x+32||my<y||my>=y+32||ModernPackHooks.config(wml$packId())==null)return;
        PackClientSmoke116.gearDrawn(wml$packId());
        int gx=x+19,gy=y+1,c=mx>=gx&&my<gy+13?0xFFFFFFFF:0xFFBBBBBB;
        GuiComponent.fill(g,gx,gy,gx+13,gy+13,0xE0202020);
        GuiComponent.fill(g,gx+4,gy+2,gx+9,gy+11,c);GuiComponent.fill(g,gx+2,gy+4,gx+11,gy+9,c);
        GuiComponent.fill(g,gx+3,gy+3,gx+5,gy+5,c);GuiComponent.fill(g,gx+8,gy+3,gx+10,gy+5,c);
        GuiComponent.fill(g,gx+3,gy+8,gx+5,gy+10,c);GuiComponent.fill(g,gx+8,gy+8,gx+10,gy+10,c);
        GuiComponent.fill(g,gx+5,gy+5,gx+8,gy+8,0xFF202020);
    }
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)
    private void wml$click(double mx,double my,int button,CallbackInfoReturnable<Boolean> ci){
        double x=mx-wml$left,y=my-wml$top;
        if(!wml$visible||button!=0||x<19||x>=32||y<1||y>=14)return;
        PackConfiguration config=ModernPackHooks.config(wml$packId());if(config==null)return;
        Minecraft mc=Minecraft.getInstance();
        mc.setScreen(new ModernPackScreen(mc.screen,wml$packId(),config));ci.setReturnValue(true);
    }
}
