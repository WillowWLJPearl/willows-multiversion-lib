# Volumetric lighting

WML includes an opt-in, Veil-inspired volumetric point and spot light renderer. It does not depend on Veil or change Minecraft's vanilla light engine. The same Java API and scattering algorithm are shared by all loader/version targets that can use WML's scene-depth API. GPU calls go through RenderPearl on 26.3/26.4 and through the older OpenGL backend elsewhere.

## Use from a client world render callback

Create one instance on the client render thread, retain it across frames and close it on the render thread when no longer needed. Recreate it after renderer/context destruction. Call after world rendering and before the hand and HUD, with the world framebuffer bound on OpenGL and no active render pass. The low-level API does not register callbacks itself. The separate WorldLighting integration below does so on its currently implemented adapter ranges.

```java
import dev.willow.multiversionlib.render.VolumetricLighting;
import java.util.Arrays;

// Retain this object (initialize in a render callback).
VolumetricLighting lighting = new VolumetricLighting();

// Rebuild frame info and light positions each frame as needed.
// inverseVP: column-major inverse(projection * camera rotation), without
// camera translation, using the exact projection that produced the depth.
VolumetricLighting.Frame frame = new VolumetricLighting.Frame(
    framebufferWidth, framebufferHeight, cameraX, cameraY, cameraZ,
    inverseVP, zeroToOne, reversedDepth, flipDepthY,
    96f, VolumetricLighting.Quality.MEDIUM
);
boolean rendered = lighting.render(frame, Arrays.asList(
    VolumetricLighting.Light.point(10.5, 65.5, 20.5, 8f,
        1f, 0.1f, 0.5f, 2f, 0.15f),
    VolumetricLighting.Light.spot(12.5, 70.5, 20.5, 16f,
        0.3f, 0.7f, 1f, 3f, 0.12f,
        0f, -1f, 0f, 12f, 25f)
));
```

All positions are world coordinates in blocks (double precision until camera subtraction). RGB is linear, intensity is a non-negative multiplier, density is in inverse blocks, radius is in blocks, and spotlight angles are inner and outer **half** angles. Normalize direction automatically. Set maxDistance to the desired view-ray distance cap. Quality controls samples within each intersected light volume: LOW=8, MEDIUM=16, HIGH=32, ULTRA=64.

For ordinary OpenGL projection/depth use `zeroToOne=false, reversedDepth=false, flipDepthY=false`. RenderPearl uses reversed depth; its NDC depth convention is device-specific (see RENDERPEARL_IS_ZERO_TO_ONE in the game's shaders). Set flipDepthY according to the relationship between the depth texture and clip coordinates. Supply matching flags/matrices; do not assume all Vulkan/OpenGL projections share a convention. Perspective cameras only.

The renderer captures a depth texture once per non-empty frame, intersects each camera ray with the light sphere and integrates local single scattering up to the nearest visible opaque depth. The spot cone attenuates scattering with a smooth edge. Lights are additive, and no world blocks or game light levels are changed. Resources are reused between frames, and the depth image is recreated on resize.

## Dynamic surface lighting and volumetric shadows

Use the extended overload to enable surface lighting and to supply opaque shadow casters.
Both point and spot lights support these features. A density of zero disables volumetric
scattering without disabling surface lighting.

```java
boolean rendered = lighting.render(frame, lights, Arrays.asList(
    new VolumetricLighting.Occluder(10, 64, 20, 11, 67, 21)
), true); // true = also light visible surfaces
```

The box above represents an opaque column in world coordinates. Occluders may be
larger than a block: merge adjacent full blocks into boxes where possible.
The renderer selects boxes intersecting each light's sphere and checks rays from the
light to each scattering or surface sample against them. This produces hard shadows
even for occluders outside the camera view. At most 16 relevant boxes per light are
accepted; more throws an exception before drawing. The low-level overload uses explicit boxes. The shared automatic collector below can discover loaded full cubes; general mesh shadow maps are not implemented. Do not put an emitting light inside
its own opaque occluder.

Surface normals are reconstructed from adjacent scene depth samples; the diffuse
contribution uses the captured scene color as an approximate albedo. Surface lighting
is additive and cannot recover true material color from already lit scene pixels.
It does not replace vanilla block lighting. The extended overload returns false without
drawing if required color/depth capture is unavailable.

## Shared world integration

On targets with a built-in world adapter, register a producer once. The renderer
automatically calls it during the world pass; close the returned registration
when the producer is no longer needed. No effect is enabled by default.

```java
AutoCloseable registration = WorldLighting.register(add -> {
    add.accept(VolumetricLighting.Light.point(10.5,65.5,20.5,8,
        1,0.2f,0.6f,2,0.15f));
});
WorldLighting.configure(true, true, 8, true);
// surface lighting, automatic shadows, shadow scan radius, bloom
```

The world adapter provides loaded-block queries and camera matrices.
BlockOcclusion merges neighbouring opaque full cubes and uses at most 16 boxes
per light. Its radius budget is 1–16 blocks; default 8. This is a bounded approximation:
partial blocks, entities, distant casters, and excess boxes can be missed.
WorldLighting.shadowBudgetExceeded() reports whether the most recent frame
dropped geometry. For custom meshes, use explicit occluders. Sources are evaluated
each rendered frame; registering a light is not a permanent world/dimension binding.

Built-in world callback source coverage (build and runtime certification pending):

| Target | Integration |
|---|---|
| Forge 1.7.10–1.12.2 | RenderWorldLastEvent, fixed-function matrices |
| Legacy Fabric 1.7.10–1.13.2 | Mapping-aware world/hand boundary and block queries |
| 1.13–1.14.4, published loaders (except Legacy Fabric above) | Fixed-function OpenGL and version-specific callbacks |
| 1.15–1.16.5, published loaders | Mojang matrix camera and loader callbacks |
| 1.17–1.19.2, published loaders | Mojang Matrix4f LevelRenderer mixin |
| 1.19.3–1.21.4, published loaders | JOML LevelRenderer mixin |
| 1.21.5–26.2, published loaders | GPU texture-backed framebuffer and version-specific LevelRenderer hooks |
| 26.3–26.4, published loaders | RenderPearl world pass, native depth and camera conventions |

Legacy Fabric checks its render boundary and mappings before enabling the
automatic hook; an ambiguous boundary disables it, and missing block mappings
disable automatic shadows. The coverage test checks feature gates, not runtime
behavior or the availability of every mapped member.

For a custom renderer without a built-in adapter call WorldLighting.renderWorld(frame,
worldQuery) from a suitable client world pass. Pass null for worldQuery to disable
automatic shadows. Never invoke this in addition to the built-in adapter for the
same pass. Call WorldLighting.release() on the render thread before GPU context
destruction. GPU resources are not tied to world identity; producers should
stop submitting lights on world changes as appropriate.

## Bloom and emissive rendering

```java
Bloom bloom = new Bloom(); // keep and reuse on client render thread
bloom.render(width, height, 0.75f, 0.6f, 1f, flipY);
bloom.renderEmissive(emissionTexture, width, height,
    1f, 0.8f, 1.5f, flipY);
```

The first operation captures scene color, extracts bright pixels, downsamples
to half resolution, blurs in two directions and adds the result to the scene.
The second accepts a WML-owned, black-background emissive image. The consuming
mod is responsible for drawing emissive geometry and masking occluded pixels.
It does not automatically recognize emissive block textures or rewrite vanilla
material rendering. Both paths use LDR RGBA8 buffers, not HDR. Reuse the Bloom
instance and close it on the render thread. The texture Y convention must
match the backend and its intermediate targets.

## Heterogeneous volumetric fog

`VolumetricFog.render(frame, density, verticalGradient, cloudiness, red, green, blue, timeSeconds)`
captures scene color and depth, reconstructs the camera ray, and integrates Beer–Lambert
extinction through animated three-dimensional noise. Density increases along downward
rays according to the vertical gradient. RGB is a linear scattering radiance, not a
screen tint; use zero or a very small value for dark cave air. Density is inverse
blocks and the gradient is inverse blocks per block. Keep and close the effect on
the render thread. A frame may also be constructed from the exact game projection and
Minecraft yaw/pitch using `VolumetricLighting.Frame.fromCamera`. That convenience
factory does not incorporate camera roll or other model-view transformations.

This is a full-screen LDR effect, not a replacement for the vanilla light engine
or a physically coupled multi-light atmospheric renderer. Use an actual world
callback before the hand and HUD and do not stack with other medium-specific effects.
Capture failure returns false; no depth-independent overlay is substituted.

## Compatibility verification

The Build Minecraft mods workflow includes GLSL validation, common logic tests, and an exact-one-adapter source coverage audit across the configured target matrix.
Use the workflow's full_matrix input to compile all 191 configured combinations
(70 Minecraft releases across Forge, Fabric, NeoForge and Quilt at the time of writing).
This can consume substantial CI quota; filter by loader if needed. A successful
compile does not prove a world callback runs or that the GPU renders correctly.
Run actual clients with visible light sources, shadow casters, bloom, resize
and dimension changes on the supported renderer families.

## Current limitations and integration checklist

- Each published target has an adapter source family. A feature manifest or successful compile alone does not establish that its callback runs or captures the correct matrices and framebuffer.
- If the backend cannot copy scene depth (e.g. unsupported framebuffer format/usage or multisampled legacy depth), render returns false without drawing. On 26.2, verify the actual projection/depth conventions of the source framebuffer.
- Scene depth prevents effects behind opaque geometry in the camera view. Explicit boxes cast hard shadows from light to sample; the automatic collector approximates loaded opaque full cubes only. Transparent blocks, water and particles follow whichever depth was captured.
- This is additive in-scattering, not a complete atmospheric renderer: no scene extinction, true material G-buffer, general mesh shadow maps, HDR bloom, area/directional lights, temporal accumulation or HDR light buffers yet. Additive blending also accumulates target alpha with the existing WML blend mode.
- One full-screen triangle per enabled effect per in-range light. Empty frames do not capture depth or draw. Start with a few lights and low/medium quality; reduced-resolution rendering, tile culling and light batching are future performance work.
- Test on each target: point light in an empty scene, behind a wall, near camera/inside sphere, spotlight rotated, a supplied column between light and sample (including off-camera), a surface-only light with zero density, resize, dimension changes, empty list, and hand/HUD ordering. Check Vulkan and OpenGL separately where available.

The implementation is original and uses WML's existing renderer. Veil is an architectural inspiration, not a source dependency.
