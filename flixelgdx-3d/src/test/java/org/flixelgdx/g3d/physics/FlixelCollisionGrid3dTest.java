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
package org.flixelgdx.g3d.physics;

import org.flixelgdx.g3d.FlixelGroup3d;
import org.flixelgdx.g3d.FlixelObject3d;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelCollisionGrid3dTest {

  /** An object that remembers its place in the test's arrays. */
  private static final class Box extends FlixelObject3d {
    final int id;

    Box(int id, float x, float y, float z, float w, float h, float d) {
      super(x, y, z);
      this.id = id;
      setHitbox(w, h, d);
    }
  }

  private static Box[] randomBoxes(Random random, int count, int firstId) {
    Box[] boxes = new Box[count];
    for (int i = 0; i < count; i++) {
      float size = random.nextInt(20) == 0 ? 15f : 0.2f + random.nextFloat() * 2f;
      boxes[i] = new Box(firstId + i, random.nextFloat() * 20f - 10f, random.nextFloat() * 20f - 10f,
          random.nextFloat() * 20f - 10f, size, 0.2f + random.nextFloat() * 2f, size * 0.5f + 0.1f);
    }
    return boxes;
  }

  private static FlixelGroup3d<Box> group(Box[] boxes) {
    FlixelGroup3d<Box> group = new FlixelGroup3d<>(Box[]::new);
    for (Box box : boxes) {
      group.add(box);
    }
    return group;
  }

  @Test
  void theGridFindsTheSamePairsAsTestingEveryPair() {
    Random random = new Random(1234L);
    Box[] first = randomBoxes(random, 300, 0);
    Box[] second = randomBoxes(random, 300, 300);
    int[][] found = new int[600][600];
    BiConsumer<FlixelObject3d, FlixelObject3d> record = (a, b) -> found[((Box) a).id][((Box) b).id]++;
    FlixelPhysics3d.overlap(group(first), group(second), record, null);
    assertTrue(FlixelCollisionGrid3d.context(0).usedGrid(), "two groups of 300 use the grid");
    int pairs = 0;
    for (Box a : first) {
      for (Box b : second) {
        boolean expected = a.overlaps(b);
        assertEquals(expected ? 1 : 0, found[a.id][b.id], "pair " + a.id + ", " + b.id);
        if (expected) {
          pairs++;
        }
      }
    }
    assertTrue(pairs > 50, "the random boxes overlap often enough to mean something");
  }

  @Test
  void aGroupAgainstItselfFindsEveryPairOnceWithTheGrid() {
    Random random = new Random(99L);
    Box[] boxes = randomBoxes(random, 400, 0);
    FlixelGroup3d<Box> crowd = group(boxes);
    int[][] found = new int[400][400];
    FlixelPhysics3d.overlap(crowd, crowd, (a, b) -> found[((Box) a).id][((Box) b).id]++, null);
    assertTrue(FlixelCollisionGrid3d.context(0).usedGrid());
    for (int i = 0; i < boxes.length; i++) {
      assertEquals(0, found[i][i]);
      for (int j = i + 1; j < boxes.length; j++) {
        int expected = boxes[i].overlaps(boxes[j]) ? 1 : 0;
        assertEquals(expected, found[i][j] + found[j][i], "pair " + i + ", " + j);
      }
    }
  }

  @Test
  void smallChecksTestEveryPairWithoutTheGrid() {
    Box player = new Box(0, 0f, 0f, 0f, 1f, 1f, 1f);
    Box[] coins = randomBoxes(new Random(5L), 10, 1);
    FlixelPhysics3d.overlap(player, group(coins));
    assertFalse(FlixelCollisionGrid3d.context(0).usedGrid());
  }

  @Test
  void theStorageStopsGrowingAfterTheFirstCheck() {
    Random random = new Random(7L);
    FlixelGroup3d<Box> first = group(randomBoxes(random, 500, 0));
    FlixelGroup3d<Box> second = group(randomBoxes(random, 500, 500));
    FlixelPhysics3d.collide(first, second);
    FlixelPhysics3d.overlap(first, first);
    int capacity = FlixelCollisionGrid3d.context(0).getCapacity();
    for (int round = 0; round < 5; round++) {
      FlixelPhysics3d.collide(first, second);
      FlixelPhysics3d.overlap(first, first);
      assertEquals(capacity, FlixelCollisionGrid3d.context(0).getCapacity(), "round " + round);
    }
  }

  @Test
  void objectsFarFromTheOriginAndHugeObjectsAreStillFound() {
    Box[] far = new Box[40];
    for (int i = 0; i < far.length; i++) {
      far[i] = new Box(i, 1e6f + i * 0.5f, -1e6f, 3e5f, 1f, 1f, 1f);
    }
    Box[] others = new Box[40];
    for (int i = 0; i < others.length; i++) {
      others[i] = new Box(40 + i, 1e6f + i * 0.5f + 0.25f, -1e6f, 3e5f, 1f, 1f, 1f);
    }
    others[0] = new Box(40, 1e6f, -1e6f, 3e5f, 1000f, 1000f, 1000f);
    int[] count = new int[1];
    FlixelPhysics3d.overlap(group(far), group(others), (a, b) -> count[0]++, null);
    int expected = 0;
    for (Box a : far) {
      for (Box b : others) {
        if (a.overlaps(b)) {
          expected++;
        }
      }
    }
    assertEquals(expected, count[0]);
    assertTrue(count[0] >= 40, "the huge box overlaps every far box");
  }
}
