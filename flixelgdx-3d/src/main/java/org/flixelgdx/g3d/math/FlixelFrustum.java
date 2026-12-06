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

import org.flixelgdx.g3d.FlixelCamera3d;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;

/**
 * The part of the world a camera can see: a cut-off pyramid bounded by six planes.
 *
 * <p>Picture standing in a dark room with a flashlight that has a square lens. Everything the light touches is
 * inside the frustum; the walls of the beam are the left, right, bottom and top planes, and the camera's near and
 * far planes cut the beam off at both ends. Anything outside all of that cannot show up on screen, so the renderer
 * can skip it without drawing a single triangle. That is called <em>frustum culling</em>.
 *
 * <pre>{@code
 * FlixelFrustum frustum = scene.getCamera().getFrustum();
 * if (frustum.testBox(worldBox) == FlixelFrustum.Result.OUTSIDE) {
 *   // The camera cannot see anything inside worldBox.
 * }
 * }</pre>
 *
 * <p>{@link #set(FlixelMatrix, boolean)} reads the planes out of a view-projection matrix, so it works for
 * perspective and orthographic cameras alike. Each plane is stored as {@code a * x + b * y + c * z + d = 0}, with
 * the normal {@code (a, b, c)} of length 1 and pointing into the frustum, so a point is on the inside of a plane when
 * {@code a * x + b * y + c * z + d >= 0}. Nothing here allocates. This class is not thread safe.
 */
public class FlixelFrustum {

  /** The index of the left plane, for {@link #getPlane(int, FlixelVector3)}. */
  public static final int LEFT = 0;

  /** The index of the right plane. */
  public static final int RIGHT = 1;

  /** The index of the bottom plane. */
  public static final int BOTTOM = 2;

  /** The index of the top plane. */
  public static final int TOP = 3;

  /** The index of the near plane, the one closest to the camera. */
  public static final int NEAR = 4;

  /** The index of the far plane, past which nothing is drawn. */
  public static final int FAR = 5;

  /** The number of planes. */
  public static final int PLANE_COUNT = 6;

  // Four floats per plane: the normal (a, b, c) and the distance d.
  private final float[] planes = new float[PLANE_COUNT * 4];

  /** Creates a frustum that contains everything, until {@link #set(FlixelMatrix, boolean)} is called. */
  public FlixelFrustum() {
    for (int i = 0; i < PLANE_COUNT; i++) {
      planes[i * 4 + 3] = Float.POSITIVE_INFINITY;
    }
  }

  /**
   * Reads the six planes out of a view-projection matrix (the projection times the view).
   *
   * <p>A point is visible when its clip coordinates {@code (x, y, z, w)} satisfy {@code -w <= x <= w},
   * {@code -w <= y <= w} and either {@code 0 <= z <= w} or {@code -w <= z <= w}, depending on the depth range the
   * projection was built for. Each of those six limits is one plane, made from the rows of the matrix.
   *
   * @param viewProjection The matrix that maps world space to clip space, such as
   *     {@link FlixelCamera3d#getCombined()}.
   * @param depthZeroToOne {@code true} when clip depth goes from 0 to 1 (WebGPU), {@code false} when it goes from -1
   *     to 1. It must match the depth range the projection was built with.
   * @return This frustum, for chaining.
   */
  public @NotNull FlixelFrustum set(@NotNull FlixelMatrix viewProjection, boolean depthZeroToOne) {
    // The matrix is column-major, so row r of the matrix is m[r], m[4 + r], m[8 + r] and m[12 + r].
    float[] m = viewProjection.val;
    setPlane(LEFT, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12]);
    setPlane(RIGHT, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12]);
    setPlane(BOTTOM, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13]);
    setPlane(TOP, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13]);
    if (depthZeroToOne) {
      setPlane(NEAR, m[2], m[6], m[10], m[14]);
    } else {
      setPlane(NEAR, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14]);
    }
    setPlane(FAR, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14]);
    return this;
  }

  /**
   * Returns whether a point is inside the frustum or on its surface.
   *
   * @param x The x of the point, in world space.
   * @param y The y of the point.
   * @param z The z of the point.
   * @return {@code true} when the camera could see the point.
   */
  public boolean containsPoint(float x, float y, float z) {
    for (int i = 0; i < PLANE_COUNT * 4; i += 4) {
      if (planes[i] * x + planes[i + 1] * y + planes[i + 2] * z + planes[i + 3] < 0f) {
        return false;
      }
    }
    return true;
  }

  /**
   * Tests a sphere against the frustum.
   *
   * @param x The x of the center, in world space.
   * @param y The y of the center.
   * @param z The z of the center.
   * @param radius The radius of the sphere.
   * @return {@link Result#OUTSIDE} when the sphere is entirely outside, {@link Result#INSIDE} when it is entirely
   *     inside, and {@link Result#INTERSECTING} when it crosses at least one plane.
   */
  public @NotNull Result testSphere(float x, float y, float z, float radius) {
    Result result = Result.INSIDE;
    for (int i = 0; i < PLANE_COUNT * 4; i += 4) {
      float distance = planes[i] * x + planes[i + 1] * y + planes[i + 2] * z + planes[i + 3];
      if (distance < -radius) {
        return Result.OUTSIDE;
      }
      if (distance < radius) {
        result = Result.INTERSECTING;
      }
    }
    return result;
  }

  /**
   * Tests an axis-aligned box against the frustum.
   *
   * <p>For each plane, only the corner of the box that lies furthest along the plane's normal is checked: when even
   * that corner is behind the plane, the whole box is. The test is conservative, so a box close to a corner of the
   * frustum may be reported as {@link Result#INTERSECTING} although it is just outside; it is never reported outside
   * when part of it can be seen. An empty box is always outside.
   *
   * @param box The box, in world space.
   * @return {@link Result#OUTSIDE} when the box is entirely outside, {@link Result#INSIDE} when it is entirely
   *     inside, and {@link Result#INTERSECTING} otherwise.
   */
  public @NotNull Result testBox(@NotNull FlixelBox3 box) {
    if (box.isEmpty()) {
      return Result.OUTSIDE;
    }
    float minX = box.getMinX();
    float minY = box.getMinY();
    float minZ = box.getMinZ();
    float maxX = box.getMaxX();
    float maxY = box.getMaxY();
    float maxZ = box.getMaxZ();
    Result result = Result.INSIDE;
    for (int i = 0; i < PLANE_COUNT * 4; i += 4) {
      float a = planes[i];
      float b = planes[i + 1];
      float c = planes[i + 2];
      float d = planes[i + 3];
      float far = a * (a >= 0f ? maxX : minX) + b * (b >= 0f ? maxY : minY) + c * (c >= 0f ? maxZ : minZ) + d;
      if (far < 0f) {
        return Result.OUTSIDE;
      }
      float near = a * (a >= 0f ? minX : maxX) + b * (b >= 0f ? minY : maxY) + c * (c >= 0f ? minZ : maxZ) + d;
      if (near < 0f) {
        result = Result.INTERSECTING;
      }
    }
    return result;
  }

  /**
   * Writes the normal of one plane into {@code normal} and returns its distance term.
   *
   * @param index The plane, such as {@link #LEFT} or {@link #FAR}.
   * @param normal The vector that receives the unit normal, which points into the frustum.
   * @return The {@code d} of {@code a * x + b * y + c * z + d = 0}.
   * @throws IndexOutOfBoundsException If {@code index} is not between 0 and {@link #PLANE_COUNT} - 1.
   */
  public float getPlane(int index, @NotNull FlixelVector3 normal) {
    if (index < 0 || index >= PLANE_COUNT) {
      throw new IndexOutOfBoundsException("There is no plane " + index + "; a frustum has " + PLANE_COUNT + ".");
    }
    int at = index * 4;
    normal.set(planes[at], planes[at + 1], planes[at + 2]);
    return planes[at + 3];
  }

  private void setPlane(int index, float a, float b, float c, float d) {
    float length = (float) Math.sqrt(a * a + b * b + c * c);
    float scale = length > 0f ? 1f / length : 0f;
    int at = index * 4;
    planes[at] = a * scale;
    planes[at + 1] = b * scale;
    planes[at + 2] = c * scale;
    planes[at + 3] = d * scale;
  }

  /** Where a shape lies compared to a frustum. */
  public enum Result {
    /** Entirely outside: the camera cannot see any of it. */
    OUTSIDE,
    /** Partly inside: it crosses at least one plane. */
    INTERSECTING,
    /** Entirely inside. */
    INSIDE
  }
}
