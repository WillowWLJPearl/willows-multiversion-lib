package dev.example;

import net.fabricmc.api.ModInitializer;

public final class FabricMod implements ModInitializer {
    @Override public void onInitialize() {
        Example.init();
    }
}
