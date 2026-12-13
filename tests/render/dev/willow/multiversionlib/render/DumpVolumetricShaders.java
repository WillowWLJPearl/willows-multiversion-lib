package dev.willow.multiversionlib.render;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Emit the actual shader sources for glslangValidator, without Minecraft or a GPU. */
public final class DumpVolumetricShaders {
    public static void main(String[] args) throws Exception {
        Path directory = Paths.get(args[0]);
        Files.createDirectories(directory);
        write(directory,"legacy.vert",VolumetricShaders.LEGACY_VERTEX);
        write(directory,"legacy.frag",VolumetricShaders.LEGACY_FRAGMENT);
        write(directory,"modern.vert",VolumetricShaders.MODERN_VERTEX);
        write(directory,"modern.frag",VolumetricShaders.MODERN_FRAGMENT);
        write(directory,"legacy-surface.frag",VolumetricShaders.LEGACY_SURFACE);
        write(directory,"modern-surface.frag",VolumetricShaders.MODERN_SURFACE);
        write(directory,"legacy-bloom.frag",BloomShaders.LEGACY);
        write(directory,"modern-bloom.frag",BloomShaders.MODERN);
        write(directory,"legacy-fog.frag",FogShaders.LEGACY);
        write(directory,"modern-fog.frag",FogShaders.MODERN);
    }
    private static void write(Path directory,String name,String source) throws Exception {
        Files.write(directory.resolve(name),source.getBytes(StandardCharsets.UTF_8));
    }
}
