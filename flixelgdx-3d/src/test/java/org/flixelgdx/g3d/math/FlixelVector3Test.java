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
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelVector3Test {

  private static final float EPS = 0.0001f;

  @Test
  void constructorsAndSet() {
    FlixelVector3 a = new FlixelVector3();
    assertTrue(a.isZero());
    FlixelVector3 b = new FlixelVector3(1f, 2f, 3f);
    FlixelVector3 c = new FlixelVector3(b);
    assertTrue(c.isEqual(b));
    assertSame(a, a.set(b));
    assertTrue(a.isEqual(b));
    assertTrue(a.setZero().isZero());
    assertEquals("(1.0, 2.0, 3.0)", b.toString());
  }

  @Test
  void arithmeticIsChainable() {
    FlixelVector3 v = new FlixelVector3(1f, 2f, 3f);
    v.add(new FlixelVector3(1f, 1f, 1f)).sub(0.5f, 0.5f, 0.5f).scale(2f);
    assertTrue(v.isEqual(new FlixelVector3(3f, 5f, 7f)));
    v.sub(new FlixelVector3(3f, 5f, 7f)).add(1f, 2f, 3f).scale(1f, 2f, 3f).negate();
    assertTrue(v.isEqual(new FlixelVector3(-1f, -4f, -9f)));
  }

  @Test
  void dotAndCrossFollowTheRightHandRule() {
    FlixelVector3 x = new FlixelVector3(1f, 0f, 0f);
    FlixelVector3 y = new FlixelVector3(0f, 1f, 0f);
    assertEquals(0f, x.dot(y));
    assertEquals(32f, new FlixelVector3(1f, 2f, 3f).dot(4f, 5f, 6f));
    assertTrue(new FlixelVector3(x).cross(y).isEqual(new FlixelVector3(0f, 0f, 1f)));
    assertTrue(new FlixelVector3(y).cross(x).isEqual(new FlixelVector3(0f, 0f, -1f)));
    assertTrue(new FlixelVector3(0f, 0f, 1f).cross(1f, 0f, 0f).isEqual(y));
  }

  @Test
  void lengthAndNormalize() {
    FlixelVector3 v = new FlixelVector3(3f, 4f, 12f);
    assertEquals(13f, v.length(), EPS);
    assertEquals(169f, v.lengthSquared(), EPS);
    v.normalize();
    assertEquals(1f, v.length(), EPS);
    assertEquals(3f / 13f, v.x, EPS);
    FlixelVector3 zero = new FlixelVector3().normalize();
    assertTrue(zero.isZero());
  }

  @Test
  void lerpAndDistance() {
    FlixelVector3 a = new FlixelVector3(0f, 0f, 0f);
    FlixelVector3 b = new FlixelVector3(10f, -10f, 4f);
    assertTrue(new FlixelVector3(a).lerp(b, 0f).isEqual(a));
    assertTrue(new FlixelVector3(a).lerp(b, 1f).isEqual(b));
    assertTrue(new FlixelVector3(a).lerp(b, 0.5f).isEqual(new FlixelVector3(5f, -5f, 2f)));
    assertEquals(5f, new FlixelVector3(1f, 1f, 1f).distanceTo(new FlixelVector3(4f, 5f, 1f)), EPS);
    assertEquals(25f, new FlixelVector3(1f, 1f, 1f).distanceSquaredTo(4f, 5f, 1f), EPS);
  }

  @Test
  void transformPointAppliesTranslationButDirectionDoesNot() {
    FlixelMatrix m = new FlixelMatrix().translate(1f, 2f, 3f).scale(2f, 2f, 2f);
    assertTrue(new FlixelVector3(1f, 1f, 1f).transformPoint(m).isEqual(new FlixelVector3(3f, 4f, 5f)));
    assertTrue(new FlixelVector3(1f, 1f, 1f).transformDirection(m).isEqual(new FlixelVector3(2f, 2f, 2f)));
  }

  @Test
  void projectDividesByW() {
    FlixelMatrix m = new FlixelMatrix();
    m.val[FlixelMatrix.M33] = 2f;
    assertTrue(new FlixelVector3(2f, 4f, 6f).project(m).isEqual(new FlixelVector3(1f, 2f, 3f)));
    m.val[FlixelMatrix.M33] = 0f;
    assertTrue(new FlixelVector3(2f, 4f, 6f).project(m).isEqual(new FlixelVector3(2f, 4f, 6f)));
  }

  @Test
  void rotateByQuarterTurnAroundY() {
    FlixelQuaternion q = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f);
    assertTrue(new FlixelVector3(1f, 0f, 0f).rotate(q).isEqual(new FlixelVector3(0f, 0f, -1f), EPS));
    assertTrue(new FlixelVector3(0f, 0f, 1f).rotate(q).isEqual(new FlixelVector3(1f, 0f, 0f), EPS));
  }

  @Test
  void isEqualUsesEpsilon() {
    FlixelVector3 a = new FlixelVector3(1f, 1f, 1f);
    assertTrue(a.isEqual(new FlixelVector3(1.05f, 1f, 0.95f), 0.1f));
    assertFalse(a.isEqual(new FlixelVector3(1.2f, 1f, 1f), 0.1f));
    assertFalse(a.isEqual(new FlixelVector3(1f, 1.2f, 1f), 0.1f));
    assertFalse(a.isEqual(new FlixelVector3(1f, 1f, 1.2f), 0.1f));
    assertFalse(a.isEqual(new FlixelVector3(1.001f, 1f, 1f)));
  }
}
