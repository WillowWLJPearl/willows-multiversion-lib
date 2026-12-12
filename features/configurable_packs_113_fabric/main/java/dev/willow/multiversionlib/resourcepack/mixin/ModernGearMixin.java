package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(targets="net.minecraft.client.gui.screen.resourcepack.ResourcePackEntryWidget")
public abstract class ModernGearMixin{
    @Unique private int wml$x,wml$y;
    @Unique private String wml$id(){return ModernPackHooks.entryId(this);}
    @Inject(method="method_6700(IIIIZF)V",at=@At("TAIL"),require=0)
    private void wml$draw(int x,int y,int w,int h,boolean hovered,float tick,CallbackInfo ci){
        wml$x=x;wml$y=y;
        if(!hovered||ModernPackHooks.config(wml$id())==null)return;
        int gx=x+19,gy=y+1,c=0xFFBBBBBB;
        DrawableHelper.fill(gx,gy,gx+13,gy+13,0xE0202020);
        DrawableHelper.fill(gx+4,gy+2,gx+9,gy+11,c);DrawableHelper.fill(gx+2,gy+4,gx+11,gy+9,c);
        DrawableHelper.fill(gx+3,gy+3,gx+5,gy+5,c);DrawableHelper.fill(gx+8,gy+3,gx+10,gy+5,c);
        DrawableHelper.fill(gx+3,gy+8,gx+5,gy+10,c);DrawableHelper.fill(gx+8,gy+8,gx+10,gy+10,c);
        DrawableHelper.fill(gx+5,gy+5,gx+8,gy+8,0xFF202020);
    }
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true,require=0)
    private void wml$click(double mx,double my,int button,CallbackInfoReturnable<Boolean> ci){
        if(button!=0||mx<wml$x+19||mx>=wml$x+32||my<wml$y+1||my>=wml$y+14)return;
        String id=wml$id();PackConfiguration cfg=ModernPackHooks.config(id);if(cfg==null)return;
        MinecraftClient client=MinecraftClient.getInstance();
        client.setScreen(new ModernPackScreen(client.currentScreen,id,cfg));ci.setReturnValue(true);
    }
}
