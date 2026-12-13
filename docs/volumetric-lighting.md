# Volumetric lighting

WML includes an opt-in, Veil-inspired volumetric point and spot light renderer. It does not depend on Veil or change Minecraft's vanilla light engine. The same Java API and scattering algorithm are shared by all loader/version targets that can use WML's scene-depth API. GPU calls go through RenderPearl on 26.3/26.4 and through the older OpenGL backend elsewhere.

## Use from a client world render callback

Create one instance on the client render thread, retain it across frames and close it on the render thread when no longer needed. Recreate it after renderer/context destruction. Call after world rendering and before the hand and HUD, with the world framebuffer bound on OpenGL and no active render pass. This library does not automatically register a world render callback or extract Minecraft camera matrices.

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
accepted; more throws an exception before drawing. Automatic world geometry discovery
and general mesh shadow maps are not implemented. Do not put an emitting light inside
its own opaque occluder.

Surface normals are reconstructed from adjacent scene depth samples; the diffuse
contribution uses the captured scene color as an approximate albedo. Surface lighting
is additive and cannot recover true material color from already lit scene pixels.
It does not replace vanilla block lighting. The extended overload returns false without
drawing if required color/depth capture is unavailable.

## Current limitations and integration checklist

- Callbacks/camera adapters must still be provided by the consuming client mod on each target. There are no loader-specific imports in this API; that is source portability, not verified runtime compatibility.
- If the backend cannot copy scene depth (e.g. unsupported framebuffer format/usage or multisampled legacy depth), render returns false without drawing. On 26.2, verify the actual projection/depth conventions of the source framebuffer.
- Scene depth prevents effects behind opaque geometry in the camera view. Explicit boxes cast hard shadows from light to sample; arbitrary world geometry is not automatically included. Transparent blocks, water and particles follow whichever depth was captured.
- This is additive in-scattering, not a complete atmospheric renderer: no scene extinction, true material G-buffer, general mesh shadow maps, bloom, area/directional lights, temporal accumulation or HDR light buffers yet. Additive blending also accumulates target alpha with the existing WML blend mode.
- One full-screen triangle per enabled effect per in-range light. Empty frames do not capture depth or draw. Start with a few lights and low/medium quality; reduced-resolution rendering, tile culling and light batching are future performance work.
- Test on each target: point light in an empty scene, behind a wall, near camera/inside sphere, spotlight rotated, a supplied column between light and sample (including off-camera), a surface-only light with zero density, resize, dimension changes, empty list, and hand/HUD ordering. Check Vulkan and OpenGL separately where available.

The implementation is original and uses WML's existing renderer. Veil is an architectural inspiration, not a source dependency.
