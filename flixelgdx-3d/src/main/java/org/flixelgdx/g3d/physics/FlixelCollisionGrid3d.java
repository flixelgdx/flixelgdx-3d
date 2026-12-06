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

import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.FlixelObject3d;
import org.flixelgdx.g3d.IFlixelBasic3d;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.group.FlixelBasicGroupable;

import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/**
 * The broad phase behind {@link FlixelPhysics3d}: it finds the pairs of objects worth testing, without allocating.
 *
 * <p>Checking every object on one side against every object on the other side gets slow fast: two groups of 200 are
 * 40,000 checks. This class first flattens both sides into plain lists of objects that exist and have a hitbox, then
 * decides how to find the pairs worth testing, exactly like the framework's 2D collision grid, with one more axis:
 *
 * <ul>
 *   <li>When there are only a few possible pairs (for example one player against a group of coins), it tests every
 *       pair. Building a grid would cost more than it saves.</li>
 *   <li>Otherwise it drops every object of the second side into a grid of cube-shaped cells (a spatial hash, so the
 *       grid needs no fixed size and works anywhere in the world) and only tests each object of the first side
 *       against the objects that share a cell with it.</li>
 * </ul>
 *
 * <p>Think of it like sorting mail by building and floor before delivering it: each letter only visits the flats on
 * its own floor. Objects whose hitbox covers too many cells (such as a big floor) are kept in a short list that every
 * query checks, so they never flood the grid.
 *
 * <p>Every buffer is kept and reused between calls, one set per nesting level so a callback may check again. Buffers
 * only grow (by doubling) when a call needs more room than any call before, so once the game's largest groups have
 * been checked, nothing is allocated anymore.
 */
final class FlixelCollisionGrid3d {

  /** The largest number of cells one object may cover before it is tested against everything instead. */
  static final int MAX_CELLS_PER_OBJECT = 27;

  /**
   * How expensive a grid insert or query is compared to one plain pair test. The grid is only used when
   * {@code count1 * count2 > GRID_COST * (count1 + count2)}.
   */
  static final int GRID_COST = 16;

  /** One context per nesting level, so a callback can safely check again. */
  private static final FlixelArray<FlixelCollisionGrid3d> CONTEXTS = new FlixelArray<>(FlixelCollisionGrid3d[]::new, 2);
  private static int depth;

  /** How many cells the object measured by cover(...) spans on each axis. */
  private long cellsX;
  private long cellsY;
  private long cellsZ;

  private final FlixelArray<FlixelObject3d> list1 = new FlixelArray<>(FlixelObject3d[]::new, 64);
  private final FlixelArray<FlixelObject3d> list2 = new FlixelArray<>(FlixelObject3d[]::new, 64);
  private final FlixelBox3 bounds = new FlixelBox3();

  /** The first entry in each bucket, or {@code -1} when the bucket is empty. */
  private int[] heads = new int[64];

  /** The entry after each entry in the same bucket, or {@code -1} at the end of the chain. */
  private int[] next = new int[64];

  /** The index in the second list that each entry points to. */
  private int[] entries = new int[64];

  /** The last query that tested each object of the second list, so objects in several shared cells are tested once. */
  private int[] stamps = new int[64];

  /** Indices in the second list of objects that cover too many cells to be put in the grid. */
  private int[] large = new int[16];

  private int entryCount;
  private int largeCount;
  private int mask;
  private int stamp;
  private float invCellSize;
  private int cellX0;
  private int cellY0;
  private int cellZ0;

  private boolean usedGrid;

  private FlixelCollisionGrid3d() {}

  /**
   * Tests two objects or groups against each other, using the grid when it pays off.
   *
   * @param obj1 The first object or group.
   * @param obj2 The second object or group.
   * @param notify Called for each pair that counts. May be {@code null}.
   * @param process Must return {@code true} for a pair to count. May be {@code null}.
   * @param separate Runs after {@code process} and must also return {@code true}. May be {@code null}.
   * @return {@code true} if any pair counted.
   */
  static boolean check(IFlixelBasic3d obj1,
      IFlixelBasic3d obj2,
      BiConsumer<FlixelObject3d, FlixelObject3d> notify,
      BiPredicate<FlixelObject3d, FlixelObject3d> process,
      BiPredicate<FlixelObject3d, FlixelObject3d> separate) {
    FlixelCollisionGrid3d grid = context(depth);
    depth++;
    try {
      return grid.run(obj1, obj2, notify, process, separate);
    } finally {
      depth--;
      // Drop the references so killed or removed objects can be garbage collected.
      grid.list1.clear();
      grid.list2.clear();
    }
  }

  /**
   * Returns the context of a nesting level, creating it the first time that level is reached.
   *
   * @param level The nesting level, 0 for a call that is not inside a callback. Levels are reached one at a time,
   *     so it is at most the number of contexts created so far.
   * @return The context.
   */
  static FlixelCollisionGrid3d context(int level) {
    if (level < CONTEXTS.getSize()) {
      return CONTEXTS.get(level);
    }
    FlixelCollisionGrid3d created = new FlixelCollisionGrid3d();
    CONTEXTS.add(created);
    return created;
  }

  private boolean run(IFlixelBasic3d obj1,
      IFlixelBasic3d obj2,
      BiConsumer<FlixelObject3d, FlixelObject3d> notify,
      BiPredicate<FlixelObject3d, FlixelObject3d> process,
      BiPredicate<FlixelObject3d, FlixelObject3d> separate) {
    usedGrid = false;
    // A group checked against itself is collected once, and each pair is tested once.
    boolean same = obj1 == obj2;
    collect(obj1, list1);
    FlixelArray<FlixelObject3d> second = list1;
    if (!same) {
      collect(obj2, list2);
      second = list2;
    }
    int count1 = list1.getSize();
    int count2 = second.getSize();
    if (count1 == 0 || count2 == 0) {
      return false;
    }
    FlixelObject3d[] objects1 = list1.getItems();
    FlixelObject3d[] objects2 = second.getItems();
    boolean result = false;

    if ((long) count1 * count2 <= (long) GRID_COST * (count1 + count2)) {
      for (int i = 0; i < count1; i++) {
        FlixelObject3d fo1 = objects1[i];
        for (int j = same ? i + 1 : 0; j < count2; j++) {
          result |= test(fo1, objects2[j], notify, process, separate);
        }
      }
      return result;
    }

    usedGrid = true;
    build(objects1, count1, objects2, count2);
    for (int i = 0; i < count1; i++) {
      result |= query(objects1[i], same ? i + 1 : 0, objects2, count2, notify, process, separate);
    }
    return result;
  }

  // Adds every existing object with a hitbox inside basic (or basic itself) to out, with indexed loops.
  private static void collect(IFlixelBasic3d basic, FlixelArray<FlixelObject3d> out) {
    if (basic instanceof FlixelBasicGroupable<?> group) {
      FlixelArray<?> members = group.getMembers();
      if (members == null) {
        return;
      }
      Object[] items = members.getItems();
      for (int i = 0, n = members.getSize(); i < n; i++) {
        if (items[i] instanceof IFlixelBasic3d member && member.isExists()) {
          collect(member, out);
        }
      }
      return;
    }
    if (basic instanceof FlixelObject3d object && object.isExists() && !object.isHitboxEmpty()) {
      out.add(object);
    }
  }

  // The narrow phase on one pair: a box test, then the callbacks.
  private static boolean test(FlixelObject3d fo1,
      FlixelObject3d fo2,
      BiConsumer<FlixelObject3d, FlixelObject3d> notify,
      BiPredicate<FlixelObject3d, FlixelObject3d> process,
      BiPredicate<FlixelObject3d, FlixelObject3d> separate) {
    // A callback earlier in this call may have killed or moved either object, so overlaps(...) checks again.
    if (fo1 == fo2 || !fo1.overlaps(fo2)) {
      return false;
    }
    if (process != null && !process.test(fo1, fo2)) {
      return false;
    }
    if (separate != null && !separate.test(fo1, fo2)) {
      return false;
    }
    if (notify != null) {
      notify.accept(fo1, fo2);
    }
    return true;
  }

  // Picks a cell size and inserts every object of the second side into the grid.
  private void build(FlixelObject3d[] objects1, int count1, FlixelObject3d[] objects2, int count2) {
    // Cells about twice the average object size keep most objects in one to eight cells.
    float total = 0f;
    for (int i = 0; i < count1; i++) {
      total += largestSide(objects1[i]);
    }
    for (int j = 0; j < count2; j++) {
      total += largestSide(objects2[j]);
    }
    float cellSize = 2f * total / (count1 + count2);
    if (!(cellSize >= 0.01f) || Float.isInfinite(cellSize)) {
      // Also catches NaN from objects with broken sizes.
      cellSize = 1f;
    }
    invCellSize = 1f / cellSize;

    int bucketCount = Integer.highestOneBit(Math.max(16, count2 * 8 - 1)) << 1;
    if (heads.length < bucketCount) {
      heads = new int[bucketCount];
    }
    Arrays.fill(heads, 0, bucketCount, -1);
    mask = bucketCount - 1;

    if (stamps.length < count2) {
      stamps = new int[Math.max(count2, stamps.length * 2)];
    }
    Arrays.fill(stamps, 0, count2, 0);
    stamp = 0;
    entryCount = 0;
    largeCount = 0;

    // Insert backwards so each bucket's chain lists objects in their original order.
    for (int j = count2 - 1; j >= 0; j--) {
      if (!cover(objects2[j])) {
        addLarge(j);
        continue;
      }
      // Loop by offset rather than by cell index so a cell index near Integer.MAX_VALUE cannot loop forever.
      for (int dz = 0; dz < cellsZ; dz++) {
        for (int dy = 0; dy < cellsY; dy++) {
          for (int dx = 0; dx < cellsX; dx++) {
            insert(hash(cellX0 + dx, cellY0 + dy, cellZ0 + dz), j);
          }
        }
      }
    }
  }

  // Tests one object of the first side against the objects of the second side, from index first on, that share a
  // cell with it.
  private boolean query(FlixelObject3d fo1,
      int first,
      FlixelObject3d[] objects2,
      int count2,
      BiConsumer<FlixelObject3d, FlixelObject3d> notify,
      BiPredicate<FlixelObject3d, FlixelObject3d> process,
      BiPredicate<FlixelObject3d, FlixelObject3d> separate) {
    if (!fo1.isExists()) {
      return false;
    }
    boolean result = false;
    if (!cover(fo1)) {
      // Walking that many cells would cost more than testing everything.
      for (int j = first; j < count2; j++) {
        result |= test(fo1, objects2[j], notify, process, separate);
      }
      return result;
    }
    int current = nextStamp(count2);
    for (int dz = 0; dz < cellsZ; dz++) {
      for (int dy = 0; dy < cellsY; dy++) {
        for (int dx = 0; dx < cellsX; dx++) {
          for (int e = heads[hash(cellX0 + dx, cellY0 + dy, cellZ0 + dz)]; e != -1; e = next[e]) {
            int j = entries[e];
            if (j >= first && stamps[j] != current) {
              stamps[j] = current;
              result |= test(fo1, objects2[j], notify, process, separate);
            }
          }
        }
      }
    }
    for (int k = 0; k < largeCount; k++) {
      int j = large[k];
      if (j >= first && stamps[j] != current) {
        stamps[j] = current;
        result |= test(fo1, objects2[j], notify, process, separate);
      }
    }
    return result;
  }

  // Works out the range of cells an object's hitbox covers. Returns false when it covers too many to walk.
  private boolean cover(FlixelObject3d object) {
    FlixelBox3 box = object.getHitbox(bounds);
    cellX0 = cell(box.getMinX());
    cellY0 = cell(box.getMinY());
    cellZ0 = cell(box.getMinZ());
    cellsX = (long) cell(box.getMaxX()) - cellX0 + 1;
    cellsY = (long) cell(box.getMaxY()) - cellY0 + 1;
    cellsZ = (long) cell(box.getMaxZ()) - cellZ0 + 1;
    return cellsX * cellsY * cellsZ <= MAX_CELLS_PER_OBJECT;
  }

  private static float largestSide(FlixelObject3d object) {
    return Math.max(object.getWidth(), Math.max(object.getHeight(), object.getDepth()));
  }

  private int nextStamp(int count2) {
    if (stamp == Integer.MAX_VALUE) {
      Arrays.fill(stamps, 0, count2, 0);
      stamp = 0;
    }
    return ++stamp;
  }

  private int cell(float value) {
    return (int) Math.floor(value * invCellSize);
  }

  private int hash(int cx, int cy, int cz) {
    int h = cx * 0x9E3779B1 ^ cy * 0x85EBCA77 ^ cz * 0xC2B2AE3D;
    return (h ^ (h >>> 16)) & mask;
  }

  private void insert(int bucket, int index) {
    if (entryCount == entries.length) {
      int capacity = entries.length * 2;
      entries = Arrays.copyOf(entries, capacity);
      next = Arrays.copyOf(next, capacity);
    }
    entries[entryCount] = index;
    next[entryCount] = heads[bucket];
    heads[bucket] = entryCount;
    entryCount++;
  }

  private void addLarge(int index) {
    if (largeCount == large.length) {
      large = Arrays.copyOf(large, large.length * 2);
    }
    large[largeCount++] = index;
  }

  /**
   * Returns how many slots the reusable storage of this context holds in total, to check that it stops growing.
   *
   * @return The summed length of every buffer.
   */
  int getCapacity() {
    return list1.getItems().length + list2.getItems().length + heads.length + next.length + entries.length
        + stamps.length + large.length;
  }

  /**
   * Returns whether the last check of this context sorted objects into the grid instead of testing every pair.
   *
   * @return {@code true} when the grid was used.
   */
  boolean usedGrid() {
    return usedGrid;
  }
}
