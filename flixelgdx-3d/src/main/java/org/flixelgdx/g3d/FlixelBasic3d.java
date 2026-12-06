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

import org.flixelgdx.Flixel;
import org.flixelgdx.FlixelBasic;
import org.flixelgdx.collections.FlixelSet;
import org.flixelgdx.graphics.FlixelBatch;
import org.jetbrains.annotations.NotNull;

/**
 * The most generic 3D object, mirroring the framework's {@link FlixelBasic}.
 *
 * <p>It has no position or graphics, only lifecycle flags and a unique ID. {@link FlixelObject3d} extends it with a
 * position, rotation and scale. The lifecycle works exactly like the 2D one: {@link #kill()} hides an object and
 * stops its updates until {@link #revive()} brings it back, and {@link #destroy()} is for objects you are done with
 * for good.
 *
 * <h2>Only add 3D objects to a 3D scene</h2>
 * <p>A 3D object draws through a 3D scene, not through the 2D batch. If one is added to a 2D state or group by
 * mistake, it would simply never show up, which is hard to track down. To catch that, {@link #draw(FlixelBatch)}
 * logs a warning in debug mode the first time a 3D object of each class is drawn by the 2D renderer. The warning
 * is logged once per class (not per object), so a mistake with a thousand bullets still logs a single line. In
 * release mode the check is skipped entirely.
 */
public abstract class FlixelBasic3d implements IFlixelBasic3d {

  private static final FlixelSet<Class<?>> WARNED_CLASSES = new FlixelSet<>();
  private static int idEnumerator = 0;

  /** A unique ID among 3D objects, starting from 0 and increasing by 1 for each {@code FlixelBasic3d} created. */
  public final int id;

  /** Controls whether {@link #update(float)} is automatically called. */
  public boolean active = true;

  /** Whether this object is alive. {@link #kill()} and {@link #revive()} both flip this switch. */
  public boolean alive = true;

  /** Controls whether this object is updated and drawn at all. */
  public boolean exists = true;

  /** Controls whether this object is drawn. */
  public boolean visible = true;

  /** Creates a new 3D object with a unique auto-assigned ID. */
  public FlixelBasic3d() {
    this.id = idEnumerator++;
  }

  /**
   * Updates the logic of this object. Override it to add game rules and behavior.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  @Override
  public void update(float elapsed) {}

  /**
   * Warns, in debug mode, that a 3D object is being drawn by the 2D renderer.
   *
   * <p>3D objects are drawn by a 3D scene, so this method is only reached when the object was added to a 2D state
   * or group. It draws nothing. The first time an object of a given class gets here in debug mode, a warning is
   * logged that says to add it to a 3D scene instead; later calls for the same class stay quiet.
   *
   * @param batch The 2D batch, which is not used.
   */
  @Override
  public void draw(@NotNull FlixelBatch batch) {
    if (Flixel.isDebugMode()) {
      warnDrawnIn2d(getClass());
    }
  }

  /**
   * Draws this object into its 3D scene. A plain {@code FlixelBasic3d} has nothing to draw, so this does nothing;
   * subclasses such as {@link FlixelModel} override it.
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {}

  /**
   * Cleans up this object for good. A destroyed object should not be used anymore; use {@link #kill()} to disable
   * it for a while instead.
   */
  @Override
  public void destroy() {
    active = false;
    alive = true;
    exists = false;
    visible = true;
  }

  /** Flags this object as dead and nonexistent, so it is no longer updated or drawn. */
  @Override
  public void kill() {
    alive = false;
    exists = false;
  }

  /** Brings this object back to life by setting {@link #alive} and {@link #exists} to {@code true}. */
  @Override
  public void revive() {
    alive = true;
    exists = true;
  }

  @Override
  public void toggleVisible() {
    visible = !visible;
  }

  @Override
  public void toggleKilled() {
    if (isKilled()) {
      revive();
    } else {
      kill();
    }
  }

  @Override
  public String toString() {
    return getClass().getSimpleName() + "(ID=" + id + ")";
  }

  static void warnDrawnIn2d(@NotNull Class<?> type) {
    if (WARNED_CLASSES.add(type)) {
      Flixel.warn(
          "{} is a 3D object, but it was drawn by the 2D renderer, so it is invisible. "
              + "Add 3D objects to a FlixelScene3d instead of a 2D state or group.",
          type.getSimpleName());
    }
  }

  @Override
  public boolean isExists() {
    return exists;
  }

  @Override
  public void setExists(boolean exists) {
    this.exists = exists;
  }

  @Override
  public boolean isActive() {
    return active;
  }

  @Override
  public void setActive(boolean active) {
    this.active = active;
  }

  @Override
  public boolean isVisible() {
    return visible;
  }

  @Override
  public void setVisible(boolean visible) {
    this.visible = visible;
  }

  @Override
  public boolean isKilled() {
    return !exists;
  }

  @Override
  public void setKilled(boolean killed) {
    if (killed) {
      kill();
    } else {
      revive();
    }
  }
}
