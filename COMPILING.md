# Compiling & Testing

FlixelGDX 3D is a library extension, not a standalone game, so it cannot be run by itself. It also is not fully
self-contained: it depends on the FlixelGDX framework (`org.flixelgdx:flixelgdx-core` and
`org.flixelgdx:flixelgdx-gpu`). Testing your changes therefore has two parts: getting the extension to build
against the framework, and then consuming your local extension from a separate test game.

This guide focuses on what is specific to this repository. For the full environment setup (installing JDK 25
with Eclipse Temurin, Git, IDE configuration, and platform troubleshooting), follow the framework's guide,
which applies here unchanged:
**[flixelgdx/flixelgdx -> COMPILING.md](https://github.com/flixelgdx/flixelgdx/blob/master/COMPILING.md)**.

---

## Table of contents

1. [Prerequisites](#prerequisites)
2. [Getting the source](#getting-the-source)
3. [How this extension depends on the framework](#how-this-extension-depends-on-the-framework)
4. [Building the extension](#building-the-extension)
5. [Testing the extension in a game (composite build)](#testing-the-extension-in-a-game-composite-build)
6. [Troubleshooting](#troubleshooting)

---

## Prerequisites

- **Java (JDK 25, Eclipse Temurin).** The build uses the Gradle wrapper and a Java 25 toolchain. Install
  Temurin 25 as described in the framework's
  [COMPILING.md](https://github.com/flixelgdx/flixelgdx/blob/master/COMPILING.md).
- **Git**, to clone this repository and, optionally, the framework.

Verify Java after installing:

```bash
java -version   # should report 25 and mention OpenJDK / Temurin
```

If another JDK is your default, point `JAVA_HOME` at JDK 25 for the build, for example:

```bash
JAVA_HOME=/path/to/jdk-25 ./gradlew build
```

---

## Getting the source

```bash
git clone https://github.com/flixelgdx/flixelgdx-3d.git
cd flixelgdx-3d
```

---

## How this extension depends on the framework

The `flixelgdx-3d` module declares the framework as an ordinary external dependency, pinned to the `flixelgdx`
version in [`gradle/libs.versions.toml`](gradle/libs.versions.toml):

```
flixelgdx-3d -> org.flixelgdx:flixelgdx-core   (api)
flixelgdx-3d -> org.flixelgdx:flixelgdx-gpu    (implementation)
```

Gradle resolves those coordinates from the repositories declared in
[`settings.gradle.kts`](settings.gradle.kts):

- **Maven Central** - the normal case once a framework release is published.
- **Sonatype OSS** (release and snapshot repositories) - for framework builds published ahead of a Maven
  Central sync.
- **JitPack** - a framework build from a GitHub branch or commit, referenced by its JitPack coordinates.

### Building against a local framework checkout automatically

[`settings.gradle.kts`](settings.gradle.kts) checks whether `../flixelgdx` exists next to this repository and, if
it does, includes it as a composite build automatically:

```kotlin
if (file("../flixelgdx").isDirectory) {
  includeBuild("../flixelgdx")
}
```

This substitutes the framework artifacts (`flixelgdx-core` and `flixelgdx-gpu`) with your local `../flixelgdx`
checkout by module coordinates, so the `flixelgdx` version number in the catalog does not need to match while the
sibling checkout is present. Any framework change is picked up on the next build with no republishing. Clone the
framework next to this repository to opt in:

```bash
cd ..
git clone https://github.com/flixelgdx/flixelgdx.git
cd flixelgdx-3d
```

### Building against a framework checkout somewhere else

When the framework lives somewhere other than `../flixelgdx` (for example a second worktree on another branch),
point the build at it. The first of these that is set wins, and each one replaces the `../flixelgdx` check:

1. The `flixelgdx.dir` Gradle property, for one build:
   ```bash
   ./gradlew build -Pflixelgdx.dir=/path/to/flixelgdx
   ```
2. `flixelgdx.dir` in a `local.properties` file at the root of this repository, for every build on your machine
   (the file is ignored by Git):
   ```properties
   flixelgdx.dir=/path/to/flixelgdx
   ```
3. The `FLIXELGDX_DIR` environment variable:
   ```bash
   FLIXELGDX_DIR=/path/to/flixelgdx ./gradlew build
   ```

A relative path is resolved against this repository's root. The build stops with an error when the path is not a
FlixelGDX checkout, instead of silently falling back to a published version.

Remove or rename the `../flixelgdx` directory (and leave the settings above unset) to go back to resolving the
framework from a repository.

> [!TIP]
> The build keeps Gradle's console output quiet. Add `--console=plain` (or `-i` for much more detail) to see which
> tasks run.

---

## Building the extension

Build the module:

```bash
./gradlew assemble
```

Run the same checks CI runs on every push:

```bash
./gradlew spotlessCheck   # formatting
./gradlew jlintCheck      # code quality and Javadoc completeness (rules in jlint.yml)
./gradlew javadocAll      # Javadoc with doclint on the published module
./gradlew test            # unit tests, then the coverage check
```

Apply formatting fixes automatically before committing:

```bash
./gradlew spotlessApply
```

### Tests and coverage

Unit tests go in `flixelgdx-3d/src/test/java`, in the same package as the class they cover, and use JUnit 5.
`./gradlew test` runs them, then measures with [JaCoCo](https://www.jacoco.org/jacoco/) which lines they ran, and
fails when they cover less than **70% of the lines** or **60% of the branches**. A run narrowed with `--tests` skips
the coverage check, since it only runs part of the suite. The report is written to
`flixelgdx-3d/build/reports/jacoco/test/html/index.html`.

### Optional tests with glTF sample models

`FlixelGltfSampleModelsTest` loads real models from a `test-models/` folder at the root of this repository: Box,
BoxTextured, Duck, CesiumMan, and every `.gltf` and `.glb` file it finds there (the set used so far is Box,
BoxTextured, Duck, OrientationTest, TextureCoordinateTest, AlphaBlendModeTest, MetalRoughSpheres, DamagedHelmet,
CesiumMan, Fox, AnimatedMorphCube and Sponza). `FlixelSkinGpuTest` also plays CesiumMan, every clip of Fox and
AnimatedMorphCube on Dawn's null backend. The models come from the KhronosGroup
[glTF-Sample-Assets](https://github.com/KhronosGroup/glTF-Sample-Assets) repository: copy the folders you want from
its `Models` folder into `test-models/`, keeping their layout (for example `test-models/Box/glTF-Binary/Box.glb`).
Each model has its own license in that repository. The folder is ignored by Git and must never be committed; when it
is missing (as on CI), these tests skip themselves.

While the module only holds `package-info.java` files, there is nothing to test or document, so the tests, the
coverage check and Javadoc are skipped. As soon as the first class is added, the build fails until that code has
tests (the `requireTests` task) and those tests meet the coverage floor.

---

## Testing the extension in a game (composite build)

To actually see the extension work, you consume your local extension from a test game. There are two ways to
point it at your local extension.

### Method 1: Composite build (recommended)

A **Gradle composite build** makes the test game compile directly against your extension source, so every
change is picked up on the next build with no republishing.

1. Open your test game project.
2. In the game's **`settings.gradle`** (or `settings.gradle.kts`), include the extension build below the
   `rootProject.name` line:
   ```gradle
   includeBuild '/path/to/flixelgdx-3d'
   ```
   - **Windows**: use forward slashes, e.g. `C:/Users/You/flixelgdx-3d`.
   - **macOS/Linux**: e.g. `/home/you/projects/flixelgdx-3d`.
   - If you are also changing the framework, also include it: `includeBuild '/path/to/flixelgdx'`. If your
     `flixelgdx-3d` checkout has a sibling `../flixelgdx` directory, its own composite build already picks that
     up (see above), so you usually only need to add the one `includeBuild` line here.
3. Declare the dependency normally in the matching module; the composite build substitutes it with your local
   project automatically:
   ```gradle
   implementation 'org.flixelgdx:flixelgdx-3d:<version>'
   ```
4. Refresh Gradle and run the game.

> [!NOTE]
> The version string in the dependency does not have to match while a composite build is active; Gradle
> substitutes by module coordinates (group and name), so your local extension is used regardless of the number
> you write.

### Method 2: `mavenLocal()`

If you prefer not to use a composite build:

1. Publish the extension to your local Maven repository:
   ```bash
   ./gradlew publishToMavenLocal
   ```
2. In the test game's root `build.gradle`, add `mavenLocal()` to `repositories` before `mavenCentral()`.

Re-run `publishToMavenLocal` each time you change the extension and want the game to pick it up. Use Method 1
to avoid that.

---

## Troubleshooting

### `Could not find org.flixelgdx:flixelgdx-core` (or `flixelgdx-gpu`)

- **Cause**: the framework version this extension targets (`flixelgdx` in
  [`gradle/libs.versions.toml`](gradle/libs.versions.toml)) is not available in any of the repositories
  configured in [`settings.gradle.kts`](settings.gradle.kts), and no sibling `../flixelgdx` checkout is present.
- **Fix**: clone the framework next to this repository (`../flixelgdx`), as described in
  [Building against a local framework checkout automatically](#building-against-a-local-framework-checkout-automatically),
  or point `flixelgdx.dir` at a checkout elsewhere
  ([Building against a framework checkout somewhere else](#building-against-a-framework-checkout-somewhere-else)),
  so the framework builds from source instead of being resolved from a repository.

### Spotless failures

- **Fix**: run `./gradlew spotlessApply` and commit the reformatted files.

### jlint failures

- **Fix**: read the reported rule name and location in the console output. Most failures are missing Javadoc, a
  banned standard Java collection, or a fully-qualified `@link`; see [jlint.yml](jlint.yml) for the full rules.
  `./gradlew jlintFix` applies the safe automatic fixes.

For anything not covered here, the framework's
[COMPILING.md](https://github.com/flixelgdx/flixelgdx/blob/master/COMPILING.md#troubleshooting) troubleshooting
section applies to this repository as well.
