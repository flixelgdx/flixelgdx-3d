<div align="center">

  # FlixelGDX 3D

  [![CI](https://github.com/flixelgdx/flixelgdx-3d/actions/workflows/ci_build.yml/badge.svg)](https://github.com/flixelgdx/flixelgdx-3d/actions/workflows/ci_build.yml)
  [![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
  [![Java 25+](https://img.shields.io/badge/Java-25%2B-orange)](https://adoptium.net/temurin/releases?version=25&os=any&arch=any)

  FlixelGDX 3D is a 3D extension for the game framework [FlixelGDX](https://github.com/flixelgdx/flixelgdx).
  It brings 3D scenes, models and cameras to FlixelGDX without leaving the framework's simple, state-based way of
  making games.
</div>

> [!WARNING]
> FlixelGDX 3D is a work in progress. A 3D scene can already draw meshes (boxes, planes, spheres and animated glTF
> models with skeletons and morph targets) with simple and physically based materials, see-through and cut-out surfaces, a 3D camera, directional,
> point and spot lights with real-time shadows and a depth buffer,
> skips what the camera cannot see, has arcade physics with raycasts and mouse picking, animated 3D sprites, fog and
> a low-resolution mode, and draws thousands of copies of a mesh or a sprite in one draw command with instancing (see
> [What exists today](#what-exists-today)).

---

## The idea

A 3D game in FlixelGDX should still feel like a FlixelGDX game. So instead of replacing the framework's 2D
renderer, the extension puts 3D *inside* it:

- 3D objects live inside a `FlixelScene3d`.
- A `FlixelScene3d` is a normal 2D object that you add to a state, like a sprite.
- The scene draws its 3D children into its own color and depth targets, then shows the result through the 2D batch.

Because the scene is just another 2D object, it works with everything a sprite works with: cameras, shaders,
substates, and 2D HUDs drawn on top. The extension also reuses the framework's lifecycle, managers, assets, tweens,
timers, input, audio and debugger, so there is no second set of systems to learn.

Like the framework, it draws with WebGPU through jwebgpu on every platform FlixelGDX supports (desktop, Android and
the web), and its shaders are written in WGSL.

## What exists today

- **3D math** (`org.flixelgdx.g3d.math`): `FlixelVector3`, `FlixelQuaternion`, and `FlixelMatrix3d`, a set of
  static helpers that build model, view (look-at), perspective and orthographic matrices inside the framework's
  `FlixelMatrix`, plus `FlixelBox3` (an axis-aligned box) and `FlixelFrustum` (the six planes around what a camera
  sees). Nothing allocates while you use them.
- **3D objects** (`org.flixelgdx.g3d`): `IFlixelBasic3d`, `FlixelBasic3d`, `FlixelObject3d` (position, quaternion
  rotation, scale, arcade motion, cached local and world matrices, and parent/child transforms) and
  `FlixelGroup3d`.
- **The scene and the renderer**: `FlixelScene3d`, a normal 2D object that renders its 3D children once per frame
  into its own color and depth targets and draws the result through the 2D batch; `FlixelCamera3d` (perspective or
  orthographic); `FlixelModel` (a mesh with a material); `FlixelMesh` with built-in boxes, planes and spheres;
  `FlixelMaterial` with an unlit, a lit (Lambert), a toon and a physically based (PBR) shader, a base color, up to five
  textures, and custom WGSL shaders with uniforms set by name; and `FlixelLight` (directional, point and spot, up to 8
  per scene) plus the scene's ambient color.
- **Physically based materials**: `FlixelMaterial.pbr(color)` follows glTF's metallic-roughness model (Cook-Torrance
  with GGX, height-correlated Smith visibility and Schlick Fresnel, lit in linear space) with metallic, roughness,
  emissive color and strength, and base color, metallic-roughness, normal, occlusion and emissive textures. Normal
  maps use per-vertex tangents when a mesh has them (`FlixelMesh.generateTangents()`) and screen-space derivatives
  otherwise. The ambient color lights it from every direction; environment maps are not drawn yet.
- **Shadows**: a directional or spot light casts real-time shadows with `setCastShadows(true)`. The scene draws a
  shadow map from the light every frame (2048 pixels on each side by default), softens its edges with a small filter,
  and darkens only that light's direct light, so the ambient light still fills the shade. Every model and 3D sprite
  casts and receives shadows; `setCastShadows(false)` and `setReceiveShadows(false)` opt an object out.
- **Culling**: every mesh measures the box around it once, and the scene skips meshes whose box is outside the
  camera's view before anything reaches the GPU (`scene.setFrustumCulling(false)` turns it off;
  `getDrawnCount()` and `getCulledCount()` show what it saved).
- **Transparency**: a material's alpha mode follows glTF. `OPAQUE` ignores alpha, `MASK` cuts out pixels below a
  cutoff (leaves, fences), and `BLEND` mixes with what is behind it (glass, water); blended meshes are drawn after
  the solid ones, from far to near. Custom shaders get every mode for free. Mirrored objects (a negative scale) still
  show their outside.
- **glTF 2.0 models**: `new FlixelModel().loadModel(file)` loads a `.glb` or `.gltf` file (meshes,
  materials, textures, the node tree, skins, morph targets and animations). Its materials become physically based materials with every texture of the
  file (or unlit ones with `KHR_materials_unlit`), and meshes with a normal map get the file's tangents or computed
  ones. The file is loaded once through `Flixel.assets` and shared by every model
  that shows it (`FlixelModelData`), and each part of the model is a `FlixelModelNode` you can find by name and move.
- **Model animation**: `model.animation.play("Run")` plays a clip of the file on that model alone (looping, speed,
  pause, a finished signal), and `play("Walk", 0.25f)` blends into another clip over a quarter of a second. Skinned
  meshes bend on the GPU (up to 256 joints per skin, four per vertex) and their shadows follow; morph targets (faces,
  blinks) are blended per model, eight at a time.
- **Arcade physics** (`org.flixelgdx.g3d.physics`): every `FlixelObject3d` has an axis-aligned hitbox (a model sizes
  it to its mesh), with `immovable`, `elasticity`, `mass`, allowed sides and touching flags like 2D objects.
  `FlixelPhysics3d.overlap(...)` and `collide(...)` check objects and groups against each other, with a spatial hash
  that creates no garbage, and `collide` pushes objects apart one axis at a time like the 2D framework. There is no
  world gravity: give falling objects an acceleration.
- **Raycasts and picking**: `FlixelRay` tests rays against boxes, spheres and triangles, and
  `scene.raycast(...)` and `scene.raycastScreen(x, y, hit)` find the nearest object a ray or the mouse points at,
  against hitboxes or, when asked, against a model's triangles. The result goes into a `FlixelRaycastHit` you reuse.
- **3D sprites**: `FlixelSprite3d` shows a frame of a 2D sprite sheet or atlas in the 3D world, with the framework's
  own frames and `FlixelAnimationController`. It is sized from the frame in pixels per meter, stands on its anchor
  (the bottom center by default), and can face the camera (`SPHERICAL`), turn around the up axis only like the
  enemies of classic shooters (`CYLINDRICAL`, the default), or keep its own rotation (`NONE`). It cuts out
  transparent pixels by default, and can be blended, tinted, flipped and lit.
- **Instancing**: `FlixelInstancedModel` draws many copies of one mesh (or of a whole glTF file's static meshes) with
  one material in one draw command per mesh, each copy with its own position, rotation, scale and tint, and
  `FlixelSpriteBatch3d` does the same for billboards cut from one sprite sheet, each with its own frame. Only the
  copies that changed are sent to the GPU again, and both cast shadows.
- **Retro looks**: `scene.setResolution(320, 180)` renders the 3D world with a fixed number of big, sharp pixels, and
  `setLinearFog(...)` and `setExponentialFog(...)` fade the distance into a fog color, in the built-in shaders and in
  custom ones through `flixel3d_apply_fog(...)`. `scene.setRetro(true)` adds the rest of an early 3D console in one
  call: vertices snapped to the pixel grid, textures mapped without perspective correction, 15-bit color with ordered
  dithering, and unsmoothed textures, each still its own setting.
- **Toon shading and outlines**: `FlixelMaterial.toon(color)` lights a surface in a few flat bands (3 by default),
  with an optional rim of light along the silhouette, and works with lights, fog, textures and every alpha mode.
  Materials and models can draw a solid outline in meters or in pixels (the inverted hull method: the mesh is drawn a
  second time, pushed out along its normals, with front faces culled).

```java
public class PlayState extends FlixelState {

  @Override
  public void create() {
    FlixelScene3d scene = new FlixelScene3d(); // Fills the game, like a full-screen sprite.
    scene.setBackgroundColor(FlixelColor.NAVY);
    scene.getCamera().setPosition(0f, 2f, 5f).lookAt(0f, 0f, 0f);

    FlixelModel crate = new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.ORANGE));
    crate.setAngularVelocity(0f, 45f, 0f); // Spins around its up axis.
    scene.add(crate);
    scene.add(new FlixelModel(FlixelMesh.plane(10f, 10f), FlixelMaterial.lit(FlixelColor.GRAY), 0f, -0.5f, 0f));

    // A see-through pane of blue glass in front of the crate.
    FlixelMaterial glass = FlixelMaterial.lit(FlixelColor.BLUE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    glass.getColor().setAlpha(0.4f);
    scene.add(new FlixelModel(FlixelMesh.box(1.5f, 1f, 0.05f), glass, 0f, 0f, 1f));

    // A glTF model exported from Blender or any other 3D tool.
    FlixelModel duck = new FlixelModel().loadModel(Flixel.files.internal("models/duck.glb"));
    scene.add(duck.setPosition(2f, -0.5f, 0f));

    // An animated character: its clip plays every update.
    FlixelModel fox = new FlixelModel().loadModel(Flixel.files.internal("models/fox.glb"));
    fox.animation.play("Run");
    scene.add(fox.setScale(0.02f).setPosition(-2f, -0.5f, 0f));

    add(scene); // The 3D world is now part of the 2D state.
  }
}
```

A ball that falls onto a floor and bounces, and picking objects with the mouse:

```java
public class BounceState extends FlixelState {

  private final FlixelRaycastHit hit = new FlixelRaycastHit(); // Reused, so picking creates no garbage.
  private FlixelScene3d scene;
  private FlixelModel ball;
  private FlixelModel floor;

  @Override
  public void create() {
    scene = new FlixelScene3d();
    scene.getCamera().setPosition(0f, 3f, 8f).lookAt(0f, 1f, 0f);

    floor = new FlixelModel(FlixelMesh.box(10f, 1f, 10f), FlixelMaterial.lit(FlixelColor.GRAY), 0f, -0.5f, 0f)
        .setImmovable(true); // Its hitbox comes from its mesh.
    ball = new FlixelModel(FlixelMesh.sphere(0.5f), FlixelMaterial.lit(FlixelColor.RED), 0f, 4f, 0f)
        .setElasticity(0.7f); // Bounces back with 70% of its speed.
    ball.setAcceleration(0f, -9.81f, 0f); // Gravity is just an acceleration, like in 2D.
    scene.add(floor);
    scene.add(ball);
    add(scene);
  }

  @Override
  public void update(float elapsed) {
    super.update(elapsed); // Moves the ball first.
    FlixelPhysics3d.collide(ball, floor); // Then stops it at the floor and bounces it.
    if (ball.justTouched(FlixelDirectionFlags3d.FLOOR)) {
      // Play a bounce sound.
    }
    if (Flixel.mouse.justPressed(FlixelMouseButton.LEFT)
        && scene.raycastScreen(Flixel.mouse.getWorldX(), Flixel.mouse.getWorldY(), null, true, hit)
        && hit.getObject() == ball) {
      ball.setVelocityY(6f); // Clicking the ball kicks it up. The hit is precise: the sphere, not its box.
    }
  }
}
```

An animated pixel-art character standing on a 3D floor, in a foggy, low-resolution world:

```java
public class ForestState extends FlixelState {

  @Override
  public void create() {
    FlixelScene3d scene = new FlixelScene3d();
    scene.setResolution(320, 180);                     // Chunky pixels, like an early 3D console.
    scene.setLinearFog(4f, 20f).setFogColor(FlixelColor.GRAY);
    scene.setBackgroundColor(FlixelColor.GRAY);        // The sky matches the fog.
    scene.getCamera().setPosition(0f, 1.5f, 4f).lookAt(0f, 0.5f, 0f);
    scene.add(new FlixelModel(FlixelMesh.plane(40f, 40f), FlixelMaterial.unlit(FlixelColor.GREEN)));

    FlixelSprite3d hero = new FlixelSprite3d(0f, 0f, 0f);
    hero.loadGraphic(Flixel.files.internal("images/hero.png"), 32, 32).setPixelsPerUnit(32f); // 1 meter tall.
    hero.animation.add("walk", new int[] {0, 1, 2, 3}, 8, true);
    hero.animation.play("walk");
    scene.add(hero); // Its feet are on the floor, and it turns to face the camera.

    add(scene);
  }
}
```

A cartoon character with an ink outline, in a scene that looks like an early 3D console:

```java
FlixelScene3d scene = new FlixelScene3d();
scene.setRetro(true); // 240 pixels tall, snapped vertices, wobbly textures, 15-bit dithered color.

FlixelMaterial skin = FlixelMaterial.toon(FlixelColor.ORANGE)
    .setBands(3)                              // Shadow, half light and full light.
    .setRimLight(FlixelColor.WHITE, 0.5f)     // A bright edge along the silhouette.
    .setOutline(FlixelColor.BLACK, 0.02f);    // A 2 cm ink line around every mesh painted with it.
scene.add(new FlixelModel(FlixelMesh.sphere(0.5f), skin));
add(scene);
```

A shiny metal ball lit by a lamp and a flashlight:

```java
scene.add(new FlixelModel(FlixelMesh.sphere(0.5f), FlixelMaterial.pbr(FlixelColor.GRAY).setMetallic(1f).setRoughness(0.3f)));
scene.addLight(FlixelLight.point(1f, 2f, 1f).setIntensity(8f).setRange(10f));          // A bulb, full color at 1 meter.
scene.addLight(FlixelLight.spot(0f, 3f, 2f, 0f, -1f, -0.7f, 15f, 25f).setIntensity(20f)); // A cone from 15 to 25 degrees.
```

Shadows from the sun, in two lines:

```java
FlixelScene3d scene = new FlixelScene3d();
scene.getLights().first().setCastShadows(true); // The scene's own sun now casts shadows.
```

A forest of 5000 trees, drawn with one draw command per mesh of the tree file:

```java
FlixelInstancedModel forest = new FlixelInstancedModel().loadModel(Flixel.files.internal("models/tree.glb"));
forest.ensureCapacity(5000);
for (int i = 0; i < 5000; i++) {
  forest.addInstance(Flixel.random.nextFloat(-100f, 100f), 0f, Flixel.random.nextFloat(-100f, 100f),
      Flixel.random.nextFloat(0f, 360f), Flixel.random.nextFloat(0.8f, 1.2f)); // Position, turn, size.
}
scene.add(forest);
```

A field of grass tufts from one sprite sheet, each showing one of its 4 frames, all in one draw command:

```java
FlixelSpriteBatch3d grass = new FlixelSpriteBatch3d().loadGraphic(Flixel.files.internal("images/grass.png"), 16, 16);
for (int i = 0; i < 2000; i++) {
  grass.addSprite(Flixel.random.nextFloat(-20f, 20f), 0f, Flixel.random.nextFloat(-20f, 20f), i % 4);
}
scene.add(grass);
```

Use instancing for many copies of the same thing that need no logic of their own (trees, grass, rocks, crowds of
props). Use separate `FlixelModel`s and `FlixelSprite3d`s for things that animate on their own, collide, get outlined,
or are only a handful: an instanced model is culled as a whole, its blended copies are not sorted among themselves, and
its copies have no hitboxes.

If a surface shows fine stripes where it should be lit ("shadow acne"), raise the light's `setShadowBias(meters)` or
`setShadowSlopeBias(pixels)`; if shadows start a little away from the objects that cast them, lower them. A directional
light covers the camera's view up to `setShadowDistance(meters)` (30 by default): a smaller distance gives sharper
shadows. `setShadowMapSize(1024)` saves memory on small devices.

## Planned features

The work is split into a shared foundation and two tracks built on top of it.

**Foundation**

- 3D math (vectors, matrices, quaternions) that does not create garbage every frame
- Transforms, the 3D scene, and a 3D camera (done)
- Meshes and static glTF model loading (done)
- Basic materials and depth testing, frustum culling, and sorting for transparent objects (done)
- Arcade physics: velocity, drag, box overlap and collide, and raycasts (done)

**Stylized track**

- Billboard sprites (done)
- Low-resolution rendering and fog (done)
- Toon shading, outlines and a retro preset (done)

**Realistic track**

- Physically based rendering (PBR), point and spot lights (done)
- Image-based lighting (environment maps)
- Shadows (done)
- Skinned (animated) models and morph targets (done)
- Instancing (done)

Full rigid-body physics may follow later as an optional module.

---

## Project navigation

- **[Project Structure](ARCHITECTURE.md)**: How the extension fits together, and why.
- **[Compiling & Testing](COMPILING.md)**: How to build the extension and test it against a local copy of the framework.
- **[Contributing Guide](CONTRIBUTING.md)**: Coding standards and how to contribute.
- **[Code of Conduct](CODE_OF_CONDUCT.md)**: Rules set in place for a stable open source community.
- **[Project Roles](GOVERNANCE.md)**: How each role for the project operates, including project leaders and maintainers.
