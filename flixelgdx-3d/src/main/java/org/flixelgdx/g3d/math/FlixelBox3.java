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
package org.flixelgdx.g3d.math;

import org.flixelgdx.g3d.FlixelMesh;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;

/**
 * An axis-aligned box in 3D space: the smallest box, with sides parallel to the x, y and z axes, that holds a shape.
 *
 * <p>Think of the cardboard box a toy is shipped in. The box is much simpler than the toy, so asking "is the box in
 * view?" or "do these two boxes touch?" is cheap, and when the box is not in view the toy cannot be either. Every
 * {@link FlixelMesh} keeps such a box around its vertices, and the renderer moves it
 * into the world with {@link #transform(FlixelMatrix, FlixelBox3)} to skip meshes the camera cannot see.
 *
 * <pre>{@code
 * // Kept as a field so it is reused every frame.
 * private final FlixelBox3 worldBox = new FlixelBox3();
 *
 * public void update(float elapsed) {
 *   model.getMesh().getBounds().transform(model.getWorldMatrix(), worldBox);
 *   boolean seen = scene.getCamera().getFrustum().testBox(worldBox) != FlixelFrustum.Result.OUTSIDE;
 * }
 * }</pre>
 *
 * <p>A new box is <em>empty</em>: it holds no point at all, and {@link #extend(float, float, float)} grows it around
 * the first point it is given. Every method changes this box in place or writes into an {@code out} box, so nothing
 * is allocated. This class is not thread safe.
 */
public class FlixelBox3 {

  private float minX = Float.POSITIVE_INFINITY;
  private float minY = Float.POSITIVE_INFINITY;
  private float minZ = Float.POSITIVE_INFINITY;
  private float maxX = Float.NEGATIVE_INFINITY;
  private float maxY = Float.NEGATIVE_INFINITY;
  private float maxZ = Float.NEGATIVE_INFINITY;

  /** Creates an empty box. */
  public FlixelBox3() {}

  /**
   * Creates a box that copies another box.
   *
   * @param other The box to copy.
   */
  public FlixelBox3(@NotNull FlixelBox3 other) {
    set(other);
  }

  /**
   * Creates a box from its two opposite corners.
   *
   * @param minX The smallest x.
   * @param minY The smallest y.
   * @param minZ The smallest z.
   * @param maxX The largest x.
   * @param maxY The largest y.
   * @param maxZ The largest z.
   */
  public FlixelBox3(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    set(minX, minY, minZ, maxX, maxY, maxZ);
  }

  /**
   * Copies another box.
   *
   * @param other The box to copy.
   * @return This box, for chaining.
   */
  public @NotNull FlixelBox3 set(@NotNull FlixelBox3 other) {
    return set(other.minX, other.minY, other.minZ, other.maxX, other.maxY, other.maxZ);
  }

  /**
   * Sets the two opposite corners of the box.
   *
   * <p>The values are used as given. A minimum that is larger than its maximum makes the box empty.
   *
   * @param minX The smallest x.
   * @param minY The smallest y.
   * @param minZ The smallest z.
   * @param maxX The largest x.
   * @param maxY The largest y.
   * @param maxZ The largest z.
   * @return This box, for chaining.
   */
  public @NotNull FlixelBox3 set(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    this.minX = minX;
    this.minY = minY;
    this.minZ = minZ;
    this.maxX = maxX;
    this.maxY = maxY;
    this.maxZ = maxZ;
    return this;
  }

  /**
   * Makes the box empty again, so the next {@link #extend(float, float, float)} starts over.
   *
   * @return This box, for chaining.
   */
  public @NotNull FlixelBox3 clear() {
    minX = Float.POSITIVE_INFINITY;
    minY = Float.POSITIVE_INFINITY;
    minZ = Float.POSITIVE_INFINITY;
    maxX = Float.NEGATIVE_INFINITY;
    maxY = Float.NEGATIVE_INFINITY;
    maxZ = Float.NEGATIVE_INFINITY;
    return this;
  }

  /**
   * Grows the box just enough to hold a point. A point that is already inside changes nothing.
   *
   * @param x The x of the point.
   * @param y The y of the point.
   * @param z The z of the point.
   * @return This box, for chaining.
   */
  public @NotNull FlixelBox3 extend(float x, float y, float z) {
    minX = Math.min(minX, x);
    minY = Math.min(minY, y);
    minZ = Math.min(minZ, z);
    maxX = Math.max(maxX, x);
    maxY = Math.max(maxY, y);
    maxZ = Math.max(maxZ, z);
    return this;
  }

  /**
   * Returns whether a point is inside the box or on its surface.
   *
   * @param x The x of the point.
   * @param y The y of the point.
   * @param z The z of the point.
   * @return {@code true} when the point is inside. An empty box contains nothing.
   */
  public boolean contains(float x, float y, float z) {
    return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
  }

  /**
   * Writes the box that holds this box after it was moved, turned and scaled by a matrix, into {@code out}.
   *
   * <p>A turned box no longer lines up with the axes, so the result is the axis-aligned box around it, which can be
   * a little bigger than the turned box itself. That is fine for questions like "can the camera see it?", where a
   * box that is slightly too big only means a mesh is drawn that could have been skipped. {@code out} may be this
   * box. An empty box stays empty.
   *
   * @param matrix The matrix to transform by, such as an object's world matrix.
   * @param out The box that receives the result.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelBox3 transform(@NotNull FlixelMatrix matrix, @NotNull FlixelBox3 out) {
    if (isEmpty()) {
      return out.clear();
    }
    // Arvo's method: start from the translation, then for every matrix entry add whichever end of the box gives
    // the smaller (or larger) product. It is exact for the transformed corners and needs no loop over them.
    float[] m = matrix.val;
    float ax = minX;
    float ay = minY;
    float az = minZ;
    float bx = maxX;
    float by = maxY;
    float bz = maxZ;
    float outMinX = m[FlixelMatrix.M03];
    float outMinY = m[FlixelMatrix.M13];
    float outMinZ = m[FlixelMatrix.M23];
    float outMaxX = outMinX;
    float outMaxY = outMinY;
    float outMaxZ = outMinZ;
    for (int row = 0; row < 3; row++) {
      float lo = 0f;
      float hi = 0f;
      for (int column = 0; column < 3; column++) {
        float value = m[column * 4 + row];
        float from = column == 0 ? ax : column == 1 ? ay : az;
        float to = column == 0 ? bx : column == 1 ? by : bz;
        float e = value * from;
        float f = value * to;
        lo += Math.min(e, f);
        hi += Math.max(e, f);
      }
      if (row == 0) {
        outMinX += lo;
        outMaxX += hi;
      } else if (row == 1) {
        outMinY += lo;
        outMaxY += hi;
      } else {
        outMinZ += lo;
        outMaxZ += hi;
      }
    }
    return out.set(outMinX, outMinY, outMinZ, outMaxX, outMaxY, outMaxZ);
  }

  /**
   * Returns whether the box holds no point at all.
   *
   * @return {@code true} for a new or cleared box, or one whose minimum is past its maximum on some axis.
   */
  public boolean isEmpty() {
    return !(minX <= maxX && minY <= maxY && minZ <= maxZ);
  }

  /**
   * Returns the radius of the sphere around the box: half of the length of its diagonal.
   *
   * <p>Together with the center ({@link #getCenterX()} and friends), this is a bounding sphere, which stays the same
   * however the box is turned.
   *
   * @return The radius, or 0 for an empty box.
   */
  public float getRadius() {
    if (isEmpty()) {
      return 0f;
    }
    float w = maxX - minX;
    float h = maxY - minY;
    float d = maxZ - minZ;
    return (float) Math.sqrt(w * w + h * h + d * d) * 0.5f;
  }

  /**
   * Returns the x of the center of the box.
   *
   * @return The middle of the smallest and largest x.
   */
  public float getCenterX() {
    return (minX + maxX) * 0.5f;
  }

  /**
   * Returns the y of the center of the box.
   *
   * @return The middle of the smallest and largest y.
   */
  public float getCenterY() {
    return (minY + maxY) * 0.5f;
  }

  /**
   * Returns the z of the center of the box.
   *
   * @return The middle of the smallest and largest z.
   */
  public float getCenterZ() {
    return (minZ + maxZ) * 0.5f;
  }

  /**
   * Returns the size of the box on the x axis.
   *
   * @return The largest x minus the smallest x, or 0 for an empty box.
   */
  public float getWidth() {
    return isEmpty() ? 0f : maxX - minX;
  }

  /**
   * Returns the size of the box on the y axis.
   *
   * @return The largest y minus the smallest y, or 0 for an empty box.
   */
  public float getHeight() {
    return isEmpty() ? 0f : maxY - minY;
  }

  /**
   * Returns the size of the box on the z axis.
   *
   * @return The largest z minus the smallest z, or 0 for an empty box.
   */
  public float getDepth() {
    return isEmpty() ? 0f : maxZ - minZ;
  }

  @Override
  public String toString() {
    return "[" + minX + ", " + minY + ", " + minZ + " .. " + maxX + ", " + maxY + ", " + maxZ + "]";
  }

  public float getMinX() {
    return minX;
  }

  public float getMinY() {
    return minY;
  }

  public float getMinZ() {
    return minZ;
  }

  public float getMaxX() {
    return maxX;
  }

  public float getMaxY() {
    return maxY;
  }

  public float getMaxZ() {
    return maxZ;
  }
}
