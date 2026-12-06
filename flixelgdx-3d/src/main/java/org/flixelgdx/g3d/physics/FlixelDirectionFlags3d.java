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

import org.flixelgdx.g3d.FlixelObject3d;
import org.flixelgdx.util.FlixelDirectionFlags;

/**
 * Bit flags for the six sides of a 3D hitbox, used to say which sides may collide and which sides are touching
 * something.
 *
 * <p>These are the 3D version of the framework's {@link FlixelDirectionFlags}, with one more axis. Each flag names
 * the side of an object that faces that way, in the extension's y-up, right-handed world:
 *
 * <ul>
 *   <li>{@link #RIGHT} faces {@code +x} and {@link #LEFT} faces {@code -x}.</li>
 *   <li>{@link #UP} faces {@code +y} (the sky) and {@link #DOWN} faces {@code -y} (the ground).</li>
 *   <li>{@link #FRONT} faces {@code +z} and {@link #BACK} faces {@code -z}. {@code +z} is the side a glTF model
 *       faces, and it points toward a camera that looks down {@code -z}, like a scene's default camera.</li>
 * </ul>
 *
 * <p>The left, right, up and down flags have the same values as the 2D flags, so a 2D habit such as
 * {@code isTouching(FLOOR)} reads the same in 3D. Combine flags with {@code |}:
 *
 * <pre>{@code
 * // A one-way platform that only stops things falling onto it from above.
 * platform.setAllowCollisions(FlixelDirectionFlags3d.UP);
 *
 * if (player.isTouching(FlixelDirectionFlags3d.FLOOR)) {
 *   player.setVelocityY(5f); // Jump only while standing on something.
 * }
 * }</pre>
 *
 * @see FlixelObject3d#isTouching(int)
 * @see FlixelObject3d#setAllowCollisions(int)
 */
public final class FlixelDirectionFlags3d {

  /** No side at all. */
  public static final int NONE = 0;

  /** The side that faces {@code -x}. */
  public static final int LEFT = FlixelDirectionFlags.LEFT;

  /** The side that faces {@code +x}. */
  public static final int RIGHT = FlixelDirectionFlags.RIGHT;

  /** The side that faces {@code +y}, the top. */
  public static final int UP = FlixelDirectionFlags.UP;

  /** The side that faces {@code -y}, the bottom. */
  public static final int DOWN = FlixelDirectionFlags.DOWN;

  /** The side that faces {@code +z}, the front of a glTF model and the side a default camera sees. */
  public static final int FRONT = 0x10000;

  /** The side that faces {@code -z}. */
  public static final int BACK = 0x100000;

  /** Every side. */
  public static final int ANY = LEFT | RIGHT | UP | DOWN | FRONT | BACK;

  /** The bottom side, which touches the floor an object stands on. */
  public static final int FLOOR = DOWN;

  /** The top side, which touches a ceiling. */
  public static final int CEILING = UP;

  /** The four sides that face sideways, which touch walls. */
  public static final int WALL = LEFT | RIGHT | FRONT | BACK;

  private FlixelDirectionFlags3d() {}
}
