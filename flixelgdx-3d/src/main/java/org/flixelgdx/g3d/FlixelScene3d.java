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
import org.flixelgdx.graphics.FlixelBatch;
import org.flixelgdx.graphics.FlixelFrame;
import org.flixelgdx.graphics.FlixelRenderTarget;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuTexture;
import io.github.stringdotjar.jwebgpu.GpuTextureView;

import java.util.Objects;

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
 * same way it does for the 2D scene. Both targets are recreated when that size changes. A scene that no 2D camera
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
 * <p>{@link #destroy()} destroys the 3D children and the camera, and frees the targets. Meshes and materials are
 * not destroyed, because they may be shared (see {@link FlixelModel#destroy()}).
 */
public class FlixelScene3d extends FlixelObject {

  private long registeredFrame;
  private long lastDrawnFrame = -1L;

  private final FlixelGroup3d<IFlixelBasic3d> members = new FlixelGroup3d<>(IFlixelBasic3d[]::new);
  private final FlixelArray<FlixelLight> lights = new FlixelArray<>(FlixelLight[]::new);
  private final FlixelColor ambientColor = new FlixelColor(0.25f, 0.25f, 0.25f, 1f);
  private final FlixelColor backgroundColor = new FlixelColor(0f, 0f, 0f, 0f);
  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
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
  private int drawnCount;
  private int culledCount;

  private boolean antialiasing;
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
   * Adds a light to this scene. Up to {@value FlixelWgsl3d#MAX_LIGHTS} enabled lights shine at once; later ones are
   * ignored.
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
    target.getTexture().setSmooth(antialiasing);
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
    float scale = Flixel.graphics.getRenderScale();
    int w = Math.max(1, Math.round(getWidth() * scale));
    int h = Math.max(1, Math.round(getHeight() * scale));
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
   * Returns the lights of this scene, in the order they shine. The array belongs to the scene; you may add, remove
   * and reorder lights in it directly.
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
   * Returns the width of the color target in pixels: the scene's width times the render scale.
   *
   * @return The target width, or {@code 0} before the scene was first rendered.
   */
  public int getTargetWidth() {
    return targetWidth;
  }

  /**
   * Returns the height of the color target in pixels: the scene's height times the render scale.
   *
   * @return The target height, or {@code 0} before the scene was first rendered.
   */
  public int getTargetHeight() {
    return targetHeight;
  }
}
