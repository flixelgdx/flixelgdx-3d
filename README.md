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
> FlixelGDX 3D is a work in progress and **nothing can be drawn yet**. The 3D math and the 3D object hierarchy
> exist (see [What exists today](#what-exists-today)); the scene, the renderer and everything else below are still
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
  `FlixelMatrix`. Nothing allocates while you use them.
- **3D objects** (`org.flixelgdx.g3d`): `IFlixelBasic3d`, `FlixelBasic3d`, `FlixelObject3d` (position, quaternion
  rotation, scale, arcade motion, cached local and world matrices, and parent/child transforms) and
  `FlixelGroup3d`.

```java
FlixelObject3d crate = new FlixelObject3d(0f, 0f, -5f)
    .setScale(2f)
    .setAngleY(45f)
    .setVelocity(0f, 0f, 1f);
```

## Planned features

The work is split into a shared foundation and two tracks built on top of it.

**Foundation**

- 3D math (vectors, matrices, quaternions) that does not create garbage every frame
- Transforms, the 3D scene, and a 3D camera
- Meshes and glTF model loading
- Basic materials, depth testing, and culling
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

- **[Project Structure](ARCHITECTURE.md)**: How the extension is planned to fit together, and why.
- **[Compiling & Testing](COMPILING.md)**: How to build the extension and test it against a local copy of the framework.
- **[Contributing Guide](CONTRIBUTING.md)**: Coding standards and how to contribute.
- **[Code of Conduct](CODE_OF_CONDUCT.md)**: Rules set in place for a stable open source community.
- **[Project Roles](GOVERNANCE.md)**: How each role for the project operates, including project leaders and maintainers.
