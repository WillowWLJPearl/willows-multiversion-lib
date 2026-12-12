package dev.willow.multiversionlib;

import java.util.Locale;
import java.util.logging.Logger;

/** Reversible LWJGL 2 swap-interval workaround; no global GPU or game config changes. */
public final class LegacyDisplayCompatibility {
    private static final Logger LOG = Logger.getLogger("willowsmultiversionlib");
    private LegacyDisplayCompatibility() {}

    public static void initialize() {
        if (ClientRuntime.gameDirectory() == null) return;
        String mode = System.getProperty("wml.legacyDisplay", "auto").toLowerCase(Locale.ROOT);
        if ("off".equals(mode)) return;
        try {
            Class<?> display = Class.forName("org.lwjgl.opengl.Display", false, LegacyDisplayCompatibility.class.getClassLoader());
            if (!Boolean.TRUE.equals(display.getMethod("isCreated").invoke(null)) ||
                !Boolean.TRUE.equals(display.getMethod("isCurrent").invoke(null))) {
                LOG.info("Legacy display workaround skipped: no current OpenGL context during initialization");
                return;
            }
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
            String vendor = String.valueOf(gl.getMethod("glGetString", int.class).invoke(null, 0x1F00));
            String renderer = String.valueOf(gl.getMethod("glGetString", int.class).invoke(null, 0x1F01));
            String version = String.valueOf(gl.getMethod("glGetString", int.class).invoke(null, 0x1F02));
            LOG.info("Legacy OpenGL: " + vendor + " / " + renderer + " / " + version);
            if ("auto".equals(mode)) {
                if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows") ||
                    !vendor.toLowerCase(Locale.ROOT).contains("nvidia")) return;
                mode = "vsync-off";
            }
            if (!"vsync-on".equals(mode) && !"vsync-off".equals(mode)) {
                LOG.warning("Unknown wml.legacyDisplay mode: " + mode);
                return;
            }
            display.getMethod("setVSyncEnabled", boolean.class).invoke(null, "vsync-on".equals(mode));
            LOG.info("Legacy display workaround applied: " + mode + " (runtime only)");
        } catch (ClassNotFoundException ignored) {
            // LWJGL 3 or a non-graphical runtime.
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warning("Legacy display workaround unavailable: " + e);
        }
    }
}
