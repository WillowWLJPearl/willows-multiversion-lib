package wml.mod_${mod_id};

import net.fabricmc.api.ModInitializer;

public final class QuiltEntry implements ModInitializer {
    @Override public void onInitialize() {
        ${initializer}.init();
    }
}
