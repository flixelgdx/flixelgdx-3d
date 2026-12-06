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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelRayTest {

  private static final float EPS = 0.0001f;

  private static void assertVector(float x, float y, float z, FlixelVector3 actual) {
    assertEquals(x, actual.x, EPS, "x");
    assertEquals(y, actual.y, EPS, "y");
    assertEquals(z, actual.z, EPS, "z");
  }

  @Test
  void theDirectionIsScaledToALengthOfOne() {
    FlixelRay ray = new FlixelRay(1f, 2f, 3f, 0f, 0f, -5f);
    assertEquals(1f, ray.getOriginX());
    assertEquals(2f, ray.getOriginY());
    assertEquals(3f, ray.getOriginZ());
    assertEquals(0f, ray.getDirectionX());
    assertEquals(0f, ray.getDirectionY());
    assertEquals(-1f, ray.getDirectionZ(), EPS);
    FlixelVector3 point = ray.getPoint(2f, new FlixelVector3());
    assertVector(1f, 2f, 1f, point);
    FlixelRay copy = new FlixelRay().set(ray);
    assertEquals(-1f, copy.getDirectionZ(), EPS);
    assertTrue(copy.toString().contains("FlixelRay"));
    FlixelRay standard = new FlixelRay();
    assertEquals(-1f, standard.getDirectionZ());
  }

  @Test
  void aDirectionWithoutLengthIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> new FlixelRay(0f, 0f, 0f, 0f, 0f, 0f));
    assertThrows(IllegalArgumentException.class, () -> new FlixelRay().set(0f, 0f, 0f, Float.NaN, 0f, 1f));
    assertThrows(IllegalArgumentException.class,
        () -> new FlixelRay().set(0f, 0f, 0f, Float.POSITIVE_INFINITY, 0f, 1f));
  }

  @Test
  void aRayHitsTheNearFaceOfABoxWithItsOutwardNormal() {
    FlixelBox3 box = new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f);
    FlixelVector3 normal = new FlixelVector3();
    assertEquals(4f, new FlixelRay(0f, 5f, 0f, 0f, -1f, 0f).intersectBox(box, normal), EPS);
    assertVector(0f, 1f, 0f, normal);
    assertEquals(2f, new FlixelRay(-3f, 0.5f, 0.5f, 1f, 0f, 0f).intersectBox(box, normal), EPS);
    assertVector(-1f, 0f, 0f, normal);
    assertEquals(9f, new FlixelRay(0f, 0f, -10f, 0f, 0f, 1f).intersectBox(box, normal), EPS);
    assertVector(0f, 0f, -1f, normal);
    float diagonal = new FlixelRay(3f, 3f, 3f, -1f, -1f, -1f).intersectBox(box);
    assertEquals((float) Math.sqrt(12f), diagonal, EPS);
  }

  @Test
  void aRayMissesABoxBesideOrBehindIt() {
    FlixelBox3 box = new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f);
    FlixelVector3 normal = new FlixelVector3(7f, 7f, 7f);
    assertEquals(FlixelRay.MISS, new FlixelRay(3f, 5f, 0f, 0f, -1f, 0f).intersectBox(box, normal));
    assertEquals(FlixelRay.MISS, new FlixelRay(0f, 5f, 0f, 0f, 1f, 0f).intersectBox(box, normal), "behind");
    assertEquals(FlixelRay.MISS, new FlixelRay(0f, 5f, 0f, 1f, -1f, 0f).intersectBox(box, normal), "passes by");
    assertVector(7f, 7f, 7f, normal);
    assertEquals(FlixelRay.MISS, new FlixelRay().intersectBox(new FlixelBox3()), "an empty box");
  }

  @Test
  void aRayParallelToFacesHitsOnlyBetweenThem() {
    FlixelBox3 box = new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f);
    assertEquals(4f, new FlixelRay(-5f, 0.5f, 0f, 1f, 0f, 0f).intersectBox(box), EPS);
    assertEquals(FlixelRay.MISS, new FlixelRay(-5f, 1.5f, 0f, 1f, 0f, 0f).intersectBox(box));
    assertEquals(4f, new FlixelRay(-5f, 1f, 0f, 1f, 0f, 0f).intersectBox(box), EPS, "grazing the top face");
  }

  @Test
  void aRayStartingInsideABoxHitsAtDistanceZero() {
    FlixelBox3 box = new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f);
    FlixelVector3 normal = new FlixelVector3();
    assertEquals(0f, new FlixelRay(0f, 0f, 0f, 1f, 0f, 0f).intersectBox(box, normal));
    assertVector(-1f, 0f, 0f, normal);
  }

  @Test
  void aFlatBoxCanBeHitThroughItsFlatSide() {
    FlixelBox3 floor = new FlixelBox3(-5f, 0f, -5f, 5f, 0f, 5f);
    FlixelVector3 normal = new FlixelVector3();
    assertEquals(3f, new FlixelRay(1f, 3f, 1f, 0f, -1f, 0f).intersectBox(floor, normal), EPS);
    assertVector(0f, 1f, 0f, normal);
  }

  @Test
  void aRayHitsTheNearSideOfASphere() {
    FlixelVector3 normal = new FlixelVector3();
    FlixelRay ray = new FlixelRay(0f, 0f, 10f, 0f, 0f, -1f);
    assertEquals(8f, ray.intersectSphere(0f, 0f, 0f, 2f, normal), EPS);
    assertVector(0f, 0f, 1f, normal);
    assertEquals(4f, new FlixelRay(5f, 1f, 0f, -1f, 0f, 0f).intersectSphere(0f, 1f, 0f, 1f), EPS);
    float grazing = new FlixelRay(-5f, 1f, 0f, 1f, 0f, 0f).intersectSphere(0f, 0f, 0f, 1f, normal);
    assertEquals(5f, grazing, EPS);
    assertVector(0f, 1f, 0f, normal);
  }

  @Test
  void aRayMissesASphereBesideBehindOrWithANegativeRadius() {
    assertEquals(FlixelRay.MISS, new FlixelRay(0f, 3f, 10f, 0f, 0f, -1f).intersectSphere(0f, 0f, 0f, 2f));
    assertEquals(FlixelRay.MISS, new FlixelRay(0f, 0f, 10f, 0f, 0f, 1f).intersectSphere(0f, 0f, 0f, 2f), "behind");
    assertEquals(FlixelRay.MISS, new FlixelRay(0f, 0f, 10f, 0f, 0f, -1f).intersectSphere(0f, 0f, 0f, -1f));
  }

  @Test
  void aRayStartingInsideASphereHitsAtDistanceZero() {
    FlixelVector3 normal = new FlixelVector3();
    assertEquals(0f, new FlixelRay(0.5f, 0f, 0f, 0f, 1f, 0f).intersectSphere(0f, 0f, 0f, 1f, normal));
    assertVector(0f, -1f, 0f, normal);
    assertEquals(0f, new FlixelRay(0f, 0f, 0f, 0f, 1f, 0f).intersectSphere(0f, 0f, 0f, 0f, normal), "a point");
  }

  @Test
  void aRayHitsATriangleFromEitherSideWithTheNormalFacingIt() {
    FlixelVector3 normal = new FlixelVector3();
    // A counterclockwise triangle in the z = 0 plane, facing +z.
    FlixelRay front = new FlixelRay(0.25f, 0.25f, 5f, 0f, 0f, -1f);
    assertEquals(5f, front.intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, normal), EPS);
    assertVector(0f, 0f, 1f, normal);
    FlixelRay back = new FlixelRay(0.25f, 0.25f, -2f, 0f, 0f, 1f);
    assertEquals(2f, back.intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, normal), EPS);
    assertVector(0f, 0f, -1f, normal);
    assertEquals(5f, new FlixelRay(0.5f, 0.5f, 5f, 0f, 0f, -1f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f,
        0f), EPS, "a point on the long edge counts");
    float slanted = new FlixelRay(0.2f, 3f, 0.2f, 0f, -1f, 0f).intersectTriangle(0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f,
        1f, normal);
    assertEquals(2.8f, slanted, EPS);
    assertEquals(-1f / (float) Math.sqrt(2f), normal.x, EPS);
    assertEquals(1f / (float) Math.sqrt(2f), normal.y, EPS);
  }

  @Test
  void aRayMissesATriangleBesideBehindParallelOrDegenerate() {
    assertEquals(FlixelRay.MISS,
        new FlixelRay(0.8f, 0.8f, 5f, 0f, 0f, -1f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f));
    assertEquals(FlixelRay.MISS,
        new FlixelRay(-0.1f, 0.5f, 5f, 0f, 0f, -1f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f));
    assertEquals(FlixelRay.MISS,
        new FlixelRay(0.5f, -0.1f, 5f, 0f, 0f, -1f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f));
    assertEquals(FlixelRay.MISS,
        new FlixelRay(0.25f, 0.25f, 5f, 0f, 0f, 1f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f), "behind");
    assertEquals(FlixelRay.MISS,
        new FlixelRay(-5f, 0.25f, 0f, 1f, 0f, 0f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f), "parallel");
    assertEquals(FlixelRay.MISS,
        new FlixelRay(0.5f, 0f, 5f, 0f, 0f, -1f).intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 2f, 0f, 0f), "a line");
  }

  @Test
  void normalsAreLeftAloneOnAMissAndOptional() {
    FlixelVector3 normal = new FlixelVector3(3f, 3f, 3f);
    FlixelRay ray = new FlixelRay(10f, 10f, 10f, 1f, 0f, 0f);
    ray.intersectSphere(0f, 0f, 0f, 1f, normal);
    ray.intersectTriangle(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, normal);
    assertVector(3f, 3f, 3f, normal);
    assertSame(normal, normal.set(1f, 2f, 3f));
  }
}
