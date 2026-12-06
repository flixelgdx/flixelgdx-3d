/*
 * MIT License
 *
 * Copyright (c) 2026 stringdotjar
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package org.flixelgdx.g3d;

import org.flixelgdx.Flixel;
import org.flixelgdx.FlixelCamera;
import org.flixelgdx.FlixelObject;
import org.flixelgdx.FlixelSprite;
import org.flixelgdx.backend.gpu.FlixelGpuRenderTarget;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.g3d.physics.FlixelPhysics3d;
import org.flixelgdx.g3d.physics.FlixelRaycastHit;
import org.flixelgdx.graphics.FlixelBatch;
import org.flixelgdx.graphics.FlixelFrame;
import org.flixelgdx.graphics.FlixelRenderTarget;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuTexture;
import io.github.stringdotjar.jwebgpu.GpuTextureView;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * A window into a 3D world that you add to a normal FlixelGDX state, like a sprite.
 *
 * <p>Think of a TV hanging on the wall of a 2D room. The 3D world plays inside the TV, and the room does not care
 * what is on screen: it can move the TV, tint it, cover part of it with a sticky note (a 2D HUD drawn after it), or
 * look at it through any 2D camera. The scene holds the 3D world (its children, a {@link FlixelCamera3d}, lights and
 * an ambient color) and is itself a {@link FlixelObject} in the 2D world, with a position and a size in pixels. By
 * default it fills the whole game.
 *
 * <pre>{@code
 * public class PlayState extends FlixelState {
 *
 *   private FlixelModel crate;
 *
 *   @Override
 *   public void create() {
 *     FlixelScene3d scene = new FlixelScene3d(); // Fills the game.
 *     scene.setBackgroundColor(FlixelColor.NAVY);
 *     scene.getCamera().setPosition(0f, 2f, 5f).lookAt(0f, 0f, 0f);
 *
 *     crate = new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.ORANGE));
 *     crate.setAngularVelocity(0f, 45f, 0f); // Spins a full turn every 8 seconds.
 *     scene.add(crate);
 *     scene.add(new FlixelModel(FlixelMesh.plane(10f, 10f), FlixelMaterial.lit(FlixelColor.GRAY), 0f, -0.5f, 0f));
 *
 *     add(scene);
 *     add(new FlixelText(10, 10, 0, "Score: 0")); // 2D, drawn on top of the 3D world.
 *   }
 * }
 * }</pre>
 *
 * <h2>How a frame works</h2>
 *
 * <ol>
 *   <li>{@link #update(float)} updates the scene like any 2D object, then its camera and its 3D children.</li>
 *   <li>Before any 2D camera draws, the extension's 3D manager renders every visible scene once: it clears the
 *       scene's own color target to {@link #getBackgroundColor()} and its own depth target, then calls
 *       {@link IFlixelBasic3d#draw3d(FlixelRenderer3d)} on every child that exists and is visible. The depth target
 *       makes near things hide far things, whatever order they are drawn in.</li>
 *   <li>{@link #draw(FlixelBatch)} only draws the finished color target through the 2D batch, like a sprite draws
 *       its texture. A scene seen by two 2D cameras is still rendered once.</li>
 * </ol>
 *
 * <p>The color target is a framework render target sized to the scene's size times the render scale
 * ({@code Flixel.graphics.getRenderScale()}), so lowering the render scale makes the 3D world cheaper to draw, the
 * same way it does for the 2D scene. {@link #setResolution(int, int)} gives the targets a fixed size instead, for
 * the chunky pixels of early 3D consoles. Both targets are recreated when their size changes. A scene that no 2D camera
 * has drawn for a couple of frames (for example because its state is hidden under a substate) is not rendered until
 * it is drawn again. When no WebGPU renderer is active (in tests or a headless run), the scene updates normally and
 * simply draws nothing.
 *
 * <h2>The 2D side</h2>
 *
 * <p>The position, the size, the angle and the scroll factor come from {@link FlixelObject} and work like a
 * sprite's. The scene can be tinted and faded with {@link #getColor()}, and {@link #setAntialiasing(boolean)}
 * chooses smooth or sharp scaling when the 2D camera zooms. The background color starts fully transparent, so
 * whatever was drawn behind the scene shows through where no 3D object covers it.
 *
 * <h2>Raycasts and picking</h2>
 *
 * <p>{@link #raycast(float, float, float, float, float, float, float, FlixelRaycastHit)} finds the nearest 3D object
 * a ray hits, and {@link #raycastScreen(float, float, FlixelRaycastHit)} does the same for a point on the scene, such
 * as the mouse, through the scene's camera. Both fill a {@link FlixelRaycastHit} you keep, so they create no garbage:
 *
 * <pre>{@code
 * private final FlixelRaycastHit hit = new FlixelRaycastHit();
 *
 * public void update(float elapsed) {
 *   super.update(elapsed);
 *   if (Flixel.mouse.justPressed(FlixelMouseButton.LEFT)
 *       && scene.raycastScreen(Flixel.mouse.getWorldX(), Flixel.mouse.getWorldY(), null, true, hit)) {
 *     selected = hit.getObject(); // The object under the mouse, tested against its triangles.
 *   }
 * }
 * }</pre>
 *
 * <h2>Fog</h2>
 *
 * <p>{@link #setLinearFog(float, float)} and {@link #setExponentialFog(float)} fade far surfaces into
 * {@link #getFogColor()}. The built-in lit and unlit shaders (and sprites) apply it, and custom shaders get it with
 * {@code flixel3d_apply_fog(...)} (see {@link FlixelWgsl3d}).
 *
 * <h2>The retro look</h2>
 *
 * <p>{@link #setRetro(boolean)} makes the scene look like an early 3D console in one call: a low resolution with big
 * sharp pixels, vertices that snap to those pixels, textures that swim without perspective correction, 15-bit color
 * with ordered dithering, and unsmoothed textures. Every part is its own setting
 * ({@link #setResolution(int, int)}, {@link #setVertexSnapping(boolean)}, {@link #setAffineMapping(boolean)},
 * {@link #setColorDepth(int)}, {@link #setDithering(boolean)} and {@link #setNearestFiltering(boolean)}), so the
 * preset is a starting point to adjust:
 *
 * <pre>{@code
 * scene.setRetro(true).setAffineMapping(false); // The look, without the wobbly textures.
 * }</pre>
 *
 * <p>These are scene settings rather than material settings because they imitate the machine that draws the whole
 * picture, so every surface, sprite and outline in the scene follows them together. They travel in the frame uniform
 * and cost nothing when off. Custom shaders follow them through the preamble's helpers (see {@link FlixelWgsl3d}).
 *
 * <p>{@link #destroy()} destroys the 3D children and the camera, and frees the targets. Meshes and materials are
 * not destroyed, because they may be shared (see {@link FlixelModel#destroy()}).
 */
public class FlixelScene3d extends FlixelObject {

  /** The bits per color channel of a scene that does not lower its colors: every step of the color target. */
  public static final int FULL_COLOR_DEPTH = 8;

  /** The height in pixels of the fixed resolution {@link #setRetro(boolean)} picks, like most early 3D consoles. */
  public static final int RETRO_HEIGHT = 240;

  /** The bits per color channel {@link #setRetro(int, int)} picks: 15-bit color, like early 3D consoles. */
  public static final int RETRO_COLOR_DEPTH = 5;

  private long registeredFrame;
  private long lastDrawnFrame = -1L;

  private final FlixelGroup3d<IFlixelBasic3d> members = new FlixelGroup3d<>(IFlixelBasic3d[]::new);
  private final FlixelArray<FlixelLight> lights = new FlixelArray<>(FlixelLight[]::new);
  private final FlixelColor ambientColor = new FlixelColor(0.25f, 0.25f, 0.25f, 1f);
  private final FlixelColor backgroundColor = new FlixelColor(0f, 0f, 0f, 0f);
  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
  private final FlixelColor fogColor = new FlixelColor(0.5f, 0.5f, 0.5f, 1f);
  private final FlixelRay ray = new FlixelRay();
  private final FlixelMatrix inverseCombined = new FlixelMatrix();
  private final FlixelVector3 nearPoint = new FlixelVector3();
  private final FlixelVector3 farPoint = new FlixelVector3();
  private FlixelCamera3d camera;
  @Nullable
  private FlixelRenderTarget colorTarget;
  @Nullable
  private FlixelFrame frame;
  @Nullable
  private GpuTexture depthTexture;
  @Nullable
  private GpuTextureView depthView;
  private int depthGeneration;
  private int targetWidth;
  private int targetHeight;
  private int resolutionWidth;
  private int resolutionHeight;
  private int drawnCount;
  private int colorDepth = FULL_COLOR_DEPTH;
  private int culledCount;
  private float screenRayLength;
  private FogMode fogMode = FogMode.NONE;
  private float fogStart;
  private float fogEnd;
  private float fogDensity;

  private boolean antialiasing;
  private boolean vertexSnapping;
  private boolean affineMapping;
  private boolean dithering;
  private boolean nearestFiltering;
  private boolean registered;
  private boolean frustumCulling = true;

  /**
   * Creates a scene at the top-left corner of the game that fills the whole game ({@code Flixel.getDesignWidth()}
   * by {@code Flixel.getDesignHeight()} pixels).
   */
  public FlixelScene3d() {
    this(0f, 0f, Flixel.getDesignWidth(), Flixel.getDesignHeight());
  }

  /**
   * Creates a scene with the given position and size in the 2D world.
   *
   * <p>The scene starts with a camera at {@code (0, 0, 5)} looking toward the origin, one white light shining down
   * at an angle (see {@link FlixelLight}), a dark gray ambient color and a transparent background.
   *
   * @param x The x position of the top-left corner, in pixels.
   * @param y The y position of the top-left corner, in pixels.
   * @param width The width, in pixels.
   * @param height The height, in pixels.
   */
  public FlixelScene3d(float x, float y, float width, float height) {
    super(x, y, width, height);
    camera = new FlixelCamera3d(0f, 0f, 5f);
    lights.add(FlixelLight.directional(-0.4f, -1f, -0.6f));
    register();
  }

  /**
   * Adds a 3D object to this scene. It is updated with the scene and drawn into it. Does nothing for {@code null}.
   *
   * @param member The 3D object to add.
   */
  public void add(@Nullable IFlixelBasic3d member) {
    members.add(member);
  }

  /**
   * Removes a 3D object from this scene without destroying it.
   *
   * @param member The 3D object to remove.
   */
  public void remove(@Nullable IFlixelBasic3d member) {
    members.remove(member);
  }

  /**
   * Adds a light to this scene.
   *
   * <p>Up to {@value FlixelWgsl3d#MAX_LIGHTS} enabled lights shine at once, because every lit pixel goes through each
   * of them. A scene with more enabled lights picks {@value FlixelWgsl3d#MAX_LIGHTS} of them again every frame, so the
   * lights that matter most for what the camera sees are the ones that shine:
   *
   * <ol>
   *   <li>Directional lights come first, in the order they were added, because they reach everything.</li>
   *   <li>Point and spot lights fill the remaining places, nearest first: a light counts by the distance from the
   *       camera to the edge of its reach (its distance minus its range, or its distance when it has no range), so a
   *       light whose range covers the camera always counts as near. Lights at the same distance keep their order.</li>
   * </ol>
   *
   * <p>A light that is not picked is ignored for that frame. Giving point and spot lights a range
   * ({@link FlixelLight#setRange(float)}) makes the choice match what they light.
   *
   * @param light The light to add.
   * @return The light, for chaining.
   */
  public @NotNull FlixelLight addLight(@NotNull FlixelLight light) {
    lights.add(Objects.requireNonNull(light, "The light cannot be null."));
    return light;
  }

  /**
   * Removes a light from this scene.
   *
   * @param light The light to remove.
   * @return {@code true} if the scene had the light.
   */
  public boolean removeLight(@NotNull FlixelLight light) {
    return lights.removeValue(light, true);
  }

  /**
   * Updates the scene's own 2D motion, then its camera, then every 3D child that exists and is active.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  @Override
  public void update(float elapsed) {
    super.update(elapsed);
    if (camera.isExists() && camera.isActive()) {
      camera.update(elapsed);
    }
    members.update(elapsed);
  }

  /**
   * Draws what the 3D world looked like this frame through the 2D batch, like a sprite draws its texture.
   *
   * <p>Nothing is drawn before the scene was rendered for the first time, which never happens without a WebGPU
   * renderer.
   *
   * @param batch The 2D batch, already begun by the 2D camera being drawn.
   */
  @Override
  public void draw(@NotNull FlixelBatch batch) {
    if (!visible || !isOnDrawCamera()) {
      return;
    }
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    if (manager != null) {
      lastDrawnFrame = manager.getFrame();
    }
    FlixelRenderTarget target = colorTarget;
    FlixelFrame region = frame;
    if (target == null || region == null) {
      return;
    }
    FlixelCamera cam = Flixel.getDrawCamera();
    if (cam == null && !Flixel.cameras.isEmpty()) {
      cam = Flixel.cameras.first();
    }
    float drawX = cam != null ? cam.worldToViewX(getX(), getScrollX()) : getX();
    float drawY = cam != null ? cam.worldToViewY(getY(), getScrollY()) : getY();
    float w = getWidth();
    float h = getHeight();
    // A fixed low resolution is meant to show big, sharp pixels, so it is always scaled up without smoothing.
    target.getTexture().setSmooth(antialiasing && resolutionWidth == 0);
    batch.setColor(color);
    batch.draw(region, drawX, drawY, w * 0.5f, h * 0.5f, w, h, 1f, 1f, getAngle(), false, target.isFlipped());
    batch.setColor(FlixelColor.WHITE);
  }

  /**
   * Destroys the camera and every 3D child, frees the color and depth targets, and stops rendering this scene.
   * Meshes and materials are left alone, because they may be shared.
   */
  @Override
  public void destroy() {
    super.destroy();
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    if (manager != null) {
      manager.remove(this);
    }
    registered = false;
    members.destroy();
    camera.destroy();
    lights.clear();
    releaseTargets();
  }

  /**
   * Finds the nearest 3D object of this scene that a ray hits, testing hitboxes only.
   *
   * @param originX The x of the ray's starting point, in the 3D world.
   * @param originY The y of the ray's starting point.
   * @param originZ The z of the ray's starting point.
   * @param directionX The x of the ray's direction. It does not need to have a length of 1.
   * @param directionY The y of the ray's direction.
   * @param directionZ The z of the ray's direction.
   * @param maxDistance The farthest distance along the ray that counts, in meters.
   * @param hit Receives the nearest hit, and is cleared on a miss.
   * @return {@code true} if an object was hit within {@code maxDistance}.
   * @throws IllegalArgumentException If the direction has no length.
   * @see #raycast(float, float, float, float, float, float, float, Predicate, boolean, FlixelRaycastHit)
   */
  public boolean raycast(float originX, float originY, float originZ, float directionX, float directionY,
      float directionZ, float maxDistance, @NotNull FlixelRaycastHit hit) {
    return raycast(originX, originY, originZ, directionX, directionY, directionZ, maxDistance, null, false, hit);
  }

  /**
   * Finds the nearest 3D object of this scene that a ray hits.
   *
   * <p>Every child that exists and is active (inside groups too) is tested against its hitbox, unless the filter
   * turns it down. With {@code precise} set, a {@link FlixelModel} whose hitbox is hit only counts when the ray also
   * hits one of the triangles it draws, and the hit then names the node, mesh and triangle (see
   * {@link FlixelPhysics3d#raycast(IFlixelBasic3d, FlixelRay, float, Predicate, boolean, FlixelRaycastHit)}).
   *
   * <pre>{@code
   * // Can the guard see the player? Walls block the view, other guards do not.
   * private final Predicate<FlixelObject3d> onlyWalls = object -> object instanceof Wall;
   *
   * boolean blocked = scene.raycast(gx, gy, gz, px - gx, py - gy, pz - gz, distanceToPlayer, onlyWalls, false, hit);
   * }</pre>
   *
   * @param originX The x of the ray's starting point, in the 3D world.
   * @param originY The y of the ray's starting point.
   * @param originZ The z of the ray's starting point.
   * @param directionX The x of the ray's direction. It does not need to have a length of 1.
   * @param directionY The y of the ray's direction.
   * @param directionZ The z of the ray's direction.
   * @param maxDistance The farthest distance along the ray that counts, in meters.
   * @param filter Returns whether an object may be hit, or {@code null} for every object. Store it in a field so no
   *     lambda is created every frame.
   * @param precise {@code true} to test models against their triangles after their hitbox.
   * @param hit Receives the nearest hit, and is cleared on a miss.
   * @return {@code true} if an object was hit within {@code maxDistance}.
   * @throws IllegalArgumentException If the direction has no length.
   */
  public boolean raycast(float originX, float originY, float originZ, float directionX, float directionY,
      float directionZ, float maxDistance, @Nullable Predicate<FlixelObject3d> filter, boolean precise,
      @NotNull FlixelRaycastHit hit) {
    ray.set(originX, originY, originZ, directionX, directionY, directionZ);
    return FlixelPhysics3d.raycast(members, ray, maxDistance, filter, precise, hit);
  }

  /**
   * Finds the nearest 3D object under a point of the scene, testing hitboxes only.
   *
   * @param x The x of the point, in the same 2D coordinates as the scene's position.
   * @param y The y of the point, in the same 2D coordinates as the scene's position.
   * @param hit Receives the nearest hit, and is cleared on a miss.
   * @return {@code true} if an object is under the point.
   * @see #raycastScreen(float, float, Predicate, boolean, FlixelRaycastHit)
   */
  public boolean raycastScreen(float x, float y, @NotNull FlixelRaycastHit hit) {
    return raycastScreen(x, y, null, false, hit);
  }

  /**
   * Finds the nearest 3D object under a point of the scene, such as the mouse.
   *
   * <p>The point is turned into a ray through the scene's camera with {@link #getScreenRay(float, float, FlixelRay)},
   * which accounts for where the scene is, how big it is and its angle, so it works for a scene that does not fill
   * the window. The ray runs from the camera's near plane to its far plane, and the hit's distance is measured from
   * the near plane. A point outside the scene hits nothing.
   *
   * @param x The x of the point, in the same 2D coordinates as the scene's position: {@code Flixel.mouse.getWorldX()}
   *     for a scene that scrolls with the 2D camera (a scroll factor of 1, the default).
   * @param y The y of the point, in the same 2D coordinates as the scene's position.
   * @param filter Returns whether an object may be hit, or {@code null} for every object.
   * @param precise {@code true} to test models against their triangles after their hitbox, which is what picking
   *     usually wants.
   * @param hit Receives the nearest hit, and is cleared on a miss.
   * @return {@code true} if an object is under the point.
   */
  public boolean raycastScreen(float x, float y, @Nullable Predicate<FlixelObject3d> filter, boolean precise,
      @NotNull FlixelRaycastHit hit) {
    if (!getScreenRay(x, y, ray)) {
      hit.reset();
      return false;
    }
    return FlixelPhysics3d.raycast(members, ray, screenRayLength, filter, precise, hit);
  }

  /**
   * Turns a point of the scene into the ray that the camera sees through it, from the near plane toward the far
   * plane.
   *
   * <p>The point is in the same 2D coordinates as the scene's position (y down). It is first moved into the scene's
   * own rectangle, undoing the scene's angle, then into the camera's view: the top-left corner of the scene is the
   * top-left of what the camera sees. The camera's aspect ratio is set to the scene's width divided by its height
   * first, as the renderer does, and the projection follows the active renderer's depth range.
   *
   * @param x The x of the point.
   * @param y The y of the point.
   * @param out Receives the ray. It is left alone when this returns {@code false}.
   * @return {@code false} when the point is outside the scene, the scene has no size, or the camera cannot be
   *     inverted.
   */
  public boolean getScreenRay(float x, float y, @NotNull FlixelRay out) {
    float w = getWidth();
    float h = getHeight();
    if (!(w > 0f && h > 0f)) {
      return false;
    }
    float localX = x - getX();
    float localY = y - getY();
    float angle = getAngle();
    if (angle != 0f) {
      // The scene is drawn turned clockwise by its angle around its center, so turn the point back.
      float radians = angle * FlixelMath.DEG_TO_RAD;
      float cos = (float) Math.cos(radians);
      float sin = (float) Math.sin(radians);
      float dx = localX - w * 0.5f;
      float dy = localY - h * 0.5f;
      localX = w * 0.5f + cos * dx + sin * dy;
      localY = h * 0.5f - sin * dx + cos * dy;
    }
    if (localX < 0f || localX > w || localY < 0f || localY > h) {
      return false;
    }
    camera.setAspect(w / h);
    if (!FlixelMatrix3d.invert(camera.getCombined(), inverseCombined)) {
      return false;
    }
    float ndcX = localX / w * 2f - 1f;
    float ndcY = 1f - localY / h * 2f;
    float nearDepth = Flixel.graphics.isDepthZeroToOne() ? 0f : -1f;
    nearPoint.set(ndcX, ndcY, nearDepth).project(inverseCombined);
    farPoint.set(ndcX, ndcY, 1f).project(inverseCombined);
    float dx = farPoint.x - nearPoint.x;
    float dy = farPoint.y - nearPoint.y;
    float dz = farPoint.z - nearPoint.z;
    float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (!(length > 0f) || Float.isInfinite(length)) {
      return false;
    }
    screenRayLength = length;
    out.set(nearPoint.x, nearPoint.y, nearPoint.z, dx, dy, dz);
    return true;
  }

  /**
   * Returns whether the 3D manager should render this scene this frame: it exists, is visible, has a size, and was
   * drawn by a 2D camera recently (or was only just created).
   *
   * @param currentFrame The 3D manager's frame number.
   * @return {@code true} to render it.
   */
  boolean shouldRender(long currentFrame) {
    if (!exists || !visible || getWidth() <= 0f || getHeight() <= 0f) {
      return false;
    }
    long seen = Math.max(lastDrawnFrame, registeredFrame);
    return currentFrame - seen <= FlixelScene3dManager.IDLE_FRAMES;
  }

  /**
   * Makes sure the color and depth targets exist on the current device and match the scene's size times the render
   * scale, recreating them when they do not.
   *
   * @param renderer The renderer that creates the depth texture.
   * @return {@code false} when the graphics backend cannot provide a GPU color target.
   */
  boolean prepareTargets(@NotNull FlixelRenderer3d renderer) {
    int w;
    int h;
    if (resolutionWidth > 0) {
      w = resolutionWidth;
      h = resolutionHeight;
    } else {
      float scale = Flixel.graphics.getRenderScale();
      w = Math.max(1, Math.round(getWidth() * scale));
      h = Math.max(1, Math.round(getHeight() * scale));
    }
    if (colorTarget == null || w != targetWidth || h != targetHeight) {
      releaseTargets();
      FlixelRenderTarget created = Flixel.graphics.createRenderTarget(w, h);
      if (!(created instanceof FlixelGpuRenderTarget)) {
        created.destroy();
        return false;
      }
      colorTarget = created;
      frame = new FlixelFrame(created.getTexture());
      targetWidth = w;
      targetHeight = h;
    }
    if (depthTexture == null || depthGeneration != renderer.getGeneration()) {
      releaseDepth();
      depthTexture = renderer.createDepthTexture(w, h);
      depthView = depthTexture.createView(null);
      depthGeneration = renderer.getGeneration();
    }
    return true;
  }

  /**
   * Draws every 3D child that exists and is visible.
   *
   * @param renderer The renderer to draw with.
   */
  void drawChildren(@NotNull FlixelRenderer3d renderer) {
    members.draw3d(renderer);
  }

  /**
   * Stores the draw statistics of the render that just finished.
   *
   * @param drawn How many meshes passed the frustum test.
   * @param culled How many meshes were skipped because they were out of view.
   */
  void setStats(int drawn, int culled) {
    drawnCount = drawn;
    culledCount = culled;
  }

  private void register() {
    FlixelScene3dManager manager = FlixelScene3dManager.get();
    manager.add(this);
    registeredFrame = manager.getFrame();
    registered = true;
  }

  private void releaseTargets() {
    if (colorTarget != null) {
      colorTarget.destroy();
      colorTarget = null;
    }
    frame = null;
    targetWidth = 0;
    targetHeight = 0;
    releaseDepth();
  }

  private void releaseDepth() {
    if (depthView != null) {
      depthView.release();
      depthView = null;
    }
    if (depthTexture != null) {
      depthTexture.release();
      depthTexture = null;
    }
  }

  @Nullable
  GpuTextureView getColorView() {
    return colorTarget instanceof FlixelGpuRenderTarget gpu ? gpu.getGpuTexture().getView() : null;
  }

  /**
   * Renders the 3D world at a fixed, usually low, number of pixels, whatever the scene's size and the render scale.
   *
   * <p>The picture is then stretched over the scene with sharp, nearest-neighbor scaling, so every 3D pixel shows as
   * a crisp block, like on early 3D consoles. It is also much cheaper to draw. The camera's aspect ratio still comes
   * from the scene's size, so a resolution with a different shape gives pixels that are not square, as old consoles
   * often did. Mouse picking with {@link #raycastScreen(float, float, FlixelRaycastHit)} works the same way, because
   * it measures points in the scene's own size.
   *
   * <pre>{@code
   * scene.setResolution(320, 180); // A 16:9 scene drawn with 320 x 180 big pixels.
   * scene.clearResolution();       // Back to the scene's size times the render scale.
   * }</pre>
   *
   * @param width The width of the color target, in pixels.
   * @param height The height of the color target, in pixels.
   * @return This scene, for chaining.
   * @throws IllegalArgumentException If a size is below 1.
   */
  public @NotNull FlixelScene3d setResolution(int width, int height) {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("A scene resolution needs at least 1 x 1 pixels, not " + width + " x "
          + height + ".");
    }
    resolutionWidth = width;
    resolutionHeight = height;
    return this;
  }

  /**
   * Turns a fixed resolution off: the targets go back to the scene's size times the render scale.
   *
   * @return This scene, for chaining.
   */
  public @NotNull FlixelScene3d clearResolution() {
    resolutionWidth = 0;
    resolutionHeight = 0;
    return this;
  }

  /**
   * Returns whether {@link #setResolution(int, int)} fixed the size of the targets.
   *
   * @return {@code true} when the scene renders at a fixed resolution.
   */
  public boolean hasFixedResolution() {
    return resolutionWidth > 0;
  }

  /**
   * Turns the whole early 3D console look on or off in one call, with a fixed height of {@value #RETRO_HEIGHT}
   * pixels.
   *
   * <p>On, it is {@link #setRetro(int, int)} with a width that keeps the scene's shape: {@value #RETRO_HEIGHT} times
   * the scene's width divided by its height, rounded (320 for a 4:3 scene, 427 for 16:9). Off, it turns every one of
   * those settings back to its default, including a fixed resolution set before.
   *
   * <pre>{@code
   * scene.setRetro(true);           // Everything at once...
   * scene.setDithering(false);      // ...then fine-tune any single effect.
   * }</pre>
   *
   * @param retro {@code true} to turn the look on, {@code false} to turn every part of it off.
   * @return This scene, for chaining.
   */
  public @NotNull FlixelScene3d setRetro(boolean retro) {
    if (!retro) {
      return clearResolution().setVertexSnapping(false).setAffineMapping(false).setDithering(false)
          .setColorDepth(FULL_COLOR_DEPTH).setNearestFiltering(false);
    }
    float h = getHeight();
    int width = h > 0f ? Math.max(1, Math.round(RETRO_HEIGHT * getWidth() / h)) : RETRO_HEIGHT * 4 / 3;
    return setRetro(width, RETRO_HEIGHT);
  }

  /**
   * Turns the whole early 3D console look on in one call, at a given resolution.
   *
   * <p>Think of it as plugging the scene into an old console and an old TV at once. It sets:
   *
   * <ul>
   *   <li>a fixed low resolution, scaled up with sharp pixels ({@link #setResolution(int, int)});</li>
   *   <li>vertices snapped to those pixels ({@link #setVertexSnapping(boolean)});</li>
   *   <li>textures mapped without perspective correction ({@link #setAffineMapping(boolean)});</li>
   *   <li>{@value #RETRO_COLOR_DEPTH} bits per color channel ({@link #setColorDepth(int)}), dithered
   *       ({@link #setDithering(boolean)});</li>
   *   <li>sharp, nearest-neighbor texture filtering for every material ({@link #setNearestFiltering(boolean)}).</li>
   * </ul>
   *
   * <p>Each setting can still be changed on its own afterward. {@link #setRetro(boolean)} with {@code false} turns all
   * of them off again.
   *
   * @param width The width of the fixed resolution, in pixels.
   * @param height The height of the fixed resolution, in pixels.
   * @return This scene, for chaining.
   * @throws IllegalArgumentException If a size is below 1.
   */
  public @NotNull FlixelScene3d setRetro(int width, int height) {
    return setResolution(width, height).setVertexSnapping(true).setAffineMapping(true).setDithering(true)
        .setColorDepth(RETRO_COLOR_DEPTH).setNearestFiltering(true);
  }

  /**
   * Returns the retro effect bits the shaders read from the frame uniform.
   *
   * @return {@link FlixelWgsl3d#RETRO_SNAP}, {@link FlixelWgsl3d#RETRO_AFFINE} and {@link FlixelWgsl3d#RETRO_DITHER},
   *     for the effects that are on.
   */
  int getRetroFlags() {
    int flags = 0;
    if (vertexSnapping) {
      flags |= FlixelWgsl3d.RETRO_SNAP;
    }
    if (affineMapping) {
      flags |= FlixelWgsl3d.RETRO_AFFINE;
    }
    if (dithering) {
      flags |= FlixelWgsl3d.RETRO_DITHER;
    }
    return flags;
  }

  /**
   * Lowers every color the scene draws to a number of bits per channel, like the 15-bit colors of early 3D consoles.
   *
   * <p>With 5 bits, each of red, green and blue keeps 32 steps instead of 256, so smooth gradients (lighting, fog)
   * turn into visible bands. Turn {@link #setDithering(boolean)} on as well to break the bands into a fine pattern,
   * as those consoles did. The color is lowered as each surface is drawn, after its lighting and fog, by the entry
   * point the renderer adds to every shader (see {@link FlixelWgsl3d}); the background color is not changed.
   *
   * <pre>{@code
   * scene.setColorDepth(5).setDithering(true); // 15-bit color, dithered.
   * scene.setColorDepth(FlixelScene3d.FULL_COLOR_DEPTH); // Back to every step of the target.
   * }</pre>
   *
   * @param bits The bits per channel, from 1 (two steps per channel) to {@value #FULL_COLOR_DEPTH} (unchanged, the
   *     default).
   * @return This scene, for chaining.
   * @throws IllegalArgumentException If {@code bits} is below 1 or above {@value #FULL_COLOR_DEPTH}.
   * @see #setRetro(boolean)
   */
  public @NotNull FlixelScene3d setColorDepth(int bits) {
    if (bits < 1 || bits > FULL_COLOR_DEPTH) {
      throw new IllegalArgumentException("A color depth needs 1 to " + FULL_COLOR_DEPTH + " bits, not " + bits + ".");
    }
    colorDepth = bits;
    return this;
  }

  /**
   * Fills the distance with fog that starts at one distance from the camera and hides everything past another.
   *
   * <p>Between the two distances, surfaces fade evenly into {@link #getFogColor()}. Fog hides the edge of the world,
   * sets a mood, and lets far objects be culled without popping into view. Set the background color to the fog color
   * so the sky matches the fog.
   *
   * <pre>{@code
   * scene.setLinearFog(5f, 25f).setFogColor(FlixelColor.GRAY);
   * scene.setBackgroundColor(FlixelColor.GRAY);
   * }</pre>
   *
   * @param start The distance where fog starts, in meters from the camera.
   * @param end The distance where fog hides everything, in meters from the camera. Must be greater than
   *     {@code start}.
   * @return This scene, for chaining.
   * @throws IllegalArgumentException If {@code start} is negative or {@code end} is not greater than {@code start}.
   */
  public @NotNull FlixelScene3d setLinearFog(float start, float end) {
    if (!(start >= 0f && end > start) || Float.isInfinite(end)) {
      throw new IllegalArgumentException("Linear fog needs 0 <= start < end, not " + start + " and " + end + ".");
    }
    fogMode = FogMode.LINEAR;
    fogStart = start;
    fogEnd = end;
    return this;
  }

  /**
   * Fills the distance with fog that thickens quickly near the camera and slowly far away, like real mist.
   *
   * <p>A surface at distance {@code d} is covered by {@code 1 - e^(-density * d)} of fog: with a density of 0.1, a
   * surface 10 meters away is about 63% fog, and one 30 meters away about 95%.
   *
   * @param density How quickly the fog thickens, per meter.
   * @return This scene, for chaining.
   * @throws IllegalArgumentException If the density is negative or not a number.
   */
  public @NotNull FlixelScene3d setExponentialFog(float density) {
    if (!(density >= 0f) || Float.isInfinite(density)) {
      throw new IllegalArgumentException("Fog density cannot be negative: " + density + ".");
    }
    fogMode = FogMode.EXPONENTIAL;
    fogDensity = density;
    return this;
  }

  /**
   * Turns fog off.
   *
   * @return This scene, for chaining.
   */
  public @NotNull FlixelScene3d clearFog() {
    fogMode = FogMode.NONE;
    return this;
  }

  /**
   * Sets the fog color by copying another color.
   *
   * @param color The new fog color, as it appears on screen. Its alpha is not used.
   * @return This scene, for chaining.
   */
  public @NotNull FlixelScene3d setFogColor(@NotNull FlixelColor color) {
    fogColor.set(color);
    return this;
  }

  /**
   * Replaces the camera the scene is seen through. The old camera is not destroyed.
   *
   * @param camera The new camera.
   */
  public void setCamera(@NotNull FlixelCamera3d camera) {
    this.camera = Objects.requireNonNull(camera, "The camera cannot be null.");
  }

  /**
   * Sets the ambient color by copying another color.
   *
   * @param color The new ambient color, as it appears on screen.
   */
  public void setAmbientColor(@NotNull FlixelColor color) {
    ambientColor.set(color);
  }

  /**
   * Sets the background color by copying another color. Use an alpha of {@code 0} to let the 2D world behind the
   * scene show through.
   *
   * @param color The new background color.
   */
  public void setBackgroundColor(@NotNull FlixelColor color) {
    backgroundColor.set(color);
  }

  /**
   * Sets the tint by copying another color.
   *
   * @param color The new tint.
   */
  public void setColor(@NotNull FlixelColor color) {
    this.color.set(color);
  }

  /**
   * Returns the 3D image of the last frame, to draw it somewhere else too (for example on a sprite).
   *
   * @return The texture of the color target, or {@code null} before the scene was first rendered.
   */
  public @Nullable FlixelTexture getTexture() {
    return colorTarget != null ? colorTarget.getTexture() : null;
  }

  @Nullable
  GpuTextureView getDepthView() {
    return depthView;
  }

  @Nullable
  GpuTexture getDepthTexture() {
    return depthTexture;
  }

  @Nullable
  FlixelRenderTarget getColorTarget() {
    return colorTarget;
  }

  boolean isRegistered() {
    return registered;
  }

  /**
   * Returns the 3D objects of this scene.
   *
   * <p>The group belongs to the scene. Use it to read, sort or recycle members; add and remove them with
   * {@link #add(IFlixelBasic3d)} and {@link #remove(IFlixelBasic3d)}.
   *
   * @return The scene's group of 3D objects.
   */
  public @NotNull FlixelGroup3d<IFlixelBasic3d> getMembers() {
    return members;
  }

  public @NotNull FlixelCamera3d getCamera() {
    return camera;
  }

  /**
   * Returns the lights of this scene, in the order they were added. The array belongs to the scene; you may add,
   * remove and reorder lights in it directly. See {@link #addLight(FlixelLight)} for which ones shine.
   *
   * @return The live list of lights.
   */
  public @NotNull FlixelArray<FlixelLight> getLights() {
    return lights;
  }

  /**
   * Returns the ambient color, the light that reaches every surface of a lit material from every side, so faces
   * turned away from all lights are not pitch black. It is the scene's own object: changing it changes the scene.
   *
   * @return The live ambient color. Its alpha is not used.
   */
  public @NotNull FlixelColor getAmbientColor() {
    return ambientColor;
  }

  /**
   * Returns the color the scene is cleared to before the 3D world is drawn. It is the scene's own object: changing it
   * changes the scene.
   *
   * @return The live background color.
   */
  public @NotNull FlixelColor getBackgroundColor() {
    return backgroundColor;
  }

  /**
   * Returns the tint the finished 3D image is drawn with, like a sprite's color. It is the scene's own object:
   * change its alpha to fade the whole 3D world in or out.
   *
   * @return The live tint color.
   */
  public @NotNull FlixelColor getColor() {
    return color;
  }

  /**
   * Returns the color fog fades surfaces into. It is the scene's own object: changing it changes the scene.
   *
   * @return The live fog color, a middle gray by default.
   */
  public @NotNull FlixelColor getFogColor() {
    return fogColor;
  }

  public @NotNull FogMode getFogMode() {
    return fogMode;
  }

  public float getFogStart() {
    return fogStart;
  }

  public float getFogEnd() {
    return fogEnd;
  }

  public float getFogDensity() {
    return fogDensity;
  }

  /**
   * Returns whether meshes out of the camera's view are skipped.
   *
   * @return {@code true} (the default) when the scene culls.
   */
  public boolean isFrustumCulling() {
    return frustumCulling;
  }

  /**
   * Chooses whether meshes out of the camera's view are skipped.
   *
   * <p>Before a mesh is drawn, the box around it ({@link FlixelMesh#getBounds()}) is moved into the world and tested
   * against the camera's {@link FlixelCamera3d#getFrustum() frustum}. A mesh whose box is entirely outside cannot
   * show up on screen, so it is skipped before anything is sent to the GPU. This is on by default and is almost
   * always a win; turn it off only to check whether a missing object is being culled by mistake, for example because
   * a custom vertex shader moves vertices far away from the mesh's own box.
   *
   * @param frustumCulling {@code true} to skip meshes out of view.
   */
  public void setFrustumCulling(boolean frustumCulling) {
    this.frustumCulling = frustumCulling;
  }

  /**
   * Returns how many meshes passed the frustum test the last time the scene was rendered.
   *
   * <p>Together with {@link #getCulledCount()} it shows how much culling saves, for example in a debugger panel.
   *
   * @return The number of meshes that were in view (or all of them, when culling is off).
   */
  public int getDrawnCount() {
    return drawnCount;
  }

  /**
   * Returns how many meshes were skipped because they were out of view the last time the scene was rendered.
   *
   * @return The number of culled meshes, 0 when culling is off.
   */
  public int getCulledCount() {
    return culledCount;
  }

  /**
   * Chooses whether vertices are snapped to the pixel grid of the color target, like on early 3D consoles.
   *
   * <p>Those consoles placed every corner of a triangle on a whole pixel, so models wobble and edges jitter as things
   * move. The effect is strongest with a low resolution ({@link #setResolution(int, int)}), whose big pixels are the
   * grid; at full resolution it is barely visible. The built-in shaders and sprites follow it, and so do custom
   * shaders whose {@code vs_main} ends with {@code flixel3d_vertex_output(...)} or calls {@code flixel3d_snap(clip)}
   * (see {@link FlixelWgsl3d}).
   *
   * @param vertexSnapping {@code true} to snap vertices.
   * @return This scene, for chaining.
   * @see #setRetro(boolean)
   */
  public @NotNull FlixelScene3d setVertexSnapping(boolean vertexSnapping) {
    this.vertexSnapping = vertexSnapping;
    return this;
  }

  /**
   * Chooses whether textures are mapped without perspective correction (affine mapping), like on early 3D consoles.
   *
   * <p>Those consoles spread a texture evenly across a triangle on screen instead of following its depth, so textures
   * on large polygons near the camera bend and swim as the camera moves. Split big surfaces into smaller triangles to
   * tame it, as games of that time did. The built-in shaders and sprites follow it, and so do custom shaders that
   * sample at {@code flixel3d_texture_uv(in)} (see {@link FlixelWgsl3d}).
   *
   * @param affineMapping {@code true} to map textures without perspective correction.
   * @return This scene, for chaining.
   * @see #setRetro(boolean)
   */
  public @NotNull FlixelScene3d setAffineMapping(boolean affineMapping) {
    this.affineMapping = affineMapping;
    return this;
  }

  /**
   * Chooses whether colors are dithered with a 4x4 ordered (Bayer) pattern as they are lowered to the color depth.
   *
   * <p>Without dithering, a color between two steps is rounded to the nearest one, which shows as bands. With it,
   * neighboring pixels get different thresholds, so the in-between color becomes a fine checkered mix of the two
   * steps that looks like the right shade from a distance. It matters most with a low {@link #setColorDepth(int)};
   * at {@value #FULL_COLOR_DEPTH} bits the pattern is too faint to see. The pattern is laid on the pixels of the
   * color target, so a low resolution shows it in big pixels.
   *
   * @param dithering {@code true} to dither.
   * @return This scene, for chaining.
   * @see #setRetro(boolean)
   */
  public @NotNull FlixelScene3d setDithering(boolean dithering) {
    this.dithering = dithering;
    return this;
  }

  /**
   * Returns how many bits per channel the scene keeps of every color it draws.
   *
   * @return The color depth, {@value #FULL_COLOR_DEPTH} (unchanged) by default.
   */
  public int getColorDepth() {
    return colorDepth;
  }

  /**
   * Chooses whether every material is sampled with sharp, nearest-neighbor filtering in this scene, whatever its own
   * filter.
   *
   * <p>Early 3D consoles did not smooth their textures, so each pixel of a texture shows as a crisp square. This changes nothing
   * in the materials, which may be shared with other scenes: a material drawn in a scene with and one without it
   * keeps one bind group for each.
   *
   * @param nearestFiltering {@code true} to sample every texture with nearest filtering.
   * @return This scene, for chaining.
   */
  public @NotNull FlixelScene3d setNearestFiltering(boolean nearestFiltering) {
    this.nearestFiltering = nearestFiltering;
    return this;
  }

  public boolean isNearestFiltering() {
    return nearestFiltering;
  }

  public boolean isDithering() {
    return dithering;
  }

  public boolean isVertexSnapping() {
    return vertexSnapping;
  }

  public boolean isAffineMapping() {
    return affineMapping;
  }

  public boolean isAntialiasing() {
    return antialiasing;
  }

  /**
   * Chooses how the finished 3D image is scaled when a 2D camera zooms or the render scale is not 1, like
   * {@link FlixelSprite#setAntialiasing(boolean)}.
   *
   * @param antialiasing {@code true} for smooth scaling, {@code false} for sharp pixels.
   */
  public void setAntialiasing(boolean antialiasing) {
    this.antialiasing = antialiasing;
  }

  /**
   * Returns the fixed width set with {@link #setResolution(int, int)}.
   *
   * @return The width in pixels, or {@code 0} when the resolution is not fixed.
   */
  public int getResolutionWidth() {
    return resolutionWidth;
  }

  /**
   * Returns the fixed height set with {@link #setResolution(int, int)}.
   *
   * @return The height in pixels, or {@code 0} when the resolution is not fixed.
   */
  public int getResolutionHeight() {
    return resolutionHeight;
  }

  /**
   * Returns the width of the color target in pixels: the fixed resolution, or else the scene's width times the
   * render scale.
   *
   * @return The target width, or {@code 0} before the scene was first rendered.
   */
  public int getTargetWidth() {
    return targetWidth;
  }

  /**
   * Returns the height of the color target in pixels: the fixed resolution, or else the scene's height times the
   * render scale.
   *
   * @return The target height, or {@code 0} before the scene was first rendered.
   */
  public int getTargetHeight() {
    return targetHeight;
  }

  /** The kinds of fog a scene can have. The built-in shaders and {@code flixel3d_apply_fog(...)} apply it. */
  public enum FogMode {
    /** No fog. */
    NONE,
    /** Fog that thickens evenly between a start and an end distance ({@link #setLinearFog(float, float)}). */
    LINEAR,
    /** Fog that thickens exponentially with the distance ({@link #setExponentialFog(float)}). */
    EXPONENTIAL
  }
}
