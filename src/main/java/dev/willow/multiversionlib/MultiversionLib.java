package dev.willow.multiversionlib;

/** Shared, loader-independent initialization. Keep client rendering out of server startup. */
public final class MultiversionLib {
    public static final String MOD_ID = "willowsmultiversionlib";

    private MultiversionLib() {}

    public static void init() {
        // Register shared services as they are implemented.
    }
}
