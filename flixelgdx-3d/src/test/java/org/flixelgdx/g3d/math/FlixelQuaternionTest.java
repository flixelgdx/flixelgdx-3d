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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelQuaternionTest {

  private static final float EPS = 0.0001f;

  @Test
  void defaultIsIdentity() {
    FlixelQuaternion q = new FlixelQuaternion();
    assertTrue(q.isIdentity());
    assertTrue(new FlixelVector3(1f, 2f, 3f).rotate(q).isEqual(new FlixelVector3(1f, 2f, 3f)));
    assertTrue(new FlixelQuaternion(1f, 2f, 3f, 4f).idt().isIdentity());
    assertTrue(
        new FlixelQuaternion(new FlixelQuaternion(1f, 2f, 3f, 4f)).isEqual(new FlixelQuaternion(1f, 2f, 3f, 4f)));
    assertEquals("(0.0, 0.0, 0.0, 1.0)", q.toString());
  }

  @Test
  void axisAngleDegreesAndRadiansAgree() {
    FlixelQuaternion deg = new FlixelQuaternion().setFromAxis(1f, 2f, 3f, 70f);
    FlixelQuaternion rad = new FlixelQuaternion().setFromAxisRad(1f, 2f, 3f, 70f * FlixelMath.DEG_TO_RAD);
    assertTrue(deg.isEqual(rad, EPS));
    assertEquals(1f, deg.length(), EPS);
  }

  @Test
  void axisIsNormalizedAndZeroAxisGivesIdentity() {
    FlixelQuaternion a = new FlixelQuaternion().setFromAxis(0f, 5f, 0f, 90f);
    FlixelQuaternion b = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f);
    assertTrue(a.isEqual(b, EPS));
    assertTrue(new FlixelQuaternion().setFromAxis(0f, 0f, 0f, 90f).isIdentity());
  }

  @Test
  void quarterTurnsFollowTheRightHandRule() {
    FlixelQuaternion aroundX = new FlixelQuaternion().setFromAxis(1f, 0f, 0f, 90f);
    assertTrue(new FlixelVector3(0f, 1f, 0f).rotate(aroundX).isEqual(new FlixelVector3(0f, 0f, 1f), EPS));
    FlixelQuaternion aroundZ = new FlixelQuaternion().setFromAxis(0f, 0f, 1f, 90f);
    assertTrue(new FlixelVector3(1f, 0f, 0f).rotate(aroundZ).isEqual(new FlixelVector3(0f, 1f, 0f), EPS));
  }

  @Test
  void eulerMatchesYawTimesPitchTimesRoll() {
    FlixelQuaternion euler = new FlixelQuaternion().setFromEuler(30f, 45f, 60f);
    FlixelQuaternion expected = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 45f)
        .mul(new FlixelQuaternion().setFromAxis(1f, 0f, 0f, 30f))
        .mul(new FlixelQuaternion().setFromAxis(0f, 0f, 1f, 60f));
    assertTrue(euler.isEqual(expected, EPS));
    FlixelQuaternion rad = new FlixelQuaternion()
        .setFromEulerRad(30f * FlixelMath.DEG_TO_RAD, 45f * FlixelMath.DEG_TO_RAD, 60f * FlixelMath.DEG_TO_RAD);
    assertTrue(euler.isEqual(rad, EPS));
  }

  @Test
  void eulerRoundTrips() {
    FlixelVector3 out = new FlixelVector3();
    FlixelQuaternion q = new FlixelQuaternion().setFromEuler(20f, -130f, 75f);
    assertSame(out, q.toEuler(out));
    assertTrue(out.isEqual(new FlixelVector3(20f, -130f, 75f), 0.01f));
    q.toEulerRad(out);
    assertEquals(-130f * FlixelMath.DEG_TO_RAD, out.y, EPS);
  }

  @Test
  void eulerAtStraightUpPutsTheTurnInYaw() {
    FlixelVector3 out = new FlixelVector3();
    FlixelQuaternion q = new FlixelQuaternion().setFromEuler(-90f, 30f, 0f);
    q.toEuler(out);
    assertEquals(-90f, out.x, 0.05f);
    assertEquals(0f, out.z);
    FlixelQuaternion back = new FlixelQuaternion().setFromEuler(out.x, out.y, out.z);
    assertTrue(back.isSameRotation(q, 0.001f));
  }

  @Test
  void mulAppliesRightSideFirstAndPremulLeftSide() {
    FlixelQuaternion yaw = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f);
    FlixelQuaternion pitch = new FlixelQuaternion().setFromAxis(1f, 0f, 0f, 90f);
    FlixelQuaternion combined = new FlixelQuaternion(yaw).mul(pitch);
    FlixelVector3 v = new FlixelVector3(0f, 1f, 0f).rotate(combined);
    FlixelVector3 expected = new FlixelVector3(0f, 1f, 0f).rotate(pitch).rotate(yaw);
    assertTrue(v.isEqual(expected, EPS));
    FlixelQuaternion pre = new FlixelQuaternion(pitch).premul(yaw);
    assertTrue(pre.isEqual(combined, EPS));
  }

  @Test
  void conjugateAndInvertUndoTheRotation() {
    FlixelQuaternion q = new FlixelQuaternion().setFromAxis(1f, 1f, 0f, 50f);
    assertTrue(new FlixelQuaternion(q).mul(new FlixelQuaternion(q).conjugate()).isIdentity());
    assertTrue(new FlixelQuaternion(q).mul(new FlixelQuaternion(q).invert()).isIdentity());
    FlixelQuaternion scaled = new FlixelQuaternion(q.x * 2f, q.y * 2f, q.z * 2f, q.w * 2f);
    FlixelQuaternion product = new FlixelQuaternion(scaled).mul(new FlixelQuaternion(scaled).invert());
    assertTrue(product.isEqual(new FlixelQuaternion(), EPS));
    FlixelQuaternion zero = new FlixelQuaternion(0f, 0f, 0f, 0f).invert();
    assertEquals(0f, zero.lengthSquared());
  }

  @Test
  void normalize() {
    FlixelQuaternion q = new FlixelQuaternion(0f, 2f, 0f, 0f).normalize();
    assertTrue(q.isEqual(new FlixelQuaternion(0f, 1f, 0f, 0f)));
    assertTrue(new FlixelQuaternion(0f, 0f, 0f, 0f).normalize().isIdentity());
    assertSame(q, q.normalize());
  }

  @Test
  void slerpBlendsAlongTheShortestArc() {
    FlixelQuaternion from = new FlixelQuaternion();
    FlixelQuaternion to = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f);
    assertTrue(new FlixelQuaternion(from).slerp(to, 0f).isEqual(from, EPS));
    assertTrue(new FlixelQuaternion(from).slerp(to, 1f).isEqual(to, EPS));
    FlixelQuaternion half = new FlixelQuaternion(from).slerp(to, 0.5f);
    assertTrue(half.isEqual(new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 45f), EPS));
    FlixelQuaternion negated = new FlixelQuaternion(-to.x, -to.y, -to.z, -to.w);
    FlixelQuaternion halfNegated = new FlixelQuaternion(from).slerp(negated, 0.5f);
    assertTrue(halfNegated.isSameRotation(half, EPS));
    FlixelQuaternion close = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 0.5f);
    FlixelQuaternion nearHalf = new FlixelQuaternion(from).slerp(close, 0.5f);
    assertTrue(nearHalf.isEqual(new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 0.25f), EPS));
  }

  @Test
  void toMatrixRotatesLikeTheQuaternion() {
    FlixelQuaternion q = new FlixelQuaternion().setFromEuler(10f, 20f, 30f);
    FlixelMatrix m = new FlixelMatrix().translate(5f, 5f, 5f);
    assertSame(m, q.toMatrix(m));
    FlixelVector3 byMatrix = new FlixelVector3(1f, 2f, 3f).transformPoint(m);
    FlixelVector3 byQuaternion = new FlixelVector3(1f, 2f, 3f).rotate(q);
    assertTrue(byMatrix.isEqual(byQuaternion, EPS));
    assertEquals(1f, m.val[FlixelMatrix.M33]);
  }

  @Test
  void lookRotationPointsPlusZAlongTheDirection() {
    FlixelQuaternion q = new FlixelQuaternion().setLookRotation(1f, 0f, 0f, 0f, 1f, 0f);
    assertTrue(q.isSameRotation(new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f), EPS));
    assertTrue(new FlixelQuaternion().setLookRotation(0f, 0f, 1f, 0f, 1f, 0f).isIdentity());
    float[][] dirs =
        { { 0f, 0f, -1f }, { 1f, 2f, 3f }, { -4f, -1f, 0.5f }, { 0f, 1f, 0f }, { 0f, -3f, 0f }, { 1f, 0f, 0f } };
    for (float[] d : dirs) {
      q.setLookRotation(d[0], d[1], d[2], 0f, 1f, 0f);
      FlixelVector3 forward = new FlixelVector3(0f, 0f, 1f).rotate(q);
      assertTrue(forward.isEqual(new FlixelVector3(d[0], d[1], d[2]).normalize(), EPS));
      assertEquals(1f, q.length(), EPS);
      FlixelVector3 up = new FlixelVector3(0f, 1f, 0f).rotate(q);
      assertTrue(up.y >= -EPS);
    }
    q.setLookRotation(1f, 0f, 0f, 1f, 0f, 0f);
    assertTrue(new FlixelVector3(0f, 0f, 1f).rotate(q).isEqual(new FlixelVector3(1f, 0f, 0f), EPS));
  }

  @Test
  void lookRotationWithZeroDirectionKeepsTheRotation() {
    FlixelQuaternion q = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 30f);
    FlixelQuaternion copy = new FlixelQuaternion(q);
    assertTrue(q.setLookRotation(0f, 0f, 0f, 0f, 1f, 0f).isEqual(copy));
  }

  @Test
  void setFromAxesCoversEveryBranch() {
    float[][] angles = { { 0f, 180f, 0f }, { 180f, 0f, 0f }, { 0f, 0f, 180f }, { 170f, 10f, 5f }, { 5f, 170f, 10f } };
    FlixelMatrix m = new FlixelMatrix();
    for (float[] a : angles) {
      FlixelQuaternion q = new FlixelQuaternion().setFromEuler(a[0], a[1], a[2]);
      q.toMatrix(m);
      float[] v = m.val;
      FlixelQuaternion rebuilt = new FlixelQuaternion().setFromAxes(
          v[FlixelMatrix.M00], v[FlixelMatrix.M10], v[FlixelMatrix.M20],
          v[FlixelMatrix.M01], v[FlixelMatrix.M11], v[FlixelMatrix.M21],
          v[FlixelMatrix.M02], v[FlixelMatrix.M12], v[FlixelMatrix.M22]);
      assertTrue(rebuilt.isSameRotation(q, EPS), () -> "Failed for " + a[0] + ", " + a[1] + ", " + a[2]);
    }
  }

  @Test
  void equalityHelpers() {
    FlixelQuaternion q = new FlixelQuaternion(0.1f, 0.2f, 0.3f, 0.9f);
    assertTrue(q.isEqual(new FlixelQuaternion(0.1f, 0.2f, 0.3f, 0.9f)));
    assertFalse(q.isEqual(new FlixelQuaternion(-0.1f, -0.2f, -0.3f, -0.9f)));
    assertTrue(q.isSameRotation(new FlixelQuaternion(-0.1f, -0.2f, -0.3f, -0.9f), EPS));
    assertFalse(q.isSameRotation(new FlixelQuaternion(0.1f, 0.2f, 0.3f, -0.9f), EPS));
    assertFalse(q.isEqual(new FlixelQuaternion(0.1f, 0.25f, 0.3f, 0.9f), 0.01f));
    assertFalse(q.isEqual(new FlixelQuaternion(0.1f, 0.2f, 0.35f, 0.9f), 0.01f));
    assertEquals(0.01f + 0.04f + 0.09f + 0.81f, q.dot(q), EPS);
  }
}
