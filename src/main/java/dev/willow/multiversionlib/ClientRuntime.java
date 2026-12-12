package dev.willow.multiversionlib;

import java.io.File;
import java.nio.file.Path;
import java.util.logging.Logger;

/** Loader APIs only; no mapped Minecraft class names or client classes on a server. */
public final class ClientRuntime {
    private static final Logger LOG = Logger.getLogger("willowsmultiversionlib");
    private ClientRuntime() {}

    public static Path gameDirectory() {
        try {
            Class<?> loader = optional("org.quiltmc.loader.api.QuiltLoader");
            if (loader != null) {
                try {
                    Object env = loader.getMethod("getEnvironmentType").invoke(null);
                    if (!"CLIENT".equalsIgnoreCase(env.toString())) return null;
                    return (Path) loader.getMethod("getGameDir").invoke(null);
                } catch (NoSuchMethodException ignored) {
                    // Quilt exposes the compatible Fabric Loader API on older targets.
                }
            }
            loader = optional("net.fabricmc.loader.api.FabricLoader");
            if (loader != null) {
                Object instance = loader.getMethod("getInstance").invoke(null);
                if (!"CLIENT".equalsIgnoreCase(loader.getMethod("getEnvironmentType").invoke(instance).toString())) return null;
                return (Path) loader.getMethod("getGameDir").invoke(instance);
            }
            for (String root : new String[]{"net.neoforged.fml", "net.minecraftforge.fml"}) {
                Class<?> environment = optional(root + ".loading.FMLEnvironment");
                if (environment == null) continue;
                Object dist;
                try { dist = environment.getMethod("getDist").invoke(null); }
                catch (NoSuchMethodException ignored) { dist = environment.getField("dist").get(null); }
                if (!"CLIENT".equalsIgnoreCase(dist.toString())) return null;
                Object path = Class.forName(root + ".loading.FMLPaths").getField("GAMEDIR").get(null);
                return (Path) path.getClass().getMethod("get").invoke(path);
            }
            for (String root : new String[]{"cpw.mods.fml", "net.minecraftforge.fml"}) {
                Class<?> handler = optional(root + ".common.FMLCommonHandler");
                if (handler == null) continue;
                Object instance = handler.getMethod("instance").invoke(null);
                if (!"CLIENT".equalsIgnoreCase(handler.getMethod("getSide").invoke(instance).toString())) return null;
                Class<?> legacy = Class.forName(root + ".common.Loader");
                Object fml = legacy.getMethod("instance").invoke(null);
                return ((File) legacy.getMethod("getConfigDir").invoke(fml)).toPath().toAbsolutePath().getParent();
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.warning("Could not resolve client game directory: " + e);
        }
        return null;
    }

    private static Class<?> optional(String name) throws LinkageError {
        try { return Class.forName(name, false, ClientRuntime.class.getClassLoader()); }
        catch (ClassNotFoundException e) { return null; }
    }
}
