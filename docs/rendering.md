# Rendering with WML

Use `dev.willow.multiversionlib.render.Renderer` from a client render callback for your loader. A mod can use the same Java calls for pipelines, vertex and index buffers, RGBA textures, and off-screen passes on all WML targets. The backends are RenderPearl on 26.3 and 26.4 and desktop OpenGL on earlier versions. The older backend uses both LWJGL generations and requires OpenGL 3.0 or OpenGL 2.x with ARB framebuffer, vertex array, and pixel buffer support. Minecraft 26.2 requires its OpenGL backend for WML rendering. Use depth-disabled overlays or WML-owned targets on 26.2 because the legacy backend uses a different depth convention from the game framebuffer.

## Draw a mesh

Construct the pipeline and upload the mesh once on the render thread. Reuse both until the mesh or shader changes and close them on the same thread. A pass loads its attachments by default. You can create an off-screen target, clear or draw to it, and bind its color as a texture in a later pass.

```java
import dev.willow.multiversionlib.render.Renderer;
import java.nio.ByteBuffer;
import java.util.Collections;

// Create these once in a client render callback.
Renderer renderer = Renderer.get();
Renderer.Layout layout = new Renderer.Layout(
    Collections.singletonMap("Position", Renderer.Attribute.FLOAT2)
);
Renderer.Pipeline pipeline = renderer.createPipeline(new Renderer.PipelineSpec(
    "example:triangle",
    new Renderer.Shaders(modernVertex, modernFragment, legacyVertex, legacyFragment),
    layout, Renderer.Topology.TRIANGLES, Renderer.Blend.OPAQUE, Renderer.Depth.OFF, false,
    Collections.singletonMap("Tint", 1), Collections.emptyMap()
));

ByteBuffer vertices = Renderer.allocate(6 * Float.BYTES);
vertices.putFloat(-0.5f).putFloat(-0.5f);
vertices.putFloat( 0.5f).putFloat(-0.5f);
vertices.putFloat( 0.0f).putFloat( 0.5f);
vertices.flip();
Renderer.Mesh triangle = renderer.createMesh(layout, vertices, null);

// Call this each frame from your loader's render callback.
renderer.renderPass(null, Renderer.Clear.LOAD, pass ->
    pass.draw(pipeline, triangle,
        Collections.singletonMap("Tint", new float[] {1f, 0.35f, 0.65f, 1f}),
        Collections.emptyMap())
);
```

On RenderPearl, `null` uses Minecraft's main render target. On older versions it uses the currently bound draw framebuffer and viewport. Choose a callback that runs when your destination is available and the game has ended its previous render pass. The API draws only when a client mod calls it.

## Shaders

Use inline source or load shader strings from resources. `Shaders` accepts modern and legacy variants because both backends have different GLSL binding conventions.

| Binding | RenderPearl | Legacy OpenGL |
|---|---|---|
| Vertex attributes | `layout(location = n) in` with names and locations in the declared layout order | `attribute` with the same names |
| Uniform blocks | Named `layout(std140)` blocks of vec4s | Named `uniform vec4` arrays |
| Texture samplers | Named `uniform sampler2D` | Named `uniform sampler2D` |
| Fragment output | `layout(location = 0) out vec4` | `gl_FragColor` |
| Depth with a game-compatible projection | The game's reversed depth. `RENDERPEARL_IS_ZERO_TO_ONE` indicates the clip-depth convention | Ordinary OpenGL depth. Clip Z runs from `-W` to `W` |

If a layout has several attributes, use an insertion-ordered map to declare the packing order. For modern shader includes, pass a map of namespaced include IDs to source text when constructing `Shaders`. Supply the expanded source in the legacy variant. The modern variant compiles when first drawn against a compatible attachment format or render-pass layout. Replace the pipeline to reload its source.

For the triangle above, use these vertex shaders.

```glsl
// modernVertex
#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 Position;
void main() { gl_Position = vec4(Position, 0.5, 1.0); }
```

```glsl
// legacyVertex
#version 120
attribute vec2 Position;
void main() { gl_Position = vec4(Position, 0.0, 1.0); }
```

Use these fragment shaders with the same `Tint` binding in both paths.

```glsl
// modernFragment
#version 330
layout(std140) uniform Tint { vec4 Values[1]; };
layout(location = 0) out vec4 FragColor;
void main() { FragColor = Values[0]; }
```

```glsl
// legacyFragment
#version 120
uniform vec4 Tint[1];
void main() { gl_FragColor = Tint[0]; }
```

## Forge 1.7.10 compatibility

Add `-Dwml.legacyTessellator=true` to the client JVM arguments. In development, pass it to Gradle alongside `-Pmc=1.7.10 -Ploader=forge runClient`. Existing calls to `Tessellator.draw()` keep the same signature and return value. Simple unlit draws with smooth vertex colors and either no textures or a single default modulated texture use a WML-compiled shader. Fog, fixed-function lighting, lightmaps, other active shaders, and display-list compilation use the original draw path. Direct calls to LWJGL and other vanilla rendering entry points require separate compatibility work.

## Current coverage

The API supports a single color attachment, optional depth, indexed or non-indexed geometry, alpha and additive blending, and sampling from previous passes. RenderPearl routing uses Minecraft's selectable GPU device. Replacing vanilla world rendering, routing all historical APIs, and exposing compute, multiple render targets, and order-independent transparency are separate milestones.

## Scene color capture (experimental)

Between world rendering and GUI/hand rendering, use a viewport-sized color-only WML target and call `renderer.captureSceneColor(target)`. On success, bind that target as a sampler in a separate pass drawing to the game framebuffer. Resize the target whenever the viewport changes. No CPU readback is used. Check `supportsSceneColorCapture()` before allocating; the RenderPearl backend currently returns false. This copies color only, not scene depth, and assumes a single active color draw attachment. It does not register world render events.

Scene depth snapshots: use `supportsSceneDepthCapture()`, `createDepthSnapshot(width,height)` and `captureSceneDepth(snapshot)` between passes. Bind the snapshot as a nearest-filtered sampler. The current backend is single-sampled ordinary OpenGL depth only; RenderPearl is not implemented. Reconstruct view-space distance using the matching world projection matrix, not a hardcoded far plane. Close snapshots on the render thread.

## Scene capture

Between render passes, use `captureSceneColor` with a matching off-screen color target and
`captureSceneDepth` with a snapshot from `createDepthSnapshot`. The color and depth can then
be sampled in a later shader pass. RenderPearl 26.3 and 26.4 copy from Minecraft's main target.
Older OpenGL targets copy from the active draw viewport. Capture returns false when the
source is unavailable or the dimensions differ. Recreate snapshots after a resize.

The depth texture contains the source window depth. Minecraft's RenderPearl main target
uses reversed depth, with 1 near the camera and 0 at the far boundary. When reconstructing
clip depth from a snapshot in a RenderPearl shader, use `RENDERPEARL_IS_ZERO_TO_ONE`
to select the clip-space convention and use the projection matrix from the same frame.
