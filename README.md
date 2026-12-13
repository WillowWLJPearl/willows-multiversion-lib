# Willow's Multiversion Library

Shared runtime infrastructure for Minecraft mods, built with [Willow's Multiversal Loader](https://github.com/WillowWLJPearl/multiversion-loader-template). Intended for the loader/version combinations supported by WML, from Minecraft 1.7.10 through 26.4 and later. Individual features require implementation and testing on their supported targets.

## Project scope

The first milestone is modern Minecraft rendering (using 26.3 as the architectural reference), starting on Forge 1.7.10. The goal is to backport the underlying rendering architecture and expose a consistent API, not merely add shader pack support. Newer versions should use native rendering infrastructure wherever appropriate. Preserve vanilla appearance by default and keep client rendering out of dedicated-server initialization.

- Base GPU abstraction, render pipelines, shaders, buffers, framebuffers and compatibility with legacy rendering.
- Extended rendering functionality comparable to Veil only after the base rendering architecture is working.
- Independently configurable optional behaviour; no forced gameplay changes for dependent mods.

[Willow's Game Overhaul](https://github.com/WillowWLJPearl/willows-minecraft-overhaul) is a separate consumer project for optional backports, forwardports and original reworks. The library does not depend on it. Game Overhaul can consume this repository directly through WML GitHub source dependencies, without artifact publishing. The consumer must select a matching target and have Git read access.

## Build

Use JDK 21 for Minecraft 1.x and JDK 25 for 26.x; Forge Mavenizer also requires JDK 25 available. On Windows use gradlew.bat.

```sh
./gradlew -Ploader=forge -Pmc=1.7.10 wmlInfo build
./gradlew -Ploader=forge -Pmc=1.7.10 runClient
./gradlew -Ploader=fabric -Pmc=1.21.1 wmlInfo build
./gradlew -Ploader=quilt -Pmc=1.19.2 wmlInfo build
./gradlew -Ploader=neoforge -Pmc=26.4 wmlInfo build
python3 wml/matrix.py
```

Builds go to `build/<loader>/<mc>/libs`. Targets are candidates rather than proof of runtime support. The inherited CI runs representative builds; artifact uploads are opt-in with repository variable WML_UPLOAD_JARS=true.

## Source layout

Common code belongs in `src/main/java/dev/willow/multiversionlib`. Loader-specific code belongs in the relevant source root. Version-bounded features use `features/<feature>/feature.json` and the WML feature source layout. Add the WML `mod-config.json` once real settings exist; do not expose example or nonfunctional switches.

The upstream `wml/` directory is managed by the sync workflow. Add repository Actions secret WML_READ_TOKEN with read-only Contents access to the private template and enable workflow write permission. Never commit the token. Keep local overrides outside `wml/`.

## Status

The [rendering API](docs/rendering.md) supports custom shader pipelines, meshes, textures and off-screen rendering. Minecraft 26.3 and 26.4 use RenderPearl and older targets use the OpenGL backend. Forge 1.7.10 also has an opt-in bridge for compatible legacy Tessellator draws.

License: GPL-3.0 (see LICENSE).

Run `wmlExportDependency` to export the matching named and production JARs. Downstream builds invoke it automatically.

## Volumetric lighting

The shared [volumetric lighting API](docs/volumetric-lighting.md) supplies depth-clipped point lights and spotlights, optional diffuse surface illumination and explicit box-based volumetric shadows, with shader variants for OpenGL and RenderPearl. Includes automatic full-block shadow caster collection, LDR bloom, and an explicit emissive compositing API. Built-in world adapters cover Forge 1.7.10–1.12.2 and published loaders on 1.17–1.21.4; other targets require consumer-provided callbacks and camera matrices. Runtime support is not yet verified across the target matrix.

## Legacy display compatibility

LWJGL 2 clients log the actual OpenGL vendor, renderer and version when the context is current. On Windows/NVIDIA, the library tries disabling the swap interval (VSync) at runtime. This is a compatibility workaround, not a confirmed fix for every white flicker. No video settings files or global driver profiles are modified. Set the JVM property `wml.legacyDisplay` to `off`, `vsync-on` or `vsync-off` to disable or compare alternatives; `auto` is the default. On other GPUs and on servers the automatic workaround does nothing. Forge 1.7.10–1.12.2 defers the workaround until the first render tick with a current context; other loaders apply only if their initializer owns the context.

## Configurable resource packs

See [the metadata format and client integration](docs/configurable-resource-packs.md). The first adapter targets Forge 1.7.10; other targets can reuse the common filtering engine.
