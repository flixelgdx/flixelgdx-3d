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
 * A mutable quaternion that stores a 3D rotation.
 *
 * <p>A quaternion is four numbers ({@code x}, {@code y}, {@code z}, {@code w}) that describe "turn this much around
 * this axis". Think of it like the instructions on a combination lock dial: instead of remembering three separate
 * turns (which can jam when two of them line up, a problem known as gimbal lock), it remembers one single twist
 * that gets you to the final orientation. That makes quaternions safe to combine and to blend smoothly, which is why
 * every 3D object stores its rotation as one.
 *
 * <p>You rarely need to touch the four numbers yourself. Build rotations from angles with
 * {@link #setFromAxis(float, float, float, float)} or {@link #setFromEuler(float, float, float)}, combine them with
 * {@link #mul(FlixelQuaternion)}, and blend them with {@link #slerp(FlixelQuaternion, float)}.
 *
 * <pre>{@code
 * FlixelQuaternion turn = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f);
 * FlixelVector3 v = new FlixelVector3(1f, 0f, 0f).rotate(turn); // Now (0, 0, -1).
 * }</pre>
 *
 * <p>Rotations follow the right-hand rule in FlixelGDX 3D's y-up, right-handed space: point your right thumb along
 * the axis, and your fingers curl in the direction of a positive angle. Methods that take degrees use the plain
 * name, and methods that take radians add a {@code Rad} suffix.
 *
 * <p>Every operation changes this quaternion in place and returns {@code this}, so calls can be chained and no new
 * objects are created. This class is not thread safe.
 */
public class FlixelQuaternion {

  /** The x component of the rotation axis part. */
  public float x;

  /** The y component of the rotation axis part. */
  public float y;

  /** The z component of the rotation axis part. */
  public float z;

  /** The w (angle) component. */
  public float w;

  /** Creates the identity quaternion, which is no rotation at all. */
  public FlixelQuaternion() {
    idt();
  }

  /**
   * Creates a quaternion that copies another one.
   *
   * @param other The quaternion to copy.
   */
  public FlixelQuaternion(@NotNull FlixelQuaternion other) {
    set(other);
  }

  /**
   * Creates a quaternion from its four raw components.
   *
   * @param x The x component.
   * @param y The y component.
   * @param z The z component.
   * @param w The w component.
   */
  public FlixelQuaternion(float x, float y, float z, float w) {
    set(x, y, z, w);
  }

  /**
   * Resets this quaternion to the identity, which is no rotation at all.
   *
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion idt() {
    return set(0f, 0f, 0f, 1f);
  }

  /**
   * Copies another quaternion into this one.
   *
   * @param other The quaternion to copy from.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion set(@NotNull FlixelQuaternion other) {
    return set(other.x, other.y, other.z, other.w);
  }

  /**
   * Sets the four raw components.
   *
   * @param x The x component.
   * @param y The y component.
   * @param z The z component.
   * @param w The w component.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion set(float x, float y, float z, float w) {
    this.x = x;
    this.y = y;
    this.z = z;
    this.w = w;
    return this;
  }

  /**
   * Sets this quaternion to a rotation of the given angle, in degrees, around an axis.
   *
   * <p>The axis does not need to have a length of 1; it is normalized here. A zero-length axis gives the identity.
   *
   * @param axisX The axis x component.
   * @param axisY The axis y component.
   * @param axisZ The axis z component.
   * @param degrees The angle to turn, in degrees, following the right-hand rule.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion setFromAxis(float axisX, float axisY, float axisZ, float degrees) {
    return setFromAxisRad(axisX, axisY, axisZ, degrees * FlixelMath.DEG_TO_RAD);
  }

  /**
   * Sets this quaternion to a rotation of the given angle, in radians, around an axis.
   *
   * @param axisX The axis x component.
   * @param axisY The axis y component.
   * @param axisZ The axis z component.
   * @param radians The angle to turn, in radians, following the right-hand rule.
   * @return This quaternion, for chaining.
   * @see #setFromAxis(float, float, float, float)
   */
  public @NotNull FlixelQuaternion setFromAxisRad(float axisX, float axisY, float axisZ, float radians) {
    float len = (float) Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
    if (len == 0f) {
      return idt();
    }
    float half = radians * 0.5f;
    float s = (float) Math.sin(half) / len;
    return set(axisX * s, axisY * s, axisZ * s, (float) Math.cos(half));
  }

  /**
   * Sets this quaternion from three Euler angles in degrees.
   *
   * <p>The angles are applied in the order Z, then X, then Y, which is the usual order for y-up games (yaw, pitch,
   * roll). In other words, the result equals {@code yaw * pitch * roll}, where {@code yaw} turns around the y axis,
   * {@code pitch} around the x axis and {@code roll} around the z axis. Because yaw comes last, turning left and
   * right always happens around the world's up axis, no matter how the object is tilted.
   *
   * @param degreesX The pitch, around the x axis, in degrees.
   * @param degreesY The yaw, around the y axis, in degrees.
   * @param degreesZ The roll, around the z axis, in degrees.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion setFromEuler(float degreesX, float degreesY, float degreesZ) {
    return setFromEulerRad(
        degreesX * FlixelMath.DEG_TO_RAD, degreesY * FlixelMath.DEG_TO_RAD, degreesZ * FlixelMath.DEG_TO_RAD);
  }

  /**
   * Sets this quaternion from three Euler angles in radians.
   *
   * @param radiansX The pitch, around the x axis, in radians.
   * @param radiansY The yaw, around the y axis, in radians.
   * @param radiansZ The roll, around the z axis, in radians.
   * @return This quaternion, for chaining.
   * @see #setFromEuler(float, float, float)
   */
  public @NotNull FlixelQuaternion setFromEulerRad(float radiansX, float radiansY, float radiansZ) {
    float c1 = (float) Math.cos(radiansX * 0.5f);
    float s1 = (float) Math.sin(radiansX * 0.5f);
    float c2 = (float) Math.cos(radiansY * 0.5f);
    float s2 = (float) Math.sin(radiansY * 0.5f);
    float c3 = (float) Math.cos(radiansZ * 0.5f);
    float s3 = (float) Math.sin(radiansZ * 0.5f);
    return set(
        s1 * c2 * c3 + c1 * s2 * s3,
        c1 * s2 * c3 - s1 * c2 * s3,
        c1 * c2 * s3 - s1 * s2 * c3,
        c1 * c2 * c3 + s1 * s2 * s3);
  }

  /**
   * Writes this rotation as Euler angles in degrees into {@code out}, using the same order as
   * {@link #setFromEuler(float, float, float)}.
   *
   * <p>{@code out.x} receives the pitch, {@code out.y} the yaw and {@code out.z} the roll. A rotation can be
   * written as Euler angles in more than one way, so the angles you get back may differ from the ones you put in
   * while still describing the same rotation. When the pitch is straight up or down, the roll is reported as
   * {@code 0} and the whole turn goes into the yaw.
   *
   * @param out The vector that receives the angles.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 toEuler(@NotNull FlixelVector3 out) {
    return toEulerRad(out).scale(FlixelMath.RAD_TO_DEG);
  }

  /**
   * Writes this rotation as Euler angles in radians into {@code out}.
   *
   * @param out The vector that receives the angles.
   * @return {@code out}, for chaining.
   * @see #toEuler(FlixelVector3)
   */
  public @NotNull FlixelVector3 toEulerRad(@NotNull FlixelVector3 out) {
    // These are the rotation matrix entries (row, column) that the extraction needs.
    float m11 = 1f - 2f * (y * y + z * z);
    float m13 = 2f * (x * z + y * w);
    float m21 = 2f * (x * y + z * w);
    float m22 = 1f - 2f * (x * x + z * z);
    float m23 = 2f * (y * z - x * w);
    float m31 = 2f * (x * z - y * w);
    float m33 = 1f - 2f * (x * x + y * y);
    float clamped = FlixelMath.clamp(m23, -1f, 1f);
    float pitch = (float) Math.asin(-clamped);
    if (Math.abs(clamped) < 0.9999999f) {
      return out.set(pitch, (float) Math.atan2(m13, m33), (float) Math.atan2(m21, m22));
    }
    return out.set(pitch, (float) Math.atan2(-m31, m11), 0f);
  }

  /**
   * Sets this quaternion from three axes that describe an orientation.
   *
   * <p>The three axes are where the rotation sends {@code +x}, {@code +y} and {@code +z}. They must have a length
   * of 1 and be at right angles to each other, like the columns of a rotation matrix.
   *
   * @param xAxisX The x component of the rotated x axis.
   * @param xAxisY The y component of the rotated x axis.
   * @param xAxisZ The z component of the rotated x axis.
   * @param yAxisX The x component of the rotated y axis.
   * @param yAxisY The y component of the rotated y axis.
   * @param yAxisZ The z component of the rotated y axis.
   * @param zAxisX The x component of the rotated z axis.
   * @param zAxisY The y component of the rotated z axis.
   * @param zAxisZ The z component of the rotated z axis.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion setFromAxes(
      float xAxisX,
      float xAxisY,
      float xAxisZ,
      float yAxisX,
      float yAxisY,
      float yAxisZ,
      float zAxisX,
      float zAxisY,
      float zAxisZ) {
    // Matrix entries named (row, column); each axis is a column.
    float m00 = xAxisX;
    float m10 = xAxisY;
    float m20 = xAxisZ;
    float m01 = yAxisX;
    float m11 = yAxisY;
    float m21 = yAxisZ;
    float m02 = zAxisX;
    float m12 = zAxisY;
    float m22 = zAxisZ;
    float trace = m00 + m11 + m22;
    if (trace > 0f) {
      float s = 0.5f / (float) Math.sqrt(trace + 1f);
      return set((m21 - m12) * s, (m02 - m20) * s, (m10 - m01) * s, 0.25f / s);
    }
    if (m00 > m11 && m00 > m22) {
      float s = 2f * (float) Math.sqrt(1f + m00 - m11 - m22);
      return set(0.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s);
    }
    if (m11 > m22) {
      float s = 2f * (float) Math.sqrt(1f + m11 - m00 - m22);
      return set((m01 + m10) / s, 0.25f * s, (m12 + m21) / s, (m02 - m20) / s);
    }
    float s = 2f * (float) Math.sqrt(1f + m22 - m00 - m11);
    return set((m02 + m20) / s, (m12 + m21) / s, 0.25f * s, (m10 - m01) / s);
  }

  /**
   * Sets this quaternion so that its {@code +z} axis points along a direction, with its {@code +y} axis as close
   * to an up direction as possible.
   *
   * <p>glTF models face {@code +z}, so this turns a model to face the given direction. If the direction is zero,
   * this quaternion is left unchanged. If the direction is parallel to the up vector, a different up vector is
   * picked so the result is still a valid rotation.
   *
   * @param dirX The x component of the direction to face.
   * @param dirY The y component of the direction to face.
   * @param dirZ The z component of the direction to face.
   * @param upX The x component of the up direction.
   * @param upY The y component of the up direction.
   * @param upZ The z component of the up direction.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion setLookRotation(
      float dirX, float dirY, float dirZ, float upX, float upY, float upZ) {
    float len = (float) Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
    if (len == 0f) {
      return this;
    }
    float zx = dirX / len;
    float zy = dirY / len;
    float zz = dirZ / len;
    // x axis = up x z.
    float xx = upY * zz - upZ * zy;
    float xy = upZ * zx - upX * zz;
    float xz = upX * zy - upY * zx;
    float xLen = (float) Math.sqrt(xx * xx + xy * xy + xz * xz);
    if (xLen < 0.000001f) {
      // The direction is parallel to up, so use another up that cannot be parallel to it.
      float altX = Math.abs(zy) < 0.9f ? 0f : 1f;
      float altY = Math.abs(zy) < 0.9f ? 1f : 0f;
      xx = altY * zz;
      xy = -altX * zz;
      xz = altX * zy - altY * zx;
      xLen = (float) Math.sqrt(xx * xx + xy * xy + xz * xz);
    }
    xx /= xLen;
    xy /= xLen;
    xz /= xLen;
    // y axis = z x x.
    float yx = zy * xz - zz * xy;
    float yy = zz * xx - zx * xz;
    float yz = zx * xy - zy * xx;
    return setFromAxes(xx, xy, xz, yx, yy, yz, zx, zy, zz);
  }

  /**
   * Multiplies this quaternion by another one ({@code this = this * other}).
   *
   * <p>When the result rotates a vector, {@code other} is applied first and then the old value of this
   * quaternion. Applied to an object's rotation, that means {@code other} turns the object around its own local
   * axes.
   *
   * @param other The quaternion on the right side of the product.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion mul(@NotNull FlixelQuaternion other) {
    return mul(other.x, other.y, other.z, other.w);
  }

  /**
   * Multiplies this quaternion by the quaternion {@code (ox, oy, oz, ow)} ({@code this = this * other}).
   *
   * @param ox The other quaternion's x component.
   * @param oy The other quaternion's y component.
   * @param oz The other quaternion's z component.
   * @param ow The other quaternion's w component.
   * @return This quaternion, for chaining.
   * @see #mul(FlixelQuaternion)
   */
  public @NotNull FlixelQuaternion mul(float ox, float oy, float oz, float ow) {
    return set(
        w * ox + x * ow + y * oz - z * oy,
        w * oy - x * oz + y * ow + z * ox,
        w * oz + x * oy - y * ox + z * ow,
        w * ow - x * ox - y * oy - z * oz);
  }

  /**
   * Multiplies another quaternion by this one and stores the result here ({@code this = other * this}).
   *
   * <p>When the result rotates a vector, the old value of this quaternion is applied first and then
   * {@code other}. Applied to an object's rotation, that means {@code other} turns the object around the world's
   * axes.
   *
   * @param other The quaternion on the left side of the product.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion premul(@NotNull FlixelQuaternion other) {
    float ox = other.x;
    float oy = other.y;
    float oz = other.z;
    float ow = other.w;
    return set(
        ow * x + ox * w + oy * z - oz * y,
        ow * y - ox * z + oy * w + oz * x,
        ow * z + ox * y - oy * x + oz * w,
        ow * w - ox * x - oy * y - oz * z);
  }

  /**
   * Flips the axis part of this quaternion, which undoes the rotation when the quaternion has a length of 1.
   *
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion conjugate() {
    return set(-x, -y, -z, w);
  }

  /**
   * Turns this quaternion into its inverse, the rotation that undoes it.
   *
   * <p>For a quaternion with a length of 1 this is the same as {@link #conjugate()}. A zero quaternion has no
   * inverse and is left unchanged.
   *
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion invert() {
    float lenSq = lengthSquared();
    if (lenSq == 0f) {
      return this;
    }
    float inv = 1f / lenSq;
    return set(-x * inv, -y * inv, -z * inv, w * inv);
  }

  /**
   * Returns the length of this quaternion. A quaternion that holds a pure rotation has a length of 1.
   *
   * @return The length of this quaternion.
   */
  public float length() {
    return (float) Math.sqrt(lengthSquared());
  }

  /**
   * Returns the squared length of this quaternion.
   *
   * @return The squared length of this quaternion.
   */
  public float lengthSquared() {
    return x * x + y * y + z * z + w * w;
  }

  /**
   * Scales this quaternion to a length of 1, which removes the small errors that build up after many
   * multiplications. A zero quaternion becomes the identity.
   *
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion normalize() {
    float lenSq = lengthSquared();
    if (lenSq == 0f) {
      return idt();
    }
    if (lenSq == 1f) {
      return this;
    }
    float inv = 1f / (float) Math.sqrt(lenSq);
    return set(x * inv, y * inv, z * inv, w * inv);
  }

  /**
   * Returns the dot product of this quaternion and another one.
   *
   * @param other The other quaternion.
   * @return The dot product.
   */
  public float dot(@NotNull FlixelQuaternion other) {
    return x * other.x + y * other.y + z * other.z + w * other.w;
  }

  /**
   * Blends this rotation toward another one along the shortest arc, at a constant turning speed.
   *
   * <p>"Slerp" means spherical linear interpolation. Picture a point moving along the surface of a globe instead
   * of cutting straight through it: the turn speeds up and slows down evenly, so a camera or a turning character
   * looks smooth. Both quaternions should have a length of 1.
   *
   * @param target The rotation to blend toward.
   * @param alpha How far to blend: {@code 0} keeps this rotation, {@code 1} lands on {@code target}.
   * @return This quaternion, for chaining.
   */
  public @NotNull FlixelQuaternion slerp(@NotNull FlixelQuaternion target, float alpha) {
    float tx = target.x;
    float ty = target.y;
    float tz = target.z;
    float tw = target.w;
    float d = x * tx + y * ty + z * tz + w * tw;
    // q and -q are the same rotation; flip the target so the blend takes the shorter way around.
    if (d < 0f) {
      tx = -tx;
      ty = -ty;
      tz = -tz;
      tw = -tw;
      d = -d;
    }
    float s0;
    float s1;
    if (d > 0.9995f) {
      // The rotations are almost equal, so a straight blend is accurate and avoids dividing by a tiny sine.
      s0 = 1f - alpha;
      s1 = alpha;
    } else {
      float theta0 = (float) Math.acos(d);
      float sin0 = (float) Math.sin(theta0);
      s0 = (float) Math.sin((1f - alpha) * theta0) / sin0;
      s1 = (float) Math.sin(alpha * theta0) / sin0;
    }
    set(x * s0 + tx * s1, y * s0 + ty * s1, z * s0 + tz * s1, w * s0 + tw * s1);
    return normalize();
  }

  /**
   * Writes this rotation into a matrix, replacing all sixteen of its values.
   *
   * <p>The result has no translation and no scale. The quaternion should have a length of 1.
   *
   * @param out The matrix that receives the rotation.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelMatrix toMatrix(@NotNull FlixelMatrix out) {
    float[] m = out.val;
    float xx = x * x;
    float yy = y * y;
    float zz = z * z;
    float xy = x * y;
    float xz = x * z;
    float yz = y * z;
    float wx = w * x;
    float wy = w * y;
    float wz = w * z;
    m[FlixelMatrix.M00] = 1f - 2f * (yy + zz);
    m[FlixelMatrix.M01] = 2f * (xy - wz);
    m[FlixelMatrix.M02] = 2f * (xz + wy);
    m[FlixelMatrix.M03] = 0f;
    m[FlixelMatrix.M10] = 2f * (xy + wz);
    m[FlixelMatrix.M11] = 1f - 2f * (xx + zz);
    m[FlixelMatrix.M12] = 2f * (yz - wx);
    m[FlixelMatrix.M13] = 0f;
    m[FlixelMatrix.M20] = 2f * (xz - wy);
    m[FlixelMatrix.M21] = 2f * (yz + wx);
    m[FlixelMatrix.M22] = 1f - 2f * (xx + yy);
    m[FlixelMatrix.M23] = 0f;
    m[FlixelMatrix.M30] = 0f;
    m[FlixelMatrix.M31] = 0f;
    m[FlixelMatrix.M32] = 0f;
    m[FlixelMatrix.M33] = 1f;
    return out;
  }

  /**
   * Returns whether this quaternion is the identity, allowing a tiny rounding error.
   *
   * @return {@code true} if this quaternion is no rotation at all.
   */
  public boolean isIdentity() {
    return componentsEqual(0f, 0f, 0f, 1f, FlixelMath.FLOAT_ROUNDING_ERROR);
  }

  /**
   * Returns whether this quaternion is equal to another one, allowing a tiny rounding error.
   *
   * <p>The components are compared directly, so {@code q} and {@code -q} count as different even though they
   * describe the same rotation. Use {@link #isSameRotation(FlixelQuaternion, float)} to compare rotations.
   *
   * @param other The quaternion to compare with.
   * @return {@code true} if each component differs by no more than {@link FlixelMath#FLOAT_ROUNDING_ERROR}.
   */
  public boolean isEqual(@NotNull FlixelQuaternion other) {
    return isEqual(other, FlixelMath.FLOAT_ROUNDING_ERROR);
  }

  /**
   * Returns whether this quaternion is equal to another one, allowing the given error per component.
   *
   * @param other The quaternion to compare with.
   * @param epsilon The largest difference allowed for each component.
   * @return {@code true} if each component differs by no more than {@code epsilon}.
   */
  public boolean isEqual(@NotNull FlixelQuaternion other, float epsilon) {
    return componentsEqual(other.x, other.y, other.z, other.w, epsilon);
  }

  /**
   * Returns whether this quaternion describes the same rotation as another one, allowing the given error.
   *
   * <p>Unlike {@link #isEqual(FlixelQuaternion, float)}, this treats {@code q} and {@code -q} as equal, because
   * they turn things the same way.
   *
   * @param other The quaternion to compare with.
   * @param epsilon The largest difference allowed for each component.
   * @return {@code true} if both quaternions describe the same rotation.
   */
  public boolean isSameRotation(@NotNull FlixelQuaternion other, float epsilon) {
    return componentsEqual(other.x, other.y, other.z, other.w, epsilon)
        || componentsEqual(-other.x, -other.y, -other.z, -other.w, epsilon);
  }

  @Override
  public String toString() {
    return "(" + x + ", " + y + ", " + z + ", " + w + ")";
  }

  private boolean componentsEqual(float ox, float oy, float oz, float ow, float epsilon) {
    return Math.abs(x - ox) <= epsilon
        && Math.abs(y - oy) <= epsilon
        && Math.abs(z - oz) <= epsilon
        && Math.abs(w - ow) <= epsilon;
  }
}
