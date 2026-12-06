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

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A ray: a starting point and a direction, like a laser pointer that shines forever in one direction.
 *
 * <p>Rays answer "what is in that direction, and how far away?": what the mouse points at, whether an enemy can see
 * the player, where a bullet lands. The direction is always kept at a length of 1, so the distances the
 * {@code intersect...} methods return are in meters along the ray, and {@link #getPoint(float, FlixelVector3)} turns
 * a distance back into a point.
 *
 * <pre>{@code
 * // Kept as fields so nothing is created every frame.
 * private final FlixelRay ray = new FlixelRay();
 * private final FlixelVector3 normal = new FlixelVector3();
 *
 * public void update(float elapsed) {
 *   ray.set(0f, 10f, 0f, 0f, -1f, 0f); // Straight down from 10 meters up.
 *   float distance = ray.intersectBox(crateBounds, normal);
 *   if (distance != FlixelRay.MISS) {
 *     // The crate's top is 'distance' meters below, and 'normal' points up, out of the face that was hit.
 *   }
 * }
 * }</pre>
 *
 * <p>Every {@code intersect...} method returns the distance from the origin to the first point where the ray enters
 * the shape, or {@link #MISS} when it does not hit it in front of the origin. A ray that starts inside a box or a
 * sphere hits it at distance {@code 0}, and the normal it reports then points back against the ray. The optional
 * {@code normal} parameter receives the unit normal of the surface that was hit; it is left alone on a miss. Nothing
 * is allocated, and this class is not thread safe.
 */
public class FlixelRay {

  /** What the {@code intersect...} methods return when the ray misses the shape. */
  public static final float MISS = -1f;

  /** How close to parallel a ray and a triangle may be (as the sine of the angle between them) and still hit. */
  private static final float PARALLEL_EPSILON = 1e-6f;

  private float originX;
  private float originY;
  private float originZ;
  private float directionX;
  private float directionY;
  private float directionZ = -1f;
  private float near;
  private float far;
  private int nearAxis;

  /** Creates a ray at the origin that points down {@code -z}, the way a camera looks. */
  public FlixelRay() {}

  /**
   * Creates a ray from an origin and a direction.
   *
   * @param originX The x of the starting point.
   * @param originY The y of the starting point.
   * @param originZ The z of the starting point.
   * @param directionX The x of the direction. It does not need to have a length of 1.
   * @param directionY The y of the direction.
   * @param directionZ The z of the direction.
   * @throws IllegalArgumentException If the direction has no length, or is not a finite number.
   */
  public FlixelRay(float originX, float originY, float originZ, float directionX, float directionY, float directionZ) {
    set(originX, originY, originZ, directionX, directionY, directionZ);
  }

  /**
   * Copies another ray.
   *
   * @param other The ray to copy.
   * @return This ray, for chaining.
   */
  public @NotNull FlixelRay set(@NotNull FlixelRay other) {
    originX = other.originX;
    originY = other.originY;
    originZ = other.originZ;
    directionX = other.directionX;
    directionY = other.directionY;
    directionZ = other.directionZ;
    return this;
  }

  /**
   * Sets the origin and the direction. The direction is scaled to a length of 1.
   *
   * @param originX The x of the starting point.
   * @param originY The y of the starting point.
   * @param originZ The z of the starting point.
   * @param directionX The x of the direction. It does not need to have a length of 1.
   * @param directionY The y of the direction.
   * @param directionZ The z of the direction.
   * @return This ray, for chaining.
   * @throws IllegalArgumentException If the direction has no length, or is not a finite number.
   */
  public @NotNull FlixelRay set(
      float originX, float originY, float originZ, float directionX, float directionY, float directionZ) {
    float length = (float) Math.sqrt(directionX * directionX + directionY * directionY + directionZ * directionZ);
    if (!(length > 0f) || Float.isInfinite(length)) {
      throw new IllegalArgumentException("A ray needs a direction with a length, not (" + directionX + ", "
          + directionY + ", " + directionZ + ").");
    }
    this.originX = originX;
    this.originY = originY;
    this.originZ = originZ;
    this.directionX = directionX / length;
    this.directionY = directionY / length;
    this.directionZ = directionZ / length;
    return this;
  }

  /**
   * Writes the point at a distance along the ray into {@code out}.
   *
   * @param distance The distance from the origin, in meters, such as one returned by an {@code intersect...} method.
   * @param out The vector that receives the point.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getPoint(float distance, @NotNull FlixelVector3 out) {
    return out.set(originX + directionX * distance, originY + directionY * distance, originZ + directionZ * distance);
  }

  /**
   * Finds where the ray enters an axis-aligned box.
   *
   * @param box The box. An empty box is never hit.
   * @return The distance to the hit, {@code 0} when the ray starts inside the box (or on its surface), or
   *     {@link #MISS}.
   */
  public float intersectBox(@NotNull FlixelBox3 box) {
    return intersectBox(box, null);
  }

  /**
   * Finds where the ray enters an axis-aligned box, and which face it goes through.
   *
   * @param box The box. An empty box is never hit.
   * @param normal Receives the outward normal of the face that was hit (one of the six axis directions), or the
   *     reverse of the ray's direction when it starts inside. May be {@code null}.
   * @return The distance to the hit, {@code 0} when the ray starts inside the box (or on its surface), or
   *     {@link #MISS}.
   */
  public float intersectBox(@NotNull FlixelBox3 box, @Nullable FlixelVector3 normal) {
    if (box.isEmpty()) {
      return MISS;
    }
    return intersectBox(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(),
        normal);
  }

  /**
   * Finds where the ray enters an axis-aligned box given by its two opposite corners, with the slab method: the ray
   * is clipped against the pair of planes of each axis, and it hits when the three clipped ranges share a part.
   *
   * <p>A ray parallel to a pair of faces hits only when its origin lies between them. A box with no thickness on one
   * axis (such as a floor plane) can still be hit through its flat side.
   *
   * @param minX The smallest x of the box.
   * @param minY The smallest y of the box.
   * @param minZ The smallest z of the box.
   * @param maxX The largest x of the box.
   * @param maxY The largest y of the box.
   * @param maxZ The largest z of the box.
   * @param normal Receives the outward normal of the face that was hit, or the reverse of the ray's direction when
   *     it starts inside. May be {@code null}.
   * @return The distance to the hit, {@code 0} when the ray starts inside the box (or on its surface), or
   *     {@link #MISS}.
   */
  public float intersectBox(float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
      @Nullable FlixelVector3 normal) {
    near = Float.NEGATIVE_INFINITY;
    far = Float.POSITIVE_INFINITY;
    nearAxis = -1;
    if (!slab(originX, directionX, minX, maxX, 0) || !slab(originY, directionY, minY, maxY, 1)
        || !slab(originZ, directionZ, minZ, maxZ, 2) || far < 0f) {
      return MISS;
    }
    if (near <= 0f) {
      if (normal != null) {
        normal.set(-directionX, -directionY, -directionZ);
      }
      return 0f;
    }
    if (normal != null) {
      normal.setZero();
      if (nearAxis == 0) {
        normal.x = directionX > 0f ? -1f : 1f;
      } else if (nearAxis == 1) {
        normal.y = directionY > 0f ? -1f : 1f;
      } else {
        normal.z = directionZ > 0f ? -1f : 1f;
      }
    }
    return near;
  }

  /**
   * Finds where the ray enters a sphere.
   *
   * @param centerX The x of the center.
   * @param centerY The y of the center.
   * @param centerZ The z of the center.
   * @param radius The radius. A negative radius is never hit.
   * @return The distance to the hit, {@code 0} when the ray starts inside the sphere (or on it), or {@link #MISS}.
   */
  public float intersectSphere(float centerX, float centerY, float centerZ, float radius) {
    return intersectSphere(centerX, centerY, centerZ, radius, null);
  }

  /**
   * Finds where the ray enters a sphere, and the sphere's normal there.
   *
   * @param centerX The x of the center.
   * @param centerY The y of the center.
   * @param centerZ The z of the center.
   * @param radius The radius. A negative radius is never hit.
   * @param normal Receives the outward normal at the hit, or the reverse of the ray's direction when it starts
   *     inside. May be {@code null}.
   * @return The distance to the hit, {@code 0} when the ray starts inside the sphere (or on it), or {@link #MISS}.
   */
  public float intersectSphere(float centerX, float centerY, float centerZ, float radius,
      @Nullable FlixelVector3 normal) {
    if (!(radius >= 0f)) {
      return MISS;
    }
    float ox = originX - centerX;
    float oy = originY - centerY;
    float oz = originZ - centerZ;
    float c = ox * ox + oy * oy + oz * oz - radius * radius;
    if (c <= 0f) {
      if (normal != null) {
        normal.set(-directionX, -directionY, -directionZ);
      }
      return 0f;
    }
    // Solves |o + t d - center| = radius for t; d has a length of 1, so the quadratic's first term is 1.
    float b = ox * directionX + oy * directionY + oz * directionZ;
    float discriminant = b * b - c;
    if (b > 0f || discriminant < 0f) {
      return MISS;
    }
    float t = -b - (float) Math.sqrt(discriminant);
    if (t < 0f) {
      t = 0f;
    }
    if (normal != null && radius > 0f) {
      normal.set(ox + directionX * t, oy + directionY * t, oz + directionZ * t).scale(1f / radius);
    } else if (normal != null) {
      normal.set(-directionX, -directionY, -directionZ);
    }
    return t;
  }

  /**
   * Finds where the ray hits a triangle, from either side.
   *
   * @param ax The x of the first corner.
   * @param ay The y of the first corner.
   * @param az The z of the first corner.
   * @param bx The x of the second corner.
   * @param by The y of the second corner.
   * @param bz The z of the second corner.
   * @param cx The x of the third corner.
   * @param cy The y of the third corner.
   * @param cz The z of the third corner.
   * @return The distance to the hit, or {@link #MISS}.
   * @see #intersectTriangle(float, float, float, float, float, float, float, float, float, FlixelVector3)
   */
  public float intersectTriangle(
      float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
    return intersectTriangle(ax, ay, az, bx, by, bz, cx, cy, cz, null);
  }

  /**
   * Finds where the ray hits a triangle, from either side, with the Moller-Trumbore method.
   *
   * <p>The method works out the hit point as a mix of the three corners and the distance along the ray in one go,
   * without first finding the triangle's plane. A ray that runs along the triangle's plane (parallel to it) misses,
   * and so does a triangle whose corners are on one line. Points on the edges count as hits.
   *
   * @param ax The x of the first corner.
   * @param ay The y of the first corner.
   * @param az The z of the first corner.
   * @param bx The x of the second corner.
   * @param by The y of the second corner.
   * @param bz The z of the second corner.
   * @param cx The x of the third corner.
   * @param cy The y of the third corner.
   * @param cz The z of the third corner.
   * @param normal Receives the unit normal of the triangle on the side the ray came from, so it always points back
   *     against the ray. May be {@code null}.
   * @return The distance to the hit, or {@link #MISS}.
   */
  public float intersectTriangle(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy,
      float cz, @Nullable FlixelVector3 normal) {
    float e1x = bx - ax;
    float e1y = by - ay;
    float e1z = bz - az;
    float e2x = cx - ax;
    float e2y = cy - ay;
    float e2z = cz - az;
    float px = directionY * e2z - directionZ * e2y;
    float py = directionZ * e2x - directionX * e2z;
    float pz = directionX * e2y - directionY * e2x;
    float det = e1x * px + e1y * py + e1z * pz;
    float scale = (e1x * e1x + e1y * e1y + e1z * e1z) * (e2x * e2x + e2y * e2y + e2z * e2z);
    if (det * det <= PARALLEL_EPSILON * PARALLEL_EPSILON * scale) {
      return MISS;
    }
    float inv = 1f / det;
    float sx = originX - ax;
    float sy = originY - ay;
    float sz = originZ - az;
    float u = (sx * px + sy * py + sz * pz) * inv;
    if (u < 0f || u > 1f) {
      return MISS;
    }
    float qx = sy * e1z - sz * e1y;
    float qy = sz * e1x - sx * e1z;
    float qz = sx * e1y - sy * e1x;
    float v = (directionX * qx + directionY * qy + directionZ * qz) * inv;
    if (v < 0f || u + v > 1f) {
      return MISS;
    }
    float t = (e2x * qx + e2y * qy + e2z * qz) * inv;
    if (t < 0f) {
      return MISS;
    }
    if (normal != null) {
      normal.set(e1y * e2z - e1z * e2y, e1z * e2x - e1x * e2z, e1x * e2y - e1y * e2x).normalize();
      if (normal.dot(directionX, directionY, directionZ) > 0f) {
        normal.negate();
      }
    }
    return t;
  }

  // Clips the ray against the two planes of one axis, narrowing [near, far]. Returns false when nothing is left.
  private boolean slab(float origin, float direction, float min, float max, int axis) {
    if (direction == 0f) {
      return origin >= min && origin <= max;
    }
    float inv = 1f / direction;
    float t1 = (min - origin) * inv;
    float t2 = (max - origin) * inv;
    if (t1 > t2) {
      float swap = t1;
      t1 = t2;
      t2 = swap;
    }
    if (t1 > near) {
      near = t1;
      nearAxis = axis;
    }
    if (t2 < far) {
      far = t2;
    }
    return near <= far;
  }

  @Override
  public String toString() {
    return "FlixelRay[(" + originX + ", " + originY + ", " + originZ + ") -> (" + directionX + ", " + directionY
        + ", " + directionZ + ")]";
  }

  public float getOriginX() {
    return originX;
  }

  public float getOriginY() {
    return originY;
  }

  public float getOriginZ() {
    return originZ;
  }

  /**
   * Returns the x of the direction, which has a length of 1.
   *
   * @return The x of the unit direction.
   */
  public float getDirectionX() {
    return directionX;
  }

  public float getDirectionY() {
    return directionY;
  }

  public float getDirectionZ() {
    return directionZ;
  }
}
