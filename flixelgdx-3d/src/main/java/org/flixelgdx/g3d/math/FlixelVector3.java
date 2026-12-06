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

import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;

/**
 * A mutable 3D vector with {@code x}, {@code y} and {@code z} components, used for positions, directions,
 * velocities and scales in 3D space.
 *
 * <p>3D space in FlixelGDX 3D is y-up and right-handed, and 1 unit is 1 meter. That means {@code +x} points right,
 * {@code +y} points up, and {@code +z} points toward the viewer (out of the screen), so a camera that has not been
 * turned looks down {@code -z}.
 *
 * <p>Every operation changes this vector in place and returns {@code this}, so calls can be chained and no new
 * objects are created. Think of a vector like a whiteboard: you keep one around and wipe it clean for each new
 * calculation instead of buying a new board every time.
 *
 * <pre>{@code
 * // Kept as a field so it is reused every frame.
 * private final FlixelVector3 toTarget = new FlixelVector3();
 *
 * public void update(float elapsed) {
 *   toTarget.set(targetX, targetY, targetZ).sub(myX, myY, myZ).normalize().scale(speed * elapsed);
 * }
 * }</pre>
 *
 * <p>This class is not thread safe.
 */
public class FlixelVector3 {

  /** The x component (right is positive). */
  public float x;

  /** The y component (up is positive). */
  public float y;

  /** The z component (toward the viewer is positive). */
  public float z;

  /** Creates a vector with all three components set to zero. */
  public FlixelVector3() {}

  /**
   * Creates a vector that copies another vector's components.
   *
   * @param other The vector to copy.
   */
  public FlixelVector3(@NotNull FlixelVector3 other) {
    this(other.x, other.y, other.z);
  }

  /**
   * Creates a vector with the given components.
   *
   * @param x The x component.
   * @param y The y component.
   * @param z The z component.
   */
  public FlixelVector3(float x, float y, float z) {
    this.x = x;
    this.y = y;
    this.z = z;
  }

  /**
   * Copies another vector's components into this one.
   *
   * @param other The vector to copy from.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 set(@NotNull FlixelVector3 other) {
    return set(other.x, other.y, other.z);
  }

  /**
   * Sets all three components at once.
   *
   * @param x The new x component.
   * @param y The new y component.
   * @param z The new z component.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 set(float x, float y, float z) {
    this.x = x;
    this.y = y;
    this.z = z;
    return this;
  }

  /**
   * Sets all three components to zero.
   *
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 setZero() {
    return set(0f, 0f, 0f);
  }

  /**
   * Adds another vector to this one.
   *
   * @param other The vector to add.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 add(@NotNull FlixelVector3 other) {
    return add(other.x, other.y, other.z);
  }

  /**
   * Adds the given amounts to this vector's components.
   *
   * @param dx The amount to add to {@code x}.
   * @param dy The amount to add to {@code y}.
   * @param dz The amount to add to {@code z}.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 add(float dx, float dy, float dz) {
    x += dx;
    y += dy;
    z += dz;
    return this;
  }

  /**
   * Subtracts another vector from this one.
   *
   * @param other The vector to subtract.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 sub(@NotNull FlixelVector3 other) {
    return sub(other.x, other.y, other.z);
  }

  /**
   * Subtracts the given amounts from this vector's components.
   *
   * @param dx The amount to subtract from {@code x}.
   * @param dy The amount to subtract from {@code y}.
   * @param dz The amount to subtract from {@code z}.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 sub(float dx, float dy, float dz) {
    x -= dx;
    y -= dy;
    z -= dz;
    return this;
  }

  /**
   * Multiplies all three components by the same factor.
   *
   * @param factor The factor to multiply by.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 scale(float factor) {
    return scale(factor, factor, factor);
  }

  /**
   * Multiplies each component by its own factor.
   *
   * @param factorX The factor for {@code x}.
   * @param factorY The factor for {@code y}.
   * @param factorZ The factor for {@code z}.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 scale(float factorX, float factorY, float factorZ) {
    x *= factorX;
    y *= factorY;
    z *= factorZ;
    return this;
  }

  /**
   * Flips the direction of this vector by negating every component.
   *
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 negate() {
    return set(-x, -y, -z);
  }

  /**
   * Returns the dot product of this vector and another one.
   *
   * <p>For two vectors of length 1, the dot product is the cosine of the angle between them: {@code 1} when they
   * point the same way, {@code 0} when they are at a right angle, and {@code -1} when they point in opposite
   * directions.
   *
   * @param other The other vector.
   * @return The dot product.
   */
  public float dot(@NotNull FlixelVector3 other) {
    return dot(other.x, other.y, other.z);
  }

  /**
   * Returns the dot product of this vector and the vector {@code (ox, oy, oz)}.
   *
   * @param ox The other vector's x component.
   * @param oy The other vector's y component.
   * @param oz The other vector's z component.
   * @return The dot product.
   */
  public float dot(float ox, float oy, float oz) {
    return x * ox + y * oy + z * oz;
  }

  /**
   * Sets this vector to the cross product of itself and another vector ({@code this = this x other}).
   *
   * <p>The result is at a right angle to both vectors and follows the right-hand rule: crossing {@code +x} with
   * {@code +y} gives {@code +z}.
   *
   * @param other The vector on the right side of the cross product.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 cross(@NotNull FlixelVector3 other) {
    return cross(other.x, other.y, other.z);
  }

  /**
   * Sets this vector to the cross product of itself and the vector {@code (ox, oy, oz)}.
   *
   * @param ox The other vector's x component.
   * @param oy The other vector's y component.
   * @param oz The other vector's z component.
   * @return This vector, for chaining.
   * @see #cross(FlixelVector3)
   */
  public @NotNull FlixelVector3 cross(float ox, float oy, float oz) {
    return set(y * oz - z * oy, z * ox - x * oz, x * oy - y * ox);
  }

  /**
   * Returns the length (magnitude) of this vector.
   *
   * @return The length of this vector.
   */
  public float length() {
    return (float) Math.sqrt(lengthSquared());
  }

  /**
   * Returns the squared length of this vector.
   *
   * <p>This skips the square root, so it is cheaper than {@link #length()}. Use it to compare lengths.
   *
   * @return The squared length of this vector.
   */
  public float lengthSquared() {
    return x * x + y * y + z * z;
  }

  /**
   * Scales this vector so its length becomes 1, keeping its direction.
   *
   * <p>A zero-length vector has no direction, so it is left unchanged.
   *
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 normalize() {
    float lenSq = lengthSquared();
    if (lenSq == 0f || lenSq == 1f) {
      return this;
    }
    return scale(1f / (float) Math.sqrt(lenSq));
  }

  /**
   * Moves this vector toward another one by a fraction of the distance between them.
   *
   * @param target The vector to move toward.
   * @param alpha How far to move: {@code 0} keeps this vector, {@code 1} lands on {@code target}.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 lerp(@NotNull FlixelVector3 target, float alpha) {
    return set(x + (target.x - x) * alpha, y + (target.y - y) * alpha, z + (target.z - z) * alpha);
  }

  /**
   * Returns the distance between this vector and another one, both treated as points.
   *
   * @param other The other point.
   * @return The distance between the two points.
   */
  public float distanceTo(@NotNull FlixelVector3 other) {
    return distanceTo(other.x, other.y, other.z);
  }

  /**
   * Returns the distance between this vector and the point {@code (ox, oy, oz)}.
   *
   * @param ox The other point's x coordinate.
   * @param oy The other point's y coordinate.
   * @param oz The other point's z coordinate.
   * @return The distance between the two points.
   */
  public float distanceTo(float ox, float oy, float oz) {
    return (float) Math.sqrt(distanceSquaredTo(ox, oy, oz));
  }

  /**
   * Returns the squared distance between this vector and the point {@code (ox, oy, oz)}.
   *
   * <p>This skips the square root, so it is cheaper than {@link #distanceTo(float, float, float)}. Use it to
   * compare distances.
   *
   * @param ox The other point's x coordinate.
   * @param oy The other point's y coordinate.
   * @param oz The other point's z coordinate.
   * @return The squared distance between the two points.
   */
  public float distanceSquaredTo(float ox, float oy, float oz) {
    float dx = ox - x;
    float dy = oy - y;
    float dz = oz - z;
    return dx * dx + dy * dy + dz * dz;
  }

  /**
   * Transforms this vector as a point by a matrix, so translation, rotation and scale all apply.
   *
   * <p>The vector is treated as {@code (x, y, z, 1)} and the bottom row of the matrix is ignored, which is right
   * for model and view matrices. For a projection matrix, use {@link #project(FlixelMatrix)} instead.
   *
   * @param matrix The matrix to transform by.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 transformPoint(@NotNull FlixelMatrix matrix) {
    float[] m = matrix.val;
    return set(
        m[FlixelMatrix.M00] * x + m[FlixelMatrix.M01] * y + m[FlixelMatrix.M02] * z + m[FlixelMatrix.M03],
        m[FlixelMatrix.M10] * x + m[FlixelMatrix.M11] * y + m[FlixelMatrix.M12] * z + m[FlixelMatrix.M13],
        m[FlixelMatrix.M20] * x + m[FlixelMatrix.M21] * y + m[FlixelMatrix.M22] * z + m[FlixelMatrix.M23]);
  }

  /**
   * Transforms this vector as a direction by a matrix, so rotation and scale apply but translation does not.
   *
   * <p>The vector is treated as {@code (x, y, z, 0)}. The result is not normalized, so call {@link #normalize()}
   * afterwards if the matrix holds a scale and you need a unit direction.
   *
   * @param matrix The matrix to transform by.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 transformDirection(@NotNull FlixelMatrix matrix) {
    float[] m = matrix.val;
    return set(
        m[FlixelMatrix.M00] * x + m[FlixelMatrix.M01] * y + m[FlixelMatrix.M02] * z,
        m[FlixelMatrix.M10] * x + m[FlixelMatrix.M11] * y + m[FlixelMatrix.M12] * z,
        m[FlixelMatrix.M20] * x + m[FlixelMatrix.M21] * y + m[FlixelMatrix.M22] * z);
  }

  /**
   * Transforms this vector as a point by a full 4x4 matrix and divides by the resulting {@code w}.
   *
   * <p>Use this with a projection matrix (or a combined view-projection matrix) to turn a point in view or world
   * space into normalized device coordinates. When the resulting {@code w} is {@code 0}, the point sits on the
   * camera plane and has no projection, so no division happens.
   *
   * @param matrix The matrix to transform by.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 project(@NotNull FlixelMatrix matrix) {
    float[] m = matrix.val;
    float w = m[FlixelMatrix.M30] * x + m[FlixelMatrix.M31] * y + m[FlixelMatrix.M32] * z + m[FlixelMatrix.M33];
    transformPoint(matrix);
    if (w != 0f && w != 1f) {
      scale(1f / w);
    }
    return this;
  }

  /**
   * Rotates this vector by a quaternion.
   *
   * @param rotation The rotation to apply. It should have a length of 1.
   * @return This vector, for chaining.
   */
  public @NotNull FlixelVector3 rotate(@NotNull FlixelQuaternion rotation) {
    float qx = rotation.x;
    float qy = rotation.y;
    float qz = rotation.z;
    float qw = rotation.w;
    // t = 2 * cross(q.xyz, v), then v' = v + w * t + cross(q.xyz, t).
    float tx = 2f * (qy * z - qz * y);
    float ty = 2f * (qz * x - qx * z);
    float tz = 2f * (qx * y - qy * x);
    return set(
        x + qw * tx + (qy * tz - qz * ty),
        y + qw * ty + (qz * tx - qx * tz),
        z + qw * tz + (qx * ty - qy * tx));
  }

  /**
   * Returns whether every component is exactly zero.
   *
   * @return {@code true} if this is the zero vector.
   */
  public boolean isZero() {
    return x == 0f && y == 0f && z == 0f;
  }

  /**
   * Returns whether this vector is equal to another one, allowing a tiny rounding error.
   *
   * <p>The allowed error is {@link FlixelMath#FLOAT_ROUNDING_ERROR}.
   *
   * @param other The vector to compare with.
   * @return {@code true} if each component differs by no more than the rounding error.
   */
  public boolean isEqual(@NotNull FlixelVector3 other) {
    return isEqual(other, FlixelMath.FLOAT_ROUNDING_ERROR);
  }

  /**
   * Returns whether this vector is equal to another one, allowing the given error per component.
   *
   * @param other The vector to compare with.
   * @param epsilon The largest difference allowed for each component.
   * @return {@code true} if each component differs by no more than {@code epsilon}.
   */
  public boolean isEqual(@NotNull FlixelVector3 other, float epsilon) {
    return Math.abs(x - other.x) <= epsilon && Math.abs(y - other.y) <= epsilon && Math.abs(z - other.z) <= epsilon;
  }

  @Override
  public String toString() {
    return "(" + x + ", " + y + ", " + z + ")";
  }
}
