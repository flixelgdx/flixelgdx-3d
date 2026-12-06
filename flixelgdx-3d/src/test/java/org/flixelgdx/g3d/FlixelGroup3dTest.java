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
package org.flixelgdx.g3d;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelGroup3dTest {

  private static final class Counter extends FlixelObject3d {
    int updates;

    @Override
    public void update(float elapsed) {
      updates++;
      super.update(elapsed);
    }
  }

  private static final class GrowingGroup extends FlixelGroup3d<Counter> {
    GrowingGroup(int maxSize) {
      super(Counter[]::new, maxSize);
    }

    @Override
    protected Counter createMemberForRecycle() {
      return new Counter();
    }
  }

  @Test
  void updatesOnlyExistingActiveMembers() {
    FlixelGroup3d<Counter> group = new FlixelGroup3d<>(Counter[]::new);
    Counter alive = new Counter();
    Counter dead = new Counter();
    Counter inactive = new Counter();
    group.add(alive);
    group.add(dead);
    group.add(inactive);
    group.add(null);
    dead.kill();
    inactive.setActive(false);
    group.update(1f);
    assertEquals(1, alive.updates);
    assertEquals(0, dead.updates);
    assertEquals(0, inactive.updates);
    assertEquals(3, group.getMembers().getSize());
  }

  @Test
  void addRemoveClearAndMaxSize() {
    FlixelGroup3d<Counter> group = new FlixelGroup3d<>(Counter[]::new, 2);
    Counter a = new Counter();
    group.add(a);
    group.add(new Counter());
    group.add(new Counter());
    assertEquals(2, group.getMembers().getSize());
    assertEquals(2, group.getMaxSize());
    group.remove(a);
    assertEquals(1, group.getMembers().getSize());
    assertTrue(a.exists);
    group.setMaxSize(0);
    assertEquals(0, group.getMaxSize());
    group.clear();
    assertEquals(0, group.getMembers().getSize());
  }

  @Test
  void groupsNestAndAcceptOnly3dMembers() {
    FlixelGroup3d<IFlixelBasic3d> outer = new FlixelGroup3d<>(IFlixelBasic3d[]::new);
    FlixelGroup3d<Counter> inner = new FlixelGroup3d<>(Counter[]::new);
    Counter c = new Counter();
    inner.add(c);
    outer.add(inner);
    outer.update(1f);
    assertEquals(1, c.updates);
  }

  @Test
  void recycleRevivesDeadMembersFirst() {
    FlixelGroup3d<Counter> group = new FlixelGroup3d<>(Counter[]::new);
    assertNull(group.recycle());
    Counter c = new Counter();
    group.add(c);
    c.kill();
    c.setActive(false);
    c.setVisible(false);
    assertSame(c, group.recycle());
    assertTrue(c.exists);
    assertTrue(c.alive);
    assertTrue(c.active);
    assertTrue(c.visible);
  }

  @Test
  void recycleCreatesMembersUpToTheMaxSize() {
    GrowingGroup group = new GrowingGroup(2);
    Counter first = group.recycle();
    Counter second = group.recycle();
    assertEquals(2, group.getMembers().getSize());
    assertFalse(first == second);
    assertNull(group.recycle());
    second.kill();
    assertSame(second, group.recycle());
  }

  @Test
  void destroyDestroysMembers() {
    FlixelGroup3d<Counter> group = new FlixelGroup3d<>(Counter[]::new);
    Counter c = new Counter();
    group.add(c);
    group.destroy();
    assertFalse(c.exists);
    assertNull(group.getMembers());
    group.update(1f);
    new FlixelGroup3d<>(Counter[]::new).destroy();
  }

  @Test
  void removeMemberCanDestroy() {
    FlixelGroup3d<Counter> group = new FlixelGroup3d<>(Counter[]::new);
    Counter c = new Counter();
    group.add(c);
    group.removeMember(c, true);
    assertFalse(c.exists);
    assertEquals(0, group.getMembers().getSize());
  }
}
