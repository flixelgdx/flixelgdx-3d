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
import org.flixelgdx.FlixelSprite;
import org.flixelgdx.animation.FlixelAnimationController;
import org.flixelgdx.animation.FlixelAnimationTarget;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.graphics.FlixelFrame;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * A flat picture placed in the 3D world, built on the same frames, sprite sheets and animations as a 2D
 * {@link FlixelSprite}.
 *
 * <p>Think of a cardboard cutout standing on a stage: the picture is flat, but it has a place on the stage, and it
 * can turn to face the audience. That is how characters, items and trees were drawn in many classic 3D games, and it
 * is how pixel art lives in a 3D world without being rebuilt as a model.
 *
 * <pre>{@code
 * FlixelSprite3d hero = new FlixelSprite3d(0f, 0f, -3f);
 * hero.loadGraphic(Flixel.files.internal("images/hero.png"), 32, 32); // A sheet of 32x32 frames.
 * hero.animation.add("walk", new int[] {0, 1, 2, 3}, 8, true);
 * hero.animation.play("walk");
 * scene.add(hero); // 32 pixels at 100 pixels per meter: 0.32 meters tall, feet on y = 0.
 * }</pre>
 *
 * <h2>Frames and animations</h2>
 *
 * <p>The sprite is its own {@link FlixelAnimationTarget}: it holds its graphic and frames itself, and {@link #animation}
 * is a {@link FlixelAnimationController} built for it, the same controller a 2D sprite uses. Loading a graphic, cutting
 * it into frames, reading a Sparrow atlas and playing animations therefore behave exactly like in 2D, and
 * {@link #update(float)} advances the animation. The sprite shows the current frame ({@link #getCurrentFrame()}),
 * including trimmed atlas frames (placed inside their untrimmed box like in 2D), frames packed rotated in their atlas,
 * and the per-animation offsets of {@code animation.addOffset(...)}, which are measured in pixels of the frame and
 * turned into meters through the pixels per unit.
 *
 * <h2>Size and anchor</h2>
 *
 * <p>A frame's size in pixels becomes a size in meters through {@link #getPixelsPerUnit()} ({@value
 * #DEFAULT_PIXELS_PER_UNIT} by default, so a 100 pixel tall frame is 1 meter tall), then the object's scale. The
 * position is the sprite's anchor ({@link #setAnchor(float, float)}), measured in the untrimmed frame from its
 * bottom-left corner: by default the bottom center, so a character placed at {@code y = 0} stands on a floor at
 * {@code y = 0}.
 *
 * <h2>Facing the camera</h2>
 *
 * <p>{@link #setBillboard(Billboard)} chooses how the picture turns. {@link Billboard#CYLINDRICAL} (the default) turns
 * it around the up axis only, so it always stands upright, like the enemies of classic sprite-based shooters.
 * {@link Billboard#SPHERICAL} keeps it parallel to the screen, so it always faces the camera, even from above.
 * {@link Billboard#NONE} uses the object's own rotation, for pictures that stay put, like a poster on a wall. The
 * turn is worked out while the scene draws, from the camera of that scene, so one sprite seen by two scenes faces
 * both cameras; it allocates nothing.
 *
 * <h2>How it is drawn</h2>
 *
 * <p>Every sprite draws the same shared quad mesh ({@link #getQuad()}), with a material it owns: unlit, double-sided
 * and in {@link FlixelMaterial.AlphaMode#MASK} mode, so the transparent pixels of pixel art are cut out with sharp
 * edges and the rest is solid and needs no sorting. The frame, the flips and the tint are not part of the material:
 * they travel with each draw (see {@link FlixelWgsl3d}), so sprites never change their material while drawing, and
 * every sprite with the same alpha mode and lighting shares one GPU pipeline. Use {@link #setAlphaMode} with
 * {@link FlixelMaterial.AlphaMode#BLEND} for soft edges or to fade a sprite out with {@link #setAlpha(float)}, and
 * {@link #setLit(boolean)} to let the scene's lights shade it. The texture is sampled with sharp pixels unless
 * {@link #setAntialiasing(boolean)} turns smoothing on, like a 2D sprite.
 *
 * <p>Sprites are culled and sorted like any mesh: a sprite out of the camera's view costs nothing on the GPU, and
 * blended sprites are drawn from the farthest to the nearest.
 *
 * <h2>Hitbox</h2>
 *
 * <p>Loading a graphic sizes the hitbox to the frame with {@link #updateHitbox()}: as wide and deep as the frame is
 * wide, as tall as it is tall, and placed around the picture's anchor. Call it again after scaling the sprite or
 * changing its anchor or its pixels per unit.
 */
public class FlixelSprite3d extends FlixelObject3d implements FlixelAnimationTarget {

  /** How many pixels of a frame make one meter, unless {@link #setPixelsPerUnit(float)} says otherwise. */
  public static final float DEFAULT_PIXELS_PER_UNIT = 100f;

  /** The alpha below which pixels are cut out by a new sprite's material. */
  public static final float DEFAULT_ALPHA_CUTOFF = 0.5f;

  private static final float[] AXES = new float[9];
  @Nullable
  private static FlixelMesh quad;

  /**
   * The animations of this sprite, the same controller a 2D sprite has. Add clips and play them here; the sprite
   * advances it in {@link #update(float)}.
   */
  public final FlixelAnimationController animation = new FlixelAnimationController(this);

  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
  private final FlixelMatrix drawMatrix = new FlixelMatrix();
  private final float[] extras = new float[FlixelRenderer3d.EXTRA_FLOATS];
  private FlixelMaterial material;
  private Billboard billboard = Billboard.CYLINDRICAL;
  @Nullable
  private FlixelGraphic graphic;
  // Graphics of atlases merged onto the first one, each holding one reference until it is released.
  @Nullable
  private FlixelArray<FlixelGraphic> secondaryGraphics;
  @Nullable
  private FlixelArray<FlixelFrame> atlasFrames;
  private FlixelFrame @Nullable [][] frames;
  @Nullable
  private FlixelFrame currentFrame;
  private float pixelsPerUnit = DEFAULT_PIXELS_PER_UNIT;
  private float anchorX = 0.5f;
  private float anchorY;
  private float frameOffsetX;
  private float frameOffsetY;

  private boolean ownsMaterial = true;
  private boolean flipX;
  private boolean flipY;
  private boolean antialiasing;

  /** Creates a sprite at the origin with no graphic. It draws nothing until a graphic is loaded. */
  public FlixelSprite3d() {
    this(0f, 0f, 0f);
  }

  /**
   * Creates a sprite with no graphic at the given position.
   *
   * @param x The x position of the anchor, in meters.
   * @param y The y position of the anchor, in meters.
   * @param z The z position of the anchor, in meters.
   */
  public FlixelSprite3d(float x, float y, float z) {
    super(x, y, z);
    material = createMaterial(FlixelShader3d.unlit());
  }

  /**
   * Creates a sprite at the given position showing a whole image.
   *
   * @param x The x position of the anchor, in meters.
   * @param y The y position of the anchor, in meters.
   * @param z The z position of the anchor, in meters.
   * @param graphic The image file to show, loaded with {@link #loadGraphic(FlixelFile)}.
   */
  public FlixelSprite3d(float x, float y, float z, @NotNull FlixelFile graphic) {
    this(x, y, z);
    loadGraphic(graphic);
  }

  /**
   * Returns the quad every sprite draws: a 1 by 1 meter square in the xy plane from {@code (0, 0)} to
   * {@code (1, 1)}, facing {@code +z}, with the top-left of the texture at its top-left corner.
   *
   * <p>It is shared by every sprite and created once. Do not destroy it.
   *
   * @return The shared sprite quad.
   */
  public static @NotNull FlixelMesh getQuad() {
    FlixelMesh shared = quad;
    if (shared == null || shared.isDestroyed()) {
      shared = new FlixelMesh(new float[] {
          0f, 0f, 0f, 0f, 0f, 1f, 0f, 1f,
          1f, 0f, 0f, 0f, 0f, 1f, 1f, 1f,
          1f, 1f, 0f, 0f, 0f, 1f, 1f, 0f,
          0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f,
      }, new int[] { 0, 1, 2, 0, 2, 3 });
      quad = shared;
    }
    return shared;
  }

  /**
   * Loads an image through {@code Flixel.assets} and shows all of it, like {@link FlixelSprite#loadGraphic(FlixelFile)}.
   *
   * @param file The image file, such as a {@code .png}.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadGraphic(@NotNull FlixelFile file) {
    FlixelGraphic loaded = acquire(file);
    FlixelTexture texture = loaded.getTexture();
    return loadGraphic(loaded, texture.getWidth(), texture.getHeight());
  }

  /**
   * Shows all of a graphic that is already loaded.
   *
   * @param graphic The graphic. The sprite takes over one reference, like {@link FlixelSprite#loadGraphic(FlixelGraphic)}.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadGraphic(@NotNull FlixelGraphic graphic) {
    FlixelTexture texture = Objects.requireNonNull(graphic, "The graphic cannot be null.").getTexture();
    return loadGraphic(graphic, texture.getWidth(), texture.getHeight());
  }

  /**
   * Loads a sprite sheet through {@code Flixel.assets} and cuts it into frames as wide as {@code frameWidth} and as
   * tall as the image.
   *
   * @param file The image file, such as a {@code .png}.
   * @param frameWidth The width of each frame, in pixels.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadGraphic(@NotNull FlixelFile file, int frameWidth) {
    FlixelGraphic loaded = acquire(file);
    return loadGraphic(loaded, frameWidth, loaded.getTexture().getHeight());
  }

  /**
   * Loads a sprite sheet through {@code Flixel.assets} and cuts it into a grid of frames, row by row from the
   * top-left, like {@link FlixelSprite#loadGraphic(FlixelFile, int, int)}. The frames are numbered in that order for
   * {@code animation.add(...)}.
   *
   * @param file The image file, such as a {@code .png}.
   * @param frameWidth The width of each frame, in pixels.
   * @param frameHeight The height of each frame, in pixels.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadGraphic(@NotNull FlixelFile file, int frameWidth, int frameHeight) {
    return loadGraphic(acquire(file), frameWidth, frameHeight);
  }

  /**
   * Cuts a graphic that is already loaded into a grid of frames, row by row from the top-left.
   *
   * @param graphic The graphic. The sprite takes over one reference, like a 2D sprite.
   * @param frameWidth The width of each frame, in pixels.
   * @param frameHeight The height of each frame, in pixels.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadGraphic(@NotNull FlixelGraphic graphic, int frameWidth, int frameHeight) {
    FlixelFrame[][] grid = splitFrames(Objects.requireNonNull(graphic, "The graphic cannot be null.").getTexture(),
        frameWidth, frameHeight);
    replaceGraphic(graphic);
    frames = grid;
    atlasFrames = null;
    currentFrame = grid[0][0];
    animation.clear();
    setAntialiasing(antialiasing);
    return updateHitbox();
  }

  /**
   * Loads a Sparrow atlas (an image and the {@code .xml} file next to it with the same name) and shows its first
   * frame, like {@code sprite.ensureAnimation().addSparrowFrames(file)} on a 2D sprite. Add clips by name with
   * {@code animation.addByPrefix(...)}. Calling it again adds the frames of another atlas to the ones the sprite
   * already has, so one sprite can play clips from several sheets.
   *
   * <pre>{@code
   * FlixelSprite3d bird = new FlixelSprite3d().loadSparrowAtlas(Flixel.files.internal("images/bird"));
   * bird.animation.addByPrefix("fly", "bird fly", 24, true);
   * bird.animation.play("fly");
   * }</pre>
   *
   * @param file The atlas, without an extension ({@code images/bird} reads {@code images/bird.png} and
   *     {@code images/bird.xml}).
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadSparrowAtlas(@NotNull FlixelFile file) {
    animation.addSparrowFrames(Objects.requireNonNull(file, "The atlas file cannot be null."));
    return updateHitbox();
  }

  /**
   * Shows frames that were already cut from a graphic, for example by an atlas parser such as
   * {@link FlixelAnimationController#parseSparrowFrames}. The animations are cleared and the first frame is shown.
   *
   * @param graphic The graphic the frames come from. The sprite takes over one reference.
   * @param frames The frames, in the order {@code animation.addFromAtlas(...)} numbers them.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d loadFrames(@NotNull FlixelGraphic graphic, @NotNull FlixelArray<FlixelFrame> frames) {
    applySparrowAtlas(graphic, frames);
    return this;
  }

  /**
   * Replaces the sprite's frames with a newly loaded atlas and shows its first frame. Called by {@link #animation}
   * when the first atlas is loaded; game code uses {@link #loadSparrowAtlas(FlixelFile)} or
   * {@link #loadFrames(FlixelGraphic, FlixelArray)} instead.
   *
   * <p>The sprite takes over the reference its loader retained on {@code newGraphic}, releases the graphics it held
   * before, clears its animations and sizes its hitbox to the first frame. An empty atlas shows nothing.
   *
   * @param newGraphic The graphic backing {@code parsedFrames}, already retained by its loader.
   * @param parsedFrames The parsed atlas frames, which may be empty. The sprite keeps this array.
   */
  @Override
  public void applySparrowAtlas(@NotNull FlixelGraphic newGraphic, @NotNull FlixelArray<FlixelFrame> parsedFrames) {
    Objects.requireNonNull(newGraphic, "The graphic cannot be null.");
    Objects.requireNonNull(parsedFrames, "The frames cannot be null.");
    replaceGraphic(newGraphic);
    atlasFrames = parsedFrames;
    frames = null;
    currentFrame = parsedFrames.isEmpty() ? null : parsedFrames.first();
    animation.clear();
    setAntialiasing(antialiasing);
    updateHitbox();
  }

  /**
   * Adds the frames of another atlas to the ones the sprite already has, keeping its clips and the frame it shows.
   * Called by {@link #animation} when another atlas is loaded onto a sprite that has one.
   *
   * <p>The sprite takes over the reference its loader retained on {@code newGraphic} and releases it when the sprite
   * is destroyed or loads a new graphic, so the merged sheet's texture stays loaded while its frames can be shown.
   *
   * @param newGraphic The graphic backing {@code parsedFrames}, already retained by its loader.
   * @param parsedFrames The frames to append, which may be empty.
   */
  @Override
  public void mergeSparrowAtlas(@NotNull FlixelGraphic newGraphic, @NotNull FlixelArray<FlixelFrame> parsedFrames) {
    Objects.requireNonNull(newGraphic, "The graphic cannot be null.");
    Objects.requireNonNull(parsedFrames, "The frames cannot be null.");
    if (secondaryGraphics == null) {
      secondaryGraphics = new FlixelArray<>(2);
    }
    secondaryGraphics.add(newGraphic);
    if (newGraphic.isLoaded()) {
      newGraphic.getTexture().setSmooth(antialiasing);
    }
    if (atlasFrames == null) {
      atlasFrames = parsedFrames;
    } else {
      atlasFrames.addAll(parsedFrames);
    }
  }

  /**
   * Updates the sprite's motion like any {@link FlixelObject3d}, then advances its animation.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  @Override
  public void update(float elapsed) {
    super.update(elapsed);
    animation.update(elapsed);
  }

  /**
   * Draws the current frame on the shared quad, turned as {@link #getBillboard()} says toward the camera of the
   * scene being drawn. Nothing is drawn when the sprite is hidden or has no frame, nor in the shadow pass when it
   * does not cast shadows ({@link #isCastShadows()}). In the shadow pass the picture still faces the scene's camera,
   * so its shadow is the shape the camera sees, squeezed when the light comes from the side.
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {
    FlixelScene3d scene = renderer.getScene();
    if (!visible || scene == null || renderer.isShadowPass() && !isCastShadows()
        || !getDrawMatrix(scene.getCamera(), drawMatrix)) {
      return;
    }
    FlixelFrame frame = currentFrame;
    FlixelTexture texture = frame.getTexture();
    // A sprite whose frames come from several sheets switches textures with its frame.
    if (material.getTexture() != texture) {
      material.setTexture(texture);
    }
    extras[0] = color.getRed();
    extras[1] = color.getGreen();
    extras[2] = color.getBlue();
    extras[3] = color.getAlpha();
    writeTextureTransform(frame, flipX, flipY, extras, 4);
    renderer.submit(getQuad(), material, drawMatrix, FlixelRenderer3d.isMirrored(drawMatrix), extras,
        FlixelRenderer3d.NO_OUTLINE, isReceiveShadows());
  }

  /**
   * Writes the matrix the current frame is drawn with, as seen from a camera: it places the shared quad
   * ({@link #getQuad()}) where the frame shows, sized in meters and turned as {@link #getBillboard()} says.
   *
   * <p>The renderer calls this while drawing. It is public so that games and tools can place things exactly on a
   * sprite (for example a speech bubble above its head).
   *
   * @param camera The camera the sprite is seen through.
   * @param out Receives the matrix. It is left alone when this returns {@code false}.
   * @return {@code false} when the sprite has no frame to show.
   */
  public boolean getDrawMatrix(@NotNull FlixelCamera3d camera, @NotNull FlixelMatrix out) {
    FlixelFrame frame = currentFrame;
    if (frame == null || frame.originalWidth <= 0 || frame.originalHeight <= 0) {
      return false;
    }
    int sourceWidth = frame.originalWidth;
    int sourceHeight = frame.originalHeight;
    int regionWidth = frame.rotated ? frame.getRegionHeight() : frame.getRegionWidth();
    int regionHeight = frame.rotated ? frame.getRegionWidth() : frame.getRegionHeight();
    // Where the region sits in its untrimmed box, in pixels from the box's top-left corner (y down), like in 2D.
    float left = FlixelFrame.regionInsetX(sourceWidth, regionWidth, frame.offsetX, flipX) - frameOffsetX;
    float top = FlixelFrame.regionInsetY(sourceHeight, regionHeight, frame.offsetY, flipY) - frameOffsetY;
    // The same rectangle in meters, from the anchor, with y up.
    float ppu = pixelsPerUnit;
    float quadX = (left - anchorX * sourceWidth) / ppu;
    float quadY = (sourceHeight - top - regionHeight - anchorY * sourceHeight) / ppu;
    float quadWidth = regionWidth / ppu;
    float quadHeight = regionHeight / ppu;

    float[] w = getWorldMatrix().val;
    float px = w[FlixelMatrix.M03];
    float py = w[FlixelMatrix.M13];
    float pz = w[FlixelMatrix.M23];
    float[] axes = AXES;
    if (!billboardAxes(billboard, w, camera, getScaleX(), getScaleY(), getScaleZ(), axes)) {
      return false;
    }
    float ax = axes[0];
    float ay = axes[1];
    float az = axes[2];
    float bx = axes[3];
    float by = axes[4];
    float bz = axes[5];
    float cx = axes[6];
    float cy = axes[7];
    float cz = axes[8];
    float[] m = out.val;
    m[FlixelMatrix.M00] = ax * quadWidth;
    m[FlixelMatrix.M10] = ay * quadWidth;
    m[FlixelMatrix.M20] = az * quadWidth;
    m[FlixelMatrix.M30] = 0f;
    m[FlixelMatrix.M01] = bx * quadHeight;
    m[FlixelMatrix.M11] = by * quadHeight;
    m[FlixelMatrix.M21] = bz * quadHeight;
    m[FlixelMatrix.M31] = 0f;
    m[FlixelMatrix.M02] = cx;
    m[FlixelMatrix.M12] = cy;
    m[FlixelMatrix.M22] = cz;
    m[FlixelMatrix.M32] = 0f;
    m[FlixelMatrix.M03] = px + ax * quadX + bx * quadY;
    m[FlixelMatrix.M13] = py + ay * quadX + by * quadY;
    m[FlixelMatrix.M23] = pz + az * quadX + bz * quadY;
    m[FlixelMatrix.M33] = 1f;
    return true;
  }

  /**
   * Sizes the hitbox to the current frame: as wide and deep as the frame is wide, as tall as it is tall (both in
   * meters, times the absolute scale), and centered on the frame's untrimmed box around the anchor.
   *
   * <p>A sprite without a frame gets an empty hitbox. Like every hitbox, it stays axis-aligned and does not turn
   * with the picture.
   *
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d updateHitbox() {
    FlixelFrame frame = currentFrame;
    if (frame == null) {
      return setHitbox(0f, 0f, 0f);
    }
    float width = frame.originalWidth / pixelsPerUnit * Math.abs(getScaleX());
    float height = frame.originalHeight / pixelsPerUnit * Math.abs(getScaleY());
    return setHitbox(width, height, width, (0.5f - anchorX) * width, (0.5f - anchorY) * height, 0f);
  }

  /**
   * Fits the hitbox to the frame being shown, through {@link #updateHitbox()}.
   *
   * <p>{@link #animation} calls this when an atlas clip starts, so the hitbox follows whichever clip is playing.
   */
  @Override
  public void fitHitboxToFrame() {
    updateHitbox();
  }

  /**
   * Centers the picture on the hitbox, using the untrimmed size of {@code frame}. {@link #animation} calls this from
   * {@code animation.centerOffsets(...)} with the current frame.
   *
   * <p>A 3D sprite places both its picture and its hitbox around its anchor, so this works in the sprite's own
   * units: the hitbox (in meters) is measured in pixels of the frame from the anchor, through the pixels per unit
   * and the scale, and the offset ({@link #setOffset(float, float)}) is set so the middle of the frame's untrimmed box
   * lands on the middle of the hitbox. With a hitbox from {@link #updateHitbox()}, which already surrounds the
   * untrimmed box, the offset becomes {@code (0, 0)}. Nothing changes while the x or y scale is zero.
   *
   * <p>With {@code adjustPosition}, the picture stays where it was in the world, and the sprite (with its hitbox)
   * moves along the x and y axes of its parent instead, so the hitbox ends up centered on the picture. The move
   * follows the picture exactly when the picture faces along the z axis, as an unturned sprite or a sprite seen by
   * a camera looking along z does.
   *
   * @param frame The frame to center on.
   * @param adjustPosition Whether to move the sprite instead of the picture.
   */
  @Override
  public void centerOnFrame(@NotNull FlixelFrame frame, boolean adjustPosition) {
    float scaleX = getScaleX();
    float scaleY = getScaleY();
    if (scaleX == 0f || scaleY == 0f) {
      return;
    }
    float ppu = pixelsPerUnit;
    float sourceWidth = frame.originalWidth;
    float sourceHeight = frame.originalHeight;
    // The hitbox in pixels of the frame, from the anchor, with y up. A negative scale mirrors the picture, so the
    // hitbox's center is mirrored with it.
    float hitWidth = getWidth() * ppu / Math.abs(scaleX);
    float hitHeight = getHeight() * ppu / Math.abs(scaleY);
    float hitLeft = getHitboxOffsetX() * ppu / scaleX - hitWidth * 0.5f;
    float hitBottom = getHitboxOffsetY() * ppu / scaleY - hitHeight * 0.5f;
    // A positive x offset moves the picture left and a positive y offset moves it up, like in 2D.
    float x = -anchorX * sourceWidth - hitLeft + FlixelAnimationController.centeredOffset(sourceWidth, hitWidth);
    float y = hitBottom + anchorY * sourceHeight - FlixelAnimationController.centeredOffset(sourceHeight, hitHeight);
    if (adjustPosition) {
      translate((x - frameOffsetX) * scaleX / ppu, (frameOffsetY - y) * scaleY / ppu, 0f);
    }
    setOffset(x, y);
  }

  /**
   * Destroys the sprite: releases its graphics, clears its frames and animations and destroys the material it owns.
   * A material set with {@link #setMaterial(FlixelMaterial)} is left alone, because it may be shared.
   *
   * <p>Every graphic is released once; destroying the sprite again releases nothing more.
   */
  @Override
  public void destroy() {
    super.destroy();
    animation.clear();
    releaseGraphics();
    atlasFrames = null;
    frames = null;
    currentFrame = null;
    frameOffsetX = 0f;
    frameOffsetY = 0f;
    if (ownsMaterial) {
      material.destroy();
    }
  }

  /**
   * Writes the three axes a picture is placed along: right, up and back, three floats each, as {@link #getBillboard()}
   * describes. {@link Billboard#NONE} uses the first three columns of the world matrix; the other modes use the
   * camera, times the scales. {@link FlixelSpriteBatch3d} shares this math.
   *
   * @param billboard How the picture turns.
   * @param world The world matrix values of the object.
   * @param camera The camera the picture is seen through.
   * @param sx The x scale, for the billboard modes.
   * @param sy The y scale, for the billboard modes.
   * @param sz The z scale, for the billboard modes.
   * @param out Receives nine floats.
   * @return {@code false} when the camera's axes are degenerate and no picture can be placed.
   */
  static boolean billboardAxes(Billboard billboard, float[] world, FlixelCamera3d camera, float sx, float sy,
      float sz, float[] out) {
    float ax;
    float ay;
    float az;
    float bx;
    float by;
    float bz;
    float cx;
    float cy;
    float cz;
    if (billboard == Billboard.NONE) {
      ax = world[FlixelMatrix.M00];
      ay = world[FlixelMatrix.M10];
      az = world[FlixelMatrix.M20];
      bx = world[FlixelMatrix.M01];
      by = world[FlixelMatrix.M11];
      bz = world[FlixelMatrix.M21];
      cx = world[FlixelMatrix.M02];
      cy = world[FlixelMatrix.M12];
      cz = world[FlixelMatrix.M22];
    } else {
      float[] c = camera.getWorldMatrix().val;
      if (billboard == Billboard.SPHERICAL) {
        // The camera's own right, up and back axes: the picture stays parallel to the screen.
        float rx = c[FlixelMatrix.M00];
        float ry = c[FlixelMatrix.M10];
        float rz = c[FlixelMatrix.M20];
        float ux = c[FlixelMatrix.M01];
        float uy = c[FlixelMatrix.M11];
        float uz = c[FlixelMatrix.M21];
        float fx = c[FlixelMatrix.M02];
        float fy = c[FlixelMatrix.M12];
        float fz = c[FlixelMatrix.M22];
        float r = length(rx, ry, rz);
        float u = length(ux, uy, uz);
        float f = length(fx, fy, fz);
        if (r == 0f || u == 0f || f == 0f) {
          return false;
        }
        ax = rx / r * sx;
        ay = ry / r * sx;
        az = rz / r * sx;
        bx = ux / u * sy;
        by = uy / u * sy;
        bz = uz / u * sy;
        cx = fx / f * sz;
        cy = fy / f * sz;
        cz = fz / f * sz;
      } else {
        // Only the camera's heading counts: its back axis flattened onto the ground. When the camera looks
        // straight down, its up axis (which then points ahead of it) gives the heading instead.
        float fx = c[FlixelMatrix.M02];
        float fz = c[FlixelMatrix.M22];
        float f = length(fx, 0f, fz);
        if (f < 1e-4f * length(c[FlixelMatrix.M02], c[FlixelMatrix.M12], fz)) {
          fx = -c[FlixelMatrix.M01];
          fz = -c[FlixelMatrix.M21];
          f = length(fx, 0f, fz);
        }
        if (f == 0f) {
          return false;
        }
        fx /= f;
        fz /= f;
        // Right is up crossed with forward, so the three axes stay right-handed.
        ax = fz * sx;
        ay = 0f;
        az = -fx * sx;
        bx = 0f;
        by = sy;
        bz = 0f;
        cx = fx * sz;
        cy = 0f;
        cz = fz * sz;
      }
    }
    out[0] = ax;
    out[1] = ay;
    out[2] = az;
    out[3] = bx;
    out[4] = by;
    out[5] = bz;
    out[6] = cx;
    out[7] = cy;
    out[8] = cz;
    return true;
  }

  /**
   * Writes the texture coordinate transform that shows a frame on the shared quad: two rows {@code (a, b, c)} for
   * {@code u = a * s + b * t + c} and {@code v} likewise, where {@code (s, t)} is the quad's own texture coordinate.
   * It handles flips and frames packed rotated 90 degrees clockwise in their atlas.
   *
   * @param frame The frame to show.
   * @param flipX Whether to mirror it left to right.
   * @param flipY Whether to mirror it top to bottom.
   * @param out Receives six floats.
   * @param at Where in {@code out} to start.
   */
  static void writeTextureTransform(FlixelFrame frame, boolean flipX, boolean flipY, float[] out, int at) {
    float u = frame.getU();
    float v = frame.getV();
    float du = frame.getU2() - u;
    float dv = frame.getV2() - v;
    // The shown point of the picture is (s0 + ss * s, t0 + st * t), which mirrors s or t when flipped.
    float s0 = flipX ? 1f : 0f;
    float ss = flipX ? -1f : 1f;
    float t0 = flipY ? 1f : 0f;
    float st = flipY ? -1f : 1f;
    if (frame.rotated) {
      // Turned clockwise in the atlas: the picture's left edge is the region's top edge, and its top edge is the
      // region's right edge.
      out[at] = 0f;
      out[at + 1] = -du * st;
      out[at + 2] = u + du - du * t0;
      out[at + 3] = dv * ss;
      out[at + 4] = 0f;
      out[at + 5] = v + dv * s0;
    } else {
      out[at] = du * ss;
      out[at + 1] = 0f;
      out[at + 2] = u + du * s0;
      out[at + 3] = 0f;
      out[at + 4] = dv * st;
      out[at + 5] = v + dv * t0;
    }
  }

  private static float length(float x, float y, float z) {
    return (float) Math.sqrt(x * x + y * y + z * z);
  }

  private static FlixelGraphic acquire(FlixelFile file) {
    Objects.requireNonNull(file, "The graphic file cannot be null.");
    return Flixel.assets.<FlixelGraphic>get(file.getPath()).retain().get();
  }

  // Cuts a texture into a grid of equally sized frames, row by row from the top-left, like a 2D sprite. It only runs
  // while a graphic loads, never every frame.
  @SuppressWarnings("jlint:hot-path-allocation")
  static FlixelFrame[][] splitFrames(FlixelTexture texture, int frameWidth, int frameHeight) {
    int columns = Math.max(1, texture.getWidth() / Math.max(1, frameWidth));
    int rows = Math.max(1, texture.getHeight() / Math.max(1, frameHeight));
    FlixelFrame[][] out = new FlixelFrame[rows][];
    for (int i = 0; i < rows; i++) {
      FlixelFrame[] row = new FlixelFrame[columns];
      for (int j = 0; j < columns; j++) {
        row[j] = new FlixelFrame(texture, j * frameWidth, i * frameHeight, frameWidth, frameHeight);
      }
      out[i] = row;
    }
    return out;
  }

  // Lets go of every graphic the sprite holds and takes over the caller's reference to the new one.
  private void replaceGraphic(FlixelGraphic newGraphic) {
    releaseGraphics();
    graphic = newGraphic;
  }

  // Releases the reference the sprite holds on each of its graphics, exactly once.
  private void releaseGraphics() {
    FlixelArray<FlixelGraphic> secondary = secondaryGraphics;
    if (secondary != null) {
      for (int i = 0; i < secondary.getSize(); i++) {
        secondary.get(i).release();
      }
      secondaryGraphics = null;
    }
    if (graphic != null) {
      graphic.release();
      graphic = null;
    }
  }

  private FlixelMaterial createMaterial(FlixelShader3d shader) {
    FlixelMaterial created = new FlixelMaterial(shader).setDoubleSided(true)
        .setAlphaMode(FlixelMaterial.AlphaMode.MASK).setAlphaCutoff(DEFAULT_ALPHA_CUTOFF);
    if (material != null) {
      created.setAlphaMode(material.getAlphaMode()).setAlphaCutoff(material.getAlphaCutoff())
          .setFilter(material.getFilter()).setWrap(material.getWrapU(), material.getWrapV())
          .setDoubleSided(material.isDoubleSided()).setTexture(material.getTexture());
    }
    return created;
  }

  @Override
  public @NotNull FlixelSprite3d setPosition(float x, float y, float z) {
    super.setPosition(x, y, z);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setX(float x) {
    super.setX(x);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setY(float y) {
    super.setY(y);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setZ(float z) {
    super.setZ(z);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d translate(float dx, float dy, float dz) {
    super.translate(dx, dy, dz);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setScale(float scale) {
    super.setScale(scale);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setScale(float scaleX, float scaleY, float scaleZ) {
    super.setScale(scaleX, scaleY, scaleZ);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setRotation(@NotNull FlixelQuaternion rotation) {
    super.setRotation(rotation);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d rotate(float axisX, float axisY, float axisZ, float degrees) {
    super.rotate(axisX, axisY, axisZ, degrees);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d rotateRad(float axisX, float axisY, float axisZ, float radians) {
    super.rotateRad(axisX, axisY, axisZ, radians);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngles(float degreesX, float degreesY, float degreesZ) {
    super.setAngles(degreesX, degreesY, degreesZ);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAnglesRad(float radiansX, float radiansY, float radiansZ) {
    super.setAnglesRad(radiansX, radiansY, radiansZ);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngleX(float degrees) {
    super.setAngleX(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngleXRad(float radians) {
    super.setAngleXRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngleY(float degrees) {
    super.setAngleY(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngleYRad(float radians) {
    super.setAngleYRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngleZ(float degrees) {
    super.setAngleZ(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAngleZRad(float radians) {
    super.setAngleZRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setVelocity(float velocityX, float velocityY, float velocityZ) {
    super.setVelocity(velocityX, velocityY, velocityZ);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d lookAt(float targetX, float targetY, float targetZ) {
    super.lookAt(targetX, targetY, targetZ);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setHitbox(float width, float height, float depth) {
    super.setHitbox(width, height, depth);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setHitbox(
      float width, float height, float depth, float offsetX, float offsetY, float offsetZ) {
    super.setHitbox(width, height, depth, offsetX, offsetY, offsetZ);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setImmovable(boolean immovable) {
    super.setImmovable(immovable);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setElasticity(float elasticity) {
    super.setElasticity(elasticity);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setMass(float mass) {
    super.setMass(mass);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setAllowCollisions(int allowCollisions) {
    super.setAllowCollisions(allowCollisions);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setSolid(boolean solid) {
    super.setSolid(solid);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setCastShadows(boolean castShadows) {
    super.setCastShadows(castShadows);
    return this;
  }

  @Override
  public @NotNull FlixelSprite3d setReceiveShadows(boolean receiveShadows) {
    super.setReceiveShadows(receiveShadows);
    return this;
  }

  /**
   * Chooses whether the scene's ambient color and lights shade the sprite.
   *
   * <p>Sprites are unlit by default, so pixel art keeps the exact colors it was drawn with. A lit sprite is shaded
   * as a flat card facing where it is turned. The sprite's own material is replaced by one with the built-in lit or
   * unlit shader that keeps its alpha mode, filter and other settings; a material set with
   * {@link #setMaterial(FlixelMaterial)} is replaced too, but not destroyed.
   *
   * @param lit {@code true} to light the sprite.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setLit(boolean lit) {
    FlixelShader3d shader = lit ? FlixelShader3d.lit() : FlixelShader3d.unlit();
    if (material.getShader() == shader) {
      return this;
    }
    FlixelMaterial created = createMaterial(shader);
    if (ownsMaterial) {
      material.destroy();
    }
    material = created;
    ownsMaterial = true;
    return this;
  }

  /**
   * Returns whether the sprite is drawn with the built-in lit shader.
   *
   * @return {@code true} when the scene's lights shade the sprite.
   */
  public boolean isLit() {
    return material.getShader() == FlixelShader3d.lit();
  }

  /**
   * Sets how the alpha of the picture is used, on the sprite's material.
   *
   * <p>{@link FlixelMaterial.AlphaMode#MASK} (the default) cuts out pixels whose alpha is below the cutoff, which
   * suits pixel art. {@link FlixelMaterial.AlphaMode#BLEND} gives soft edges and lets {@link #setAlpha(float)} fade
   * the sprite, at the cost of sorting. {@link FlixelMaterial.AlphaMode#OPAQUE} ignores alpha.
   *
   * @param alphaMode The alpha mode.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setAlphaMode(@NotNull FlixelMaterial.AlphaMode alphaMode) {
    material.setAlphaMode(alphaMode);
    return this;
  }

  /**
   * Returns how the alpha of the picture is used, read from the sprite's material.
   *
   * @return The material's alpha mode.
   */
  public @NotNull FlixelMaterial.AlphaMode getAlphaMode() {
    return material.getAlphaMode();
  }

  /**
   * Sets the anchor: the point of the frame that sits at the sprite's position and that scaling and billboarding
   * turn around.
   *
   * <p>It is measured in the untrimmed frame, from its bottom-left corner, as a fraction of its size: {@code (0, 0)}
   * is the bottom-left corner, {@code (0.5, 0)} (the default) the middle of the bottom edge, where a character's feet
   * are, and {@code (0.5, 0.5)} the center, for things that float, such as a coin.
   *
   * @param x The fraction of the width, from the left.
   * @param y The fraction of the height, from the bottom.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setAnchor(float x, float y) {
    anchorX = x;
    anchorY = y;
    return this;
  }

  /**
   * Sets how many pixels of a frame make one meter.
   *
   * @param pixelsPerUnit The number of pixels per meter, {@value #DEFAULT_PIXELS_PER_UNIT} by default.
   * @return This sprite, for chaining.
   * @throws IllegalArgumentException If the value is not above zero.
   */
  public @NotNull FlixelSprite3d setPixelsPerUnit(float pixelsPerUnit) {
    if (!(pixelsPerUnit > 0f) || Float.isInfinite(pixelsPerUnit)) {
      throw new IllegalArgumentException("Pixels per unit must be above zero, not " + pixelsPerUnit + ".");
    }
    this.pixelsPerUnit = pixelsPerUnit;
    return this;
  }

  /**
   * Chooses how the picture turns toward the camera (see {@link Billboard}).
   *
   * <p>In {@link Billboard#SPHERICAL} and {@link Billboard#CYLINDRICAL} modes the object's rotation is ignored, and
   * so are the rotation and scale of a parent: only the world position and the sprite's own scale are used.
   *
   * @param billboard The billboard mode.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setBillboard(@NotNull Billboard billboard) {
    this.billboard = Objects.requireNonNull(billboard, "The billboard mode cannot be null.");
    return this;
  }

  /**
   * Draws the sprite with another material, for example a custom shader, or one material shared by many sprites of
   * the same sheet. The sprite does not own it, so destroying the sprite leaves it alone.
   *
   * <p>The sprite sets the material's texture to the texture of its current frame while drawing, so share one
   * material only between sprites whose frames come from the same texture.
   *
   * @param material The material.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setMaterial(@NotNull FlixelMaterial material) {
    Objects.requireNonNull(material, "The material cannot be null.");
    if (material == this.material) {
      return this;
    }
    if (ownsMaterial) {
      this.material.destroy();
    }
    this.material = material;
    ownsMaterial = false;
    return this;
  }

  /**
   * Chooses smooth or sharp sampling, exactly like {@link FlixelSprite#setAntialiasing(boolean)}: it sets the smooth
   * flag of the sprite's textures, which a sprite material follows.
   *
   * @param antialiasing {@code true} for smooth pixels, {@code false} (the default) for sharp ones.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setAntialiasing(boolean antialiasing) {
    this.antialiasing = antialiasing;
    if (graphic != null && graphic.isLoaded()) {
      graphic.getTexture().setSmooth(antialiasing);
    }
    FlixelArray<FlixelGraphic> secondary = secondaryGraphics;
    if (secondary != null) {
      for (int i = 0; i < secondary.getSize(); i++) {
        FlixelGraphic merged = secondary.get(i);
        if (merged.isLoaded()) {
          merged.getTexture().setSmooth(antialiasing);
        }
      }
    }
    return this;
  }

  /**
   * Mirrors the picture on both axes at once.
   *
   * @param x {@code true} to mirror it left to right.
   * @param y {@code true} to mirror it top to bottom.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d flip(boolean x, boolean y) {
    flipX = x;
    flipY = y;
    return this;
  }

  /**
   * Returns the alpha of the tint.
   *
   * @return The alpha, from 0 (invisible) to 1.
   */
  public float getAlpha() {
    return color.getAlpha();
  }

  /**
   * Sets the alpha of the tint. In the default {@link FlixelMaterial.AlphaMode#MASK} mode, a sprite whose alpha
   * drops below the cutoff disappears at once; use {@link FlixelMaterial.AlphaMode#BLEND} to fade it smoothly.
   *
   * @param alpha The alpha, from 0 (invisible) to 1.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setAlpha(float alpha) {
    color.setAlpha(alpha);
    return this;
  }

  /**
   * Sets the tint by copying another color, like a 2D sprite's color. Its alpha fades the sprite.
   *
   * @param color The new tint.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setColor(@NotNull FlixelColor color) {
    this.color.set(color);
    return this;
  }

  /**
   * Sets the tint from its components.
   *
   * @param r The red component, from 0 to 1.
   * @param g The green component, from 0 to 1.
   * @param b The blue component, from 0 to 1.
   * @param a The alpha component, from 0 to 1.
   * @return This sprite, for chaining.
   */
  public @NotNull FlixelSprite3d setColor(float r, float g, float b, float a) {
    color.set(r, g, b, a);
    return this;
  }

  /**
   * Returns the frame shown right now, which the animation changes.
   *
   * @return The current frame, or {@code null} before a graphic is loaded.
   */
  @Override
  public @Nullable FlixelFrame getCurrentFrame() {
    return currentFrame;
  }

  /**
   * Returns the width of the current frame before trimming and scaling.
   *
   * @return The width in pixels, or {@code 0} without a frame.
   */
  public float getFrameWidth() {
    return currentFrame != null ? currentFrame.originalWidth : 0f;
  }

  /**
   * Returns the height of the current frame before trimming and scaling.
   *
   * @return The height in pixels, or {@code 0} without a frame.
   */
  public float getFrameHeight() {
    return currentFrame != null ? currentFrame.originalHeight : 0f;
  }

  /**
   * Returns how wide the sprite looks: the frame width divided by the pixels per unit, times the absolute x scale.
   *
   * @return The width in meters.
   */
  public float getDisplayWidth() {
    return getFrameWidth() / pixelsPerUnit * Math.abs(getScaleX());
  }

  /**
   * Returns how tall the sprite looks: the frame height divided by the pixels per unit, times the absolute y scale.
   *
   * @return The height in meters.
   */
  public float getDisplayHeight() {
    return getFrameHeight() / pixelsPerUnit * Math.abs(getScaleY());
  }

  /**
   * Returns the frames of the sprite's atlas, including the frames of atlases merged onto it.
   *
   * @return The atlas frames, or {@code null} when the sprite shows a sprite sheet or nothing.
   */
  @Override
  public @Nullable FlixelArray<FlixelFrame> getAtlasRegions() {
    return atlasFrames;
  }

  /**
   * Returns the grid of frames cut from the sprite sheet.
   *
   * @return The frames indexed {@code [row][column]}, or {@code null} when the sprite shows an atlas or nothing.
   */
  @Override
  public FlixelFrame @Nullable [][] getFrames() {
    return frames;
  }

  /**
   * Shows a frame. {@link #animation} calls this when the displayed keyframe changes.
   *
   * @param frame The frame to show, or {@code null} to show nothing.
   */
  @Override
  public void setCurrentFrameForAnimation(@Nullable FlixelFrame frame) {
    currentFrame = frame;
  }

  /**
   * Sets how far the picture is drawn from where it would be, in pixels of the frame, like a 2D sprite's offset. A
   * positive {@code x} moves the picture left and a positive {@code y} moves it up; the pixels become meters through
   * {@link #getPixelsPerUnit()} and the scale.
   *
   * <p>{@code animation.addOffset(...)} sets it for you each time a clip starts.
   *
   * @param x The horizontal offset, in pixels.
   * @param y The vertical offset, in pixels.
   */
  @Override
  public void setOffset(float x, float y) {
    frameOffsetX = x;
    frameOffsetY = y;
  }

  /**
   * Returns the graphic the sprite's frames come from.
   *
   * @return The graphic, or {@code null} before one is loaded.
   */
  public @Nullable FlixelGraphic getGraphic() {
    return graphic;
  }

  /**
   * Returns the material the sprite is drawn with.
   *
   * @return The sprite's own material, or the one set with {@link #setMaterial(FlixelMaterial)}.
   */
  public @NotNull FlixelMaterial getMaterial() {
    return material;
  }

  /**
   * Returns the tint the picture is multiplied with. It is the sprite's own object: changing it changes the sprite.
   *
   * @return The live tint, white by default.
   */
  public @NotNull FlixelColor getColor() {
    return color;
  }

  /**
   * Returns whether the sprite asks for smooth sampling, like {@link FlixelSprite#isAntialiasing()}.
   *
   * @return {@code true} for smooth pixels.
   */
  public boolean isAntialiasing() {
    return antialiasing;
  }

  public boolean isFlipX() {
    return flipX;
  }

  public @NotNull FlixelSprite3d setFlipX(boolean flipX) {
    this.flipX = flipX;
    return this;
  }

  public boolean isFlipY() {
    return flipY;
  }

  public @NotNull FlixelSprite3d setFlipY(boolean flipY) {
    this.flipY = flipY;
    return this;
  }

  public @NotNull Billboard getBillboard() {
    return billboard;
  }

  public float getPixelsPerUnit() {
    return pixelsPerUnit;
  }

  public float getAnchorX() {
    return anchorX;
  }

  public float getAnchorY() {
    return anchorY;
  }

  public float getOffsetX() {
    return frameOffsetX;
  }

  public float getOffsetY() {
    return frameOffsetY;
  }

  /** How a {@link FlixelSprite3d} turns toward the camera. */
  public enum Billboard {
    /** The picture uses the object's own rotation, like a poster on a wall. */
    NONE,
    /** The picture always faces the camera, parallel to the screen, even when seen from above or below. */
    SPHERICAL,
    /** The picture turns around the up axis only and stays upright, like the enemies of classic shooters. */
    CYLINDRICAL
  }
}
