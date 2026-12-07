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
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.graphics.FlixelFrame;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

/**
 * Many flat pictures from one sprite sheet, such as grass tufts, coins, particles or a crowd of enemies, drawn in the
 * 3D world with one draw command.
 *
 * <p>Think of a sheet of stickers: every sprite of the batch is a sticker cut from the same sheet, placed somewhere in
 * the world, turned toward the camera like a {@link FlixelSprite3d}. Each sprite has its own position, frame, scale,
 * flips and tint, set by its index; the sheet, the material and the way the pictures face the camera are shared. The
 * vertex shader turns every sprite toward the camera on the GPU, so the CPU does no work for a sprite that did not
 * change.
 *
 * <pre>{@code
 * FlixelSpriteBatch3d grass = new FlixelSpriteBatch3d().loadGraphic(Flixel.files.internal("images/grass.png"), 16, 16);
 * for (int i = 0; i < 2000; i++) {
 *   grass.addSprite(Flixel.random.nextFloat(-20f, 20f), 0f, Flixel.random.nextFloat(-20f, 20f), i % 4);
 * }
 * scene.add(grass);
 * }</pre>
 *
 * <h2>How sprites are placed</h2>
 *
 * <p>Sprites are measured like a {@link FlixelSprite3d}: a frame's pixels become meters through
 * {@link #getPixelsPerUnit()}, then the sprite's own scale, and the anchor ({@link #setAnchor(float, float)}, the
 * bottom center by default) sits on the sprite's position. Trimmed atlas frames sit inside their untrimmed box, and
 * flips mirror around it. Positions are in the batch's own space: the batch's world matrix places them. The billboard
 * mode ({@link #setBillboard(FlixelSprite3d.Billboard)}) is shared by every sprite: {@code CYLINDRICAL} (the default)
 * and {@code SPHERICAL} turn every picture toward the camera of the scene being drawn, times the batch's own scale,
 * and {@code NONE} lays every picture in the batch's own xy plane.
 *
 * <p>Animate a sprite by changing its frame with {@link #setSpriteFrame(int, int)}: frames are numbered like the
 * frames of a {@link FlixelSprite3d} (a grid row by row from the top-left, or the order of an atlas), and changing one
 * sends one row to the GPU. Frames packed rotated in an atlas are shown upright.
 *
 * <h2>What is supported</h2>
 *
 * <p>Every material kind and alpha mode, fog, the retro look, and shadows (the batch casts the shape the camera sees,
 * like a 3D sprite). The batch is culled as a whole by the box around every sprite. Blended sprites are sorted with the
 * other blended meshes by the center of that box, but not among themselves; the default {@link
 * FlixelMaterial.AlphaMode#MASK} cut-out needs no sorting. Not supported: per-animation offsets, outlines, hitboxes,
 * collisions and raycasts (the batch's hitbox is empty), and every frame must come from the same texture.
 *
 * <p>Use a batch for many pictures that need no logic of their own, and separate {@link FlixelSprite3d}s for
 * characters that animate on their own clips, collide, or must be sorted one by one when blended.
 */
public class FlixelSpriteBatch3d extends FlixelObject3d {

  /** How many floats one sprite takes in the instance buffer. */
  public static final int FLOATS = FlixelWgsl3d.SPRITE_INSTANCE_STRIDE / 4;

  // Position (3) and scale (2) of each sprite.
  private static final int STATE = 5;
  private static final int FLIP_X = 1;
  private static final int FLIP_Y = 2;
  private static final FlixelFrame[] NO_FRAMES = {};
  private static final float[] AXES = new float[9];

  private final FlixelInstanceBuffer instances = new FlixelInstanceBuffer(FLOATS, FlixelInstanceBuffer.KIND_SPRITE);
  private final FlixelBox3 bounds = new FlixelBox3();
  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
  private final float[] extras = new float[FlixelRenderer3d.EXTRA_FLOATS];
  private float[] state = new float[STATE * 16];
  private int[] spriteFrames = new int[16];
  private int[] flags = new int[16];
  private FlixelFrame[] frames = NO_FRAMES;
  private FlixelMaterial material;
  private FlixelSprite3d.Billboard billboard = FlixelSprite3d.Billboard.CYLINDRICAL;
  @Nullable
  private FlixelGraphic graphic;
  private float pixelsPerUnit = FlixelSprite3d.DEFAULT_PIXELS_PER_UNIT;
  private float anchorX = 0.5f;
  private float anchorY;

  private boolean ownsMaterial = true;
  private boolean antialiasing;
  private boolean boundsDirty;

  /** Creates an empty batch with no graphic. It draws nothing until a graphic is loaded and sprites are added. */
  public FlixelSpriteBatch3d() {
    super(0f, 0f, 0f);
    material = createMaterial(FlixelShader3d.unlit());
  }

  /**
   * Loads an image through {@code Flixel.assets} and uses all of it as the only frame.
   *
   * @param file The image file, such as a {@code .png}.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d loadGraphic(@NotNull FlixelFile file) {
    FlixelGraphic loaded = acquire(file);
    FlixelTexture texture = loaded.getTexture();
    return loadGraphic(loaded, texture.getWidth(), texture.getHeight());
  }

  /**
   * Loads a sprite sheet through {@code Flixel.assets} and cuts it into a grid of frames, row by row from the top-left,
   * like {@link FlixelSprite3d#loadGraphic(FlixelFile, int, int)}.
   *
   * @param file The image file, such as a {@code .png}.
   * @param frameWidth The width of each frame, in pixels.
   * @param frameHeight The height of each frame, in pixels.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d loadGraphic(@NotNull FlixelFile file, int frameWidth, int frameHeight) {
    return loadGraphic(acquire(file), frameWidth, frameHeight);
  }

  /**
   * Cuts a graphic that is already loaded into a grid of frames, row by row from the top-left.
   *
   * @param graphic The graphic. The batch takes over one reference, like a sprite.
   * @param frameWidth The width of each frame, in pixels.
   * @param frameHeight The height of each frame, in pixels.
   * @return This batch, for chaining.
   */
  @SuppressWarnings("jlint:hot-path-allocation")
  public @NotNull FlixelSpriteBatch3d loadGraphic(@NotNull FlixelGraphic graphic, int frameWidth, int frameHeight) {
    FlixelFrame[][] grid = FlixelSprite3d.splitFrames(
        Objects.requireNonNull(graphic, "The graphic cannot be null.").getTexture(), frameWidth, frameHeight);
    FlixelFrame[] flat = new FlixelFrame[grid.length * grid[0].length];
    for (int row = 0; row < grid.length; row++) {
      System.arraycopy(grid[row], 0, flat, row * grid[0].length, grid[row].length);
    }
    useFrames(graphic, flat);
    return this;
  }

  /**
   * Uses frames that were already cut from a graphic, for example by an atlas parser. Every frame must come from the
   * graphic's texture, because the whole batch draws from one texture.
   *
   * @param graphic The graphic the frames come from. The batch takes over one reference.
   * @param frames The frames, in the order {@link #setSpriteFrame(int, int)} numbers them. They are copied.
   * @return This batch, for chaining.
   * @throws IllegalArgumentException If a frame comes from another texture.
   */
  @SuppressWarnings("jlint:hot-path-allocation")
  public @NotNull FlixelSpriteBatch3d loadFrames(@NotNull FlixelGraphic graphic,
      @NotNull FlixelArray<FlixelFrame> frames) {
    Objects.requireNonNull(graphic, "The graphic cannot be null.");
    Objects.requireNonNull(frames, "The frames cannot be null.");
    FlixelFrame[] copied = new FlixelFrame[frames.getSize()];
    for (int i = 0; i < copied.length; i++) {
      copied[i] = frames.get(i);
      if (copied[i].getTexture() != graphic.getTexture()) {
        throw new IllegalArgumentException(
            "Frame " + i + " comes from another texture; a sprite batch draws from one.");
      }
    }
    useFrames(graphic, copied);
    return this;
  }

  /**
   * Adds a sprite showing the first frame, with a scale of 1, no flips and a white tint.
   *
   * @param x The x position of its anchor, in meters, in the batch's own space.
   * @param y The y position of its anchor, in meters.
   * @param z The z position of its anchor, in meters.
   * @return The index of the new sprite, which is the number of sprites before it was added.
   */
  public int addSprite(float x, float y, float z) {
    return addSprite(x, y, z, 0);
  }

  /**
   * Adds a sprite showing a frame, with a scale of 1, no flips and a white tint.
   *
   * @param x The x position of its anchor, in meters, in the batch's own space.
   * @param y The y position of its anchor, in meters.
   * @param z The z position of its anchor, in meters.
   * @param frame The frame to show (see {@link #setSpriteFrame(int, int)}).
   * @return The index of the new sprite, which is the number of sprites before it was added.
   */
  public int addSprite(float x, float y, float z, int frame) {
    int index = instances.add();
    growState();
    int at = index * STATE;
    state[at] = x;
    state[at + 1] = y;
    state[at + 2] = z;
    state[at + 3] = 1f;
    state[at + 4] = 1f;
    spriteFrames[index] = frame;
    flags[index] = 0;
    float[] rows = instances.getData();
    int tint = index * FLOATS + 13;
    rows[tint] = 1f;
    rows[tint + 1] = 1f;
    rows[tint + 2] = 1f;
    rows[tint + 3] = 1f;
    writeSprite(index);
    return index;
  }

  /**
   * Removes a sprite. The last sprite moves into its place to keep the sprites packed, so its index becomes
   * {@code index}; every other index stays the same.
   *
   * @param index The sprite to remove.
   * @return The index the moved sprite had before, which is {@code index} itself when the last one was removed.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public int removeSprite(int index) {
    checkIndex(index);
    int last = instances.removeSwap(index);
    if (last != index) {
      System.arraycopy(state, last * STATE, state, index * STATE, STATE);
      spriteFrames[index] = spriteFrames[last];
      flags[index] = flags[last];
    }
    boundsDirty = true;
    return last;
  }

  /** Removes every sprite. The memory they used is kept for the next ones. */
  public void clearSprites() {
    instances.clear();
    boundsDirty = true;
  }

  /**
   * Makes room for a number of sprites at once, so adding them one by one never grows the arrays.
   *
   * @param capacity How many sprites must fit.
   * @return This batch, for chaining.
   * @throws IllegalArgumentException If {@code capacity} is negative.
   */
  public @NotNull FlixelSpriteBatch3d ensureCapacity(int capacity) {
    if (capacity < 0) {
      throw new IllegalArgumentException("The capacity cannot be negative, but it was " + capacity + ".");
    }
    instances.ensureCapacity(capacity);
    growState();
    return this;
  }

  /**
   * Moves a sprite.
   *
   * @param index The sprite.
   * @param x The x position of its anchor, in meters, in the batch's own space.
   * @param y The y position of its anchor, in meters.
   * @param z The z position of its anchor, in meters.
   * @return This batch, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelSpriteBatch3d setSpritePosition(int index, float x, float y, float z) {
    checkIndex(index);
    int at = index * STATE;
    state[at] = x;
    state[at + 1] = y;
    state[at + 2] = z;
    writeSprite(index);
    return this;
  }

  /**
   * Shows another frame on a sprite, which is how sprites of a batch animate. A frame number outside the batch's
   * frames shows nothing.
   *
   * @param index The sprite.
   * @param frame The frame, numbered like the frames of a {@link FlixelSprite3d}.
   * @return This batch, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelSpriteBatch3d setSpriteFrame(int index, int frame) {
    checkIndex(index);
    if (spriteFrames[index] != frame) {
      spriteFrames[index] = frame;
      writeSprite(index);
    }
    return this;
  }

  /**
   * Scales a sprite's picture. Use {@link #setSpriteFlip(int, boolean, boolean)} to mirror it, not a negative scale.
   *
   * @param index The sprite.
   * @param scaleX The scale of its width.
   * @param scaleY The scale of its height.
   * @return This batch, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelSpriteBatch3d setSpriteScale(int index, float scaleX, float scaleY) {
    checkIndex(index);
    int at = index * STATE;
    state[at + 3] = scaleX;
    state[at + 4] = scaleY;
    writeSprite(index);
    return this;
  }

  /**
   * Mirrors a sprite's picture, around its untrimmed frame like a {@link FlixelSprite3d}.
   *
   * @param index The sprite.
   * @param flipX Whether to mirror it left to right.
   * @param flipY Whether to mirror it top to bottom.
   * @return This batch, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelSpriteBatch3d setSpriteFlip(int index, boolean flipX, boolean flipY) {
    checkIndex(index);
    flags[index] = (flipX ? FLIP_X : 0) | (flipY ? FLIP_Y : 0);
    writeSprite(index);
    return this;
  }

  /**
   * Tints a sprite: its picture is multiplied by this color, alpha included.
   *
   * @param index The sprite.
   * @param color The tint, as it appears on screen. It is copied.
   * @return This batch, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelSpriteBatch3d setSpriteColor(int index, @NotNull FlixelColor color) {
    return setSpriteColor(index, color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
  }

  /**
   * Tints a sprite: its picture is multiplied by this color, alpha included.
   *
   * @param index The sprite.
   * @param r The red amount, from 0 to 1.
   * @param g The green amount, from 0 to 1.
   * @param b The blue amount, from 0 to 1.
   * @param a The alpha, from 0 to 1.
   * @return This batch, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelSpriteBatch3d setSpriteColor(int index, float r, float g, float b, float a) {
    checkIndex(index);
    float[] rows = instances.getData();
    int at = index * FLOATS + 13;
    rows[at] = r;
    rows[at + 1] = g;
    rows[at + 2] = b;
    rows[at + 3] = a;
    instances.markChanged(index);
    return this;
  }

  /**
   * Writes the tint of a sprite into a color.
   *
   * @param index The sprite.
   * @param out The color that receives it.
   * @return {@code out}, for chaining.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public @NotNull FlixelColor getSpriteColor(int index, @NotNull FlixelColor out) {
    checkIndex(index);
    float[] rows = instances.getData();
    int at = index * FLOATS + 13;
    return out.set(rows[at], rows[at + 1], rows[at + 2], rows[at + 3]);
  }

  /**
   * Returns the x position of a sprite's anchor, in the batch's own space.
   *
   * @param index The sprite.
   * @return The x position, in meters.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public float getSpriteX(int index) {
    checkIndex(index);
    return state[index * STATE];
  }

  /**
   * Returns the y position of a sprite's anchor, in the batch's own space.
   *
   * @param index The sprite.
   * @return The y position, in meters.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public float getSpriteY(int index) {
    checkIndex(index);
    return state[index * STATE + 1];
  }

  /**
   * Returns the z position of a sprite's anchor, in the batch's own space.
   *
   * @param index The sprite.
   * @return The z position, in meters.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public float getSpriteZ(int index) {
    checkIndex(index);
    return state[index * STATE + 2];
  }

  /**
   * Returns the frame a sprite shows.
   *
   * @param index The sprite.
   * @return The frame number.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public int getSpriteFrame(int index) {
    checkIndex(index);
    return spriteFrames[index];
  }

  /**
   * Returns whether a sprite's picture is mirrored left to right.
   *
   * @param index The sprite.
   * @return {@code true} when it is flipped on x.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public boolean isSpriteFlipX(int index) {
    checkIndex(index);
    return (flags[index] & FLIP_X) != 0;
  }

  /**
   * Returns whether a sprite's picture is mirrored top to bottom.
   *
   * @param index The sprite.
   * @return {@code true} when it is flipped on y.
   * @throws IndexOutOfBoundsException If there is no sprite at {@code index}.
   */
  public boolean isSpriteFlipY(int index) {
    checkIndex(index);
    return (flags[index] & FLIP_Y) != 0;
  }

  /**
   * Draws every sprite in one draw command, turned toward the camera of the scene being drawn, when the batch is
   * visible and has sprites and frames. In the shadow pass it draws nothing when it does not cast shadows.
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {
    FlixelScene3d scene = renderer.getScene();
    if (!visible || scene == null || instances.getCount() == 0 || frames.length == 0
        || renderer.isShadowPass() && !isCastShadows()) {
      return;
    }
    FlixelMatrix world = getWorldMatrix();
    if (!writeAxes(scene.getCamera(), instances.axes)) {
      return;
    }
    FlixelTexture texture = frames[0].getTexture();
    if (material.getTexture() != texture) {
      material.setTexture(texture);
    }
    extras[0] = color.getRed();
    extras[1] = color.getGreen();
    extras[2] = color.getBlue();
    extras[3] = color.getAlpha();
    System.arraycopy(FlixelRenderer3d.PLAIN_EXTRAS, 4, extras, 4, 6);
    renderer.submitInstances(FlixelSprite3d.getQuad(), material, world, isMirrored(instances.axes), extras,
        isReceiveShadows(), instances, updateBounds());
  }

  /**
   * Writes where a corner of a sprite's picture is in the world, seen from a camera: the same math as the vertex
   * shader's {@code flixel3d_sprite_corner(...)}, for tests and for tools that place things on a sprite.
   *
   * @param index The sprite.
   * @param s The corner's x on the picture, from 0 (left) to 1 (right).
   * @param t The corner's y on the picture, from 0 (bottom) to 1 (top).
   * @param camera The camera the batch is seen through.
   * @param out Receives the position.
   * @return {@code false} when the camera's axes are degenerate; {@code out} is then left alone.
   */
  boolean getSpriteCorner(int index, float s, float t, FlixelCamera3d camera, FlixelVector3 out) {
    float[] axes = AXES;
    if (!writeAxes(camera, axes)) {
      return false;
    }
    float[] rows = instances.getData();
    int at = index * FLOATS;
    float offsetX = rows[at + 3] + s * rows[at + 5];
    float offsetY = rows[at + 4] + t * rows[at + 6];
    out.set(rows[at], rows[at + 1], rows[at + 2]).transformPoint(getWorldMatrix());
    out.set(out.x + axes[0] * offsetX + axes[3] * offsetY, out.y + axes[1] * offsetX + axes[4] * offsetY,
        out.z + axes[2] * offsetX + axes[5] * offsetY);
    return true;
  }

  /**
   * Destroys the batch: releases its graphic, frees its instance buffer and destroys the material it owns. A material
   * set with {@link #setMaterial(FlixelMaterial)} is left alone, because it may be shared.
   */
  @Override
  public void destroy() {
    super.destroy();
    if (graphic != null) {
      graphic.release();
      graphic = null;
    }
    frames = NO_FRAMES;
    instances.destroy();
    instances.clear();
    if (ownsMaterial) {
      material.destroy();
    }
  }

  // Writes the right and up axes of the pictures and their normal (the side the picture faces), three floats each.
  private boolean writeAxes(FlixelCamera3d camera, float[] out) {
    if (!FlixelSprite3d.billboardAxes(billboard, getWorldMatrix().val, camera, getScaleX(), getScaleY(), getScaleZ(),
        out)) {
      return false;
    }
    // The normal of the quad's plane: right crossed with up, turned to the side the back axis points to, which is the
    // direction of the inverse transpose of the draw matrix that a single sprite would use.
    float nx = out[1] * out[5] - out[2] * out[4];
    float ny = out[2] * out[3] - out[0] * out[5];
    float nz = out[0] * out[4] - out[1] * out[3];
    float side = nx * out[6] + ny * out[7] + nz * out[8];
    float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
    if (length > 0f) {
      float scale = (side < 0f ? -1f : 1f) / length;
      out[6] = nx * scale;
      out[7] = ny * scale;
      out[8] = nz * scale;
    }
    return true;
  }

  // Whether right, up and the normal turn the quad's counterclockwise front faces clockwise, as a mirror does.
  private static boolean isMirrored(float[] axes) {
    float cx = axes[1] * axes[5] - axes[2] * axes[4];
    float cy = axes[2] * axes[3] - axes[0] * axes[5];
    float cz = axes[0] * axes[4] - axes[1] * axes[3];
    return cx * axes[6] + cy * axes[7] + cz * axes[8] < 0f;
  }

  // Writes the row of a sprite: its anchor, its picture's rectangle in meters, the frame's texture coordinates.
  private void writeSprite(int index) {
    float[] rows = instances.getData();
    int at = index * FLOATS;
    int s = index * STATE;
    rows[at] = state[s];
    rows[at + 1] = state[s + 1];
    rows[at + 2] = state[s + 2];
    int frameIndex = spriteFrames[index];
    FlixelFrame frame = frameIndex >= 0 && frameIndex < frames.length ? frames[frameIndex] : null;
    if (frame == null || frame.originalWidth <= 0 || frame.originalHeight <= 0) {
      // Nothing to show: a rectangle of no size covers no pixels.
      Arrays.fill(rows, at + 3, at + 13, 0f);
    } else {
      boolean flipX = (flags[index] & FLIP_X) != 0;
      boolean flipY = (flags[index] & FLIP_Y) != 0;
      int sourceWidth = frame.originalWidth;
      int sourceHeight = frame.originalHeight;
      int regionWidth = frame.rotated ? frame.getRegionHeight() : frame.getRegionWidth();
      int regionHeight = frame.rotated ? frame.getRegionWidth() : frame.getRegionHeight();
      // The same placement as FlixelSprite3d.getDrawMatrix(...): the region inside its untrimmed box, from the anchor.
      float left = FlixelFrame.regionInsetX(sourceWidth, regionWidth, frame.offsetX, flipX);
      float top = FlixelFrame.regionInsetY(sourceHeight, regionHeight, frame.offsetY, flipY);
      float ppu = pixelsPerUnit;
      float scaleX = state[s + 3];
      float scaleY = state[s + 4];
      rows[at + 3] = (left - anchorX * sourceWidth) / ppu * scaleX;
      rows[at + 4] = (sourceHeight - top - regionHeight - anchorY * sourceHeight) / ppu * scaleY;
      rows[at + 5] = regionWidth / ppu * scaleX;
      rows[at + 6] = regionHeight / ppu * scaleY;
      FlixelSprite3d.writeTextureTransform(frame, flipX, flipY, rows, at + 7);
    }
    instances.markChanged(index);
    boundsDirty = true;
  }

  // Measures the box around every sprite again when one changed: each anchor, grown by how far its picture reaches.
  private FlixelBox3 updateBounds() {
    if (!boundsDirty) {
      return bounds;
    }
    boundsDirty = false;
    bounds.clear();
    // Billboards turn with the camera, not with the batch: the box is grown enough to hold them once the batch's
    // matrix scales it, even when that scale differs per axis.
    float grow = 1f;
    if (billboard != FlixelSprite3d.Billboard.NONE) {
      float sx = Math.abs(getScaleX());
      float sy = Math.abs(getScaleY());
      float sz = Math.abs(getScaleZ());
      float smallest = Math.min(sx, Math.min(sy, sz));
      grow = smallest > 0f ? Math.max(sx, Math.max(sy, sz)) / smallest : 1f;
    }
    float[] rows = instances.getData();
    for (int i = 0, n = instances.getCount(); i < n; i++) {
      int at = i * FLOATS;
      float reachX = Math.max(Math.abs(rows[at + 3]), Math.abs(rows[at + 3] + rows[at + 5]));
      float reachY = Math.max(Math.abs(rows[at + 4]), Math.abs(rows[at + 4] + rows[at + 6]));
      float reach = (float) Math.sqrt(reachX * reachX + reachY * reachY) * grow;
      bounds.extend(rows[at] - reach, rows[at + 1] - reach, rows[at + 2] - reach)
          .extend(rows[at] + reach, rows[at + 1] + reach, rows[at + 2] + reach);
    }
    return bounds;
  }

  // Takes over a graphic and its frames, and writes every sprite again for them.
  private void useFrames(FlixelGraphic newGraphic, FlixelFrame[] newFrames) {
    if (graphic != null && graphic != newGraphic) {
      graphic.release();
    }
    graphic = newGraphic;
    frames = newFrames;
    setAntialiasing(antialiasing);
    rewriteAll();
  }

  private void rewriteAll() {
    for (int i = 0, n = instances.getCount(); i < n; i++) {
      writeSprite(i);
    }
    boundsDirty = true;
  }

  private void growState() {
    int capacity = instances.getCapacity();
    if (spriteFrames.length < capacity) {
      state = Arrays.copyOf(state, capacity * STATE);
      spriteFrames = Arrays.copyOf(spriteFrames, capacity);
      flags = Arrays.copyOf(flags, capacity);
    }
  }

  private void checkIndex(int index) {
    if (index < 0 || index >= instances.getCount()) {
      throw new IndexOutOfBoundsException("There is no sprite " + index + "; the batch has " + instances.getCount()
          + ".");
    }
  }

  private FlixelMaterial createMaterial(FlixelShader3d shader) {
    FlixelMaterial created = new FlixelMaterial(shader).setDoubleSided(true)
        .setAlphaMode(FlixelMaterial.AlphaMode.MASK).setAlphaCutoff(FlixelSprite3d.DEFAULT_ALPHA_CUTOFF);
    if (material != null) {
      created.setAlphaMode(material.getAlphaMode()).setAlphaCutoff(material.getAlphaCutoff())
          .setFilter(material.getFilter()).setWrap(material.getWrapU(), material.getWrapV())
          .setDoubleSided(material.isDoubleSided()).setTexture(material.getTexture());
    }
    return created;
  }

  private static FlixelGraphic acquire(FlixelFile file) {
    Objects.requireNonNull(file, "The graphic file cannot be null.");
    return Flixel.assets.<FlixelGraphic>get(file.getPath()).retain().get();
  }

  /**
   * Lets the scene's lights shade the sprites ({@code true}), or shows them as they are ({@code false}, the default),
   * like {@link FlixelSprite3d#setLit(boolean)}.
   *
   * @param lit Whether the sprites are lit.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d setLit(boolean lit) {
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
   * Sets how the material uses alpha: {@code MASK} (the default) cuts out transparent pixels, and {@code BLEND} blends
   * soft edges (the batch is then sorted as a whole, not sprite by sprite).
   *
   * @param alphaMode The alpha mode.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d setAlphaMode(@NotNull FlixelMaterial.AlphaMode alphaMode) {
    material.setAlphaMode(alphaMode);
    return this;
  }

  /**
   * Sets where the anchor of every sprite is, as fractions of its untrimmed frame from the bottom-left, like
   * {@link FlixelSprite3d#setAnchor(float, float)}. Every sprite is written again.
   *
   * @param x The anchor's x, from 0 (left) to 1 (right).
   * @param y The anchor's y, from 0 (bottom) to 1 (top).
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d setAnchor(float x, float y) {
    anchorX = x;
    anchorY = y;
    rewriteAll();
    return this;
  }

  /**
   * Sets how many pixels of a frame make one meter. Every sprite is written again.
   *
   * @param pixelsPerUnit The pixels per meter, above zero.
   * @return This batch, for chaining.
   * @throws IllegalArgumentException If {@code pixelsPerUnit} is not above zero or is infinite.
   */
  public @NotNull FlixelSpriteBatch3d setPixelsPerUnit(float pixelsPerUnit) {
    if (!(pixelsPerUnit > 0f) || Float.isInfinite(pixelsPerUnit)) {
      throw new IllegalArgumentException("Pixels per unit must be above zero, not " + pixelsPerUnit + ".");
    }
    this.pixelsPerUnit = pixelsPerUnit;
    rewriteAll();
    return this;
  }

  /**
   * Sets how every picture turns toward the camera.
   *
   * @param billboard The billboard mode.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d setBillboard(@NotNull FlixelSprite3d.Billboard billboard) {
    this.billboard = Objects.requireNonNull(billboard, "The billboard mode cannot be null.");
    boundsDirty = true;
    return this;
  }

  /**
   * Draws the batch with a material of your own, such as one with a custom shader. The batch's texture is put into it
   * when it draws. The material is not destroyed with the batch.
   *
   * @param material The material.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d setMaterial(@NotNull FlixelMaterial material) {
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
   * Smooths the texture when it is scaled ({@code true}), or keeps sharp pixels ({@code false}, the default).
   *
   * @param antialiasing Whether to smooth the texture.
   * @return This batch, for chaining.
   */
  public @NotNull FlixelSpriteBatch3d setAntialiasing(boolean antialiasing) {
    this.antialiasing = antialiasing;
    if (graphic != null && graphic.isLoaded()) {
      graphic.getTexture().setSmooth(antialiasing);
    }
    return this;
  }

  /**
   * Returns how many frames the batch's sprites can show.
   *
   * @return The number of frames, 0 before a graphic is loaded.
   */
  public int getFrameCount() {
    return frames.length;
  }

  /**
   * Returns how many sprites the batch draws.
   *
   * @return The number of sprites.
   */
  public int getSpriteCount() {
    return instances.getCount();
  }

  /**
   * Returns how many sprites fit before the arrays grow.
   *
   * @return The capacity, at least {@link #getSpriteCount()}.
   */
  public int getCapacity() {
    return instances.getCapacity();
  }

  /**
   * Returns the color every sprite of the batch is multiplied by, on top of its own tint. Change it in place, for
   * example to fade the whole batch out with its alpha.
   *
   * @return The batch's color.
   */
  public @NotNull FlixelColor getColor() {
    return color;
  }

  public @NotNull FlixelMaterial getMaterial() {
    return material;
  }

  public @NotNull FlixelSprite3d.Billboard getBillboard() {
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

  public boolean isAntialiasing() {
    return antialiasing;
  }

  public @Nullable FlixelGraphic getGraphic() {
    return graphic;
  }

  @NotNull
  FlixelInstanceBuffer getInstances() {
    return instances;
  }
}
