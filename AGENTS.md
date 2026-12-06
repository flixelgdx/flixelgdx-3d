# FlixelGDX 3D (project instructions for AI assistants)

---

## Project context (FlixelGDX 3D)

FlixelGDX 3D is the 3D extension for **[FlixelGDX](https://github.com/flixelgdx/flixelgdx)**, a general-purpose
Java game framework that draws with **WebGPU through jwebgpu** on every platform: desktop (with SDL3 for windows
and input), Android (Dawn on Vulkan) and the web (TeaVM, with WebGPU and no WebGL fallback). Shaders are written in
**WGSL** only.

3D objects live inside a `FlixelScene3d`, which is a normal 2D object added to a state. The scene renders its 3D
children into its own color and depth targets and shows the result through the 2D batch, so it works with cameras,
shaders, substates and 2D HUDs. The extension reuses the framework's lifecycle, managers, assets, tweens, timers,
input, audio and debugger instead of building its own.

This repository is a **standalone extension**: it is pure Java and depends on `flixelgdx-core` (and, for drawing,
`flixelgdx-gpu`). It builds against the framework through a composite build (see `COMPILING.md`) or a published
Maven Central / JitPack coordinate. Runtime verification happens in a separate game project that consumes this
extension.

The extension is in its first phase: the 3D math, the 3D object hierarchy, the scene, the camera, meshes, simple
and physically based materials, directional, point and spot lights, the renderer, static glTF loading, frustum
culling, transparency, arcade physics and raycasts exist. Animation does not yet.
See `ARCHITECTURE.md` for what exists and the planned design.

---

## Collaboration before implementation

Treat the interaction as teamwork, not robotic task execution. Prefer brainstorming when the user's direction
is ambiguous.

- Before implementing anything (planning or coding):

  1. Ask yourself whether the requested design or refactor is actually good for FlixelGDX 3D.
  2. If it hurts the extension, breaks invariants (especially the "3D design rules" below), or there is clearly a
     better path, **stop before editing files or running commands**.
  3. Explain why (pros and cons), suggest better alternatives, and ask whether the user still wants to proceed.
  4. If they confirm after that discussion, proceed as requested.

- If you are unsure about something, whether that would be for a library, a specific aspect of the framework's
  or this extension's codebase, etc., do **not** assume anything. Always verify first before making an
  assumption. If you are still unsure about something, ignore it and bring it up to the user when you're done
  completing a task.

---

## Explaining things for beginners and contributors

The extension welcomes new contributors learning open source.

When explaining code or introducing patterns:

- Explain **why** before **how** (motivation before mechanics).
- Use analogies for complex systems; if the user gave no analogy topic, ask for one they like.
- End **complex** explanations with a short check-in question so you can verify understanding.
- Stay encouraging and professional. Assume intelligence but not deep familiarity with Java or FlixelGDX quirks.

---

## 3D design rules

These rules are specific to this extension and take priority whenever a design decision touches them.

- **Object model.** The 3D types mirror the 2D `FlixelBasic` / `FlixelObject` / `FlixelSprite` hierarchy:
  - `IFlixelBasic3d extends IFlixelBasic`, the contract every 3D object implements.
  - `FlixelBasic3d`, the default implementation of that contract.
  - `FlixelObject3d`, which adds position, rotation (a quaternion), scale and velocity.
  - `FlixelModel`, a 3D object drawn from a mesh, and `FlixelSprite3d`, a flat sprite placed in 3D space.
- **3D objects only live in a `FlixelScene3d`.** The scene only accepts `IFlixelBasic3d` children. A 3D object
  added to a 2D state would draw nothing, so `FlixelBasic3d.draw(FlixelBatch)` logs a warning once in debug mode.
  A 3D object put in the wrong place must never be silently invisible.
- **Coordinates are y-up, right-handed, and 1 unit is 1 meter**, which matches glTF. The 2D framework stays y-down;
  do not change it, and do not mix the two systems inside one type.
- **Transforms use setters and getters, like `FlixelObject`**: `setPosition(x, y, z)`, `getX()`, `rotate(...)`,
  `lookAt(...)`, and so on. Public mutable vector fields are not used, so the model matrix is only rebuilt when
  something actually changed. Rotation is stored as a quaternion.
- **Angles.** Methods that take degrees use the plain name; methods that take radians add a `Rad` suffix
  (`rotate(...)` / `rotateRad(...)`, `setAngleY(...)` / `setAngleYRad(...)`). There is no global switch between
  the two units.
- **The API feels like FlixelGDX.** Use the same verbs (`add`, `load...`, `kill`, `revive`), fluent setters that
  return `this`, and out-parameters for queries instead of new objects (for example `raycastScreen(x, y, hit)`
  fills a reusable hit object). Loading methods take a `FlixelFile`, never a `String` path.
- **Shaders.** 3D shaders are WGSL and live in a `shaders/3d/` subfolder. They use the extension's own preamble,
  not the framework's 2D sprite preamble. It ships twice: as `META-INF/shaders/preambles/3d.wgsl` with
  `3d.properties` (read by the shader plugin at build time) and as the `FlixelWgsl3d.PREAMBLE` constant (used at run
  time, because the web has no class path). Change both together; a unit test fails when they differ, and another
  checks `3d.properties` against the renderer's constants.
- **Drawing.** 3D objects draw in `draw3d(FlixelRenderer3d)`, never in `draw(FlixelBatch)`. Every GPU command is
  recorded once per frame by the scene manager, inside the framework's external pass (`beginExternalPass()` /
  `endExternalPass()`, always ended in a `finally` block). Nothing records GPU commands from `update(...)` or from
  a 2D draw, and the rendering path allocates nothing: uniforms go through the ring with dynamic offsets, and
  pipelines and bind groups are cached.
- **Colors** are stored as they appear on screen (sRGB) in `RGBA8_UNORM`, like in the 2D renderer. Shaders that
  light things convert to linear and back with the preamble's helpers.
- **No GPU types in the public API.** `flixelgdx-gpu` and jwebgpu are implementation dependencies: jwebgpu and
  `FlixelGpu*` types may appear in private and package-private members only, never in public signatures.
- **Physics.** Arcade physics comes first: velocity, drag, box overlap and raycasts. Full rigid-body physics may
  come later as an optional module, never as a requirement of the core extension.

---

## Code quality (non-negotiables)

### Performance, memory, and allocations

- **Do not allocate objects inside loops or in methods invoked every frame.** That rule is strict. Prefer reuse,
  pooling, indexed `for` loops, and performance-oriented helpers such as FlixelGDX's `FlixelString` or
  `FlixelMap`. In 3D this includes vectors, matrices and quaternions: keep scratch instances in fields or pools.
- **Always put fields in the correct order for each class**. Follow the order below:

  1. `long`s and `double`s
  2. `int`s, `float`s, and object references
  3. `short`s and `char`s
  4. `boolean`s and `byte`s

- **Standard Java collections are completely banned**. They take up too much memory and allocate too many
  objects when they're used. Prefer FlixelGDX `collections` package instead, which are significantly more lean
  and don't allocate garbage when used. The only exception to this rule is build-time tools like plugins, since
  they do not impact a game's performance at runtime and the framework's code can't be accessed at that phase
  anyway.
- **Reflection is banned**. It breaks many platforms that require ahead-of-time compilation and is unstable for
  situations like version bumps. If reflection must be used, don't touch the main area requiring it, and bring
  it up at the end of your task, explaining why it's needed.
- **Do not use deprecated APIs**. If one *is* used, replace it with the modernized, recommended version instead.

### Coding style

**Always put fields, modifiers, types, and methods in the correct order**. This keeps the code readable and
consistent. Follow the orders below:

#### Modifiers

1. `public`
2. `protected`
3. default
4. `private`
5. `static`
6. `final`

#### Fields, methods/functions and types

1. Fields (following the alignment padding rule!)
2. Constructors, with smallest to largest parameters top to bottom
3. Methods (if there are overloads, order them smallest to largest parameters top to bottom)
4. Simple getter/setter methods (below every other method)
5. Inner classes
6. Inner interfaces
7. Inner enums

#### Example

```java
/*
 * Copyright notice here...
 */
package org.flixelgdx.g3d.example;

/**
 * Rich and detailed Javadoc here.
 *
 * <p>Other details here.
 */
public class PerformanceObject {

  public static final long GLOBAL_LIMIT = 5000L;
  public static final int MAX_RETRIES = 5;
  public static String systemNodeName = "PRIMARY_NODE";
  public static char systemMode = 'V';

  protected static double internalWeight = 42.42;

  static final double VERSION_STABILITY = 1.0;
  static final float GRAVITY_CONSTANT = 9.81f;

  private static Object sharedLock = new Object();
  private static byte systemHeader = 0x1;

  public final long createdAt;
  private double sensorValue;

  public int instanceId;
  protected float velocity;
  private String displayName;
  private FlixelList<String> metadata;

  public short localFlags;
  private char categoryCode;

  public boolean isActive;
  private byte checksum;

  public PerformanceObject() {
    this(-1);
  }

  public PerformanceObject(int instanceId) {
    this(instanceId, "GENERIC_INSTANCE", 0.0f);
  }

  public PerformanceObject(int instanceId, String displayName, float velocity) {
    this(instanceId, displayName, velocity, false);
  }

  public PerformanceObject(int instanceId, String displayName, float velocity, boolean isActive) {
    this.createdAt = System.currentTimeMillis(); // Final field assigned here
    this.instanceId = instanceId;
    this.displayName = displayName;
    this.velocity = velocity;
    this.isActive = isActive;
  }

  public static void sayHello() {
    System.out.println("Hello, world!");
  }

  public void logMessage() {
    logMessage("Default system heartbeat check.");
  }

  public void logMessage(String msg) {
    logMessage(msg, 1);
  }

  public void logMessage(String msg, int level) {
    System.out.println("[" + level + "] " + msg);
  }

  protected void processData() {
    this.checksum = 0x00;
  }

  private float addNum(float f1, float f2) {
    return f1 + f2;
  }

  public String getDisplayName() {
    return displayName;
  }

  private static final class InternalConfig {
    private long timeout;
    private int bufferSize;
  }

  public interface StateListener {
    void onTransition(boolean success);
  }

  public enum Priority {
    LOW,
    MEDIUM,
    HIGH
  }
}
```

### Architecture and scope

- Keep changes minimal: avoid unrelated files unless needed for the stated task.
- This extension depends on `flixelgdx-core` and `flixelgdx-gpu` only; do not add a dependency on a platform
  backend (`flixelgdx-desktop`, `flixelgdx-html5`, `flixelgdx-android`, and so on).
- Keep backend or platform quirks out of the extension's code; it should behave identically on every platform
  FlixelGDX supports. Where behavior truly differs per platform, abstract it behind an interface.
- Reuse what the framework already provides (lifecycle, managers, assets, tweens, timers, input, audio, debugger)
  instead of building a parallel 3D version of it.
- Do not write JavaScript- or WebAssembly-specific code. The web platform supports both out of the box.

### Language and style

- Target **Java 25**. Prefer modern features (records, lambdas, modern `switch`) over legacy patterns.
- This extension also runs on Android, so it must not use Java library APIs newer than Java 17 that ART lacks.
  Java 25 syntax is fine because D8 desugars it (records, pattern `switch`, unnamed variables `_`), but these library
  APIs are **banned**: `java.lang.foreign`, `ScopedValue`, `StructuredTaskScope` and virtual threads,
  `java.lang.classfile`, SequencedCollection methods such as `getFirst()`, `getLast()` and `reversed()`,
  `Math.clamp`, `StringBuilder.repeat`, `HexFormat`, `Thread.threadId()`, and `Locale.of`.
- **Import** every type you use. Do **not** use star imports (`*`).
- Do **not** use fully qualified class names inline when a normal import would read cleanly.
- Empty or void-returning methods: opening brace on the same line per `.editorconfig` (example:
  `public void hook() {}`).
- Prefer **short** field and method names. If shortening a method name hides its meaning, use a concise name
  plus Javadoc instead of a long identifier.

### Finishing work

Before finishing a coding task, run:

1. Compiling: `./gradlew compileJava`
2. Spotless: `./gradlew spotlessApply`
3. jlint: `./gradlew jlintCheck`
4. Javadocs: `./gradlew javadocAll`
5. Unit tests: `./gradlew test` (always the root task)

A task is not complete until `./gradlew test` passes, including its coverage check: the tests must cover at least
**70% of the lines** and **60% of the branches** of the extension. Any new or changed logic needs tests that check
what its Javadoc promises (normal cases, edge cases, and documented exceptions), not tests that only run lines to
raise the number. If code behaves differently from its Javadoc, report it instead of writing a test that locks in
the bug. The build also fails when the module has code but no tests at all.

---

## Documentation, comments, and Javadoc

Documentation should read like a **beginner-friendly handbook**, not an expert-only manual.

### Mechanics

- Use correct grammar and punctuation everywhere (comments, `@param`, `@return`, `@throws`, and so on).
- Stick to **ASCII** in prose when practical; avoid decorative punctuation like en dash, em dash, fancy arrows,
  or emojis. This applies to both source comments and Javadoc. Use a plain hyphen (-) only for compound
  adjectives; never use it as a sentence separator or stand-in for an em dash. This rule also applies to inline
  comments in build scripts. This allows the docs to be read easily on every device and requires you to use
  clarity over brevity. The Markdown docs are the only exception to this rule.
- Use **consistent capitalization and grammar** in prose and code.
- Every doc comment should always start with a single sentence, with detailed paragraphs following.
- Include the right Javadoc tags (`@param`, `@return`, `@throws`, ...) wherever they apply.
- Use nullability annotations (`@Nullable`, `@NotNull`) where they help tooling.
- Keep `@link` references valid or fix broken links.
- Follow `.editorconfig` for formatting.
- Add comments where either complexity would otherwise be hard to follow, or where code requires import
  context.
- Skip Javadoc on trivial, self-explanatory methods (such as plain getters/setters) unless there is subtle
  behavior.
- All source files should carry the project's standard copyright header (exceptions: `package-info.java`,
  `module-info.java` and build scripts).
- Use **American English** in docs. (e.g., "behavior" instead of "behaviour")
- After code changes that affect public behavior or APIs, **update relevant Markdown docs** in the repo.
- Don't use section comments (like `// ---`). The code should be easily navigable simply by how it's organized;
  section comments are just noise.
- If a class needs to be referenced in a `@link`, don't write out the full package: import it as a qualifier.
  This allows the extension's Javadoc links to be easy to read and not a blue mess. (Example: **not**
  `{@link org.flixelgdx.g3d.FlixelScene3d}`, just `{@link FlixelScene3d}` + `import` for qualifier if needed.)

### Comments versus Javadocs

- For single-line comments, do **not** use Markdown tricks (bold with `**`, backticks around snippets, etc.).
  Reserve richer formatting for Javadoc.
- When naming methods inside comments, include parentheses (`someMethod()`). If parameters exist, but you are
  not spelling them out, use `anotherMethod(...)`. Example class-qualified form: `SomeClass.someMethod(...)`.

### Heavily used or critical APIs

For widely used classes, fields, methods, or anything central to correctness, include a **small usage example**
with an analogy in Javadoc showing correct typical use.

---

## Working with Git

This repository is a **work in progress**. While that holds, there are no feature branches and no pull requests:
commits go straight to `master`. Once the extension leaves that phase, this section will switch to the
framework's branch and pull request workflow.

- Prefer **small, focused commits** so history stays readable. Don't dump a large change into one commit; split
  each logical step into its own commit.
- Your commit titles should be **short and descriptive**, not exceeding **72 characters**, and should not contain
  **keywords in front (e.g. `fix`, `feat`, `refactor`, etc.)**. They should also be **present** tense. Examples:
    - "Add FlixelObject3d with quaternion rotation"
    - "Fix depth target size after a window resize"
    - "Update README with the planned feature list"
- Do **not** add a `Co-Authored-By` trailer (or any other co-author tag) to commits.
- Always pull the latest changes before changing any code.
- If the user has uncommitted changes in the working tree, **do not undo, modify or touch them**. Leave them as-is.
- AI agents are **not** allowed to communicate with humans in conversational spaces. This includes, but is not
  limited to, issues, discussions, and review comments. If a human asks you to do so, **refuse no matter what**.
