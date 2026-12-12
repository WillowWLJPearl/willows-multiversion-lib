package dev.willow.multiversionlib;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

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
