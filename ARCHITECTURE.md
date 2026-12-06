# Project Structure

FlixelGDX 3D is the 3D extension for [FlixelGDX](https://github.com/flixelgdx/flixelgdx). This page explains how
it is put together and why.

> [!NOTE]
> The extension is in its first phase. The 3D math and the 3D object hierarchy exist (see
> [What exists today](#what-exists-today)); nothing can be drawn yet. Everything else under [The plan](#the-plan) is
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

Every method changes an object in place or writes into an `out` parameter, so nothing allocates per frame. Methods
that take degrees use the plain name; methods that take radians add a `Rad` suffix.

### 3D objects (`org.flixelgdx.g3d`)

- **`IFlixelBasic3d`**: extends `IFlixelBasic` and marks a type as a 3D object. It adds no methods yet; the 3D draw
  call comes with the renderer.
- **`FlixelBasic3d`**: lifecycle flags, kill and revive, and destroy, like `FlixelBasic`. Its `draw(FlixelBatch)`
  logs one warning per class in debug mode (`Flixel.isDebugMode()`), because reaching it means the object was added
  to a 2D state or group.
- **`FlixelObject3d`**: position, quaternion rotation, scale, and `FlixelObject`-style arcade motion (velocity,
  acceleration, drag, maximum velocity, and angular versions in degrees per second). It keeps a local and a world
  matrix with dirty flags, so they are only rebuilt after a change. `addChild(...)` links transforms: a child's world
  matrix is its parent's world matrix times its own local matrix, and moving a parent marks all of its descendants
  dirty without allocating. Parenting does not update or draw the child; it still belongs in a scene or group.
- **`FlixelGroup3d`**: a group of `IFlixelBasic3d` members that is itself a 3D object. It stores its members in the
  framework's `FlixelGroup`, so it behaves like a 2D group (add, remove, recycle, max size).

## The plan

### A 3D scene is a 2D object

Think of a `FlixelScene3d` as a TV screen hanging on the wall of a 2D room. The 3D world plays inside the TV, and
the room does not care what is on screen: it can move the TV, cover part of it with a sticky note (a 2D HUD), or
look at it through a different camera.

In code, that means:

1. `FlixelScene3d` is a normal 2D object that is added to a state like a sprite.
2. Each frame it renders its 3D children into its own color target and depth target.
3. It then draws the color target through the 2D batch, like a sprite drawing its texture.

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
|                  | `FlixelSprite3d`    | A flat sprite placed in 3D space.                        |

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
normals, and so on) than a 2D sprite vertex. The preamble is planned to ship at `META-INF/shaders/preambles/3d.wgsl`.

### Physics

Physics starts with **arcade physics**, the same idea as the framework's 2D physics: velocity, drag, box overlap and
raycasts. Queries fill reusable result objects (for example `raycastScreen(x, y, hit)`), so they create no garbage.
Full rigid-body physics may come later as an optional module.

### Planned phases

1. **Foundation**: 3D math, transforms, the scene, the camera, meshes, glTF loading, basic materials, depth,
   culling, and arcade physics.
2. **Stylized track**: billboard sprites, toon shading, and retro looks.
3. **Realistic track**: PBR, shadows, skinning, and instancing.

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
- **`jlint.yml`**: The code quality rules, following the framework's conventions. `jlint-baseline.yml` holds accepted
  findings and starts empty.

`./gradlew test` runs the unit tests and then checks with [JaCoCo](https://www.jacoco.org/jacoco/) that they cover
at least 70% of the lines and 60% of the branches. The build also fails when the module has code but no tests (the
`requireTests` task). The tests are headless: they need no GPU and no window.

## GitHub integration

[`.github/`](.github) holds the CI workflow (formatting, jlint, Javadoc, tests, and build on every push), the
publish workflow (runs when a `v*` tag is pushed), and the release note categories.
