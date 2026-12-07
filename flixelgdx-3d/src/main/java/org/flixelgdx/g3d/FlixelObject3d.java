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

import org.flixelgdx.FlixelObject;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.g3d.physics.FlixelDirectionFlags3d;
import org.flixelgdx.g3d.physics.FlixelPhysics3d;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A 3D object with a position, a rotation, a scale and arcade motion, mirroring the framework's
 * {@link FlixelObject}.
 *
 * <p>3D space is y-up and right-handed, and 1 unit is 1 meter. The position, rotation and scale are changed through
 * setters and read through getters, and every setter returns {@code this} so calls can be chained:
 *
 * <pre>{@code
 * FlixelObject3d crate = new FlixelObject3d(0f, 0f, -5f)
 *     .setScale(2f)
 *     .setAngleY(45f)
 *     .setVelocity(0f, 0f, 1f); // Slides toward the camera at 1 meter per second.
 * }</pre>
 *
 * <h2>Rotation</h2>
 * <p>The rotation is stored as a {@link FlixelQuaternion}. You can set it with Euler angles
 * ({@link #setAngles(float, float, float)}, {@link #setAngleY(float)}, and so on), turn the object around one of its
 * own axes with {@link #rotate(float, float, float, float)}, or point it at something with
 * {@link #lookAt(float, float, float)}. Euler angles use the order described in
 * {@link FlixelQuaternion#setFromEuler(float, float, float)}: yaw around y, then pitch around x, then roll around z.
 * Methods that take degrees use the plain name; methods that take radians add a {@code Rad} suffix.
 *
 * <h2>Matrices and dirty flags</h2>
 * <p>The renderer needs each object's transform as a matrix. Rebuilding it every frame for every object would waste
 * time on objects that did not move, so the object keeps two flags. Think of them like a "needs repainting" sticky
 * note: every setter that changes the transform puts the note up, and the matrix is only rebuilt the next time
 * someone asks for it with the note up. Reading values or setting a value to what it already was never puts the
 * note up.
 *
 * <ul>
 *   <li>The <b>local matrix</b> ({@link #getLocalMatrix()}) is built from this object's own position, rotation and
 *       scale.</li>
 *   <li>The <b>world matrix</b> ({@link #getWorldMatrix()}) is the parent's world matrix times the local matrix, or
 *       just the local matrix when there is no parent.</li>
 * </ul>
 *
 * <h2>Parents and children</h2>
 * <p>{@link #addChild(FlixelObject3d)} attaches another object to this one, so it follows this object around like
 * a sword held in a hand: its position, rotation and scale become relative to this object. When this object moves,
 * all of its children (and their children) are marked as needing a new world matrix, without allocating anything.
 *
 * <p>Attaching only links the transforms. It does not add the child to any scene or group, so the child still has
 * to be added to the same 3D scene (or a group in it) to be updated and drawn.
 *
 * <h2>Arcade motion</h2>
 * <p>Like {@link FlixelObject}, each call to {@link #update(float)} applies velocity, acceleration, drag and a
 * maximum speed on each axis, in meters per second. Angular velocity works the same way in degrees per second, and
 * is added to the Euler angles each frame. There is no world gravity: give an object a downward acceleration, such
 * as {@code setAcceleration(0f, -9.81f, 0f)}, to make it fall.
 *
 * <h2>Hitbox</h2>
 * <p>Like the width and height of a 2D object, every 3D object has a hitbox: a box with a width (x), a height (y)
 * and a depth (z), centered on the object's position plus an offset (see
 * {@link #setHitbox(float, float, float, float, float, float)}). Overlap and collide checks and raycasts use it. A new object has an empty hitbox (all sizes 0),
 * so it never overlaps anything; a {@link FlixelModel} sizes its hitbox to its mesh when the mesh is set.
 *
 * <p>The hitbox is <b>axis-aligned</b>: its sides always stay parallel to the world's x, y and z axes, and it does
 * not turn or scale when the object does. That keeps arcade physics cheap and predictable, the same way a 2D
 * hitbox ignores the sprite's angle. If the object turns a lot, size the box so it covers every angle, or call
 * {@link FlixelModel#updateHitbox()} again after turning it.
 *
 * <p>The hitbox is placed from the object's own position ({@link #getX()} and friends), so physics is meant for
 * objects without a parent. Attach visual parts to a physics object, not the other way around.
 *
 * <h2>Collisions</h2>
 * <p>Collisions work like the framework's 2D arcade physics. {@link #setImmovable(boolean) Immovable} objects
 * push others but are never pushed, {@link #setElasticity(float) elasticity} makes objects bounce,
 * {@link #setMass(float) mass} decides who wins when two bouncy objects meet, and
 * {@link #setAllowCollisions(int) allowed sides} make, for example, one-way platforms. After a collision,
 * {@link #isTouching(int)} and {@link #justTouched(int)} say which sides touch something, using the flags of
 * {@link FlixelDirectionFlags3d}. {@link FlixelPhysics3d} holds the overlap and collide checks. The touching flags are cleared at the end of every {@link #update(float)}, so check
 * them after colliding and before the next update.
 *
 * <p>This class is not thread safe. Its scratch math objects are shared by every instance, which is fine because the
 * game loop runs on one thread.
 */
public class FlixelObject3d extends FlixelBasic3d {

  /**
   * The maximum velocity value that means "no limit". It matches {@link FlixelObject}, where a maximum velocity of
   * {@code 10000} disables the limit.
   */
  public static final float UNLIMITED_VELOCITY = 10000f;

  /**
   * How deep, in meters, two objects may sink into each other beyond the distance they moved this frame before
   * {@link #separate(FlixelObject3d, FlixelObject3d)} gives up on them. It plays the part of the 2D
   * {@link FlixelObject#SEPARATE_BIAS}, in meters instead of pixels.
   */
  public static final float SEPARATE_BIAS = 0.1f;

  private static final int AXIS_X = 0;
  private static final int AXIS_Y = 1;
  private static final int AXIS_Z = 2;

  private static final FlixelMatrix SCRATCH_MATRIX = new FlixelMatrix();
  private static final FlixelQuaternion SCRATCH_QUATERNION = new FlixelQuaternion();
  private static final FlixelVector3 SCRATCH_VECTOR = new FlixelVector3();

  /** The x position at the start of the last update. */
  protected float lastX;

  /** The y position at the start of the last update. */
  protected float lastY;

  /** The z position at the start of the last update. */
  protected float lastZ;

  /** The velocity on the x axis, in meters per second. */
  protected float velocityX;

  /** The velocity on the y axis, in meters per second. */
  protected float velocityY;

  /** The velocity on the z axis, in meters per second. */
  protected float velocityZ;

  /** The acceleration on the x axis, in meters per second squared. */
  protected float accelerationX;

  /** The acceleration on the y axis, in meters per second squared. */
  protected float accelerationY;

  /** The acceleration on the z axis, in meters per second squared. */
  protected float accelerationZ;

  /** The drag on the x axis, applied only while there is no acceleration on that axis. */
  protected float dragX;

  /** The drag on the y axis, applied only while there is no acceleration on that axis. */
  protected float dragY;

  /** The drag on the z axis, applied only while there is no acceleration on that axis. */
  protected float dragZ;

  /** The largest speed on the x axis. {@link #UNLIMITED_VELOCITY} means no limit. */
  protected float maxVelocityX = UNLIMITED_VELOCITY;

  /** The largest speed on the y axis. {@link #UNLIMITED_VELOCITY} means no limit. */
  protected float maxVelocityY = UNLIMITED_VELOCITY;

  /** The largest speed on the z axis. {@link #UNLIMITED_VELOCITY} means no limit. */
  protected float maxVelocityZ = UNLIMITED_VELOCITY;

  /** The angular velocity around the x axis, in degrees per second. */
  protected float angularVelocityX;

  /** The angular velocity around the y axis, in degrees per second. */
  protected float angularVelocityY;

  /** The angular velocity around the z axis, in degrees per second. */
  protected float angularVelocityZ;

  /** The angular acceleration around the x axis, in degrees per second squared. */
  protected float angularAccelerationX;

  /** The angular acceleration around the y axis, in degrees per second squared. */
  protected float angularAccelerationY;

  /** The angular acceleration around the z axis, in degrees per second squared. */
  protected float angularAccelerationZ;

  /** The angular drag around the x axis, in degrees per second squared. */
  protected float angularDragX;

  /** The angular drag around the y axis, in degrees per second squared. */
  protected float angularDragY;

  /** The angular drag around the z axis, in degrees per second squared. */
  protected float angularDragZ;

  /** The largest angular speed around the x axis. {@link #UNLIMITED_VELOCITY} means no limit. */
  protected float maxAngularVelocityX = UNLIMITED_VELOCITY;

  /** The largest angular speed around the y axis. {@link #UNLIMITED_VELOCITY} means no limit. */
  protected float maxAngularVelocityY = UNLIMITED_VELOCITY;

  /** The largest angular speed around the z axis. {@link #UNLIMITED_VELOCITY} means no limit. */
  protected float maxAngularVelocityZ = UNLIMITED_VELOCITY;

  /**
   * The sides of the hitbox that may collide, as {@link FlixelDirectionFlags3d} flags. {@link FlixelDirectionFlags3d#ANY}
   * (the default) collides on every side, and {@link FlixelDirectionFlags3d#NONE} never collides.
   */
  protected int allowCollisions = FlixelDirectionFlags3d.ANY;

  /** The sides that touched something since the last update, as {@link FlixelDirectionFlags3d} flags. */
  protected int touching = FlixelDirectionFlags3d.NONE;

  /** The value {@link #touching} had during the previous frame. */
  protected int wasTouching = FlixelDirectionFlags3d.NONE;

  /** How bouncy the object is in a collision: {@code 0} (the default) does not bounce, {@code 1} bounces fully. */
  protected float elasticity;

  /** The mass used when two bouncy objects collide. It defaults to {@code 1}. */
  protected float mass = 1f;

  private float x;
  private float y;
  private float z;
  private float scaleX = 1f;
  private float scaleY = 1f;
  private float scaleZ = 1f;
  private float angleX;
  private float angleY;
  private float angleZ;
  private float width;
  private float height;
  private float depth;
  private float offsetX;
  private float offsetY;
  private float offsetZ;
  private final FlixelQuaternion rotation = new FlixelQuaternion();
  private final FlixelMatrix localMatrix = new FlixelMatrix();
  private final FlixelMatrix worldMatrix = new FlixelMatrix();
  @Nullable
  private FlixelObject3d parent;
  @Nullable
  private FlixelArray<FlixelObject3d> children;

  /** When {@code true}, {@link #updateMotion(float)} runs on each update. */
  protected boolean moves = true;

  /** When {@code true}, collisions never move this object, but it still pushes others away. */
  protected boolean immovable;

  private boolean localDirty = true;
  private boolean worldDirty = true;
  private boolean worldMirrored;
  private boolean anglesStale;
  private boolean castShadows = true;
  private boolean receiveShadows = true;

  /** Creates an object at the origin with no rotation and a scale of 1. */
  public FlixelObject3d() {
    this(0f, 0f, 0f);
  }

  /**
   * Creates an object at the given position with no rotation and a scale of 1.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   */
  public FlixelObject3d(float x, float y, float z) {
    this.x = x;
    this.y = y;
    this.z = z;
    this.lastX = x;
    this.lastY = y;
    this.lastZ = z;
  }

  /**
   * Remembers the current position as the last position, applies arcade motion if {@link #getMoves()} is
   * {@code true}, then moves the touching flags to {@link #getWasTouching()} and clears them, like
   * {@link FlixelObject#update(float)}.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  @Override
  public void update(float elapsed) {
    lastX = x;
    lastY = y;
    lastZ = z;
    if (moves) {
      updateMotion(elapsed);
    }
    wasTouching = touching;
    touching = FlixelDirectionFlags3d.NONE;
  }

  /**
   * Applies velocity, acceleration, drag and the speed limits to the position and the Euler angles, using the
   * same velocity-verlet style integration as {@link FlixelObject#updateMotion(float)}.
   *
   * <p>The transform is only marked as changed when the position or the angles actually move.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  public void updateMotion(float elapsed) {
    float delta = 0.5f
        * (computeVelocity(angularVelocityX, angularAccelerationX, angularDragX, maxAngularVelocityX, elapsed)
            - angularVelocityX);
    angularVelocityX += delta;
    float dax = angularVelocityX * elapsed;
    angularVelocityX += delta;

    delta = 0.5f
        * (computeVelocity(angularVelocityY, angularAccelerationY, angularDragY, maxAngularVelocityY, elapsed)
            - angularVelocityY);
    angularVelocityY += delta;
    float day = angularVelocityY * elapsed;
    angularVelocityY += delta;

    delta = 0.5f
        * (computeVelocity(angularVelocityZ, angularAccelerationZ, angularDragZ, maxAngularVelocityZ, elapsed)
            - angularVelocityZ);
    angularVelocityZ += delta;
    float daz = angularVelocityZ * elapsed;
    angularVelocityZ += delta;

    if (dax != 0f || day != 0f || daz != 0f) {
      syncAngles();
      setAngles(angleX + dax, angleY + day, angleZ + daz);
    }

    delta = 0.5f * (computeVelocity(velocityX, accelerationX, dragX, maxVelocityX, elapsed) - velocityX);
    velocityX += delta;
    float dx = velocityX * elapsed;
    velocityX += delta;

    delta = 0.5f * (computeVelocity(velocityY, accelerationY, dragY, maxVelocityY, elapsed) - velocityY);
    velocityY += delta;
    float dy = velocityY * elapsed;
    velocityY += delta;

    delta = 0.5f * (computeVelocity(velocityZ, accelerationZ, dragZ, maxVelocityZ, elapsed) - velocityZ);
    velocityZ += delta;
    float dz = velocityZ * elapsed;
    velocityZ += delta;

    translate(dx, dy, dz);
  }

  /**
   * Computes a new velocity on one axis after acceleration, drag and the speed limit.
   *
   * <p>Acceleration is added when it is not zero. Otherwise drag slows the velocity toward zero without passing
   * it. Finally, the velocity is clamped to {@code [-max, max]}, unless {@code max} is
   * {@link #UNLIMITED_VELOCITY}.
   *
   * @param velocity The current velocity.
   * @param acceleration The acceleration to apply.
   * @param drag The drag to apply when the acceleration is zero.
   * @param max The largest allowed speed.
   * @param elapsed Seconds elapsed since the last frame.
   * @return The new velocity.
   */
  public float computeVelocity(float velocity, float acceleration, float drag, float max, float elapsed) {
    if (acceleration != 0f) {
      velocity += acceleration * elapsed;
    } else if (drag != 0f) {
      float dragDelta = drag * elapsed;
      if (velocity - dragDelta > 0f) {
        velocity -= dragDelta;
      } else if (velocity + dragDelta < 0f) {
        velocity += dragDelta;
      } else {
        velocity = 0f;
      }
    }
    if (velocity != 0f && max != UNLIMITED_VELOCITY) {
      if (velocity > max) {
        velocity = max;
      } else if (velocity < -max) {
        velocity = -max;
      }
    }
    return velocity;
  }

  /**
   * Cleans up this object for good: resets its transform and motion, detaches it from its parent, and detaches all
   * of its children (which keep existing on their own).
   */
  @Override
  public void destroy() {
    super.destroy();
    if (parent != null) {
      parent.removeChild(this);
    }
    if (children != null) {
      FlixelObject3d[] items = children.getItems();
      for (int i = 0, n = children.getSize(); i < n; i++) {
        FlixelObject3d child = items[i];
        child.parent = null;
        child.markWorldDirty();
      }
      children.clear();
    }
    x = y = z = 0f;
    lastX = lastY = lastZ = 0f;
    scaleX = scaleY = scaleZ = 1f;
    angleX = angleY = angleZ = 0f;
    anglesStale = false;
    rotation.idt();
    velocityX = velocityY = velocityZ = 0f;
    accelerationX = accelerationY = accelerationZ = 0f;
    dragX = dragY = dragZ = 0f;
    maxVelocityX = maxVelocityY = maxVelocityZ = UNLIMITED_VELOCITY;
    angularVelocityX = angularVelocityY = angularVelocityZ = 0f;
    angularAccelerationX = angularAccelerationY = angularAccelerationZ = 0f;
    angularDragX = angularDragY = angularDragZ = 0f;
    maxAngularVelocityX = maxAngularVelocityY = maxAngularVelocityZ = UNLIMITED_VELOCITY;
    moves = true;
    width = height = depth = 0f;
    offsetX = offsetY = offsetZ = 0f;
    allowCollisions = FlixelDirectionFlags3d.ANY;
    touching = wasTouching = FlixelDirectionFlags3d.NONE;
    immovable = false;
    elasticity = 0f;
    mass = 1f;
    markLocalDirty();
  }

  /**
   * Sets the size of the hitbox, centered on the object's position.
   *
   * @param width The size on the x axis, in meters.
   * @param height The size on the y axis, in meters.
   * @param depth The size on the z axis, in meters.
   * @return This object, for chaining.
   * @see #setHitbox(float, float, float, float, float, float)
   */
  public @NotNull FlixelObject3d setHitbox(float width, float height, float depth) {
    return setHitbox(width, height, depth, 0f, 0f, 0f);
  }

  /**
   * Sets the size of the hitbox and how far its center is from the object's position.
   *
   * <p>The offset is useful when the object's position is not the middle of its shape, for example a character
   * model whose origin is at its feet: {@code setHitbox(0.6f, 1.8f, 0.6f, 0f, 0.9f, 0f)} puts a 1.8 meter tall box
   * on top of the feet. The box stays axis-aligned whatever the object's rotation (see the class description).
   *
   * @param width The size on the x axis, in meters.
   * @param height The size on the y axis, in meters.
   * @param depth The size on the z axis, in meters.
   * @param offsetX How far the center of the box is from the position on the x axis, in meters.
   * @param offsetY How far the center of the box is from the position on the y axis, in meters.
   * @param offsetZ How far the center of the box is from the position on the z axis, in meters.
   * @return This object, for chaining.
   * @throws IllegalArgumentException If a size is negative or not a number.
   */
  public @NotNull FlixelObject3d setHitbox(
      float width, float height, float depth, float offsetX, float offsetY, float offsetZ) {
    if (!(width >= 0f && height >= 0f && depth >= 0f)) {
      throw new IllegalArgumentException(
          "A hitbox cannot have a negative size: " + width + " x " + height + " x " + depth + ".");
    }
    this.width = width;
    this.height = height;
    this.depth = depth;
    this.offsetX = offsetX;
    this.offsetY = offsetY;
    this.offsetZ = offsetZ;
    return this;
  }

  /**
   * Writes the hitbox, in world space, into {@code out}.
   *
   * @param out The box that receives the hitbox.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelBox3 getHitbox(@NotNull FlixelBox3 out) {
    float cx = x + offsetX;
    float cy = y + offsetY;
    float cz = z + offsetZ;
    float hx = width * 0.5f;
    float hy = height * 0.5f;
    float hz = depth * 0.5f;
    return out.set(cx - hx, cy - hy, cz - hz, cx + hx, cy + hy, cz + hz);
  }

  /**
   * Returns whether the hitbox has no size at all, which keeps the object out of overlap checks and raycasts.
   *
   * @return {@code true} when the width, the height and the depth are all 0.
   */
  public boolean isHitboxEmpty() {
    return width == 0f && height == 0f && depth == 0f;
  }

  /**
   * Checks whether this object's hitbox overlaps another object's hitbox.
   *
   * <p>Boxes that only touch (share a side) do not overlap, like in 2D. Objects that do not exist, and objects with
   * an empty hitbox, never overlap.
   *
   * @param other The other object, or {@code null}.
   * @return {@code true} if both objects exist and their hitboxes overlap.
   */
  public boolean overlaps(@Nullable FlixelObject3d other) {
    if (other == null || !exists || !other.exists || isHitboxEmpty() || other.isHitboxEmpty()) {
      return false;
    }
    return Math.abs(x + offsetX - other.x - other.offsetX) * 2f < width + other.width
        && Math.abs(y + offsetY - other.y - other.offsetY) * 2f < height + other.height
        && Math.abs(z + offsetZ - other.z - other.offsetZ) * 2f < depth + other.depth;
  }

  /**
   * Checks whether a point is inside this object's hitbox, its sides included.
   *
   * @param pointX The x of the point, in world space.
   * @param pointY The y of the point, in world space.
   * @param pointZ The z of the point, in world space.
   * @return {@code true} if the point is inside the hitbox or on its surface.
   */
  public boolean overlapsPoint(float pointX, float pointY, float pointZ) {
    return Math.abs(pointX - x - offsetX) * 2f <= width
        && Math.abs(pointY - y - offsetY) * 2f <= height
        && Math.abs(pointZ - z - offsetZ) * 2f <= depth;
  }

  /**
   * Returns whether this object touched something on any of the given sides since the last update.
   *
   * <p>The flags are set by {@link FlixelPhysics3d#collide(IFlixelBasic3d, IFlixelBasic3d)} and cleared at the end
   * of every {@link #update(float)}.
   *
   * @param direction One or more {@link FlixelDirectionFlags3d} flags combined with {@code |}.
   * @return {@code true} when any of those sides is touching something.
   */
  public boolean isTouching(int direction) {
    return (touching & direction) != 0;
  }

  /**
   * Returns whether this object started touching something on any of the given sides this frame, for example the
   * moment it lands: {@code justTouched(FlixelDirectionFlags3d.FLOOR)}.
   *
   * @param direction One or more {@link FlixelDirectionFlags3d} flags combined with {@code |}.
   * @return {@code true} when one of those sides touches something now but touched nothing in the previous frame.
   */
  public boolean justTouched(int direction) {
    return (touching & direction) != 0 && (wasTouching & direction) == 0;
  }

  /**
   * Pushes two overlapping objects apart and changes their velocities, like {@link FlixelObject#separate}: first on
   * the x axis, then on the y axis, then on the z axis.
   *
   * <p>Each axis is handled on its own, the way the 2D framework handles x and y. On one axis, the objects only count
   * as hitting each other when they overlap after moving on that axis while still standing where they were at the
   * start of the frame on the other two axes. So an object only collides on the axes it actually moved along, which
   * in practice is the side it came in from, the side with the smallest overlap. A ball that falls onto a floor
   * while rolling sideways is pushed up, not sideways. The order x, y, z only matters for objects that came in
   * diagonally, past an edge.
   *
   * <p>On each axis where they hit:
   *
   * <ul>
   *   <li>Two {@link #isImmovable() immovable} objects are left alone.</li>
   *   <li>An object hitting an immovable one is pushed out, and its velocity on that axis becomes the immovable
   *       object's velocity minus its own times its {@link #getElasticity() elasticity}: a ball with an elasticity of
   *       {@code 0.5} that falls on the floor at 4 meters per second bounces up at 2.</li>
   *   <li>Two movable objects are each pushed half of the way. Without elasticity they leave with the average of
   *       their velocities, like two lumps of clay. With elasticity (the average of the two), they bounce like
   *       billiard balls with their {@link #getMass() masses}, and the speed they keep is scaled by it.</li>
   * </ul>
   *
   * <p>The sides that hit are added to both objects' touching flags, for example {@link FlixelDirectionFlags3d#DOWN}
   * on a ball landing on a floor and {@link FlixelDirectionFlags3d#UP} on the floor. A side that is not in an object's
   * {@link #getAllowCollisions() allowed sides} does not collide. Objects that sank deeper than they moved this
   * frame plus {@link #SEPARATE_BIAS} are not separated on that axis, which avoids teleporting objects that were
   * placed inside each other.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @return {@code true} if the objects were separated on at least one axis.
   */
  public static boolean separate(@NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2) {
    boolean separatedX = separateX(object1, object2);
    boolean separatedY = separateY(object1, object2);
    boolean separatedZ = separateZ(object1, object2);
    return separatedX || separatedY || separatedZ;
  }

  /**
   * Separates two objects on the x axis only. See {@link #separate(FlixelObject3d, FlixelObject3d)}.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @return {@code true} if the objects hit each other on the x axis and were separated.
   */
  public static boolean separateX(@NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2) {
    return separateAxis(object1, object2, AXIS_X);
  }

  /**
   * Separates two objects on the y axis only. See {@link #separate(FlixelObject3d, FlixelObject3d)}.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @return {@code true} if the objects hit each other on the y axis and were separated.
   */
  public static boolean separateY(@NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2) {
    return separateAxis(object1, object2, AXIS_Y);
  }

  /**
   * Separates two objects on the z axis only. See {@link #separate(FlixelObject3d, FlixelObject3d)}.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @return {@code true} if the objects hit each other on the z axis and were separated.
   */
  public static boolean separateZ(@NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2) {
    return separateAxis(object1, object2, AXIS_Z);
  }

  /**
   * Works out how deep two objects hit each other on the x axis this frame, and adds the sides that hit to their
   * touching flags. See {@link #separate(FlixelObject3d, FlixelObject3d)} for when two objects hit.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @param checkMaxOverlap Whether to ignore overlaps deeper than the distance both moved plus
   *     {@link #SEPARATE_BIAS}.
   * @return The overlap in meters: positive when {@code object1} moved into {@code object2} toward {@code +x},
   *     negative toward {@code -x}, and {@code 0} when they did not hit or a side that hit may not collide.
   */
  public static float computeOverlapX(
      @NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2, boolean checkMaxOverlap) {
    return computeOverlap(object1, object2, AXIS_X, checkMaxOverlap);
  }

  /**
   * Works out how deep two objects hit each other on the y axis this frame, and adds the sides that hit to their
   * touching flags. See {@link #computeOverlapX(FlixelObject3d, FlixelObject3d, boolean)}.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @param checkMaxOverlap Whether to ignore overlaps deeper than the distance both moved plus
   *     {@link #SEPARATE_BIAS}.
   * @return The overlap in meters: positive when {@code object1} moved into {@code object2} toward {@code +y} (up),
   *     negative toward {@code -y}, and {@code 0} when they did not hit or a side that hit may not collide.
   */
  public static float computeOverlapY(
      @NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2, boolean checkMaxOverlap) {
    return computeOverlap(object1, object2, AXIS_Y, checkMaxOverlap);
  }

  /**
   * Works out how deep two objects hit each other on the z axis this frame, and adds the sides that hit to their
   * touching flags. See {@link #computeOverlapX(FlixelObject3d, FlixelObject3d, boolean)}.
   *
   * @param object1 The first object.
   * @param object2 The second object.
   * @param checkMaxOverlap Whether to ignore overlaps deeper than the distance both moved plus
   *     {@link #SEPARATE_BIAS}.
   * @return The overlap in meters: positive when {@code object1} moved into {@code object2} toward {@code +z},
   *     negative toward {@code -z}, and {@code 0} when they did not hit or a side that hit may not collide.
   */
  public static float computeOverlapZ(
      @NotNull FlixelObject3d object1, @NotNull FlixelObject3d object2, boolean checkMaxOverlap) {
    return computeOverlap(object1, object2, AXIS_Z, checkMaxOverlap);
  }

  private static boolean separateAxis(FlixelObject3d object1, FlixelObject3d object2, int axis) {
    boolean immovable1 = object1.immovable;
    boolean immovable2 = object2.immovable;
    if (immovable1 && immovable2) {
      return false;
    }
    float overlap = computeOverlap(object1, object2, axis, true);
    if (overlap == 0f) {
      return false;
    }
    float v1 = object1.velocityOn(axis);
    float v2 = object2.velocityOn(axis);
    if (!immovable1 && !immovable2) {
      overlap *= 0.5f;
      object1.moveOn(axis, -overlap);
      object2.moveOn(axis, overlap);
      float averageElasticity = (object1.elasticity + object2.elasticity) * 0.5f;
      if (averageElasticity > 0f) {
        float m1 = object1.mass;
        float m2 = object2.mass;
        float total = m1 + m2;
        object1.setVelocityOn(axis, ((m1 - m2) * v1 + 2f * m2 * v2) / total * averageElasticity);
        object2.setVelocityOn(axis, ((m2 - m1) * v2 + 2f * m1 * v1) / total * averageElasticity);
      } else {
        float average = (v1 + v2) * 0.5f;
        object1.setVelocityOn(axis, average);
        object2.setVelocityOn(axis, average);
      }
    } else if (immovable1) {
      object2.moveOn(axis, overlap);
      object2.setVelocityOn(axis, v1 - v2 * object2.elasticity);
    } else {
      object1.moveOn(axis, -overlap);
      object1.setVelocityOn(axis, v2 - v1 * object1.elasticity);
    }
    return true;
  }

  private static float computeOverlap(FlixelObject3d object1, FlixelObject3d object2, int axis, boolean checkMax) {
    float delta1 = object1.positionOn(axis) - object1.lastOn(axis);
    float delta2 = object2.positionOn(axis) - object2.lastOn(axis);
    if (delta1 == delta2) {
      return 0f;
    }
    // The boxes are swept along this axis over the frame's movement, and stand where they started on the others.
    for (int k = AXIS_X; k <= AXIS_Z; k++) {
      float min1 = object1.boxMinOn(k, k == axis ? object1.positionOn(k) : object1.lastOn(k));
      float max1 = min1 + object1.sizeOn(k);
      float min2 = object2.boxMinOn(k, k == axis ? object2.positionOn(k) : object2.lastOn(k));
      float max2 = min2 + object2.sizeOn(k);
      if (k == axis) {
        min1 -= Math.max(delta1, 0f);
        max1 -= Math.min(delta1, 0f);
        min2 -= Math.max(delta2, 0f);
        max2 -= Math.min(delta2, 0f);
      }
      if (max1 <= min2 || min1 >= max2) {
        return 0f;
      }
    }
    float maxOverlap = Math.abs(delta1) + Math.abs(delta2) + SEPARATE_BIAS;
    float min1 = object1.boxMinOn(axis, object1.positionOn(axis));
    float min2 = object2.boxMinOn(axis, object2.positionOn(axis));
    int positive = positiveSide(axis);
    int negative = negativeSide(axis);
    float overlap;
    if (delta1 > delta2) {
      overlap = min1 + object1.sizeOn(axis) - min2;
      if (checkMax && overlap > maxOverlap) {
        return 0f;
      }
      if ((object1.allowCollisions & positive) == 0 || (object2.allowCollisions & negative) == 0) {
        return 0f;
      }
      object1.touching |= positive;
      object2.touching |= negative;
    } else {
      overlap = min1 - min2 - object2.sizeOn(axis);
      if (checkMax && -overlap > maxOverlap) {
        return 0f;
      }
      if ((object1.allowCollisions & negative) == 0 || (object2.allowCollisions & positive) == 0) {
        return 0f;
      }
      object1.touching |= negative;
      object2.touching |= positive;
    }
    return overlap;
  }

  private static int positiveSide(int axis) {
    return axis == AXIS_X ? FlixelDirectionFlags3d.RIGHT
        : axis == AXIS_Y ? FlixelDirectionFlags3d.UP : FlixelDirectionFlags3d.FRONT;
  }

  private static int negativeSide(int axis) {
    return axis == AXIS_X ? FlixelDirectionFlags3d.LEFT
        : axis == AXIS_Y ? FlixelDirectionFlags3d.DOWN : FlixelDirectionFlags3d.BACK;
  }

  private float positionOn(int axis) {
    return axis == AXIS_X ? x : axis == AXIS_Y ? y : z;
  }

  private float lastOn(int axis) {
    return axis == AXIS_X ? lastX : axis == AXIS_Y ? lastY : lastZ;
  }

  private float sizeOn(int axis) {
    return axis == AXIS_X ? width : axis == AXIS_Y ? height : depth;
  }

  // The smallest coordinate of the hitbox on one axis, with the object's position on that axis at the given value.
  private float boxMinOn(int axis, float position) {
    return axis == AXIS_X ? position + offsetX - width * 0.5f
        : axis == AXIS_Y ? position + offsetY - height * 0.5f : position + offsetZ - depth * 0.5f;
  }

  private float velocityOn(int axis) {
    return axis == AXIS_X ? velocityX : axis == AXIS_Y ? velocityY : velocityZ;
  }

  private void setVelocityOn(int axis, float velocity) {
    if (axis == AXIS_X) {
      velocityX = velocity;
    } else if (axis == AXIS_Y) {
      velocityY = velocity;
    } else {
      velocityZ = velocity;
    }
  }

  private void moveOn(int axis, float amount) {
    if (axis == AXIS_X) {
      setPosition(x + amount, y, z);
    } else if (axis == AXIS_Y) {
      setPosition(x, y + amount, z);
    } else {
      setPosition(x, y, z + amount);
    }
  }

  /**
   * Returns whether any side of the hitbox may collide.
   *
   * @return {@code true} unless the allowed sides are {@link FlixelDirectionFlags3d#NONE}.
   */
  public boolean isSolid() {
    return allowCollisions != FlixelDirectionFlags3d.NONE;
  }

  /**
   * Lets every side collide, or none.
   *
   * @param solid {@code true} for {@link FlixelDirectionFlags3d#ANY}, {@code false} for
   *     {@link FlixelDirectionFlags3d#NONE}.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setSolid(boolean solid) {
    allowCollisions = solid ? FlixelDirectionFlags3d.ANY : FlixelDirectionFlags3d.NONE;
    return this;
  }

  /**
   * Sets the position.
   *
   * @param x The new x position, in meters.
   * @param y The new y position, in meters.
   * @param z The new z position, in meters.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setPosition(float x, float y, float z) {
    if (this.x == x && this.y == y && this.z == z) {
      return this;
    }
    this.x = x;
    this.y = y;
    this.z = z;
    markLocalDirty();
    return this;
  }

  /**
   * Sets the x position, keeping y and z.
   *
   * @param x The new x position, in meters.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setX(float x) {
    return setPosition(x, y, z);
  }

  /**
   * Sets the y position, keeping x and z.
   *
   * @param y The new y position, in meters.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setY(float y) {
    return setPosition(x, y, z);
  }

  /**
   * Sets the z position, keeping x and y.
   *
   * @param z The new z position, in meters.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setZ(float z) {
    return setPosition(x, y, z);
  }

  /**
   * Moves the object by the given amounts, along the axes of its parent's space (or the world's, without a
   * parent).
   *
   * @param dx The amount to move on the x axis, in meters.
   * @param dy The amount to move on the y axis, in meters.
   * @param dz The amount to move on the z axis, in meters.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d translate(float dx, float dy, float dz) {
    return setPosition(x + dx, y + dy, z + dz);
  }

  /**
   * Sets the same scale on all three axes.
   *
   * @param scale The new scale. {@code 1} is the original size.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setScale(float scale) {
    return setScale(scale, scale, scale);
  }

  /**
   * Sets the scale on each axis.
   *
   * @param scaleX The new scale on the x axis.
   * @param scaleY The new scale on the y axis.
   * @param scaleZ The new scale on the z axis.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setScale(float scaleX, float scaleY, float scaleZ) {
    if (this.scaleX == scaleX && this.scaleY == scaleY && this.scaleZ == scaleZ) {
      return this;
    }
    this.scaleX = scaleX;
    this.scaleY = scaleY;
    this.scaleZ = scaleZ;
    markLocalDirty();
    return this;
  }

  /**
   * Copies a rotation into this object. The rotation is normalized after copying.
   *
   * @param rotation The new rotation.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setRotation(@NotNull FlixelQuaternion rotation) {
    this.rotation.set(rotation).normalize();
    anglesStale = true;
    markLocalDirty();
    return this;
  }

  /**
   * Copies this object's rotation into {@code out}.
   *
   * <p>The rotation is copied instead of returned so that it cannot be changed behind the object's back, which
   * would leave the matrices stale.
   *
   * @param out The quaternion that receives the rotation.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelQuaternion getRotation(@NotNull FlixelQuaternion out) {
    return out.set(rotation);
  }

  /**
   * Turns the object around one of its own (local) axes by an angle in degrees.
   *
   * <p>For example, {@code rotate(0f, 1f, 0f, 90f)} turns the object a quarter turn to its left around its own up
   * axis, wherever it is currently facing.
   *
   * @param axisX The x component of the axis, in the object's own space.
   * @param axisY The y component of the axis, in the object's own space.
   * @param axisZ The z component of the axis, in the object's own space.
   * @param degrees The angle to turn, in degrees, following the right-hand rule.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d rotate(float axisX, float axisY, float axisZ, float degrees) {
    return rotateRad(axisX, axisY, axisZ, degrees * FlixelMath.DEG_TO_RAD);
  }

  /**
   * Turns the object around one of its own (local) axes by an angle in radians.
   *
   * @param axisX The x component of the axis, in the object's own space.
   * @param axisY The y component of the axis, in the object's own space.
   * @param axisZ The z component of the axis, in the object's own space.
   * @param radians The angle to turn, in radians, following the right-hand rule.
   * @return This object, for chaining.
   * @see #rotate(float, float, float, float)
   */
  public @NotNull FlixelObject3d rotateRad(float axisX, float axisY, float axisZ, float radians) {
    if (radians == 0f) {
      return this;
    }
    rotation.mul(SCRATCH_QUATERNION.setFromAxisRad(axisX, axisY, axisZ, radians)).normalize();
    anglesStale = true;
    markLocalDirty();
    return this;
  }

  /**
   * Sets the rotation from three Euler angles in degrees.
   *
   * @param degreesX The pitch, around the x axis, in degrees.
   * @param degreesY The yaw, around the y axis, in degrees.
   * @param degreesZ The roll, around the z axis, in degrees.
   * @return This object, for chaining.
   * @see FlixelQuaternion#setFromEuler(float, float, float)
   */
  public @NotNull FlixelObject3d setAngles(float degreesX, float degreesY, float degreesZ) {
    if (!anglesStale && angleX == degreesX && angleY == degreesY && angleZ == degreesZ) {
      return this;
    }
    angleX = degreesX;
    angleY = degreesY;
    angleZ = degreesZ;
    anglesStale = false;
    rotation.setFromEuler(degreesX, degreesY, degreesZ);
    markLocalDirty();
    return this;
  }

  /**
   * Sets the rotation from three Euler angles in radians.
   *
   * @param radiansX The pitch, around the x axis, in radians.
   * @param radiansY The yaw, around the y axis, in radians.
   * @param radiansZ The roll, around the z axis, in radians.
   * @return This object, for chaining.
   * @see #setAngles(float, float, float)
   */
  public @NotNull FlixelObject3d setAnglesRad(float radiansX, float radiansY, float radiansZ) {
    return setAngles(
        radiansX * FlixelMath.RAD_TO_DEG, radiansY * FlixelMath.RAD_TO_DEG, radiansZ * FlixelMath.RAD_TO_DEG);
  }

  /**
   * Sets the pitch, the Euler angle around the x axis, in degrees, keeping the other two Euler angles.
   *
   * @param degrees The new pitch, in degrees.
   * @return This object, for chaining.
   * @see #setAngles(float, float, float)
   */
  public @NotNull FlixelObject3d setAngleX(float degrees) {
    syncAngles();
    return setAngles(degrees, angleY, angleZ);
  }

  /**
   * Sets the pitch, the Euler angle around the x axis, in radians, keeping the other two Euler angles.
   *
   * @param radians The new pitch, in radians.
   * @return This object, for chaining.
   * @see #setAngleX(float)
   */
  public @NotNull FlixelObject3d setAngleXRad(float radians) {
    return setAngleX(radians * FlixelMath.RAD_TO_DEG);
  }

  /**
   * Sets the yaw, the Euler angle around the y axis, in degrees, keeping the other two Euler angles.
   *
   * @param degrees The new yaw, in degrees.
   * @return This object, for chaining.
   * @see #setAngles(float, float, float)
   */
  public @NotNull FlixelObject3d setAngleY(float degrees) {
    syncAngles();
    return setAngles(angleX, degrees, angleZ);
  }

  /**
   * Sets the yaw, the Euler angle around the y axis, in radians, keeping the other two Euler angles.
   *
   * @param radians The new yaw, in radians.
   * @return This object, for chaining.
   * @see #setAngleY(float)
   */
  public @NotNull FlixelObject3d setAngleYRad(float radians) {
    return setAngleY(radians * FlixelMath.RAD_TO_DEG);
  }

  /**
   * Sets the roll, the Euler angle around the z axis, in degrees, keeping the other two Euler angles.
   *
   * @param degrees The new roll, in degrees.
   * @return This object, for chaining.
   * @see #setAngles(float, float, float)
   */
  public @NotNull FlixelObject3d setAngleZ(float degrees) {
    syncAngles();
    return setAngles(angleX, angleY, degrees);
  }

  /**
   * Sets the roll, the Euler angle around the z axis, in radians, keeping the other two Euler angles.
   *
   * @param radians The new roll, in radians.
   * @return This object, for chaining.
   * @see #setAngleZ(float)
   */
  public @NotNull FlixelObject3d setAngleZRad(float radians) {
    return setAngleZ(radians * FlixelMath.RAD_TO_DEG);
  }

  /**
   * Returns the pitch, the Euler angle around the x axis, in degrees.
   *
   * <p>If the rotation was last set with {@link #rotate(float, float, float, float)}, {@link #lookAt} or
   * {@link #setRotation(FlixelQuaternion)}, the angles are worked out from the quaternion, so they may differ from
   * the angles you would expect while still describing the same rotation.
   *
   * @return The pitch, in degrees.
   */
  public float getAngleX() {
    syncAngles();
    return angleX;
  }

  /**
   * Returns the pitch, the Euler angle around the x axis, in radians.
   *
   * @return The pitch, in radians.
   * @see #getAngleX()
   */
  public float getAngleXRad() {
    return getAngleX() * FlixelMath.DEG_TO_RAD;
  }

  /**
   * Returns the yaw, the Euler angle around the y axis, in degrees.
   *
   * @return The yaw, in degrees.
   * @see #getAngleX()
   */
  public float getAngleY() {
    syncAngles();
    return angleY;
  }

  /**
   * Returns the yaw, the Euler angle around the y axis, in radians.
   *
   * @return The yaw, in radians.
   * @see #getAngleX()
   */
  public float getAngleYRad() {
    return getAngleY() * FlixelMath.DEG_TO_RAD;
  }

  /**
   * Returns the roll, the Euler angle around the z axis, in degrees.
   *
   * @return The roll, in degrees.
   * @see #getAngleX()
   */
  public float getAngleZ() {
    syncAngles();
    return angleZ;
  }

  /**
   * Returns the roll, the Euler angle around the z axis, in radians.
   *
   * @return The roll, in radians.
   * @see #getAngleX()
   */
  public float getAngleZRad() {
    return getAngleZ() * FlixelMath.DEG_TO_RAD;
  }

  /**
   * Turns the object so that its {@code +z} axis (the side a glTF model faces) points at a point, keeping its up
   * axis as close to the world's {@code +y} as possible.
   *
   * <p>The target is in world space, even when this object has a parent. If the target is exactly at this object's
   * position, nothing changes.
   *
   * @param targetX The x position to look at, in world space.
   * @param targetY The y position to look at, in world space.
   * @param targetZ The z position to look at, in world space.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d lookAt(float targetX, float targetY, float targetZ) {
    FlixelMatrix world = getWorldMatrix();
    float[] w = world.val;
    float dirX = targetX - w[FlixelMatrix.M03];
    float dirY = targetY - w[FlixelMatrix.M13];
    float dirZ = targetZ - w[FlixelMatrix.M23];
    if (dirX == 0f && dirY == 0f && dirZ == 0f) {
      return this;
    }
    float upX = 0f;
    float upY = 1f;
    float upZ = 0f;
    // The rotation is relative to the parent, so bring the world direction and up into the parent's space.
    if (parent != null && FlixelMatrix3d.invert(parent.getWorldMatrix(), SCRATCH_MATRIX)) {
      SCRATCH_VECTOR.set(dirX, dirY, dirZ).transformDirection(SCRATCH_MATRIX);
      dirX = SCRATCH_VECTOR.x;
      dirY = SCRATCH_VECTOR.y;
      dirZ = SCRATCH_VECTOR.z;
      SCRATCH_VECTOR.set(0f, 1f, 0f).transformDirection(SCRATCH_MATRIX);
      upX = SCRATCH_VECTOR.x;
      upY = SCRATCH_VECTOR.y;
      upZ = SCRATCH_VECTOR.z;
    }
    rotation.setLookRotation(dirX, dirY, dirZ, upX, upY, upZ);
    anglesStale = true;
    markLocalDirty();
    return this;
  }

  /**
   * Attaches another object to this one, so its transform becomes relative to this object.
   *
   * <p>If the child already has a parent, it is detached from it first. Attaching only links the transforms; the
   * child still has to be added to a 3D scene or group to be updated and drawn.
   *
   * @param child The object to attach.
   * @return This object, for chaining.
   * @throws IllegalArgumentException If {@code child} is this object or one of its ancestors, which would make a
   *     loop.
   */
  public @NotNull FlixelObject3d addChild(@NotNull FlixelObject3d child) {
    for (FlixelObject3d node = this; node != null; node = node.parent) {
      if (node == child) {
        throw new IllegalArgumentException("An object cannot be attached to itself or to one of its children.");
      }
    }
    if (child.parent == this) {
      return this;
    }
    if (child.parent != null) {
      child.parent.removeChild(child);
    }
    if (children == null) {
      children = new FlixelArray<>(FlixelObject3d[]::new);
    }
    children.add(child);
    child.parent = this;
    child.markWorldDirty();
    return this;
  }

  /**
   * Detaches a child from this object. The child keeps its local position, rotation and scale, which are now
   * relative to the world instead of this object. Does nothing if {@code child} is not attached to this object.
   *
   * @param child The object to detach.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d removeChild(@NotNull FlixelObject3d child) {
    if (child.parent != this || children == null) {
      return this;
    }
    children.removeValue(child, true);
    child.parent = null;
    child.markWorldDirty();
    return this;
  }

  /**
   * Sets the velocity on all three axes.
   *
   * @param velocityX The velocity on the x axis, in meters per second.
   * @param velocityY The velocity on the y axis, in meters per second.
   * @param velocityZ The velocity on the z axis, in meters per second.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setVelocity(float velocityX, float velocityY, float velocityZ) {
    this.velocityX = velocityX;
    this.velocityY = velocityY;
    this.velocityZ = velocityZ;
    return this;
  }

  /**
   * Sets the acceleration on all three axes. For example, {@code setAcceleration(0f, -9.81f, 0f)} is Earth's
   * gravity.
   *
   * @param accelerationX The acceleration on the x axis, in meters per second squared.
   * @param accelerationY The acceleration on the y axis, in meters per second squared.
   * @param accelerationZ The acceleration on the z axis, in meters per second squared.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setAcceleration(float accelerationX, float accelerationY, float accelerationZ) {
    this.accelerationX = accelerationX;
    this.accelerationY = accelerationY;
    this.accelerationZ = accelerationZ;
    return this;
  }

  /**
   * Sets the drag on all three axes. Drag slows an axis down only while that axis has no acceleration.
   *
   * @param dragX The drag on the x axis, in meters per second squared.
   * @param dragY The drag on the y axis, in meters per second squared.
   * @param dragZ The drag on the z axis, in meters per second squared.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setDrag(float dragX, float dragY, float dragZ) {
    this.dragX = dragX;
    this.dragY = dragY;
    this.dragZ = dragZ;
    return this;
  }

  /**
   * Sets the largest speed on each axis. Pass {@link #UNLIMITED_VELOCITY} for no limit.
   *
   * @param maxX The largest speed on the x axis, in meters per second.
   * @param maxY The largest speed on the y axis, in meters per second.
   * @param maxZ The largest speed on the z axis, in meters per second.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setMaxVelocity(float maxX, float maxY, float maxZ) {
    this.maxVelocityX = maxX;
    this.maxVelocityY = maxY;
    this.maxVelocityZ = maxZ;
    return this;
  }

  /**
   * Sets the angular velocity around each axis, in degrees per second.
   *
   * @param degreesX The angular velocity around the x axis (pitch), in degrees per second.
   * @param degreesY The angular velocity around the y axis (yaw), in degrees per second.
   * @param degreesZ The angular velocity around the z axis (roll), in degrees per second.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setAngularVelocity(float degreesX, float degreesY, float degreesZ) {
    this.angularVelocityX = degreesX;
    this.angularVelocityY = degreesY;
    this.angularVelocityZ = degreesZ;
    return this;
  }

  /**
   * Sets the angular velocity around each axis, in radians per second.
   *
   * @param radiansX The angular velocity around the x axis (pitch), in radians per second.
   * @param radiansY The angular velocity around the y axis (yaw), in radians per second.
   * @param radiansZ The angular velocity around the z axis (roll), in radians per second.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setAngularVelocityRad(float radiansX, float radiansY, float radiansZ) {
    return setAngularVelocity(
        radiansX * FlixelMath.RAD_TO_DEG, radiansY * FlixelMath.RAD_TO_DEG, radiansZ * FlixelMath.RAD_TO_DEG);
  }

  /**
   * Sets the angular acceleration around each axis, in degrees per second squared.
   *
   * @param degreesX The angular acceleration around the x axis.
   * @param degreesY The angular acceleration around the y axis.
   * @param degreesZ The angular acceleration around the z axis.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setAngularAcceleration(float degreesX, float degreesY, float degreesZ) {
    this.angularAccelerationX = degreesX;
    this.angularAccelerationY = degreesY;
    this.angularAccelerationZ = degreesZ;
    return this;
  }

  /**
   * Sets the angular drag around each axis, in degrees per second squared. Angular drag slows an axis down only
   * while that axis has no angular acceleration.
   *
   * @param degreesX The angular drag around the x axis.
   * @param degreesY The angular drag around the y axis.
   * @param degreesZ The angular drag around the z axis.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setAngularDrag(float degreesX, float degreesY, float degreesZ) {
    this.angularDragX = degreesX;
    this.angularDragY = degreesY;
    this.angularDragZ = degreesZ;
    return this;
  }

  /**
   * Sets the largest angular speed around each axis, in degrees per second. Pass {@link #UNLIMITED_VELOCITY} for
   * no limit.
   *
   * @param degreesX The largest angular speed around the x axis.
   * @param degreesY The largest angular speed around the y axis.
   * @param degreesZ The largest angular speed around the z axis.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setMaxAngularVelocity(float degreesX, float degreesY, float degreesZ) {
    this.maxAngularVelocityX = degreesX;
    this.maxAngularVelocityY = degreesY;
    this.maxAngularVelocityZ = degreesZ;
    return this;
  }

  /**
   * Writes this object's position in world space into {@code out}, taking all of its parents into account.
   *
   * @param out The vector that receives the position.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getWorldPosition(@NotNull FlixelVector3 out) {
    float[] w = getWorldMatrix().val;
    return out.set(w[FlixelMatrix.M03], w[FlixelMatrix.M13], w[FlixelMatrix.M23]);
  }

  /**
   * Returns the local matrix (position, rotation and scale relative to the parent), rebuilding it first only if
   * the transform changed since the last call.
   *
   * <p>The returned matrix belongs to this object and is reused. Read it, or copy it, but do not change it.
   *
   * @return The local matrix.
   */
  public @NotNull FlixelMatrix getLocalMatrix() {
    if (localDirty) {
      rebuildLocalMatrix(localMatrix);
      localDirty = false;
    }
    return localMatrix;
  }

  /**
   * Returns the world matrix (the parent's world matrix times the local matrix), rebuilding it first only if this
   * object or one of its parents changed since the last call.
   *
   * <p>The returned matrix belongs to this object and is reused. Read it, or copy it, but do not change it.
   *
   * @return The world matrix.
   */
  public @NotNull FlixelMatrix getWorldMatrix() {
    if (worldDirty) {
      rebuildWorldMatrix(worldMatrix);
      // Measured here, once per rebuild, so drawing never has to work it out again.
      worldMirrored = FlixelMatrix3d.determinant(worldMatrix) < 0f;
      worldDirty = false;
    }
    return worldMatrix;
  }

  /**
   * Returns whether the world matrix mirrors this object, like a reflection: an odd number of negative scales, on
   * this object and its parents together, turn it inside out.
   *
   * <p>The renderer needs to know, because a mirrored mesh's front faces wind the other way around (see
   * {@link FlixelRenderer3d#drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean)}). It is worked out from the
   * sign of the world matrix's determinant only when the world matrix is rebuilt, which this method does first if
   * something changed.
   *
   * @return {@code true} when the world matrix has a negative determinant.
   */
  public boolean isWorldMirrored() {
    getWorldMatrix();
    return worldMirrored;
  }

  /**
   * Rebuilds the local matrix from the position, rotation and scale. Called by {@link #getLocalMatrix()} only when
   * the transform changed.
   *
   * @param out The matrix to write into.
   */
  protected void rebuildLocalMatrix(@NotNull FlixelMatrix out) {
    FlixelMatrix3d.compose(x, y, z, rotation, scaleX, scaleY, scaleZ, out);
  }

  /**
   * Rebuilds the world matrix from the parent's world matrix and the local matrix. Called by
   * {@link #getWorldMatrix()} only when this object or one of its parents changed.
   *
   * @param out The matrix to write into.
   */
  protected void rebuildWorldMatrix(@NotNull FlixelMatrix out) {
    if (parent == null) {
      out.set(getLocalMatrix());
    } else {
      FlixelMatrix3d.mul(parent.getWorldMatrix(), getLocalMatrix(), out);
    }
  }

  /**
   * Marks the local matrix, and with it the world matrices of this object and all of its children, as needing a
   * rebuild. Subclasses that add their own transform state call this when that state changes.
   */
  protected void markLocalDirty() {
    localDirty = true;
    markWorldDirty();
  }

  /**
   * Marks the world matrix of this object and of all of its children as needing a rebuild.
   *
   * <p>When this object is already marked, its children are too (a child's world matrix can only be rebuilt after
   * its parent's), so the walk stops there. This keeps repeated changes in one frame cheap.
   */
  protected void markWorldDirty() {
    if (worldDirty) {
      return;
    }
    worldDirty = true;
    if (children == null) {
      return;
    }
    FlixelObject3d[] items = children.getItems();
    for (int i = 0, n = children.getSize(); i < n; i++) {
      items[i].markWorldDirty();
    }
  }

  private void syncAngles() {
    if (anglesStale) {
      rotation.toEuler(SCRATCH_VECTOR);
      angleX = SCRATCH_VECTOR.x;
      angleY = SCRATCH_VECTOR.y;
      angleZ = SCRATCH_VECTOR.z;
      anglesStale = false;
    }
  }

  public float getX() {
    return x;
  }

  public float getY() {
    return y;
  }

  public float getZ() {
    return z;
  }

  public float getLastX() {
    return lastX;
  }

  public float getLastY() {
    return lastY;
  }

  public float getLastZ() {
    return lastZ;
  }

  public float getScaleX() {
    return scaleX;
  }

  public float getScaleY() {
    return scaleY;
  }

  public float getScaleZ() {
    return scaleZ;
  }

  public float getVelocityX() {
    return velocityX;
  }

  public @NotNull FlixelObject3d setVelocityX(float velocityX) {
    this.velocityX = velocityX;
    return this;
  }

  public float getVelocityY() {
    return velocityY;
  }

  public @NotNull FlixelObject3d setVelocityY(float velocityY) {
    this.velocityY = velocityY;
    return this;
  }

  public float getVelocityZ() {
    return velocityZ;
  }

  public @NotNull FlixelObject3d setVelocityZ(float velocityZ) {
    this.velocityZ = velocityZ;
    return this;
  }

  public float getAccelerationX() {
    return accelerationX;
  }

  public @NotNull FlixelObject3d setAccelerationX(float accelerationX) {
    this.accelerationX = accelerationX;
    return this;
  }

  public float getAccelerationY() {
    return accelerationY;
  }

  public @NotNull FlixelObject3d setAccelerationY(float accelerationY) {
    this.accelerationY = accelerationY;
    return this;
  }

  public float getAccelerationZ() {
    return accelerationZ;
  }

  public @NotNull FlixelObject3d setAccelerationZ(float accelerationZ) {
    this.accelerationZ = accelerationZ;
    return this;
  }

  public float getDragX() {
    return dragX;
  }

  public float getDragY() {
    return dragY;
  }

  public float getDragZ() {
    return dragZ;
  }

  public float getMaxVelocityX() {
    return maxVelocityX;
  }

  public float getMaxVelocityY() {
    return maxVelocityY;
  }

  public float getMaxVelocityZ() {
    return maxVelocityZ;
  }

  public float getAngularVelocityX() {
    return angularVelocityX;
  }

  public float getAngularVelocityY() {
    return angularVelocityY;
  }

  public float getAngularVelocityZ() {
    return angularVelocityZ;
  }

  public float getAngularAccelerationX() {
    return angularAccelerationX;
  }

  public float getAngularAccelerationY() {
    return angularAccelerationY;
  }

  public float getAngularAccelerationZ() {
    return angularAccelerationZ;
  }

  public float getAngularDragX() {
    return angularDragX;
  }

  public float getAngularDragY() {
    return angularDragY;
  }

  public float getAngularDragZ() {
    return angularDragZ;
  }

  public float getMaxAngularVelocityX() {
    return maxAngularVelocityX;
  }

  public float getMaxAngularVelocityY() {
    return maxAngularVelocityY;
  }

  public float getMaxAngularVelocityZ() {
    return maxAngularVelocityZ;
  }

  public boolean getMoves() {
    return moves;
  }

  public @NotNull FlixelObject3d setMoves(boolean moves) {
    this.moves = moves;
    return this;
  }

  public float getWidth() {
    return width;
  }

  public float getHeight() {
    return height;
  }

  public float getDepth() {
    return depth;
  }

  public float getHitboxOffsetX() {
    return offsetX;
  }

  public float getHitboxOffsetY() {
    return offsetY;
  }

  public float getHitboxOffsetZ() {
    return offsetZ;
  }

  public boolean isImmovable() {
    return immovable;
  }

  public @NotNull FlixelObject3d setImmovable(boolean immovable) {
    this.immovable = immovable;
    return this;
  }

  public float getElasticity() {
    return elasticity;
  }

  /**
   * Sets how bouncy the object is when a collision stops it.
   *
   * @param elasticity {@code 0} for no bounce, {@code 1} to bounce back at full speed. Values in between keep part
   *     of the speed.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setElasticity(float elasticity) {
    this.elasticity = elasticity;
    return this;
  }

  public float getMass() {
    return mass;
  }

  /**
   * Sets the mass used when two bouncy objects collide. A heavy ball barely slows down when it hits a light one.
   * Mass only matters when both objects can move and at least one of them has some elasticity.
   *
   * @param mass The mass, greater than zero.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setMass(float mass) {
    this.mass = mass;
    return this;
  }

  public int getAllowCollisions() {
    return allowCollisions;
  }

  /**
   * Sets the sides of the hitbox that may collide.
   *
   * @param allowCollisions {@link FlixelDirectionFlags3d} flags combined with {@code |}, such as
   *     {@link FlixelDirectionFlags3d#UP} for a one-way platform that only stops things landing on it.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setAllowCollisions(int allowCollisions) {
    this.allowCollisions = allowCollisions;
    return this;
  }

  public int getTouching() {
    return touching;
  }

  public int getWasTouching() {
    return wasTouching;
  }

  /**
   * Returns whether this object casts shadows when a light of its scene casts shadows.
   *
   * @return {@code true} (the default) when the object is drawn into the shadow map.
   */
  public boolean isCastShadows() {
    return castShadows;
  }

  /**
   * Sets whether this object casts shadows when a light of its scene casts shadows
   * ({@link FlixelLight#setCastShadows(boolean)}). Turn it off for objects that should never darken others, such as
   * a glowing effect, or to save drawing time on small objects whose shadows nobody would notice.
   *
   * @param castShadows {@code false} to keep the object out of the shadow map.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setCastShadows(boolean castShadows) {
    this.castShadows = castShadows;
    return this;
  }

  /**
   * Returns whether shadows fall on this object.
   *
   * @return {@code true} (the default) when the object's lit, toon or physically based materials are shadowed.
   */
  public boolean isReceiveShadows() {
    return receiveShadows;
  }

  /**
   * Sets whether shadows fall on this object. When it is off, the object's surfaces get the shadow-casting light's
   * full light even where something blocks it, which suits objects that sit on top of everything, such as a
   * pickup marker.
   *
   * @param receiveShadows {@code false} to keep shadows off the object.
   * @return This object, for chaining.
   */
  public @NotNull FlixelObject3d setReceiveShadows(boolean receiveShadows) {
    this.receiveShadows = receiveShadows;
    return this;
  }

  public @Nullable FlixelObject3d getParent() {
    return parent;
  }

  /**
   * Returns the objects attached to this one, or {@code null} if none was ever attached.
   *
   * <p>The array belongs to this object. Read it, but use {@link #addChild(FlixelObject3d)} and
   * {@link #removeChild(FlixelObject3d)} to change it.
   *
   * @return The attached children, or {@code null}.
   */
  public @Nullable FlixelArray<FlixelObject3d> getChildren() {
    return children;
  }

  /**
   * Returns whether the local matrix will be rebuilt the next time it is read.
   *
   * @return {@code true} if the transform changed since the local matrix was last built.
   */
  public boolean isLocalDirty() {
    return localDirty;
  }

  /**
   * Returns whether the world matrix will be rebuilt the next time it is read.
   *
   * @return {@code true} if this object or one of its parents changed since the world matrix was last built.
   */
  public boolean isWorldDirty() {
    return worldDirty;
  }
}
