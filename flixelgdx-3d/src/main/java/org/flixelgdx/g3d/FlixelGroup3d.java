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

import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.collections.FlixelArraySupplier;
import org.flixelgdx.group.FlixelBasicGroup;
import org.flixelgdx.group.FlixelBasicGroupable;
import org.flixelgdx.group.FlixelGroup;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A group of 3D objects that updates and draws its members and is itself a 3D object, mirroring the framework's
 * {@link FlixelBasicGroup}.
 *
 * <p>Use a group to keep related 3D objects together, like a box of chess pieces: you can add, remove, recycle and
 * destroy them as a set, and a group can be put inside another group. Because a group is an {@link IFlixelBasic3d},
 * it only accepts 3D objects, and it belongs in a 3D scene like any other 3D object.
 *
 * <pre>{@code
 * FlixelGroup3d<FlixelObject3d> crates = new FlixelGroup3d<>(FlixelObject3d[]::new, 20);
 * crates.add(new FlixelObject3d(0f, 0f, -5f));
 * }</pre>
 *
 * <p>The members live in the framework's {@link FlixelGroup}, so adding, removing, the maximum size and the
 * {@link FlixelBasicGroupable} helpers (such as {@link #getFirstDead()}) behave exactly like in a 2D group.
 * Grouping is separate from parenting: a group does not move its members, while
 * {@link FlixelObject3d#addChild(FlixelObject3d)} links their transforms.
 *
 * @param <T> The type of the members.
 */
public class FlixelGroup3d<T extends IFlixelBasic3d> extends FlixelBasic3d implements FlixelBasicGroupable<T> {

  private final FlixelGroup<T> memberList;

  /**
   * Creates an empty group with no size limit.
   *
   * @param arrayFactory Creates the typed member array, usually an array constructor such as
   *     {@code FlixelObject3d[]::new}.
   */
  public FlixelGroup3d(@NotNull FlixelArraySupplier<T[]> arrayFactory) {
    this(arrayFactory, 0);
  }

  /**
   * Creates an empty group that holds at most {@code maxSize} members.
   *
   * @param arrayFactory Creates the typed member array, usually an array constructor such as
   *     {@code FlixelObject3d[]::new}.
   * @param maxSize The largest number of members, or {@code 0} for no limit.
   */
  public FlixelGroup3d(@NotNull FlixelArraySupplier<T[]> arrayFactory, int maxSize) {
    memberList = new FlixelGroup<>(arrayFactory, maxSize);
  }

  /**
   * Adds a member to the end of this group. Does nothing for {@code null} or when the group is full.
   *
   * @param member The member to add.
   */
  @Override
  public void add(T member) {
    memberList.add(member);
  }

  /**
   * Removes a member from this group without destroying it.
   *
   * @param member The member to remove.
   */
  @Override
  public void remove(T member) {
    memberList.remove(member);
  }

  /** Removes every member from this group without destroying them. */
  @Override
  public void clear() {
    memberList.clear();
  }

  /**
   * Updates every member that exists and is active.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  @Override
  public void update(float elapsed) {
    FlixelArray<T> members = memberList.getMembers();
    if (members == null) {
      return;
    }
    try {
      T[] items = members.begin();
      for (int i = 0, n = members.getSize(); i < n; i++) {
        T member = items[i];
        if (member != null && member.isExists() && member.isActive()) {
          member.update(elapsed);
        }
      }
    } finally {
      members.end();
    }
  }

  /**
   * Draws every member that exists and is visible into the 3D scene, in the order they were added.
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {
    FlixelArray<T> members = memberList.getMembers();
    if (members == null) {
      return;
    }
    try {
      T[] items = members.begin();
      for (int i = 0, n = members.getSize(); i < n; i++) {
        T member = items[i];
        if (member != null && member.isExists() && member.isVisible()) {
          member.draw3d(renderer);
        }
      }
    } finally {
      members.end();
    }
  }

  /** Destroys this group and every member in it, then drops the member storage. */
  @Override
  public void destroy() {
    super.destroy();
    FlixelArray<T> members = memberList.getMembers();
    if (members != null) {
      try {
        T[] items = members.begin();
        for (int i = 0, n = members.getSize(); i < n; i++) {
          T member = items[i];
          if (member != null) {
            member.destroy();
          }
        }
      } finally {
        members.end();
      }
    }
    memberList.resetStorage();
  }

  /**
   * Reuses a dead member, or creates a new one, and returns it alive, active and visible.
   *
   * <p>A dead member (one that was {@link #kill()}ed) is revived first. When there is none and the group is not
   * full, {@link #createMemberForRecycle()} is asked for a new member, which is added to the group. Recycling is
   * how bullets and particles avoid creating garbage.
   *
   * @return The recycled or new member, or {@code null} if there was no dead member and none could be created.
   */
  public @Nullable T recycle() {
    memberList.ensureMembers();
    T member = getFirstDead();
    if (member == null) {
      FlixelArray<T> members = memberList.getMembers();
      if (memberList.getMaxSize() > 0 && members != null && members.getSize() >= memberList.getMaxSize()) {
        return null;
      }
      member = createMemberForRecycle();
      if (member == null) {
        return null;
      }
      memberList.add(member);
    }
    member.revive();
    member.setActive(true);
    member.setVisible(true);
    return member;
  }

  /**
   * Creates a new member for {@link #recycle()} when there is no dead one to reuse. Returns {@code null} by
   * default; override it to let {@link #recycle()} grow the group.
   *
   * @return A new member, or {@code null} to make {@link #recycle()} return {@code null}.
   */
  protected @Nullable T createMemberForRecycle() {
    return null;
  }

  @Override
  public @Nullable FlixelArray<T> getMembers() {
    return memberList.getMembers();
  }

  @Override
  public int getMaxSize() {
    return memberList.getMaxSize();
  }

  @Override
  public void setMaxSize(int maxSize) {
    memberList.setMaxSize(maxSize);
  }
}
