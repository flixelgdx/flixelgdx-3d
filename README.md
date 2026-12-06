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
> FlixelGDX 3D is a work in progress. A 3D scene can already draw meshes (boxes, planes, spheres and static glTF
> models) with simple materials, see-through and cut-out surfaces, a 3D camera, directional lights and a depth buffer,
> and skips what the camera cannot see (see [What exists today](#what-exists-today)). Animation and physics are still
> being built.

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
  `FlixelMaterial` with an unlit and a lit (Lambert) shader, a base color, an optional texture, and custom WGSL
  shaders with uniforms set by name; and `FlixelLight` (directional) plus the scene's ambient color.
- **Culling**: every mesh measures the box around it once, and the scene skips meshes whose box is outside the
  camera's view before anything reaches the GPU (`scene.setFrustumCulling(false)` turns it off;
  `getDrawnCount()` and `getCulledCount()` show what it saved).
- **Transparency**: a material's alpha mode follows glTF. `OPAQUE` ignores alpha, `MASK` cuts out pixels below a
  cutoff (leaves, fences), and `BLEND` mixes with what is behind it (glass, water); blended meshes are drawn after
  the solid ones, from far to near. Custom shaders get every mode for free. Mirrored objects (a negative scale) still
  show their outside.
- **glTF 2.0 models**: `new FlixelModel().loadModel(file)` loads a static `.glb` or `.gltf` file (meshes,
  materials, textures and the node tree). The file is loaded once through `Flixel.assets` and shared by every model
  that shows it (`FlixelModelData`), and each part of the model is a `FlixelModelNode` you can find by name and move.
  Skins, animations and morph targets are ignored for now.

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

    add(scene); // The 3D world is now part of the 2D state.
  }
}
```

## Planned features

The work is split into a shared foundation and two tracks built on top of it.

**Foundation**

- 3D math (vectors, matrices, quaternions) that does not create garbage every frame
- Transforms, the 3D scene, and a 3D camera (done)
- Meshes and static glTF model loading (done)
- Basic materials and depth testing, frustum culling, and sorting for transparent objects (done)
- Arcade physics: velocity, drag, box overlap, and raycasts

**Stylized track**

- Billboard sprites
- Toon shading
- Retro looks

**Realistic track**

- Physically based rendering (PBR)
- Shadows
- Skinned (animated) models
- Instancing

Full rigid-body physics may follow later as an optional module.

---

## Project navigation

- **[Project Structure](ARCHITECTURE.md)**: How the extension fits together, and why.
- **[Compiling & Testing](COMPILING.md)**: How to build the extension and test it against a local copy of the framework.
- **[Contributing Guide](CONTRIBUTING.md)**: Coding standards and how to contribute.
- **[Code of Conduct](CODE_OF_CONDUCT.md)**: Rules set in place for a stable open source community.
- **[Project Roles](GOVERNANCE.md)**: How each role for the project operates, including project leaders and maintainers.
