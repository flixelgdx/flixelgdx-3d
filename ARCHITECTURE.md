# Project Structure

FlixelGDX 3D is the 3D extension for [FlixelGDX](https://github.com/flixelgdx/flixelgdx). This page explains how
it is put together and why.

> [!NOTE]
> The extension is in its second phase. The 3D math, the 3D object hierarchy, the scene, its renderer (with frustum
> culling and transparency), glTF loading, arcade physics, raycasts, 3D sprites, fog, low-resolution
> scenes, toon shading, outlines, the retro preset, physically based materials, point and spot lights, real-time
> shadows, model animation, skinning, morph targets and instancing exist (see
> [What exists today](#what-exists-today)). Everything under [The plan](#the-plan) that is not described there is
> the agreed design, not a description of working code.

The extension depends on the framework; nothing in the framework depends on the extension. That one-way
relationship is why it lives in its own repository.

## Modules

- **`flixelgdx-3d`**: The only module. Its root package is `org.flixelgdx.g3d` (`3d` cannot start a Java
  identifier, so the package uses `g3d`). It depends on:
  - `flixelgdx-core` as an `api` dependency, because the extension's public types extend and accept the
    framework's types (`IFlixelBasic`, `FlixelBatch`, `FlixelFile`, and so on).
  - `flixelgdx-gpu` as an `implementation` dependency, because drawing 3D needs the framework's WebGPU renderer,
    but games should not have to see its types through this extension.

  It never depends on a platform backend (`flixelgdx-desktop`, `flixelgdx-html5`, `flixelgdx-android`), so the
  same jar works on every platform. Full rigid-body physics, if it comes, will be a separate optional module.

## What exists today

### 3D math (`org.flixelgdx.g3d.math`)

- **`FlixelVector3`**: a mutable, chainable 3D vector (add, subtract, dot, cross, normalize, lerp, distance,
  transform by a matrix as a point or as a direction, project, rotate by a quaternion).
- **`FlixelQuaternion`**: a mutable rotation (axis-angle, Euler angles in the order yaw, pitch, roll, multiply,
  inverse, slerp, look rotation, conversion to a matrix).
- **`FlixelMatrix3d`**: static helpers that write into the framework's `FlixelMatrix` instead of adding a second
  4x4 type: `compose` (translation, rotation and scale), `perspective`, `ortho`, `lookAt`, `invert`,
  `determinant` and an alias-safe `mul`. The camera matrices look down `-z` and support both clip depth ranges;
  without an explicit flag they use `Flixel.graphics.isDepthZeroToOne()`, which is `true` for WebGPU.
- **`FlixelBox3`**: an axis-aligned box (grow around points, center, size, radius) that `transform(matrix, out)`
  moves into the axis-aligned box around its turned and scaled corners.
- **`FlixelFrustum`**: the six planes around what a camera sees, read from a view-projection matrix for either clip
  depth range, with point, sphere and box tests that answer inside, outside or intersecting.
- **`FlixelRay`**: an origin and a unit direction, with ray against box (slab method), sphere and triangle
  (Moller-Trumbore, both sides) tests that return the distance or `FlixelRay.MISS` and can fill the surface normal. A
  ray that starts inside a box or sphere hits it at distance 0.

Every method changes an object in place or writes into an `out` parameter, so nothing allocates per frame. Methods
that take degrees use the plain name; methods that take radians add a `Rad` suffix.

### 3D objects (`org.flixelgdx.g3d`)

- **`IFlixelBasic3d`**: extends `IFlixelBasic` and marks a type as a 3D object. It adds the 3D draw call,
  `draw3d(FlixelRenderer3d renderer)`, the 3D twin of `draw(FlixelBatch)`.
- **`FlixelBasic3d`**: lifecycle flags, kill and revive, and destroy, like `FlixelBasic`. Its `draw(FlixelBatch)`
  logs one warning per class in debug mode (`Flixel.isDebugMode()`), because reaching it means the object was added
  to a 2D state or group.
- **`FlixelObject3d`**: position, quaternion rotation, scale, and `FlixelObject`-style arcade motion (velocity,
  acceleration, drag, maximum velocity, and angular versions in degrees per second). It keeps a local and a world
  matrix with dirty flags, so they are only rebuilt after a change. When the world matrix is rebuilt it also records
  whether it mirrors the object (a negative determinant, from an odd number of negative scales), read with
  `isWorldMirrored()`. `addChild(...)` links transforms: a child's world
  matrix is its parent's world matrix times its own local matrix, and moving a parent marks all of its descendants
  dirty without allocating. Parenting does not update or draw the child; it still belongs in a scene or group.
- **`FlixelGroup3d`**: a group of `IFlixelBasic3d` members that is itself a 3D object. It stores its members in the
  framework's `FlixelGroup`, so it behaves like a 2D group (add, remove, recycle, max size), and it passes
  `draw3d(...)` on to the members that exist and are visible.
- **`FlixelModel`**: a `FlixelObject3d` drawn from a `FlixelMesh` with a `FlixelMaterial`. Its fluent transform
  setters are overridden with the `FlixelModel` return type, so chains stay typed. Destroying a model does not
  destroy its mesh or material, because they may be shared.
- **`FlixelCamera3d`**: a `FlixelObject3d` that looks down its own `-z` axis. It is perspective (field of view in
  degrees, or radians with the `Rad` methods) or orthographic (a height in meters), its aspect ratio comes from the
  scene, and its own `lookAt(...)` points the lens (not the back) at the target. The view (the inverse of its world
  matrix), the projection and their product are cached and rebuilt only after a change, and the projection uses
  `Flixel.graphics.isDepthZeroToOne()`. Its `getFrustum()` is cached the same way.
- **`FlixelLight`**: a directional, point or spot light (`Type`), with a direction, a position, a color, an
  intensity, a range and a cone (degrees, or radians with the `Rad` methods), on or off. `attachTo(object)` makes its
  position and direction count in a 3D object's space, so it follows the object; see
  [Lights and physically based shading](#lights-and-physically-based-shading). Directional and spot lights can cast
  shadows; see [Shadows](#shadows).

### Rendering (`org.flixelgdx.g3d`)

- **`FlixelScene3d`**: the entry point, described below.
- **`FlixelMesh`**: interleaved vertices (position, normal, texture coordinate; 32 bytes each), optional tangents
  (16 bytes each, in a second buffer), optional joints and weights for skinning (four of each per vertex, 8 and 16
  bytes, in two more buffers) and 32-bit triangle indices, uploaded once to two GPU buffers and kept in memory to upload again after a device loss. `box(...)`,
  `plane(...)` and `sphere(...)` build the built-in shapes on the CPU: y-up, right-handed, counterclockwise front
  faces, unit normals pointing out, and texture coordinates from the top-left. Every mesh measures the box around
  its vertices once when it is created (`getBounds()`).
- **`FlixelShader3d`**: one WGSL file put after the 3D preamble. The built-in `unlit()`, `lit()`, `toon()` and
  `pbr()` shaders are shared; `load(FlixelFile)` reads a custom one, usually from `shaders/3d/`. The uniform struct at
  `@group(1) @binding(0)` is laid out with the framework's `FlixelWgslLayout`, the same parser 2D shaders use.
- **`FlixelMaterial`**: a shader plus a base color, up to five textures (one per `TextureSlot`: base color,
  metallic-roughness, normal, occlusion and emissive; `setTexture(...)`, or `loadTexture(...)` through
  `Flixel.assets`) sharing one filter and pair of wrap modes, double-sided drawing, and its own copy of the shader's
  uniforms, set by name with `setUniform(...)` (stored in the framework's `FlixelUniformBuffer`). Its alpha mode
  (`OPAQUE`, `MASK` with a cutoff, or `BLEND`) decides how alpha is used; see
  [Culling and transparency](#culling-and-transparency). Its physically based values (metallic, roughness,
  emissive color and strength, normal scale and occlusion strength) are used by `FlixelMaterial.pbr(color)`.
- **`FlixelRenderer3d`**: the object `draw3d(...)` receives. `drawMesh(mesh, material, worldMatrix)` records one
  draw (`drawMesh(mesh, material, worldMatrix, mirrored)` takes the mirrored flag an object cached). There is one
  renderer for the game.
- **`FlixelWgsl3d`**: the 3D shader contract: the preamble text and the sizes and names the renderer and the shader
  plugin agree on.

```java
FlixelScene3d scene = new FlixelScene3d(); // Fills the game.
scene.getCamera().setPosition(0f, 2f, 5f).lookAt(0f, 0f, 0f);
scene.add(new FlixelModel(FlixelMesh.sphere(1f), FlixelMaterial.lit(FlixelColor.WHITE)));
scene.add(new FlixelModel(FlixelMesh.plane(10f, 10f), FlixelMaterial.unlit(FlixelColor.GRAY), 0f, -1f, 0f));
add(scene);
```

#### How a frame flows

1. **Update.** The state updates the scene like any 2D object. `FlixelScene3d.update(...)` runs its own 2D motion,
   then its camera's, then its 3D children's.
2. **Render, once per frame.** The first scene that is created adds a small manager to `Flixel.managers`. Its
   order is `FlixelManager.ORDER_RENDER - 50`, so its draw hook runs before the render manager draws any 2D camera.
   When `Flixel.graphics` is the framework's WebGPU renderer and a frame is being recorded, it calls
   `beginExternalPass()` to borrow the frame's command encoder, records one render pass per scene that should be
   rendered, and calls `endExternalPass()` in a `finally` block, so the encoder is always given back. For each
   scene it:
   1. makes sure its color target (a framework render target, `RGBA8_UNORM`, sized to the scene's size times the
      render scale, or to its fixed resolution) and its depth target (`DEPTH24_PLUS`) match that size, recreating
      both when it changed;
   2. picks the lights it sends, and when one of them casts shadows, draws the shadow map in its own depth-only pass
      first (see [Shadows](#shadows));
   3. writes the frame uniform (camera, ambient color, lights, fog, shadow settings) into the uniform ring;
   4. opens a pass that clears the color target to the background color and the depth target to 1;
   5. calls `draw3d(...)` on every child that exists and is visible, which ends up in `drawMesh(...)`: meshes out of
      view are skipped, solid and cut-out meshes are recorded right away, and blended meshes are kept aside;
   6. records the blended meshes, sorted from the farthest to the nearest;
   7. ends the pass, even when a child throws.
3. **Draw.** During the camera passes, `FlixelScene3d.draw(FlixelBatch)` only draws its color target through the 2D
   batch (with its tint, angle and scroll factor), like a sprite draws its texture. Two cameras showing the scene
   draw the same image; the scene is not rendered twice.

A scene is rendered when it exists, is visible, has a size, and was drawn by a 2D camera in the last two frames (or
was just created). A scene in a hidden state therefore stops costing GPU time, and wakes up the next frame after a
camera draws it again. When `Flixel.graphics` is not the WebGPU renderer (tests, headless runs), the manager does
nothing and the scene draws nothing.

#### GPU resources and the shader contract

The 3D preamble (`FlixelWgsl3d.PREAMBLE`, also shipped as `META-INF/shaders/preambles/3d.wgsl` with
`3d.properties`, so the shader plugin can check files in `shaders/3d/` at build time) defines two bind groups,
mirroring the 2D contract:

| Group / binding | Name | What | How it is bound |
|-----------------|------|------|-----------------|
| 0 / 0 | `flixelFrame` | Camera matrices, camera position, ambient color, up to 8 lights, fog, the color target's size, retro bits, color levels and the shadow settings (880 bytes) | Uniform ring, dynamic offset per scene |
| 0 / 1 | `flixelObject` | Model and normal matrices, a tint, a texture coordinate transform, an outline size and whether shadows fall on it (192 bytes) | Uniform ring, dynamic offset per draw |
| 0 / 2 | `flixelMaterial` | Base color, alpha cutoff, toon bands, rim light, normal scale, emissive color and strength, metallic, roughness and occlusion strength (80 bytes) | The material's own small buffer, written when a value changes |
| 0 / 3 | `flixelTexture` | The base color texture, or a white pixel | Material bind group |
| 0 / 4 | `flixelSampler` | The material's filter (by default its first texture's smooth flag) and wrap modes, for all of its textures | Material bind group, one shared sampler per combination |
| 0 / 5 to 8 | `flixelMetallicRoughnessTexture`, `flixelNormalTexture`, `flixelOcclusionTexture`, `flixelEmissiveTexture` | The other textures, or a white pixel (a flat normal for the normal map) | Material bind group |
| 0 / 9 | `flixelShadowMap` | The shadow map (`texture_depth_2d`), or a one-pixel placeholder | Material bind group, the renderer's one shadow texture |
| 0 / 10 | `flixelShadowSampler` | A comparison sampler (less or equal, linear filtering) | Material bind group, one for the game |
| 0 / 11 | `flixelJoints` | The joint matrices of a skinned draw (256 matrices, 16 KB, vertex stage only) | Uniform ring, dynamic offset per skinned node |
| 1 / 0 | your struct | A custom shader's uniforms | The material's own buffer, written when a value changes |

Every draw binds group 0 with three dynamic offsets (the scene's frame slice, the object's slice, and the joint
matrices of a skinned draw, or 0 for the others). The ring is one
uniform buffer that is rewound at the start of every frame and filled front to back with slices aligned to the
device's `minUniformBufferOffsetAlignment`; it starts at 256 KB and doubles (up to 64 MB) the frame after one did not
fit. Nothing else is created while drawing:

- **Pipelines** are cached by a number built from the shader, the vertex layout (plain, with a tangent buffer, skinned,
  skinned with a tangent buffer, instanced, instanced with a tangent buffer, or a sprite batch; see
  [Instancing](#instancing-orgflixelgdxg3d)), the color and depth formats, the
  culling mode (back, none for double-sided materials, or front for outlines), the front face winding (clockwise for
  mirrored meshes), and the alpha mode (which decides the blend state and whether depth is written).
- **Bind groups** are built once per material and sampler filter (a material drawn both in a scene that forces
  nearest filtering and in one that does not keeps two) and rebuilt only when one of its five texture views, its
  sampler, the ring buffer or the shadow texture changes. All textures live in group 0, because group 1 belongs to custom shaders and the
  shader plugin checks one framework group; five textures stay far below WebGPU's limit of 16 per stage.
- **Meshes** are uploaded once. Materials upload their base color and uniforms only when they change, so a
  material holds one set of values per frame.
- After a device loss everything is rebuilt from the data kept in memory, the next time it is drawn.

**Colors** follow the 2D renderer: every color (textures, base colors, light and ambient colors, the targets) is
stored as it appears on screen (sRGB) in `RGBA8_UNORM`, and `fs_main` returns such a color with straight alpha. The
lit shader converts to linear light with `flixel3d_to_linear(...)`, lights with `flixel3d_light(...)` and converts
back with `flixel3d_to_srgb(...)`, so lighting adds up correctly without changing the framework's formats.

The **tint and texture coordinate transform** of `flixelObject` are per draw: models send white and the whole texture,
and sprites send their color and the rectangle of their current frame (mirrored for flips, turned back for frames
packed rotated in an atlas). The default vertex entry point applies the transform with `flixel3d_uv(uv)`, and
`flixel3d_base_color(uv)` multiplies the tint in, so a custom `vs_main` should pass its texture coordinate through
`flixel3d_uv(...)` too.

**Fog** is part of `flixelFrame`: a color, a mode (none, linear between a start and an end distance, or exponential
with a density) and its values, set with `FlixelScene3d.setLinearFog(...)`, `setExponentialFog(...)` and
`clearFog()`. The built-in shaders end with `flixel3d_apply_fog(color, worldPosition)`, which mixes the on-screen
color toward the fog color by `flixel3d_fog_amount(worldPosition)` (measured from the camera's position); custom
shaders call it the same way.

#### Lights and physically based shading

**Lights.** `FlixelLight.directional(...)`, `point(x, y, z)` and `spot(x, y, z, dx, dy, dz)` (with
`setCone(inner, outer)` in degrees or `setConeRad(...)`) fill the 64-byte light slots of `flixelFrame`. Point and spot
lights fade the way glTF's `KHR_lights_punctual` recommends: the inverse square of the distance, times the window
`clamp(1 - (distance / range)^4, 0, 1)` when a range is set (0 means no limit), and spot lights also fade with
`clamp((cos - cosOuter) / (cosInner - cosOuter), 0, 1)^2`. So an intensity of 1 gives the full color at 1 meter.
`flixel3d_light_at(light, worldPosition)` in the preamble and `FlixelLight.getAmountAt(x, y, z)` in Java compute the
same thing. The lit, toon and PBR shaders handle all three kinds.

```java
scene.addLight(FlixelLight.point(0f, 2f, 0f).setIntensity(8f).setRange(6f));
scene.addLight(FlixelLight.spot(0f, 1.5f, 0f, 0f, 0f, -1f, 15f, 25f).setIntensity(20f).attachTo(player));
```

A scene sends up to 8 enabled lights. With more, the renderer picks 8 every frame without allocating: directional
lights first in their order, then point and spot lights by the distance from the camera to the edge of their reach
(distance minus range). An attached light reads its object's world matrix when the frame uniform is written.

**Physically based materials.** `FlixelMaterial.pbr(color)` (the built-in `FlixelShader3d.pbr()`) follows glTF's
metallic-roughness model: the specular term is Cook-Torrance with the GGX distribution, the height-correlated
Smith-GGX visibility and Schlick's Fresnel (`f0` is 0.04 for non-metals and the base color for metals), the diffuse
term is Lambert scaled by `1 - F`, roughness is kept at 0.045 or more, and everything happens in linear light before
`flixel3d_to_srgb(...)`, fog and the retro helpers. Light radiance is multiplied by pi to cancel the `1 / pi` of the
diffuse term, so a white matte PBR surface is as bright as a lit (Lambert) one under the same light. The ambient term
is the scene's ambient color times the diffuse color plus an analytic approximation of the split-sum environment
lookup table (so metals keep some ambient light), times the occlusion texture. There is no tone mapping, and no
image-based lighting (environment maps) yet; that is future work. The `FlixelBrdf` class holds a CPU copy of the
terms for unit tests.

**Normal maps and tangents.** A mesh may carry one tangent per vertex (`vec4`, with the handedness in w) in a
second vertex buffer at location 3. Meshes without them keep the 32-byte layout and pay nothing. With tangents, the
renderer picks the vertex layout id 1 in the pipeline key and the preamble's `flixel3d_vs_tangent` entry point (a
custom `vs_main` is used as it is and ignores the extra buffer). Without them, `flixel3d_surface_normal(...)` works
the tangent out per pixel from screen-space derivatives of the position and texture coordinate. The trade-off: stored
tangents cost 16 bytes per vertex but match the MikkTSpace tangents normal maps are baked with, while derivative
tangents cost nothing in memory but are faceted per triangle and wrong at mirrored texture seams; both work on every
WebGPU device. `FlixelMesh.computeTangents(...)` (and `generateTangents()`) builds MikkTSpace-style tangents:
per-triangle `dP/du` and `dP/dv`, weighted by the corner angle, made perpendicular to the normal, without the vertex
splitting of the full algorithm.

#### Shadows

**Turning them on.** `light.setCastShadows(true)` on a directional or spot light; the scene's own default sun is
`scene.getLights().first()`. A scene draws the shadows of one light: the first enabled directional light that casts
shadows (in the order the lights were added), or else the first enabled spot light that does, among the lights it sends
that frame. Point lights cast no shadows yet: they need six maps (a cube), which is future work. Every `FlixelObject3d`
casts and receives shadows by default (`setCastShadows(...)`, `setReceiveShadows(...)`).

**The shadow pass.** When a light casts shadows, `renderScene(...)` draws the shadow map first, inside the same
external pass and before the scene's own pass: it opens a depth-only render pass on the shadow texture and calls
`draw3d(...)` on every child a second time, while `renderer.isShadowPass()` returns `true`. Models and sprites that do
not cast shadows return right away; every other `drawMesh(...)` goes to the shadow pass instead of the scene:

- Blended (`BLEND`) meshes cast no shadow, and outlines are not drawn into the map.
- A mesh whose box is outside the light's map is skipped (when the scene culls), counted apart from the scene's own
  culling statistics.
- Solid (`OPAQUE`) meshes use a pipeline with no fragment stage at all and one bind group shared by every caster
  (the shadow frame uniform and the object's uniform slice). Cut-out (`MASK`) meshes use a small fragment stage that
  samples the base color texture's alpha (times the base color and the tint) and discards below the cutoff, with one
  bind group per material. A shader whose `fs_main` is not wrapped cannot cut out pixels in the scene, so it casts a
  solid shadow.
- The depth pass uses its own built-in shader, so a custom `vs_main` that moves vertices does not move its shadow.
  Skinned meshes are bent in the depth pass too, with the same joint matrices as the scene (uploaded once per frame),
  and morphed meshes draw their blended vertices, so both cast the shadow of their current pose.
- Faces are culled like in the scene: back faces, or none for double-sided materials, with the winding swapped for
  mirrored meshes. Culling front faces instead would hide acne on lit faces, but planes, sprites and other open meshes
  would then cast nothing, so the biases below handle acne instead.
- Instanced models and sprite batches are drawn with one instanced depth draw each, reading the same instance buffer
  as the scene.
- Pipelines are cached in a small array (plain, skinned, instanced or sprite batch, solid or cut-out, three culling modes, two windings), the object uniform goes
  through the same ring as the scene's draws, and nothing is allocated.

**One shadow texture.** The renderer owns a single `DEPTH32_FLOAT` texture that every scene draws into in turn (each
scene's shadow pass is recorded right before its own pass, so they never overlap). It is as large as the largest map
asked for: a bigger `setShadowMapSize(...)` (2048 by default) grows it at once, and it shrinks the frame after no scene
needs it as large anymore (to one pixel when no scene draws shadows). A scene with a smaller map draws into the
top-left corner of the texture; the frame uniform says how much of it the map fills, and the filter never reads past
that corner. When no light casts shadows, the shaders read `shadowLight = -1` and skip the map, so there are no shader
variants.

**Fitting a directional light.** The map is orthographic. It covers the part of the camera's view between its near
plane and `setShadowDistance(...)` (30 meters by default, never past the camera's far plane): that slice is wrapped in
the smallest sphere through its corners, and the map is the square around the sphere, seen along the light. A sphere
has the same size from every direction, so turning the camera never resizes the map, and its center is moved in whole
map pixels in the light's space ("texel snapping"), so a point of the world always lands on the same spot of its pixel
and shadow edges do not shimmer while the camera moves. The depth range only covers the sphere, for precision; objects
between the light and the sphere are flattened onto the near side of the map in the vertex stage instead of being
clipped ("pancaking"), and the culling frustum reaches 1000 meters further toward the light, so tall casters outside
the view still shade it. There is one cascade: a single map for the whole distance.

**Fitting a spot light.** The map is a perspective view from the light along its direction, with a field of view two
degrees wider than its outer cone (at most 160 degrees), from 5 centimeters to its range, or to its shadow distance
when it has none.

**Sampling.** `flixel3d_shadow(worldPosition, normal)` in the preamble returns how much of the shadow-casting light
reaches a point, from 0 to 1. It moves the point toward the light by `setShadowBias(meters)` (0.02 by default) plus
`setShadowSlopeBias(pixels)` (2 by default) map pixels, measured in meters at the point, times the tangent of the
angle between the surface and the light (capped at 10), then tests the 3 by 3 map pixels around it with
`textureSampleCompareLevel(...)` and the comparison sampler (whose linear filtering already blends 4 pixels per test)
and adds the tests with the weights 1/4, 1/2 and 1/4 along each axis (`FlixelShadow.PCF_WEIGHTS`, checked against a CPU
copy in the tests). Points outside the map are lit. `flixel3d_light(...)`, `flixel3d_toon_light(...)` (before the
banding, so shade falls in the darkest band) and `flixel3d_pbr_light(...)` multiply only the shadow-casting light's
direct light by it; the ambient light is untouched, and fog and the retro effects are applied after it. A custom shader
that lights surfaces itself multiplies `flixelFrame.lights[flixelFrame.shadowLight]`'s direct light by the same
helper. Unlit materials ignore shadows, like they ignore lights.

**Limits.** One shadow-casting light per scene, one cascade, no point light shadows, hard limits of 16 to 8192 pixels
per side, no shadows from blended surfaces, and 3D sprites cast the shape the camera sees (a billboard turned toward
the camera looks thin from a light at its side; `Billboard.NONE` sprites cast exactly what they show).

#### Toon shading, outlines and the retro look

**Toon shading** (`FlixelMaterial.toon(color)`, the built-in `FlixelShader3d.toon()`) is the lit shader with the
amount of each light cut into flat bands: with `n` bands, an amount `a` from 0 to 1 gives `min(floor(a * n), n - 1) /
(n - 1)` (`flixel3d_toon_band(...)`), so 3 bands give shadow, half light and full light. The ambient light is not
banded. A hard rim light (`setRimLight(color, strength)`, `setRimWidth(...)`) is added where the surface turns away
from the camera. The bands and the rim live in `flixelMaterial`, so custom shaders can use them with
`flixel3d_toon_light(...)` and `flixel3d_rim(...)`.

**Outlines** (`FlixelOutline`, set on a material or a model; a model's replaces its materials' while it is on) use the
inverted hull method. Right after a mesh is drawn, it is drawn again with the built-in outline shader, which pushes
every vertex out along its normal by the thickness in meters, or by a number of pixels of the color target in the
direction the normal points on screen, and paints the outline color (sent as the draw's tint, with the size in
`flixelObject.outline`). That draw culls front faces instead of back faces (both swapped for mirrored meshes), reuses
the material's bind group and alpha mode (so `MASK` cut-outs match), and gets fog. Blended meshes and 3D sprites get
no outline. With frustum culling, an outline in meters grows the mesh's box first. On hard edges whose corners have
one normal per face (such as `FlixelMesh.box(...)`), the copies of a corner move apart and the outline shows gaps;
smoothed normals made once at load time, only for the outline, are the planned fix.

**The retro look** is a set of scene settings, because it imitates the machine that draws the whole picture:

| Setting | Where it happens | Why there |
|---------|------------------|-----------|
| `setResolution(w, h)` | The scene's color and depth targets, scaled up with nearest filtering | It is the size of the "screen" |
| `setVertexSnapping(...)` | `flixel3d_snap(clip)` in the vertex stage (`flixel3d_vertex_output(...)`), on the color target's pixel grid | Consoles placed vertices on whole pixels |
| `setAffineMapping(...)` | `flixel3d_texture_uv(in)` in the fragment stage, from `uv * w` and `w` interpolated with perspective correction | The division cancels the correction, and it needs no `@interpolate(linear)`, which compatibility-mode devices lack |
| `setColorDepth(bits)`, `setDithering(...)` | `flixel3d_dither(color, fragCoord)`, called by the entry point the renderer adds, after `fs_main` and its fog, before blending | Consoles dithered each polygon as it was drawn, so no extra full-screen pass or target is needed |
| `setNearestFiltering(...)` | The renderer's sampler choice for every material in the scene | Materials stay untouched and shareable |

The flags, the target size and the number of color steps travel in `flixelFrame`, so each effect costs one uniform
test when it is off. `setRetro(true)` turns all of them on (240 pixels tall, 5 bits per channel, dithered), and
`setRetro(false)` turns all of them off. The background color is not dithered, and a shader whose `fs_main` cannot be
wrapped must call `flixel3d_dither(...)` itself.

There is **no MSAA** yet: the scene targets have one sample, like the framework's render targets.

#### Culling and transparency

**Frustum culling** is on by default (`FlixelScene3d.setFrustumCulling(...)`). Before a mesh is drawn, its local box
is moved into the world with the draw's matrix (`FlixelBox3.transform(...)`) and tested against the camera's cached
frustum; a box entirely outside is skipped before any GPU work. `getDrawnCount()` and `getCulledCount()` on the scene
report the last render. Turn culling off only to debug, for example when a custom vertex shader moves vertices far
outside the mesh's box.

**Alpha modes** follow glTF. A shader's `fs_main` only returns a color with straight alpha. `FlixelWgsl3d.assemble`
turns it into a plain function and adds an entry point, `flixel3d_fs`, which calls it and then applies the mode it
reads from the pipeline constant `flixel3d_alpha_mode`, the way the framework's 2D entry point premultiplies:

| Mode | In the shader | Blending | Depth write | When it is drawn |
|------|---------------|----------|-------------|------------------|
| `OPAQUE` | alpha is set to 1 | off | on | while the children draw |
| `MASK` | pixels with alpha below `getAlphaCutoff()` are discarded, the rest get alpha 1 | off | on | while the children draw |
| `BLEND` | the color is premultiplied by its alpha | premultiplied "over", like the 2D renderer | off (still tested) | after every other mesh, from far to near |

Blended meshes are kept in arrays that only grow, with a copy of their world matrix, and sorted (an insertion sort,
which keeps equal distances in draw order) by the squared distance from the camera to the center of their world box.
Sorting whole meshes cannot order the triangles inside one mesh, or two meshes that cross; that is the usual limit of
this approach.

A see-through material is a material in `BLEND` mode with an alpha below 1 in its base color or texture:

```java
FlixelMaterial glass = FlixelMaterial.lit(FlixelColor.CYAN).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
glass.getColor().setAlpha(0.3f);
```

A shader whose `fs_main` cannot be wrapped (it does not return a plain `vec4f`, for example a struct with
`@location(0)`) still works, and a warning says so when it is created: its color is written as it is in `OPAQUE` and
`MASK` modes (nothing is cut out), and blended as straight alpha in `BLEND` mode. Blended meshes are still sorted and
do not write depth.

**Mirrored meshes**: a world matrix with a negative determinant turns counterclockwise front faces clockwise, so
those draws use a pipeline whose front face is clockwise. `FlixelObject3d` works the sign out only when it rebuilds
its world matrix; `drawMesh(...)` without the flag works it out from the matrix on every call.

### 3D sprites (`org.flixelgdx.g3d`)

`FlixelSprite3d` is a flat picture in the 3D world. It reuses the framework's 2D pieces instead of copying them:

- **Frames and animations.** The sprite implements the framework's `FlixelAnimationTarget`, so it holds its own
  graphic, grid frames and atlas frames, and `animation` is a `FlixelAnimationController` built for it, the same
  controller a 2D sprite uses; `update(...)` advances it. `loadGraphic(...)` cuts a sheet into a grid like a 2D
  sprite, and `loadSparrowAtlas(...)` and `loadFrames(...)` install an atlas; a second Sparrow atlas is merged onto
  the first, so one sprite can play clips from several sheets. The sprite takes over one reference to each graphic
  it is given and releases it exactly once, when a new graphic replaces it or the sprite is destroyed. It places the
  current `FlixelFrame` exactly like the 2D renderer does: trimmed frames sit inside their untrimmed box, flips
  mirror around that box, and per-animation offsets (`setOffset(...)`, in pixels of the frame) move the picture,
  turned into meters through the pixels per unit. Atlas clips fit the 3D hitbox to their frame, and
  `animation.centerOffsets(...)` centers the picture on the hitbox, both measured from the anchor.
- **Size and anchor.** The frame's pixels become meters through `getPixelsPerUnit()` (100 by default), then the
  object's scale. The anchor (`setAnchor(x, y)`, fractions of the untrimmed frame from its bottom-left) sits on the
  position; it starts at the bottom center, so a character stands on the floor. `updateHitbox()` (run when a graphic
  loads) gives a box as wide and deep as the frame is wide, around the anchor.
- **Billboards.** `getDrawMatrix(camera, out)` builds the matrix that places the shared unit quad (`getQuad()`) while
  the scene draws, from that scene's camera, without allocating. `NONE` uses the object's world matrix;
  `SPHERICAL` uses the camera's right, up and back axes, so the picture stays parallel to the screen; `CYLINDRICAL`
  (the default) keeps up as `+y` and turns the picture toward the camera's heading on the ground (its back axis
  flattened, or its up axis when it looks straight down). Billboard modes use the world position and the sprite's
  own scale, and ignore rotations.
- **Drawing.** Every sprite draws the same quad mesh. Its material (unlit, double-sided, `MASK` with a 0.5 cutoff;
  `setLit(...)`, `setAlphaMode(...)` and `setMaterial(...)` change it) never changes per frame: the frame rectangle,
  the flips and the tint travel in the per-draw object uniform. So all sprites with the same shader and alpha mode
  share one pipeline, and each sprite is one indexed draw with its own uniform slice. Sprites go through
  `drawMesh(...)` like any mesh, so they are frustum-culled by the quad's box and, when blended, sorted by distance.

There is no dynamic batching that merges many sprites into one vertex buffer: per-sprite tints, flips, culling and
far-to-near sorting of blended sprites all work per draw today, and a merged buffer would need a new vertex layout and
would lose the per-sprite sorting. For very large numbers of sprites, `FlixelSpriteBatch3d` draws them with instancing
instead (see [Instancing](#instancing-orgflixelgdxg3d)).

### Low-resolution scenes

`FlixelScene3d.setResolution(width, height)` gives the color and depth targets a fixed size, independent of the
scene's size and the render scale, and the scene is then scaled up with nearest filtering (even with antialiasing on)
when it draws through the 2D batch. The targets are only recreated when the size changes; `clearResolution()` goes
back to the scene's size times the render scale. The camera's aspect ratio still comes from the scene's size, and
`raycastScreen(...)` measures points in the scene's own size, so picking is not affected by the resolution.

### glTF models (`org.flixelgdx.g3d`)

`new FlixelModel().loadModel(file)` loads a glTF 2.0 file, `.glb` or `.gltf`:

```java
FlixelModel car = new FlixelModel().loadModel(Flixel.files.internal("models/car.glb")).setPosition(0f, 0f, -4f);
scene.add(car);
car.findNode("FrontLeftWheel").rotate(1f, 0f, 0f, 90f);   // One part of the model moves on its own.
car.setMaterial("Body", FlixelMaterial.lit(FlixelColor.RED)); // One mesh is painted differently, in this car only.
```

Loading is split the same way the framework splits images into `FlixelGraphic` and sprites:

- **`FlixelGltf`** (package-private) reads the file into plain arrays without touching the GPU, so the asset manager
  can run it on a worker thread. It reads the GLB container (header, JSON chunk, binary chunk) and `.gltf` JSON with
  external buffers and images found next to the file through the asset manager's file resolver, or base64 `data:`
  URIs. Buffer views with a stride and accessors of every component type (normalized or not) are copied into the
  extension's 8-float vertex layout. Triangles, triangle strips and fans are drawn (points and lines are skipped with
  a warning), missing normals become flat normals and missing indices are generated, as the specification asks.
  Materials become physically based materials with all five textures and their scale and strength;
  `TANGENT` attributes are read, and primitives whose material has a normal map but no tangents get computed ones.
  Meshes have one set of texture coordinates, so every texture of a material uses the coordinates and transform of its
  first texture (a warning names any texture that asks for others), and the first texture's sampler.
  `KHR_materials_emissive_strength`, `KHR_materials_unlit`, `KHR_mesh_quantization` and `KHR_texture_transform` are
  supported. Skins (`JOINTS_0` and `WEIGHTS_0`, with the weights made to add up to 1), morph targets and animations
  are read (see [Model animation, skinning and morph targets](#model-animation-skinning-and-morph-targets)). Sparse
  accessors, other required extensions (such as Draco compression) and broken data fail with a `FlixelGltfException`
  whose message names the file and the problem. Cameras are ignored without failing.
- **`FlixelModelData`** is the shared, loaded file: one `FlixelMesh` per primitive, one `FlixelMaterial` per glTF
  material (physically based, or unlit with `KHR_materials_unlit`), the textures and the node tree, all in the file's order so later features (animations refer to nodes by
  index) can find them. A `.glb` and `.gltf` loader is registered with `Flixel.assets`, so a file is loaded once,
  ref-counted by its handle, uploaded to the GPU once, and destroyed by `Flixel.assets.unload(path)`. Images inside
  the file become textures the data owns; image files next to it are loaded through `Flixel.assets` and shared with
  sprites. glTF's linear color factors are converted to the on-screen colors the extension stores.
- **`FlixelModel`** keeps what differs per model: one **`FlixelModelNode`** (a `FlixelObject3d`) per node of the
  file, attached to each other and to the model with `addChild(...)`, and the material of each primitive. Parenting
  is transform-only, so the model draws the tree itself: `draw3d(...)` walks a flat array of nodes and draws every
  primitive of every visible node in the default scene with that node's world matrix, which is only rebuilt after
  the model or a node above it moved. Nothing is allocated while drawing.

glTF is y-up, right-handed and in meters with `+z` forward, like this extension, so nothing is flipped. Its texture
coordinates start at the top-left of the image, like the framework's textures, so textures are not mirrored either.
Images are decoded by the platform: desktop (stb_image) and Android (`BitmapFactory`) decode PNG and JPEG anywhere.
The web can only decode images asynchronously, so images stored inside a `.glb` or a `data:` URI are not drawn there
(a warning says so), and image files next to a `.gltf` must be loaded with `Flixel.assets.load(...)` before the model.

### Model animation, skinning and morph targets

```java
FlixelModel fox = new FlixelModel().loadModel(Flixel.files.internal("models/fox.glb"));
fox.animation.play("Run");          // Loops; play("Run", false) plays once and holds the last pose.
fox.animation.play("Walk", 0.25f);  // Blends from the run into the walk over a quarter of a second.
fox.animation.onAnimationFinished.add(clip -> fox.animation.play("Idle", 0.2f));
```

- **Clips are shared, playback is not.** Each glTF animation becomes a `FlixelModelClip` in `FlixelModelData` (found
  by name with `findClip(...)` or by index): its channels (node, path, interpolation) and their key times and values,
  read once. Every model has its own `FlixelModelAnimationController` (`model.animation`), named like the 2D controller:
  `play(...)` by name or index, looping, `forceRestart`, `pause()`, `resume()`, `stop()`, `setSpeed(...)` (negative
  plays backward), `setTime(...)`, `isFinished()`, `getCurrentAnim()` and the `onAnimationFinished` signal.
- **Sampling.** `FlixelModel.update(...)` moves the clock and samples: a pose array (10 floats per node: translation,
  rotation, scale) starts from the file's rest pose, the clip writes its channels (`STEP`, `LINEAR` with slerp for
  rotations, and `CUBICSPLINE` Hermite curves, normalized for rotations; times before the first or after the last key
  hold that key), and only the parts the playing clips animate are set on the `FlixelModelNode`s, whose dirty flags
  then rebuild their world matrices when the model is drawn. Parts no playing clip animates keep the game's own
  transform. Morph target weights are sampled the same way into each node's weights. The pose arrays are made once when
  the file loads, so playing allocates nothing.
- **Crossfades.** `play(name, fadeSeconds)` keeps the old clip running on its own clock and mixes every animated part
  from its value to the new clip's (straight for translations, scales and weights, slerp for rotations) by how far the
  fade is; a part only one clip animates is mixed with the rest pose. A second fade that starts before the first ended
  drops the oldest clip.
- **Skinning on the GPU.** A skinned primitive keeps its joints (`uint16x4`) and weights (`float32x4`) in two vertex
  buffers of their own, so other meshes keep their layouts; the pipeline key has two more vertex layouts (skinned, and
  skinned with tangents), with the preamble's `flixel3d_vs_skinned` and `flixel3d_vs_skinned_tangent` entries, and
  `flixel3d_skin_matrix(joints, weights)` for custom shaders, which may define their own `vs_skinned` (a custom
  `vs_main` alone draws skinned meshes unbent). Once per frame, the model works out each joint matrix of a skinned
  node, `inverse(node world) x joint world x inverse bind`, and copies them into the frame's uniform ring; every
  primitive of that node, its outline and its shadow are bent with them through binding 11 and a dynamic offset.
- **Why a uniform window and not a storage buffer.** Storage buffers in the vertex stage do not exist on every WebGPU
  device (compatibility mode allows 0 of them, `maxStorageBuffersInVertexStage`), while a 16 KB uniform binding is
  guaranteed everywhere (`maxUniformBufferBindingSize` is 16384 in compatibility mode). Reusing the ring also keeps all
  of the renderer's bindings in the one framework group the shader plugin checks, needs no buffer per model, and costs
  one extra dynamic offset out of the 8 allowed. The price is a hard limit of **256 joints per skin**
  (`FlixelWgsl3d.MAX_JOINTS`); a node whose skin has more is drawn unbent, with a warning. Vertices take the first four
  influences (`JOINTS_0` and `WEIGHTS_0`); further ones are ignored with a warning.
- **Culling a bent mesh.** When the file loads, every joint gets the box around the vertices it pulls, measured in that
  joint's bind space. Each frame those boxes are moved by the joint's current matrix (without the inverse bind) and
  merged into one box. A skinned vertex is a weighted average of where each of its joints would put it, so it always
  lies inside that box: culling stays conservative (never culls a visible mesh) and costs 8 corners per joint per
  frame, not a walk over the vertices. The hitbox and precise raycasts still use the pose the mesh was modeled in.
- **Morph targets on the CPU.** Each model node whose mesh has morph targets keeps its own copy of those primitives'
  vertices (and tangents), sharing the file's indices, joints and weights. When its weights change, the targets are
  blended into that copy (`base + sum of weight x delta` for positions, normals and tangent directions, normals made
  1 long again), which is uploaded again into the same GPU buffers. This works on every device without storage buffers
  or extra bindings, the shadow pass and the outline see the same vertices for free, skinning applies afterward as glTF
  asks, and raycasts and the hitbox follow the blended shape. The cost is one copy of the morphed primitives per model
  (CPU and GPU), and blending time proportional to the vertices times the active targets, so it suits faces and props
  rather than huge meshes. At most **8 targets** (the largest weights, ignoring the sign) are blended at once
  (`FlixelMorphTargets.MAX_ACTIVE`); the others count as 0. A skinned and morphed node measures its joint boxes again
  after each blend.
- **Limits.** Skinned and morphed models are not instanced (each such model is its own set of draws), no sparse
  accessors, no
  `KHR_animation_pointer`, at most four influences per vertex and 256 joints per skin.

### Instancing (`org.flixelgdx.g3d`)

Instancing draws many copies of the same mesh and material in one draw command: the mesh is uploaded once, and a
second vertex buffer that steps once per *instance* tells each copy where it goes.

- **`FlixelInstancedModel`** draws copies of one mesh (`new FlixelInstancedModel(mesh, material)`) or of every static
  mesh of a glTF file (`loadModel(file)`; each node's transform in the file is baked into a copy of its meshes once at
  load time, so an instance shows the whole file as modeled). `addInstance(x, y, z, angleY, scale)` returns an index,
  and `setInstancePosition(...)`, `setInstanceRotation(...)`, `setInstanceAngles(...)`, `setInstanceScale(...)` and
  `setInstanceColor(...)` change one instance. `removeInstance(i)` moves the last instance into the hole, so the
  instances stay packed. Instances live in the model's own space: its world matrix applies on top of every instance.
- **`FlixelSpriteBatch3d`** draws many billboards from one sprite sheet: `addSprite(x, y, z, frame)`, then
  `setSpritePosition(...)`, `setSpriteFrame(...)` (which is how sprites animate), `setSpriteScale(...)`,
  `setSpriteFlip(...)` and `setSpriteColor(...)`. Pixels per unit, the anchor, the billboard mode and the material are
  shared by the batch, and frames are placed exactly like a `FlixelSprite3d` places them (trimmed frames, flips and
  rotated atlas frames included); `FlixelSprite3d.billboardAxes(...)` holds the axis math both use.

**Buffer layout.** One model instance is 64 bytes (`FlixelWgsl3d.INSTANCE_STRIDE`): the first three rows of its matrix
(the fourth is always `0, 0, 0, 1`) and its tint, four `float32x4` at locations 6 to 9 (`Flixel3dInstance`). One sprite
is 68 bytes (`SPRITE_INSTANCE_STRIDE`): its anchor, the rectangle of its picture in meters from the anchor, the two rows
of the texture coordinate transform of its frame, and its tint, at locations 6 to 10 (`Flixel3dSpriteInstance`). The
batch writes its billboard axes (right, up, and the picture's normal) into the normal matrix of the per-draw object
uniform, so the vertex shader places every corner with `flixel3d_sprite_corner(...)` and the shadow pass does the same.

**Upload strategy.** The rows live in one float array (`FlixelInstanceBuffer`) that doubles when it is full
(`ensureCapacity(n)` makes room up front). Every change marks its row, and the next draw copies only the rows between
the first and the last changed one; a forest that never moves costs no upload. The GPU buffer is as large as the
array and is created again (with every row) only when the array outgrew it or the device changed. The scene pass and
the shadow pass share the same upload.

**Normals.** The vertex shader works the normal matrix of each instance out from its matrix: the cofactors of its
upper 3x3 part (three cross products) divided by its determinant, which is exactly the inverse transpose for any
scale, even a different one per axis. That costs a few instructions per vertex instead of 36 more bytes per instance.

**Culling.** An instanced model or a batch is culled as a whole, by the box around every instance (measured again
only after an instance changed). Culling each instance would mean copying the visible rows into a new buffer every
frame, because a vertex shader cannot skip rows of a vertex buffer and storage buffers are not available in the
vertex stage of every device; for scenes that are mostly in view that costs more than letting the GPU clip the
copies that are not. Split a large world into one instanced model per area instead, so whole areas behind the camera
are skipped.

**Shaders.** The preamble adds `flixel3d_vs_instanced`, `flixel3d_vs_instanced_tangent` and
`flixel3d_vs_sprite_batch`, which build the same `Flixel3dVertexOutput` as the other entry points (so vertex snapping,
affine texture mapping, fog and shadows keep working), and hand each copy's tint to the fragment stage as
`instanceTint`, which is white in every other draw. The built-in shaders multiply their base color by it. A custom
shader opts in with its own `vs_instanced` or `vs_sprite_batch` entry point (like `vs_skinned`); a shader with only a
`vs_main` draws every copy at the same place and logs a warning once.

| Pass | Instanced models and sprite batches |
|------|-------------------------------------|
| Scene | One draw command per mesh (one per batch), every alpha mode, fog and the retro look |
| Shadow | Instanced depth pipelines (solid and cut-out, the cut-out test includes each copy's tint) |
| Blended | Sorted with the other blended meshes by the center of the batch's box; the copies inside are not sorted |
| Outlines | Not drawn |
| Picking | `FlixelInstancedModel.raycastInstances(ray, maxDistance, hit)` tests each instance's box around its meshes and sets `FlixelRaycastHit.getInstance()`; sprite batches are not pickable |
| Physics | None: the hitbox is empty, so scene raycasts, overlaps and collisions skip them |

**Limits.** Skinned meshes are not instanced (a loaded file's skinned meshes are skipped, and morphed meshes show their
base shape), an instance with a negative scale on one axis is drawn inside out unless its material is double-sided
(mirror the whole model instead), sprite batches draw every frame from one texture and ignore per-animation offsets.

**When to use it.** Use instancing for many copies (dozens to tens of thousands) of the same mesh or sheet that need
no logic of their own: forests, grass, rocks, crowds of props, particles. Use separate `FlixelModel`s and
`FlixelSprite3d`s for a handful of objects, or for objects that animate on their own, collide, get outlined, or must
be culled or sorted one by one. A scene of 5000 separate models records 5000 draws and uniform slices per pass; the
same trees as one instanced model record one draw per mesh of the tree.

### Arcade physics (`org.flixelgdx.g3d.physics`)

The 2D framework's arcade physics with one more axis. There is no world gravity, like in 2D: an object falls when the
game gives it an acceleration.

- **Hitboxes.** Every `FlixelObject3d` has a width, height and depth, centered on its position plus an offset
  (`setHitbox(...)`). A new object's hitbox is empty, and empty hitboxes never overlap or get hit. A `FlixelModel`
  sizes its hitbox to its mesh (or to every mesh of a loaded file's default scene) when the mesh is set or the file is
  loaded; `updateHitbox()` measures it again after turning or scaling the model. Hitboxes are **axis-aligned in world
  space** and never turn or scale with the object, the same way a 2D hitbox ignores a sprite's angle. They are placed
  from the object's own position, so physics objects should have no parent.
- **Collision settings**, copied from `FlixelObject`: `immovable`, `elasticity`, `mass`, the sides that may collide
  (`allowCollisions`), and the sides touching something (`touching`, `wasTouching`, `isTouching(...)`,
  `justTouched(...)`), cleared at the end of every update. `FlixelDirectionFlags3d` names the six sides (`LEFT` and
  `RIGHT` on x, `DOWN` and `UP` on y, `BACK` and `FRONT` on z, where `FRONT` faces `+z`) plus `FLOOR`, `CEILING`,
  `WALL` and `ANY`; the four 2D sides keep the 2D values.
- **`FlixelPhysics3d`** holds the entry points, as static methods like `Flixel.overlap(...)` and
  `Flixel.collide(...)` in 2D: `overlap(a, b[, notify, process])`, `collide(a, b[, notify[, process]])` and
  `raycast(...)`. They live in their own class rather than on the scene because they work on any object or group, in
  a scene or not, and a 3D game has no single current scene the way a 2D game has a current state. Each side may be an
  object or a group (nested groups included); the same group on both sides checks each pair of its members once.
- **Separation** (`FlixelObject3d.separate(...)`) runs on x, then y, then z, each axis like the 2D framework's
  `separateX` and `separateY`: on one axis, two objects hit only if they overlap after moving along that axis while
  standing where they started the frame on the other two, so objects collide on the side they came in from. An
  object hitting an immovable one is pushed out and takes the immovable object's velocity minus its own times its
  elasticity; two movable objects are each pushed half way and leave with the average velocity, or, with elasticity,
  with the velocities of a collision between their masses scaled by the average elasticity. Overlaps deeper than the
  distance both moved plus `SEPARATE_BIAS` (0.1 meters) are left alone.
- **Broad phase.** Both sides are flattened into reusable lists. A few pairs are tested directly; otherwise the second
  side goes into a spatial hash of cube cells about twice the average object size, and objects covering more than 27
  cells go into a list every query checks. The lists and index arrays only grow (by doubling) when a call needs more
  room than any call before, one set per nesting level so callbacks may check again, so nothing is allocated once
  they fit the game's largest groups.

### Raycasts and picking

- **`FlixelPhysics3d.raycast(objectOrGroup, ray, maxDistance, filter, precise, hit)`** walks the objects that exist
  and are active, asks the filter, and keeps the nearest hitbox hit. With `precise`, a `FlixelModel` whose hitbox is
  hit is then tested against the triangles it draws (`FlixelModel.raycastTriangles(...)`): the ray is moved into each
  mesh's space with the inverse world matrix, tested against the mesh's bounds, then against every triangle, and the
  normal is moved back with the inverse transpose and turned toward the ray.
- **`FlixelRaycastHit`** is the reusable result: the object, the point, the normal, the distance, and for precise
  hits the mesh, the triangle index and the `FlixelModelNode` of a loaded file.
- **`FlixelScene3d.raycast(...)`** runs it on the scene's members, and **`raycastScreen(x, y, ...)`** first turns a
  point in the scene's 2D coordinates into a ray (`getScreenRay(...)`): the point is moved into the scene's
  rectangle (undoing its angle), turned into clip space, and unprojected through the inverse of the camera's combined
  matrix at the near and far planes, for either depth range. The ray starts on the near plane, so screen hit
  distances are measured from there.
- **CPU mesh data.** Precise picking reads `FlixelMesh.getVertices()` and `getIndices()`. Every mesh (built-in shapes
  and glTF primitives) already keeps those arrays in memory to upload them again after a GPU loss, so picking adds no
  memory: the cost is the mesh itself, 32 bytes per vertex plus 4 bytes per index, which was already paid.

```java
FlixelModel floor = new FlixelModel(FlixelMesh.box(10f, 1f, 10f), FlixelMaterial.lit(FlixelColor.GRAY), 0f, -0.5f, 0f)
    .setImmovable(true);
FlixelModel ball = new FlixelModel(FlixelMesh.sphere(0.5f), FlixelMaterial.lit(FlixelColor.RED), 0f, 4f, 0f)
    .setElasticity(0.7f);
ball.setAcceleration(0f, -9.81f, 0f);

// In update(...), after super.update(elapsed):
FlixelPhysics3d.collide(ball, floor); // The ball lands, bounces, and ball.isTouching(FLOOR) becomes true.
if (scene.raycastScreen(Flixel.mouse.getWorldX(), Flixel.mouse.getWorldY(), null, true, hit)) {
  // hit.getObject() is under the mouse, tested against its triangles.
}
```

## The plan

### A 3D scene is a 2D object

Think of a `FlixelScene3d` as a TV screen hanging on the wall of a 2D room. The 3D world plays inside the TV, and
the room does not care what is on screen: it can move the TV, cover part of it with a sticky note (a 2D HUD), or
look at it through a different camera.

In code, that means:

1. `FlixelScene3d` is a normal 2D object that is added to a state like a sprite.
2. Each frame it renders its 3D children into its own color target and depth target.
3. It then draws the color target through the 2D batch, like a sprite drawing its texture.

`FlixelScene3d` extends `FlixelObject`, not `FlixelSprite`. It needs a position, a size, an angle and a scroll
factor, which `FlixelObject` has, but a sprite's graphic, frames and animation do not fit a texture that is
recreated whenever the size or the render scale changes, and whose pixel size (the size times the render scale)
differs from the size it is drawn at. The scene adds the few display settings it needs itself: a tint (with alpha)
and smooth or sharp scaling.

Because the result goes through the 2D batch, a scene works with the framework's cameras, shaders, substates and 2D
HUDs with no special cases. The extension also reuses the framework's lifecycle (`create`, `update`, `draw`,
`destroy`), managers, assets, tweens, timers, input, audio and debugger instead of building 3D copies of them.

### Object model

The 3D types mirror the 2D hierarchy, so a FlixelGDX developer already knows how they behave:

| 2D (framework)   | 3D (this extension) | What it adds                                             |
|------------------|---------------------|----------------------------------------------------------|
| `IFlixelBasic`   | `IFlixelBasic3d`    | Extends `IFlixelBasic`; the contract every 3D object has. |
| `FlixelBasic`    | `FlixelBasic3d`     | The default implementation of that contract.             |
| `FlixelObject`   | `FlixelObject3d`    | Position, rotation (a quaternion), scale and velocity.   |
| `FlixelSprite`   | `FlixelModel`       | A 3D object drawn from a mesh.                           |
|                  | `FlixelSprite3d`    | A flat sprite placed in 3D space (done).                 |

3D objects are only added to a `FlixelScene3d`, which only accepts `IFlixelBasic3d`. If a 3D object ends up in a 2D
state anyway, `FlixelBasic3d.draw(FlixelBatch)` warns once in debug mode, so the mistake never shows up as an object
that is silently invisible.

### Coordinates and units

3D space is **y-up and right-handed, and 1 unit is 1 meter**. This matches glTF, so models load without converting
axes or scale. The 2D framework stays y-down; the two systems meet only where the scene's result is drawn into the
2D world.

Transforms are changed through setters and read through getters, like `FlixelObject` (`setPosition(x, y, z)`,
`getX()`, `rotate(...)`, `lookAt(...)`). That way the object knows when something changed and only rebuilds its
model matrix then. Rotation is stored as a quaternion. Methods that take degrees use the plain name, and methods
that take radians add a `Rad` suffix (`rotate(...)` and `rotateRad(...)`).

### Rendering and shaders

The extension draws with the same WebGPU renderer as the framework (WebGPU through jwebgpu on desktop, Android and the
web, with no WebGL fallback), so it supports exactly the platforms the framework supports.

Shaders are WGSL, like the framework's. 3D shaders live in a `shaders/3d/` subfolder and use the extension's own
preamble instead of the framework's 2D sprite preamble, because a 3D vertex carries different data (3D positions,
normals, and so on) than a 2D sprite vertex. The preamble ships at `META-INF/shaders/preambles/3d.wgsl` (see
[GPU resources and the shader contract](#gpu-resources-and-the-shader-contract)).

### Physics

Physics starts with **arcade physics**, the same idea as the framework's 2D physics: velocity, drag, box overlap and
raycasts (done, see [Arcade physics](#arcade-physics-orgflixelgdxg3dphysics)). Queries fill reusable result objects
(for example `raycastScreen(x, y, hit)`), so they create no garbage. Full rigid-body physics may come later as an
optional module.

### Planned phases

1. **Foundation**: 3D math, transforms, the scene, the camera, meshes, basic materials, depth, static glTF
   loading, frustum culling, transparency and arcade physics (all done).
2. **Stylized track**: billboard sprites, low-resolution scenes, fog, toon shading, outlines and a retro preset
   (done).
3. **Realistic track**: PBR with point and spot lights, shadows, model animation, skinning and morph targets (done),
   instancing (done), then image-based lighting.

## Build system

The build uses **Gradle** with the **Kotlin DSL**, set up the same way as the framework's.

- **`settings.gradle.kts`**: Declares the module and the repositories. It includes a local framework checkout as a
  composite build, so the extension builds against the framework source instead of a published version: the path
  from `flixelgdx.dir` (a Gradle property, `local.properties`, or the `FLIXELGDX_DIR` environment variable), or else a
  `../flixelgdx` checkout next to this repository (see [COMPILING.md](COMPILING.md)).
- **`build.gradle.kts`**: The root aggregator. It registers the `javadocAll` task and nothing else.
- **`build-logic/`**: Convention plugins for the Java 25 toolchain, Spotless, jlint, Javadoc settings, and Maven
  Central publishing.
- **`gradle/libs.versions.toml`**: Every dependency version, including the framework version the extension targets.
- **`jlint.yml`**: The code quality rules, following the framework's conventions.

`./gradlew test` runs the unit tests and then checks with [JaCoCo](https://www.jacoco.org/jacoco/) that they cover
at least 70% of the lines and 60% of the branches. The build also fails when the module has code but no tests (the
`requireTests` task). The tests are headless: they need no GPU and no window. The renderer's tests run on Dawn's null backend (a fake
GPU that validates every command but draws nothing), through the `jwebgpu-ffm` test dependency and the jwebgpu
natives of the machine running them; they are skipped on a machine jwebgpu has no Dawn library for.

## GitHub integration

[`.github/`](.github) holds the CI workflow (formatting, jlint, Javadoc, tests, and build on every push), the
publish workflow (runs when a `v*` tag is pushed), and the release note categories.
