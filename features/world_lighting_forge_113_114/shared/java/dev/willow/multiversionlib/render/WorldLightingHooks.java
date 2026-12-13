package dev.willow.multiversionlib.render;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class WorldLightingHooks {
    public static void register(){MinecraftForge.EVENT_BUS.register(new WorldLightingHooks());}
    @SubscribeEvent public void onWorld(RenderWorldLastEvent event){
        if(!WorldLighting.active())return;
        Minecraft mc=Minecraft.getInstance();
        @CAMERA_CODE@
        FixedWorldFrame.render(x,y,z,(bx,by,bz)->{
            BlockPos p=new BlockPos(bx,by,bz);
            return by>=0&&by<256&&@BLOCK_QUERY@;
        });
    }
}
