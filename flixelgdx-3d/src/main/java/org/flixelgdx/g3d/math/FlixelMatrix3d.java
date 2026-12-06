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

import org.flixelgdx.Flixel;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;

/**
 * Static helpers that build 3D matrices inside the framework's {@link FlixelMatrix}.
 *
 * <p>The framework already has a 4x4 matrix type with copying, multiplying ({@link FlixelMatrix#mul}), translating
 * and scaling. This class adds what 3D needs on top of it, without a second matrix type: building a model matrix
 * from a position, rotation and scale ({@link #compose}), the camera matrices ({@link #lookAt},
 * {@link #perspective(float, float, float, float, FlixelMatrix)}, {@link #ortho}), and {@link #invert}.
 *
 * <p>Every method writes into an {@code out} matrix that you pass in, and returns it, so nothing is allocated. Keep
 * the matrices you need as fields and reuse them every frame:
 *
 * <pre>{@code
 * private final FlixelMatrix view = new FlixelMatrix();
 * private final FlixelMatrix projection = new FlixelMatrix();
 *
 * public void update(float elapsed) {
 *   FlixelMatrix3d.lookAt(0f, 2f, 5f, 0f, 0f, 0f, 0f, 1f, 0f, view);
 *   FlixelMatrix3d.perspective(60f, 16f / 9f, 0.1f, 100f, projection);
 * }
 * }</pre>
 *
 * <p>All matrices follow FlixelGDX 3D's conventions: y-up, right-handed space, where a camera that has not been
 * turned looks down {@code -z}. {@link FlixelMatrix} stores its values column-major.
 */
public final class FlixelMatrix3d {

  private FlixelMatrix3d() {}

  /**
   * Builds a model matrix from a position, a rotation and a scale.
   *
   * <p>The result is {@code translation * rotation * scale}: a point is scaled first, then rotated, then moved.
   * This is the usual order for an object's transform, like a sculptor who first sizes the clay, then turns it,
   * then puts it on the shelf.
   *
   * @param x The position on the x axis.
   * @param y The position on the y axis.
   * @param z The position on the z axis.
   * @param rotation The rotation. It should have a length of 1.
   * @param scaleX The scale on the x axis.
   * @param scaleY The scale on the y axis.
   * @param scaleZ The scale on the z axis.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   */
  public static @NotNull FlixelMatrix compose(
      float x,
      float y,
      float z,
      @NotNull FlixelQuaternion rotation,
      float scaleX,
      float scaleY,
      float scaleZ,
      @NotNull FlixelMatrix out) {
    rotation.toMatrix(out);
    float[] m = out.val;
    m[FlixelMatrix.M00] *= scaleX;
    m[FlixelMatrix.M10] *= scaleX;
    m[FlixelMatrix.M20] *= scaleX;
    m[FlixelMatrix.M01] *= scaleY;
    m[FlixelMatrix.M11] *= scaleY;
    m[FlixelMatrix.M21] *= scaleY;
    m[FlixelMatrix.M02] *= scaleZ;
    m[FlixelMatrix.M12] *= scaleZ;
    m[FlixelMatrix.M22] *= scaleZ;
    m[FlixelMatrix.M03] = x;
    m[FlixelMatrix.M13] = y;
    m[FlixelMatrix.M23] = z;
    return out;
  }

  /**
   * Builds a perspective projection with the vertical field of view in degrees, using the depth range that the
   * active renderer reports.
   *
   * <p>The depth range comes from {@code Flixel.graphics.isDepthZeroToOne()}, which is {@code true} for the
   * WebGPU renderer. Use {@link #perspective(float, float, float, float, boolean, FlixelMatrix)} to choose it
   * yourself.
   *
   * @param fovY The vertical field of view, in degrees.
   * @param aspect The width of the view divided by its height.
   * @param near The distance to the near clipping plane. Must be greater than zero.
   * @param far The distance to the far clipping plane. Must be greater than {@code near}.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   */
  public static @NotNull FlixelMatrix perspective(
      float fovY, float aspect, float near, float far, @NotNull FlixelMatrix out) {
    return perspective(fovY, aspect, near, far, Flixel.graphics.isDepthZeroToOne(), out);
  }

  /**
   * Builds a perspective projection with the vertical field of view in degrees.
   *
   * <p>Picture looking through a window: things further away look smaller. The projection maps everything
   * between the near and far planes, inside the field of view, into the renderer's clip space. A point on the near
   * plane gets depth {@code 0} (or {@code -1} when {@code zeroToOne} is {@code false}) and a point on the far plane
   * gets depth {@code 1}.
   *
   * @param fovY The vertical field of view, in degrees.
   * @param aspect The width of the view divided by its height.
   * @param near The distance to the near clipping plane. Must be greater than zero.
   * @param far The distance to the far clipping plane. Must be greater than {@code near}.
   * @param zeroToOne {@code true} for a {@code [0, 1]} depth range (WebGPU), {@code false} for {@code [-1, 1]}.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   */
  public static @NotNull FlixelMatrix perspective(
      float fovY, float aspect, float near, float far, boolean zeroToOne, @NotNull FlixelMatrix out) {
    return perspectiveRad(fovY * FlixelMath.DEG_TO_RAD, aspect, near, far, zeroToOne, out);
  }

  /**
   * Builds a perspective projection with the vertical field of view in radians, using the depth range that the
   * active renderer reports.
   *
   * @param fovY The vertical field of view, in radians.
   * @param aspect The width of the view divided by its height.
   * @param near The distance to the near clipping plane. Must be greater than zero.
   * @param far The distance to the far clipping plane. Must be greater than {@code near}.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   * @see #perspective(float, float, float, float, FlixelMatrix)
   */
  public static @NotNull FlixelMatrix perspectiveRad(
      float fovY, float aspect, float near, float far, @NotNull FlixelMatrix out) {
    return perspectiveRad(fovY, aspect, near, far, Flixel.graphics.isDepthZeroToOne(), out);
  }

  /**
   * Builds a perspective projection with the vertical field of view in radians.
   *
   * @param fovY The vertical field of view, in radians.
   * @param aspect The width of the view divided by its height.
   * @param near The distance to the near clipping plane. Must be greater than zero.
   * @param far The distance to the far clipping plane. Must be greater than {@code near}.
   * @param zeroToOne {@code true} for a {@code [0, 1]} depth range (WebGPU), {@code false} for {@code [-1, 1]}.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   * @see #perspective(float, float, float, float, boolean, FlixelMatrix)
   */
  public static @NotNull FlixelMatrix perspectiveRad(
      float fovY, float aspect, float near, float far, boolean zeroToOne, @NotNull FlixelMatrix out) {
    float f = 1f / (float) Math.tan(fovY * 0.5f);
    float range = near - far;
    clear(out);
    float[] m = out.val;
    m[FlixelMatrix.M00] = f / aspect;
    m[FlixelMatrix.M11] = f;
    if (zeroToOne) {
      m[FlixelMatrix.M22] = far / range;
      m[FlixelMatrix.M23] = near * far / range;
    } else {
      m[FlixelMatrix.M22] = (far + near) / range;
      m[FlixelMatrix.M23] = 2f * far * near / range;
    }
    m[FlixelMatrix.M32] = -1f;
    return out;
  }

  /**
   * Builds a 3D orthographic projection, using the depth range that the active renderer reports.
   *
   * @param left The left edge of the view volume.
   * @param right The right edge of the view volume.
   * @param bottom The bottom edge of the view volume.
   * @param top The top edge of the view volume.
   * @param near The distance to the near clipping plane, in front of the camera.
   * @param far The distance to the far clipping plane, in front of the camera.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   * @see #ortho(float, float, float, float, float, float, boolean, FlixelMatrix)
   */
  public static @NotNull FlixelMatrix ortho(
      float left, float right, float bottom, float top, float near, float far, @NotNull FlixelMatrix out) {
    return ortho(left, right, bottom, top, near, far, Flixel.graphics.isDepthZeroToOne(), out);
  }

  /**
   * Builds a 3D orthographic projection, where things keep the same size no matter how far away they are.
   *
   * <p>The camera looks down {@code -z}, so {@code near} and {@code far} are distances in front of it: a point at
   * {@code z = -near} gets depth {@code 0} (or {@code -1} when {@code zeroToOne} is {@code false}) and a point at
   * {@code z = -far} gets depth {@code 1}. This differs from {@link FlixelMatrix#setToOrtho}, which is set up for
   * the 2D renderer.
   *
   * @param left The left edge of the view volume.
   * @param right The right edge of the view volume.
   * @param bottom The bottom edge of the view volume.
   * @param top The top edge of the view volume.
   * @param near The distance to the near clipping plane, in front of the camera.
   * @param far The distance to the far clipping plane, in front of the camera.
   * @param zeroToOne {@code true} for a {@code [0, 1]} depth range (WebGPU), {@code false} for {@code [-1, 1]}.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   */
  public static @NotNull FlixelMatrix ortho(
      float left,
      float right,
      float bottom,
      float top,
      float near,
      float far,
      boolean zeroToOne,
      @NotNull FlixelMatrix out) {
    float range = near - far;
    clear(out);
    float[] m = out.val;
    m[FlixelMatrix.M00] = 2f / (right - left);
    m[FlixelMatrix.M11] = 2f / (top - bottom);
    m[FlixelMatrix.M03] = -(right + left) / (right - left);
    m[FlixelMatrix.M13] = -(top + bottom) / (top - bottom);
    if (zeroToOne) {
      m[FlixelMatrix.M22] = 1f / range;
      m[FlixelMatrix.M23] = near / range;
    } else {
      m[FlixelMatrix.M22] = 2f / range;
      m[FlixelMatrix.M23] = (far + near) / range;
    }
    m[FlixelMatrix.M33] = 1f;
    return out;
  }

  /**
   * Builds a view matrix for a camera at {@code eye} that looks at {@code target}.
   *
   * <p>A view matrix moves the whole world so that the camera sits at the origin looking down {@code -z} with
   * {@code +y} up. Picture a film set where, instead of moving the camera, the crew moves the entire set around a
   * camera bolted to the floor.
   *
   * <p>If {@code eye} and {@code target} are the same point, there is no direction to look in, so the result only
   * moves the world by {@code -eye}. If the view direction is parallel to {@code up}, another up direction is
   * picked so the result is still valid.
   *
   * @param eyeX The camera's x position.
   * @param eyeY The camera's y position.
   * @param eyeZ The camera's z position.
   * @param targetX The x position to look at.
   * @param targetY The y position to look at.
   * @param targetZ The z position to look at.
   * @param upX The x component of the up direction, usually {@code 0}.
   * @param upY The y component of the up direction, usually {@code 1}.
   * @param upZ The z component of the up direction, usually {@code 0}.
   * @param out The matrix that receives the result.
   * @return {@code out}, for chaining.
   */
  public static @NotNull FlixelMatrix lookAt(
      float eyeX,
      float eyeY,
      float eyeZ,
      float targetX,
      float targetY,
      float targetZ,
      float upX,
      float upY,
      float upZ,
      @NotNull FlixelMatrix out) {
    float fx = targetX - eyeX;
    float fy = targetY - eyeY;
    float fz = targetZ - eyeZ;
    float fLen = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
    if (fLen == 0f) {
      return out.idt().translate(-eyeX, -eyeY, -eyeZ);
    }
    fx /= fLen;
    fy /= fLen;
    fz /= fLen;
    // Side (right) vector s = f x up.
    float sx = fy * upZ - fz * upY;
    float sy = fz * upX - fx * upZ;
    float sz = fx * upY - fy * upX;
    float sLen = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
    if (sLen < 0.000001f) {
      // The view direction is parallel to up, so use another up that cannot be parallel to it.
      float altY = Math.abs(fy) < 0.9f ? 1f : 0f;
      float altZ = Math.abs(fy) < 0.9f ? 0f : 1f;
      sx = fy * altZ - fz * altY;
      sy = -fx * altZ;
      sz = fx * altY;
      sLen = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
    }
    sx /= sLen;
    sy /= sLen;
    sz /= sLen;
    // True up vector u = s x f.
    float ux = sy * fz - sz * fy;
    float uy = sz * fx - sx * fz;
    float uz = sx * fy - sy * fx;
    float[] m = out.val;
    m[FlixelMatrix.M00] = sx;
    m[FlixelMatrix.M01] = sy;
    m[FlixelMatrix.M02] = sz;
    m[FlixelMatrix.M03] = -(sx * eyeX + sy * eyeY + sz * eyeZ);
    m[FlixelMatrix.M10] = ux;
    m[FlixelMatrix.M11] = uy;
    m[FlixelMatrix.M12] = uz;
    m[FlixelMatrix.M13] = -(ux * eyeX + uy * eyeY + uz * eyeZ);
    m[FlixelMatrix.M20] = -fx;
    m[FlixelMatrix.M21] = -fy;
    m[FlixelMatrix.M22] = -fz;
    m[FlixelMatrix.M23] = fx * eyeX + fy * eyeY + fz * eyeZ;
    m[FlixelMatrix.M30] = 0f;
    m[FlixelMatrix.M31] = 0f;
    m[FlixelMatrix.M32] = 0f;
    m[FlixelMatrix.M33] = 1f;
    return out;
  }

  /**
   * Returns the determinant of a matrix.
   *
   * <p>A determinant of {@code 0} means the matrix squashes space flat and cannot be inverted.
   *
   * @param matrix The matrix to measure.
   * @return The determinant.
   */
  public static float determinant(@NotNull FlixelMatrix matrix) {
    float[] m = matrix.val;
    float c0 = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15]
        + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10];
    float c4 = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15]
        - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10];
    float c8 = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15]
        + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9];
    float c12 = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14]
        - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9];
    return m[0] * c0 + m[1] * c4 + m[2] * c8 + m[3] * c12;
  }

  /**
   * Writes the inverse of a matrix into {@code out}, the matrix that undoes it.
   *
   * <p>{@code out} may be the same object as {@code matrix}. When the matrix cannot be inverted (its determinant
   * is {@code 0}), {@code out} is left unchanged and this returns {@code false}.
   *
   * @param matrix The matrix to invert.
   * @param out The matrix that receives the inverse.
   * @return {@code true} if the inverse was written, {@code false} if the matrix cannot be inverted.
   */
  public static boolean invert(@NotNull FlixelMatrix matrix, @NotNull FlixelMatrix out) {
    // Cofactor expansion on the flat array. The inverse of a transposed matrix is the transposed inverse, so the
    // same formula works whether the array is read as rows or as columns.
    float[] m = matrix.val;
    float i0 = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15]
        + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10];
    float i4 = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15]
        - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10];
    float i8 = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15]
        + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9];
    float i12 = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14]
        - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9];
    float det = m[0] * i0 + m[1] * i4 + m[2] * i8 + m[3] * i12;
    if (det == 0f) {
      return false;
    }
    float i1 = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15]
        - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10];
    float i5 = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15]
        + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10];
    float i9 = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15]
        - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9];
    float i13 = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14]
        + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9];
    float i2 = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15]
        + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6];
    float i6 = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15]
        - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6];
    float i10 = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15]
        + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5];
    float i14 = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14]
        - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5];
    float i3 = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11]
        - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6];
    float i7 = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11]
        + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6];
    float i11 = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11]
        - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5];
    float i15 = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10]
        + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5];
    float inv = 1f / det;
    float[] o = out.val;
    o[0] = i0 * inv;
    o[1] = i1 * inv;
    o[2] = i2 * inv;
    o[3] = i3 * inv;
    o[4] = i4 * inv;
    o[5] = i5 * inv;
    o[6] = i6 * inv;
    o[7] = i7 * inv;
    o[8] = i8 * inv;
    o[9] = i9 * inv;
    o[10] = i10 * inv;
    o[11] = i11 * inv;
    o[12] = i12 * inv;
    o[13] = i13 * inv;
    o[14] = i14 * inv;
    o[15] = i15 * inv;
    return true;
  }

  /**
   * Multiplies two matrices and writes the product into {@code out} ({@code out = left * right}).
   *
   * <p>{@code out} may be the same object as {@code left} or {@code right}. When the product transforms a point,
   * {@code right} is applied first and then {@code left}. For example, an object's world matrix is
   * {@code parentWorld * local}.
   *
   * @param left The matrix on the left side of the product.
   * @param right The matrix on the right side of the product.
   * @param out The matrix that receives the product.
   * @return {@code out}, for chaining.
   */
  public static @NotNull FlixelMatrix mul(
      @NotNull FlixelMatrix left, @NotNull FlixelMatrix right, @NotNull FlixelMatrix out) {
    if (out == right) {
      if (out == left) {
        // Squaring a matrix in place: FlixelMatrix.mul(...) reads every value before writing, so it is safe.
        return out.mul(right);
      }
      // out = left * out. Column c of the product only reads column c of right, so each column can be written
      // back as soon as it is computed.
      float[] a = left.val;
      float[] b = out.val;
      for (int col = 0; col < 4; col++) {
        int c = col * 4;
        float b0 = b[c];
        float b1 = b[c + 1];
        float b2 = b[c + 2];
        float b3 = b[c + 3];
        b[c] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3;
        b[c + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3;
        b[c + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3;
        b[c + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3;
      }
      return out;
    }
    if (out != left) {
      out.set(left);
    }
    return out.mul(right);
  }

  private static void clear(@NotNull FlixelMatrix out) {
    float[] m = out.val;
    for (int i = 0; i < 16; i++) {
      m[i] = 0f;
    }
  }
}
