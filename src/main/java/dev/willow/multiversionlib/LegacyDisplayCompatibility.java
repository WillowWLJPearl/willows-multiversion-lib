package dev.willow.multiversionlib;

import java.util.Locale;
import java.util.logging.Logger;

/** Reversible LWJGL 2 swap-interval workaround; no global GPU or game config changes. */
public final class LegacyDisplayCompatibility {
    private static final Logger LOG = Logger.getLogger("willowsmultiversionlib");
    private LegacyDisplayCompatibility() {}

    public static void initialize() {
        if (ClientRuntime.gameDirectory() == null) return;
        if ("off".equalsIgnoreCase(System.getProperty("wml.legacyDisplay", "auto"))) return;
        try {
            Class<?> hook = Class.forName("dev.willow.multiversionlib.LegacyForgeRenderHook");
            hook.getMethod("register").invoke(null);
            return;
        } catch (ClassNotFoundException ignored) {
            // Other loaders may already have a current context at their initializer.
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warning("Could not register legacy render hook: " + e);
        }
        apply();
    }

    /** Called once the render thread owns its display. False means try on the next frame. */
    static boolean apply() {
        String mode = System.getProperty("wml.legacyDisplay", "auto").toLowerCase(Locale.ROOT);
        if ("off".equals(mode)) return true;
        try {
            Class<?> display = Class.forName("org.lwjgl.opengl.Display", false, LegacyDisplayCompatibility.class.getClassLoader());
            if (!Boolean.TRUE.equals(display.getMethod("isCreated").invoke(null)) ||
                !Boolean.TRUE.equals(display.getMethod("isCurrent").invoke(null))) {
                return false;
            }
            Class<?> gl = Class.forName("org.lwjgl.opengl.GL11");
            String vendor = String.valueOf(gl.getMethod("glGetString", int.class).invoke(null, 0x1F00));
            String renderer = String.valueOf(gl.getMethod("glGetString", int.class).invoke(null, 0x1F01));
            String version = String.valueOf(gl.getMethod("glGetString", int.class).invoke(null, 0x1F02));
            LOG.info("Legacy OpenGL: " + vendor + " / " + renderer + " / " + version);
            if ("auto".equals(mode)) {
                if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows") ||
                    !vendor.toLowerCase(Locale.ROOT).contains("nvidia")) return true;
                mode = "vsync-off";
            }
            if (!"vsync-on".equals(mode) && !"vsync-off".equals(mode)) {
                LOG.warning("Unknown wml.legacyDisplay mode: " + mode);
                return true;
            }
            display.getMethod("setVSyncEnabled", boolean.class).invoke(null, "vsync-on".equals(mode));
            LOG.info("Legacy display workaround applied: " + mode + " (runtime only)");
        } catch (ClassNotFoundException ignored) {
            // LWJGL 3 or a non-graphical runtime.
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warning("Legacy display workaround unavailable: " + e);
        }
        return true;
    }
}
