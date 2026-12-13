package dev.willow.multiversionlib;

/** Shared, loader-independent initialization. Keep client rendering out of server startup. */
public final class MultiversionLib {
    public static final String MOD_ID = "willowsmultiversionlib";
    private MultiversionLib() {}

    public static void init() {
        LegacyDisplayCompatibility.initialize();
        if (ClientRuntime.gameDirectory() != null) {
            try {
                Class.forName("dev.willow.multiversionlib.render.WorldLightingHooks").getMethod("register").invoke(null);
            } catch (ClassNotFoundException ignored) {
                // Consumer must provide a world-render adapter on this target.
            } catch (ReflectiveOperationException | LinkageError e) {
                java.util.logging.Logger.getLogger(MOD_ID).warning("World lighting adapter unavailable: " + e);
            }
            try {
                Class.forName("dev.willow.multiversionlib.resourcepack.LegacyPackHooks").getMethod("register").invoke(null);
            } catch (ClassNotFoundException ignored) {
                // A different loader/version needs its own GUI and pack adapter.
            } catch (ReflectiveOperationException | LinkageError e) {
                java.util.logging.Logger.getLogger(MOD_ID).warning("Configurable packs unavailable: " + e);
            }
        }
    }
}
