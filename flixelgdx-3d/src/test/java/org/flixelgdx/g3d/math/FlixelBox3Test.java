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

class FlixelBox3Test {

  private static final float EPS = 1e-5f;

  private static void assertBox(FlixelBox3 box, float minX, float minY, float minZ, float maxX, float maxY,
      float maxZ) {
    assertEquals(minX, box.getMinX(), EPS);
    assertEquals(minY, box.getMinY(), EPS);
    assertEquals(minZ, box.getMinZ(), EPS);
    assertEquals(maxX, box.getMaxX(), EPS);
    assertEquals(maxY, box.getMaxY(), EPS);
    assertEquals(maxZ, box.getMaxZ(), EPS);
  }

  @Test
  void aNewBoxIsEmptyAndGrowsAroundTheFirstPoint() {
    FlixelBox3 box = new FlixelBox3();
    assertTrue(box.isEmpty());
    assertFalse(box.contains(0f, 0f, 0f));
    assertEquals(0f, box.getWidth());
    assertEquals(0f, box.getHeight());
    assertEquals(0f, box.getDepth());
    assertEquals(0f, box.getRadius());
    assertSame(box, box.extend(1f, 2f, 3f));
    assertFalse(box.isEmpty());
    assertBox(box, 1f, 2f, 3f, 1f, 2f, 3f);
    box.extend(-1f, 4f, 0f);
    assertBox(box, -1f, 2f, 0f, 1f, 4f, 3f);
    assertTrue(box.contains(0f, 3f, 1f));
    assertTrue(box.contains(1f, 4f, 3f), "a point on the surface is inside");
    assertFalse(box.contains(0f, 5f, 1f));
    assertSame(box, box.clear());
    assertTrue(box.isEmpty());
  }

  @Test
  void theSizeCenterAndRadiusFollowTheCorners() {
    FlixelBox3 box = new FlixelBox3(-1f, -2f, -3f, 3f, 2f, 1f);
    assertEquals(4f, box.getWidth(), EPS);
    assertEquals(4f, box.getHeight(), EPS);
    assertEquals(4f, box.getDepth(), EPS);
    assertEquals(1f, box.getCenterX(), EPS);
    assertEquals(0f, box.getCenterY(), EPS);
    assertEquals(-1f, box.getCenterZ(), EPS);
    assertEquals((float) Math.sqrt(48.0) * 0.5f, box.getRadius(), EPS);
    FlixelBox3 copy = new FlixelBox3(box);
    assertBox(copy, -1f, -2f, -3f, 3f, 2f, 1f);
    assertTrue(new FlixelBox3(1f, 0f, 0f, 0f, 1f, 1f).isEmpty(), "a minimum past its maximum is empty");
    assertTrue(box.toString().contains(".."));
  }

  @Test
  void aTranslatedAndScaledBoxMovesWithTheMatrix() {
    FlixelBox3 box = new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f);
    FlixelMatrix m = FlixelMatrix3d.compose(10f, 0f, -5f, new FlixelQuaternion(), 2f, 3f, 0.5f, new FlixelMatrix());
    FlixelBox3 out = new FlixelBox3();
    assertSame(out, box.transform(m, out));
    assertBox(out, 8f, -3f, -5.5f, 12f, 3f, -4.5f);
  }

  @Test
  void aRotatedBoxGrowsToHoldEveryTurnedCorner() {
    FlixelBox3 box = new FlixelBox3(-1f, -1f, -1f, 1f, 1f, 1f);
    FlixelQuaternion turn = new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 45f);
    FlixelMatrix m = FlixelMatrix3d.compose(0f, 0f, 0f, turn, 1f, 1f, 1f, new FlixelMatrix());
    box.transform(m, box);
    float r = (float) Math.sqrt(2.0);
    assertBox(box, -r, -1f, -r, r, 1f, r);
  }

  @Test
  void aNegativeScaleKeepsTheMinimumBelowTheMaximum() {
    FlixelBox3 box = new FlixelBox3(0f, 0f, 0f, 1f, 2f, 3f);
    FlixelMatrix m = FlixelMatrix3d.compose(0f, 0f, 0f, new FlixelQuaternion(), -1f, 1f, 1f, new FlixelMatrix());
    FlixelBox3 out = box.transform(m, new FlixelBox3());
    assertBox(out, -1f, 0f, 0f, 0f, 2f, 3f);
  }

  @Test
  void anEmptyBoxStaysEmptyWhenTransformed() {
    FlixelBox3 out = new FlixelBox3(0f, 0f, 0f, 1f, 1f, 1f);
    new FlixelBox3().transform(new FlixelMatrix(), out);
    assertTrue(out.isEmpty());
  }
}
