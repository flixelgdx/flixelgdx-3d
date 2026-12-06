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

import org.flixelgdx.Flixel;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.FlixelGroup3d;
import org.flixelgdx.g3d.FlixelModel;
import org.flixelgdx.g3d.FlixelObject3d;
import org.flixelgdx.g3d.FlixelScene3d;
import org.flixelgdx.g3d.IFlixelBasic3d;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.group.FlixelBasicGroupable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * The arcade physics checks of FlixelGDX 3D: overlap and collide, the 3D twins of {@link Flixel#overlap} and
 * {@link Flixel#collide}.
 *
 * <p>Both take two "object or group" arguments. Each one may be a single {@link FlixelObject3d} or a
 * {@link FlixelGroup3d} (groups inside groups included), so the same call checks a player against a wall, a player
 * against a group of coins, or a group of bullets against a group of enemies. To check everything in a scene, pass
 * {@link FlixelScene3d#getMembers()}. Passing the same group twice checks its members against each other, each pair
 * once.
 *
 * <ul>
 *   <li>{@link #overlap(IFlixelBasic3d, IFlixelBasic3d, BiConsumer, BiPredicate)} only reports which hitboxes
 *       overlap, like a referee who blows the whistle but does not touch the players.</li>
 *   <li>{@link #collide(IFlixelBasic3d, IFlixelBasic3d, BiConsumer)} also pushes overlapping objects apart with
 *       {@link FlixelObject3d#separate(FlixelObject3d, FlixelObject3d)}, so they stop, slide and bounce.</li>
 * </ul>
 *
 * <pre>{@code
 * private final BiConsumer<FlixelObject3d, FlixelObject3d> onPickUp = (player, coin) -> coin.kill();
 *
 * @Override
 * public void update(float elapsed) {
 *   super.update(elapsed);                        // Moves everything first.
 *   FlixelPhysics3d.collide(player, level);       // Then stops the player at walls and floors.
 *   FlixelPhysics3d.overlap(player, coins, onPickUp, null);
 *   if (player.justTouched(FlixelDirectionFlags3d.FLOOR)) {
 *     // Play a landing sound.
 *   }
 * }
 * }</pre>
 *
 * <p>Call them after the objects moved (after {@code super.update(elapsed)} in a state), because separation looks at
 * how far each object moved since its last update. Objects that do not exist, and objects with an empty hitbox, are
 * skipped. Store callbacks in fields, as above: a lambda written inside {@code update(...)} that captures something
 * creates a new object every frame. Nothing else is allocated once the internal lists have grown to fit the game's
 * largest groups. A callback may safely call {@code overlap(...)} or {@code collide(...)} again.
 *
 * <p>There is no world gravity, like in 2D: give falling objects an acceleration, such as
 * {@code setAcceleration(0f, -9.81f, 0f)}.
 *
 * <p>{@link #raycast(IFlixelBasic3d, FlixelRay, float, Predicate, boolean, FlixelRaycastHit)} finds the nearest
 * object a ray hits in an object or group. {@link FlixelScene3d} uses it for its own raycasts, including picking
 * with the mouse.
 */
public final class FlixelPhysics3d {

  private static final BiPredicate<FlixelObject3d, FlixelObject3d> SEPARATE = FlixelObject3d::separate;
  private static final FlixelBox3 SCRATCH_BOX = new FlixelBox3();
  private static final FlixelVector3 SCRATCH_NORMAL = new FlixelVector3();

  private FlixelPhysics3d() {}

  /**
   * Checks whether any object of one side overlaps any object of the other side, without callbacks.
   *
   * @param objectOrGroup1 The first object or group, or {@code null}.
   * @param objectOrGroup2 The second object or group, or {@code null}.
   * @return {@code true} if any pair overlapped. Always {@code false} when an argument is {@code null}.
   * @see #overlap(IFlixelBasic3d, IFlixelBasic3d, BiConsumer, BiPredicate)
   */
  public static boolean overlap(@Nullable IFlixelBasic3d objectOrGroup1, @Nullable IFlixelBasic3d objectOrGroup2) {
    return overlap(objectOrGroup1, objectOrGroup2, null, null);
  }

  /**
   * Checks every object of one side against every object of the other side and reports the pairs whose hitboxes
   * overlap.
   *
   * <p>Boxes that only touch do not overlap. For each overlapping pair, {@code processCallback} decides whether it
   * counts (for example, ignore enemies that are already dying), then {@code notifyCallback} hears about it. The
   * first argument of each callback comes from {@code objectOrGroup1} and the second from {@code objectOrGroup2}.
   *
   * @param objectOrGroup1 The first object or group, or {@code null}.
   * @param objectOrGroup2 The second object or group, or {@code null}. The same group as {@code objectOrGroup1}
   *     checks its members against each other.
   * @param notifyCallback Called for each pair that overlaps and counts, or {@code null}.
   * @param processCallback Returns whether an overlapping pair counts, or {@code null} to count every pair.
   * @return {@code true} if any pair overlapped and counted. Always {@code false} when an argument is {@code null}.
   */
  public static boolean overlap(@Nullable IFlixelBasic3d objectOrGroup1,
      @Nullable IFlixelBasic3d objectOrGroup2,
      @Nullable BiConsumer<FlixelObject3d, FlixelObject3d> notifyCallback,
      @Nullable BiPredicate<FlixelObject3d, FlixelObject3d> processCallback) {
    if (objectOrGroup1 == null || objectOrGroup2 == null) {
      return false;
    }
    return FlixelCollisionGrid3d.check(objectOrGroup1, objectOrGroup2, notifyCallback, processCallback, null);
  }

  /**
   * Pushes overlapping objects of the two sides apart, without a callback.
   *
   * @param objectOrGroup1 The first object or group, or {@code null}.
   * @param objectOrGroup2 The second object or group, or {@code null}.
   * @return {@code true} if any pair was separated. Always {@code false} when an argument is {@code null}.
   * @see #collide(IFlixelBasic3d, IFlixelBasic3d, BiConsumer)
   */
  public static boolean collide(@Nullable IFlixelBasic3d objectOrGroup1, @Nullable IFlixelBasic3d objectOrGroup2) {
    return collide(objectOrGroup1, objectOrGroup2, null, null);
  }

  /**
   * Pushes overlapping objects of the two sides apart with
   * {@link FlixelObject3d#separate(FlixelObject3d, FlixelObject3d)}, which also sets their touching flags.
   *
   * <p>This is {@link #overlap(IFlixelBasic3d, IFlixelBasic3d, BiConsumer, BiPredicate)} with separation as the
   * process callback, like {@link Flixel#collide} in 2D.
   *
   * @param objectOrGroup1 The first object or group, or {@code null}.
   * @param objectOrGroup2 The second object or group, or {@code null}.
   * @param notifyCallback Called for each pair that was separated, or {@code null}.
   * @return {@code true} if any pair was separated. Always {@code false} when an argument is {@code null}.
   */
  public static boolean collide(@Nullable IFlixelBasic3d objectOrGroup1,
      @Nullable IFlixelBasic3d objectOrGroup2,
      @Nullable BiConsumer<FlixelObject3d, FlixelObject3d> notifyCallback) {
    return collide(objectOrGroup1, objectOrGroup2, notifyCallback, null);
  }

  /**
   * Pushes overlapping objects of the two sides apart, but only the pairs that {@code processCallback} accepts.
   *
   * <p>The process callback runs first, so a pair it turns down is neither separated nor reported. Use it, for
   * example, to let a ghost pass through walls.
   *
   * @param objectOrGroup1 The first object or group, or {@code null}.
   * @param objectOrGroup2 The second object or group, or {@code null}.
   * @param notifyCallback Called for each pair that was separated, or {@code null}.
   * @param processCallback Returns whether an overlapping pair should be separated, or {@code null} for every pair.
   * @return {@code true} if any pair was separated. Always {@code false} when an argument is {@code null}.
   */
  public static boolean collide(@Nullable IFlixelBasic3d objectOrGroup1,
      @Nullable IFlixelBasic3d objectOrGroup2,
      @Nullable BiConsumer<FlixelObject3d, FlixelObject3d> notifyCallback,
      @Nullable BiPredicate<FlixelObject3d, FlixelObject3d> processCallback) {
    if (objectOrGroup1 == null || objectOrGroup2 == null) {
      return false;
    }
    return FlixelCollisionGrid3d.check(objectOrGroup1, objectOrGroup2, notifyCallback, processCallback, SEPARATE);
  }

  /**
   * Finds the nearest object in an object or group that a ray hits, and fills {@code hit} with it.
   *
   * <p>Objects are tested against their hitboxes. Objects (and groups) that do not exist or are not active are
   * skipped, as are objects with an empty hitbox and objects the filter turns down. With {@code precise} set, a
   * {@link FlixelModel} whose hitbox the ray hits is then tested against the triangles it draws (see
   * {@link FlixelModel#raycastTriangles(FlixelRay, float, FlixelRaycastHit)}), and only counts when one of them is
   * hit; other objects still count by their hitbox. The hitbox is checked first either way, so a model's hitbox
   * should cover its mesh for precise hits to be found (see {@link FlixelModel#updateHitbox()}).
   *
   * <p>Nothing is allocated. Do not reuse {@code hit} inside the filter: it is being filled.
   *
   * @param objectOrGroup The object or group to test, or {@code null}.
   * @param ray The ray, in world space.
   * @param maxDistance The farthest distance along the ray that counts, in meters.
   * @param filter Returns whether an object may be hit, or {@code null} to let every object be hit. It is asked
   *     before the object is tested, so it is also a cheap way to skip objects.
   * @param precise {@code true} to test models against their triangles after their hitbox.
   * @param hit Receives the nearest hit. It is cleared first, so after a miss {@link FlixelRaycastHit#getObject()}
   *     is {@code null}.
   * @return {@code true} if something was hit within {@code maxDistance}.
   */
  public static boolean raycast(@Nullable IFlixelBasic3d objectOrGroup, @NotNull FlixelRay ray, float maxDistance,
      @Nullable Predicate<FlixelObject3d> filter, boolean precise, @NotNull FlixelRaycastHit hit) {
    hit.reset();
    if (objectOrGroup == null || !(maxDistance >= 0f)) {
      return false;
    }
    raycastInto(objectOrGroup, ray, maxDistance, filter, precise, hit);
    return hit.hasHit();
  }

  // Walks an object or group with indexed loops and keeps the nearest hit in hit.
  private static void raycastInto(IFlixelBasic3d basic, FlixelRay ray, float maxDistance,
      Predicate<FlixelObject3d> filter, boolean precise, FlixelRaycastHit hit) {
    if (basic instanceof FlixelBasicGroupable<?> group) {
      FlixelArray<?> members = group.getMembers();
      if (members == null) {
        return;
      }
      Object[] items = members.getItems();
      for (int i = 0, n = members.getSize(); i < n; i++) {
        if (items[i] instanceof IFlixelBasic3d member && member.isExists() && member.isActive()) {
          raycastInto(member, ray, maxDistance, filter, precise, hit);
        }
      }
      return;
    }
    if (!(basic instanceof FlixelObject3d object) || !object.isExists() || !object.isActive()
        || object.isHitboxEmpty() || (filter != null && !filter.test(object))) {
      return;
    }
    // Ties keep the object found first.
    float limit = hit.hasHit() ? Math.nextDown(hit.getDistance()) : maxDistance;
    float distance = ray.intersectBox(object.getHitbox(SCRATCH_BOX), SCRATCH_NORMAL);
    if (distance == FlixelRay.MISS || distance > limit) {
      return;
    }
    if (precise && object instanceof FlixelModel model) {
      model.raycastTriangles(ray, limit, hit);
      return;
    }
    hit.set(object, distance, ray.getOriginX() + ray.getDirectionX() * distance,
        ray.getOriginY() + ray.getDirectionY() * distance, ray.getOriginZ() + ray.getDirectionZ() * distance,
        SCRATCH_NORMAL.x, SCRATCH_NORMAL.y, SCRATCH_NORMAL.z);
  }
}
