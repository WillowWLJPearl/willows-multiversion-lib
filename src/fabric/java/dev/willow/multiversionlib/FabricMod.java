package dev.willow.multiversionlib;

import net.fabricmc.api.ModInitializer;

public final class FabricMod implements ModInitializer {
    @Override public void onInitialize() {
        MultiversionLib.init();
    }
}
