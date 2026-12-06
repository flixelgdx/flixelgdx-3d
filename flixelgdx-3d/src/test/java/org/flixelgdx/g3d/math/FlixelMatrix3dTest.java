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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelMatrix3dTest {

  private static final float EPS = 0.0001f;

  private static float[] rowMajor(float... rows) {
    float[] colMajor = new float[16];
    for (int r = 0; r < 4; r++) {
      for (int c = 0; c < 4; c++) {
        colMajor[c * 4 + r] = rows[r * 4 + c];
      }
    }
    return colMajor;
  }

  private static void assertIdentity(FlixelMatrix m) {
    assertArrayEquals(new FlixelMatrix().val, m.val, EPS);
  }

  @Test
  void composeIsTranslationTimesRotationTimesScale() {
    FlixelQuaternion q = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f);
    FlixelMatrix m = new FlixelMatrix();
    assertSame(m, FlixelMatrix3d.compose(1f, 2f, 3f, q, 2f, 3f, 4f, m));
    FlixelVector3 p = new FlixelVector3(1f, 1f, 1f).transformPoint(m);
    FlixelVector3 expected = new FlixelVector3(2f, 3f, 4f).rotate(q).add(1f, 2f, 3f);
    assertTrue(p.isEqual(expected, EPS));
    FlixelMatrix manual =
        new FlixelMatrix().translate(1f, 2f, 3f).mul(q.toMatrix(new FlixelMatrix())).scale(2f, 3f, 4f);
    assertArrayEquals(manual.val, m.val, EPS);
  }

  @Test
  void perspectiveZeroToOneMatchesHandComputedValues() {
    FlixelMatrix m = FlixelMatrix3d.perspective(90f, 2f, 1f, 3f, true, new FlixelMatrix());
    float[] expected = rowMajor(
        0.5f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, -1.5f, -1.5f,
        0f, 0f, -1f, 0f);
    assertArrayEquals(expected, m.val, EPS);
    assertEquals(0f, new FlixelVector3(0f, 0f, -1f).project(m).z, EPS);
    assertEquals(1f, new FlixelVector3(0f, 0f, -3f).project(m).z, EPS);
    FlixelVector3 corner = new FlixelVector3(2f, 1f, -1f).project(m);
    assertTrue(corner.isEqual(new FlixelVector3(1f, 1f, 0f), EPS));
  }

  @Test
  void perspectiveMinusOneToOneMatchesHandComputedValues() {
    FlixelMatrix m = FlixelMatrix3d.perspective(90f, 2f, 1f, 3f, false, new FlixelMatrix());
    float[] expected = rowMajor(
        0.5f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, -2f, -3f,
        0f, 0f, -1f, 0f);
    assertArrayEquals(expected, m.val, EPS);
    assertEquals(-1f, new FlixelVector3(0f, 0f, -1f).project(m).z, EPS);
    assertEquals(1f, new FlixelVector3(0f, 0f, -3f).project(m).z, EPS);
  }

  @Test
  void perspectiveDegreesAndRadiansAgree() {
    float rad = 60f * FlixelMath.DEG_TO_RAD;
    FlixelMatrix deg = FlixelMatrix3d.perspective(60f, 1.5f, 0.1f, 100f, true, new FlixelMatrix());
    FlixelMatrix radians = FlixelMatrix3d.perspectiveRad(rad, 1.5f, 0.1f, 100f, true, new FlixelMatrix());
    assertArrayEquals(deg.val, radians.val, EPS);
  }

  @Test
  void perspectiveWithoutDepthFlagUsesTheGraphicsManager() {
    FlixelMatrix headless = FlixelMatrix3d.perspective(60f, 1.5f, 0.1f, 100f, false, new FlixelMatrix());
    assertArrayEquals(headless.val, FlixelMatrix3d.perspective(60f, 1.5f, 0.1f, 100f, new FlixelMatrix()).val, EPS);
    float rad = 60f * FlixelMath.DEG_TO_RAD;
    assertArrayEquals(headless.val, FlixelMatrix3d.perspectiveRad(rad, 1.5f, 0.1f, 100f, new FlixelMatrix()).val, EPS);
  }

  @Test
  void orthoMapsTheBoxToClipSpace() {
    FlixelMatrix m = FlixelMatrix3d.ortho(-2f, 2f, -1f, 1f, 1f, 11f, true, new FlixelMatrix());
    float[] expected = rowMajor(
        0.5f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, -0.1f, -0.1f,
        0f, 0f, 0f, 1f);
    assertArrayEquals(expected, m.val, EPS);
    assertTrue(new FlixelVector3(2f, 1f, -1f).project(m).isEqual(new FlixelVector3(1f, 1f, 0f), EPS));
    assertTrue(new FlixelVector3(-2f, -1f, -11f).project(m).isEqual(new FlixelVector3(-1f, -1f, 1f), EPS));
    FlixelMatrix gl = FlixelMatrix3d.ortho(-2f, 2f, -1f, 1f, 1f, 11f, false, new FlixelMatrix());
    assertEquals(-1f, new FlixelVector3(0f, 0f, -1f).project(gl).z, EPS);
    assertEquals(1f, new FlixelVector3(0f, 0f, -11f).project(gl).z, EPS);
    FlixelMatrix byDefault = FlixelMatrix3d.ortho(-2f, 2f, -1f, 1f, 1f, 11f, new FlixelMatrix());
    assertArrayEquals(gl.val, byDefault.val, EPS);
  }

  @Test
  void lookAtFromPlusZIsATranslation() {
    FlixelMatrix m = FlixelMatrix3d.lookAt(0f, 0f, 5f, 0f, 0f, 0f, 0f, 1f, 0f, new FlixelMatrix());
    assertArrayEquals(new FlixelMatrix().translate(0f, 0f, -5f).val, m.val, EPS);
  }

  @Test
  void lookAtFromPlusXMatchesHandComputedValues() {
    FlixelMatrix m = FlixelMatrix3d.lookAt(5f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, new FlixelMatrix());
    float[] expected = rowMajor(
        0f, 0f, -1f, 0f,
        0f, 1f, 0f, 0f,
        1f, 0f, 0f, -5f,
        0f, 0f, 0f, 1f);
    assertArrayEquals(expected, m.val, EPS);
    assertTrue(new FlixelVector3(5f, 0f, 0f).transformPoint(m).isEqual(new FlixelVector3(), EPS));
    assertTrue(new FlixelVector3(0f, 0f, 0f).transformPoint(m).isEqual(new FlixelVector3(0f, 0f, -5f), EPS));
  }

  @Test
  void lookAtPutsTheTargetStraightAhead() {
    FlixelMatrix m = FlixelMatrix3d.lookAt(1f, 2f, 3f, -4f, 0.5f, 2f, 0f, 1f, 0f, new FlixelMatrix());
    FlixelVector3 target = new FlixelVector3(-4f, 0.5f, 2f).transformPoint(m);
    float dist = new FlixelVector3(1f, 2f, 3f).distanceTo(-4f, 0.5f, 2f);
    assertTrue(target.isEqual(new FlixelVector3(0f, 0f, -dist), EPS));
    assertEquals(1f, FlixelMatrix3d.determinant(m), EPS);
  }

  @Test
  void lookAtHandlesDegenerateInput() {
    FlixelMatrix same = FlixelMatrix3d.lookAt(1f, 2f, 3f, 1f, 2f, 3f, 0f, 1f, 0f, new FlixelMatrix());
    assertArrayEquals(new FlixelMatrix().translate(-1f, -2f, -3f).val, same.val, EPS);
    FlixelMatrix down = FlixelMatrix3d.lookAt(0f, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, new FlixelMatrix());
    assertEquals(1f, FlixelMatrix3d.determinant(down), EPS);
    assertTrue(new FlixelVector3(0f, 0f, 0f).transformPoint(down).isEqual(new FlixelVector3(0f, 0f, -10f), EPS));
    FlixelMatrix sideways = FlixelMatrix3d.lookAt(0f, 0f, 0f, 3f, 0f, 0f, 1f, 0f, 0f, new FlixelMatrix());
    assertEquals(1f, FlixelMatrix3d.determinant(sideways), EPS);
    assertTrue(new FlixelVector3(3f, 0f, 0f).transformPoint(sideways).isEqual(new FlixelVector3(0f, 0f, -3f), EPS));
  }

  @Test
  void invertUndoesTheMatrix() {
    FlixelQuaternion q = new FlixelQuaternion().setFromEuler(15f, 40f, -70f);
    FlixelMatrix m = FlixelMatrix3d.compose(3f, -2f, 7f, q, 2f, 0.5f, 3f, new FlixelMatrix());
    FlixelMatrix inv = new FlixelMatrix();
    assertTrue(FlixelMatrix3d.invert(m, inv));
    assertIdentity(new FlixelMatrix(m).mul(inv));
    assertIdentity(new FlixelMatrix(inv).mul(m));
    FlixelMatrix p = FlixelMatrix3d.perspective(70f, 1.3f, 0.5f, 50f, true, new FlixelMatrix());
    FlixelMatrix pInv = new FlixelMatrix(p);
    assertTrue(FlixelMatrix3d.invert(pInv, pInv));
    FlixelMatrix product = new FlixelMatrix(p).mul(pInv);
    assertArrayEquals(new FlixelMatrix().val, product.val, 0.001f);
  }

  @Test
  void invertRejectsSingularMatrices() {
    FlixelMatrix flat = new FlixelMatrix().scale(1f, 0f, 1f);
    FlixelMatrix out = new FlixelMatrix().translate(9f, 9f, 9f);
    float[] before = out.val.clone();
    assertFalse(FlixelMatrix3d.invert(flat, out));
    assertArrayEquals(before, out.val);
    assertEquals(0f, FlixelMatrix3d.determinant(flat));
  }

  @Test
  void determinantOfScaleIsTheProduct() {
    FlixelQuaternion q = new FlixelQuaternion().setFromAxis(1f, 1f, 1f, 33f);
    FlixelMatrix m = FlixelMatrix3d.compose(5f, 6f, 7f, q, 2f, 3f, 4f, new FlixelMatrix());
    assertEquals(24f, FlixelMatrix3d.determinant(m), 0.001f);
  }

  @Test
  void mulMatchesCoreAndAllowsAliasing() {
    FlixelQuaternion qa = new FlixelQuaternion().setFromEuler(10f, 20f, 30f);
    FlixelQuaternion qb = new FlixelQuaternion().setFromEuler(-40f, 5f, 60f);
    FlixelMatrix a = FlixelMatrix3d.compose(1f, 2f, 3f, qa, 1f, 2f, 1f, new FlixelMatrix());
    FlixelMatrix b = FlixelMatrix3d.compose(-3f, 0f, 2f, qb, 3f, 1f, 2f, new FlixelMatrix());
    FlixelMatrix expected = new FlixelMatrix(a).mul(b);

    FlixelMatrix out = new FlixelMatrix();
    assertSame(out, FlixelMatrix3d.mul(a, b, out));
    assertArrayEquals(expected.val, out.val, EPS);

    FlixelMatrix left = new FlixelMatrix(a);
    FlixelMatrix3d.mul(left, b, left);
    assertArrayEquals(expected.val, left.val, EPS);

    FlixelMatrix right = new FlixelMatrix(b);
    FlixelMatrix3d.mul(a, right, right);
    assertArrayEquals(expected.val, right.val, EPS);

    FlixelMatrix square = new FlixelMatrix(a);
    FlixelMatrix3d.mul(square, square, square);
    assertArrayEquals(new FlixelMatrix(a).mul(a).val, square.val, EPS);
  }
}
