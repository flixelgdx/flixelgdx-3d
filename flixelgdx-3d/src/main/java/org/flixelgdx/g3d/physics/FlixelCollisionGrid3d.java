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
import org.flixelgdx.group.FlixelBasicGroupable;

import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/**
 * Finds the pairs of objects that {@link FlixelPhysics3d} checks, without allocating.
 *
 * <p>Both sides are first flattened into plain lists of objects that exist and have a hitbox. The lists are kept
 * and reused between calls, one set per nesting level, so a callback may call {@link FlixelPhysics3d} again.
 */
final class FlixelCollisionGrid3d {

  /** One context per nesting level, so a callback can safely check again. */
  private static final FlixelArray<FlixelCollisionGrid3d> CONTEXTS = new FlixelArray<>(FlixelCollisionGrid3d[]::new, 2);
  private static int depth;

  private final FlixelArray<FlixelObject3d> list1 = new FlixelArray<>(FlixelObject3d[]::new, 64);
  private final FlixelArray<FlixelObject3d> list2 = new FlixelArray<>(FlixelObject3d[]::new, 64);

  private FlixelCollisionGrid3d() {}

  /**
   * Tests two objects or groups against each other.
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
    for (int i = 0; i < count1; i++) {
      FlixelObject3d fo1 = objects1[i];
      // A group checked against itself tests each pair once.
      for (int j = same ? i + 1 : 0; j < count2; j++) {
        result |= test(fo1, objects2[j], notify, process, separate);
      }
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
    // A callback earlier in this call may have killed either object, so overlaps(...) checks again.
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
}
