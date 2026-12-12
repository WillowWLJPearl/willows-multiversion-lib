package dev.willow.multiversionlib;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Applies the display compatibility workaround on the first real render tick. */
public final class LegacyForgeRenderHook {
    private boolean finished;
    public static void register() {
        FMLCommonHandler.instance().bus().register(new LegacyForgeRenderHook());
    }
    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (!finished && event.phase == TickEvent.Phase.START && LegacyDisplayCompatibility.apply()) {
            finished = true;
            FMLCommonHandler.instance().bus().unregister(this);
        }
    }
}
