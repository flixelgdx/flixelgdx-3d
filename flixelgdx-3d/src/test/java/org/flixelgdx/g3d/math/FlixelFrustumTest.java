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

import org.flixelgdx.math.FlixelMatrix;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelFrustumTest {

  private static final float EPS = 1e-4f;

  // A camera at the origin looking down -z with a 90 degree lens, a square image, and planes at 1 and 100 meters.
  private static FlixelFrustum perspective(boolean zeroToOne) {
    FlixelMatrix projection = FlixelMatrix3d.perspective(90f, 1f, 1f, 100f, zeroToOne, new FlixelMatrix());
    return new FlixelFrustum().set(projection, zeroToOne);
  }

  @Test
  void aNewFrustumContainsEverything() {
    FlixelFrustum frustum = new FlixelFrustum();
    assertTrue(frustum.containsPoint(1e6f, -1e6f, 1e6f));
    assertEquals(FlixelFrustum.Result.INSIDE, frustum.testBox(new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f)));
  }

  @Test
  void thePlanesAreReadFromBothDepthRanges() {
    for (boolean zeroToOne : new boolean[] { true, false }) {
      FlixelFrustum frustum = perspective(zeroToOne);
      FlixelVector3 normal = new FlixelVector3();
      float d = frustum.getPlane(FlixelFrustum.NEAR, normal);
      assertEquals(0f, normal.x, EPS);
      assertEquals(0f, normal.y, EPS);
      assertEquals(-1f, normal.z, EPS, "the near plane faces away from the camera");
      assertEquals(-1f, d, EPS, "the near plane is 1 meter in front of the camera");
      d = frustum.getPlane(FlixelFrustum.FAR, normal);
      assertEquals(1f, normal.z, EPS);
      assertEquals(100f, d, 1e-2f, "the far plane is 100 meters in front of the camera");
      float half = (float) Math.sqrt(0.5);
      frustum.getPlane(FlixelFrustum.LEFT, normal);
      assertEquals(half, normal.x, EPS, "a 90 degree lens has walls at 45 degrees");
      assertEquals(-half, normal.z, EPS);
      frustum.getPlane(FlixelFrustum.RIGHT, normal);
      assertEquals(-half, normal.x, EPS);
      frustum.getPlane(FlixelFrustum.BOTTOM, normal);
      assertEquals(half, normal.y, EPS);
      frustum.getPlane(FlixelFrustum.TOP, normal);
      assertEquals(-half, normal.y, EPS);
    }
  }

  @Test
  void pointsAreInsideOnlyBetweenAllSixPlanes() {
    for (boolean zeroToOne : new boolean[] { true, false }) {
      FlixelFrustum frustum = perspective(zeroToOne);
      assertTrue(frustum.containsPoint(0f, 0f, -5f));
      assertTrue(frustum.containsPoint(4f, -4f, -5f), "inside the 45 degree walls");
      assertFalse(frustum.containsPoint(6f, 0f, -5f));
      assertFalse(frustum.containsPoint(0f, 0f, 5f), "behind the camera");
      assertFalse(frustum.containsPoint(0f, 0f, -0.5f), "closer than the near plane");
      assertFalse(frustum.containsPoint(0f, 0f, -101f), "past the far plane");
    }
  }

  @Test
  void boxesAreInsideOutsideOrIntersecting() {
    for (boolean zeroToOne : new boolean[] { true, false }) {
      FlixelFrustum frustum = perspective(zeroToOne);
      assertEquals(FlixelFrustum.Result.INSIDE, frustum.testBox(new FlixelBox3(-1f, -1f, -11f, 1f, 1f, -9f)));
      assertEquals(FlixelFrustum.Result.OUTSIDE, frustum.testBox(new FlixelBox3(-1f, -1f, 9f, 1f, 1f, 11f)));
      assertEquals(FlixelFrustum.Result.OUTSIDE, frustum.testBox(new FlixelBox3(20f, -1f, -11f, 22f, 1f, -9f)));
      assertEquals(FlixelFrustum.Result.INTERSECTING,
          frustum.testBox(new FlixelBox3(9f, -1f, -11f, 12f, 1f, -9f)), "it crosses the right wall");
      assertEquals(FlixelFrustum.Result.INTERSECTING,
          frustum.testBox(new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f)), "it crosses the near plane");
      assertEquals(FlixelFrustum.Result.INTERSECTING,
          frustum.testBox(new FlixelBox3(-1f, -1f, -200f, 1f, 1f, -50f)), "it crosses the far plane");
      assertEquals(FlixelFrustum.Result.OUTSIDE, frustum.testBox(new FlixelBox3()), "an empty box is never seen");
    }
  }

  @Test
  void spheresAreInsideOutsideOrIntersecting() {
    FlixelFrustum frustum = perspective(true);
    assertEquals(FlixelFrustum.Result.INSIDE, frustum.testSphere(0f, 0f, -10f, 1f));
    assertEquals(FlixelFrustum.Result.INTERSECTING, frustum.testSphere(10f, 0f, -10f, 1f));
    assertEquals(FlixelFrustum.Result.OUTSIDE, frustum.testSphere(0f, 0f, 10f, 1f));
  }

  @Test
  void anOrthographicViewHasParallelWalls() {
    FlixelMatrix projection = FlixelMatrix3d.ortho(-2f, 2f, -1f, 1f, 0f, 10f, true, new FlixelMatrix());
    FlixelFrustum frustum = new FlixelFrustum();
    assertSame(frustum, frustum.set(projection, true));
    assertTrue(frustum.containsPoint(1.9f, 0.9f, -9f));
    assertFalse(frustum.containsPoint(2.1f, 0f, -1f));
    assertFalse(frustum.containsPoint(0f, 0f, -11f));
  }

  @Test
  void aMovedCameraMovesItsFrustum() {
    FlixelMatrix projection = FlixelMatrix3d.perspective(90f, 1f, 1f, 100f, true, new FlixelMatrix());
    FlixelMatrix view = FlixelMatrix3d.lookAt(50f, 0f, 0f, 60f, 0f, 0f, 0f, 1f, 0f, new FlixelMatrix());
    FlixelFrustum frustum = new FlixelFrustum().set(FlixelMatrix3d.mul(projection, view, new FlixelMatrix()), true);
    assertTrue(frustum.containsPoint(60f, 0f, 0f));
    assertFalse(frustum.containsPoint(40f, 0f, 0f));
  }

  @Test
  void askingForAPlaneThatDoesNotExistThrows() {
    FlixelFrustum frustum = new FlixelFrustum();
    assertThrows(IndexOutOfBoundsException.class, () -> frustum.getPlane(-1, new FlixelVector3()));
    assertThrows(IndexOutOfBoundsException.class, () -> frustum.getPlane(FlixelFrustum.PLANE_COUNT,
        new FlixelVector3()));
  }
}
