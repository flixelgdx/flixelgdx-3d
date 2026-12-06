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

import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelPhysics3dTest {

  private static final float EPS = 0.0001f;

  private static FlixelObject3d box(float x, float y, float z) {
    return new FlixelObject3d(x, y, z).setHitbox(1f, 1f, 1f);
  }

  private static FlixelObject3d floor() {
    return new FlixelObject3d(0f, -0.5f, 0f).setHitbox(20f, 1f, 20f).setImmovable(true);
  }

  private static void move(FlixelObject3d o, float x, float y, float z) {
    o.update(0f);
    o.setPosition(x, y, z);
  }

  private static FlixelGroup3d<FlixelObject3d> group(FlixelObject3d... members) {
    FlixelGroup3d<FlixelObject3d> group = new FlixelGroup3d<>(FlixelObject3d[]::new);
    for (FlixelObject3d member : members) {
      group.add(member);
    }
    return group;
  }

  @Test
  void overlapIsTrueForCrossingBoxesAndFalseForApartOrTouchingOnes() {
    FlixelObject3d a = box(0f, 0f, 0f);
    assertTrue(FlixelPhysics3d.overlap(a, box(0.5f, 0.5f, 0.5f)));
    assertFalse(FlixelPhysics3d.overlap(a, box(1f, 0f, 0f)), "sharing a side is only touching");
    assertFalse(FlixelPhysics3d.overlap(a, box(0f, 0f, 2f)));
    assertFalse(FlixelPhysics3d.overlap(a, null));
    assertFalse(FlixelPhysics3d.overlap(null, a));
    assertFalse(FlixelPhysics3d.collide(a, null));
    assertFalse(FlixelPhysics3d.overlap(a, new FlixelObject3d(0f, 0f, 0f)), "an empty hitbox never overlaps");
  }

  @Test
  void overlapCallsTheProcessCallbackFirstAndNotifiesWithTheSidesInOrder() {
    FlixelObject3d player = box(0f, 0f, 0f);
    FlixelObject3d coin = box(0.5f, 0f, 0f);
    FlixelObject3d farCoin = box(5f, 0f, 0f);
    FlixelObject3d[] seen = new FlixelObject3d[2];
    int[] count = new int[1];
    BiConsumer<FlixelObject3d, FlixelObject3d> notify = (first, second) -> {
      seen[0] = first;
      seen[1] = second;
      count[0]++;
    };
    assertTrue(FlixelPhysics3d.overlap(player, group(coin, farCoin), notify, null));
    assertEquals(1, count[0]);
    assertSame(player, seen[0]);
    assertSame(coin, seen[1]);
    BiPredicate<FlixelObject3d, FlixelObject3d> never = (first, second) -> false;
    assertFalse(FlixelPhysics3d.overlap(player, coin, notify, never));
    assertEquals(1, count[0], "a pair the process callback turns down is not reported");
  }

  @Test
  void deadObjectsAndDeadGroupsAreSkipped() {
    FlixelObject3d a = box(0f, 0f, 0f);
    FlixelObject3d b = box(0.5f, 0f, 0f);
    b.kill();
    assertFalse(FlixelPhysics3d.overlap(a, group(b)));
    b.revive();
    FlixelGroup3d<FlixelObject3d> inner = group(b);
    FlixelGroup3d<FlixelGroup3d<FlixelObject3d>> outer = new FlixelGroup3d<>(FlixelGroup3d[]::new);
    outer.add(inner);
    assertTrue(FlixelPhysics3d.overlap(a, outer), "groups inside groups are walked");
    inner.kill();
    assertFalse(FlixelPhysics3d.overlap(a, outer));
    assertFalse(FlixelPhysics3d.overlap(a, new FlixelGroup3d<>(FlixelObject3d[]::new)));
  }

  @Test
  void aBallFallingOntoTheFloorIsPushedUpAndTouchesIt() {
    FlixelObject3d ground = floor();
    FlixelObject3d ball = box(0f, 0.6f, 0f).setVelocity(0f, -4f, 0f);
    move(ball, 0f, 0.4f, 0f);
    assertTrue(FlixelPhysics3d.collide(ball, ground));
    assertEquals(0.5f, ball.getY(), EPS);
    assertEquals(-0.5f, ground.getY(), EPS, "an immovable floor never moves");
    assertEquals(0f, ball.getVelocityY(), EPS, "a ball without elasticity stops");
    assertTrue(ball.isTouching(FlixelDirectionFlags3d.FLOOR));
    assertTrue(ball.justTouched(FlixelDirectionFlags3d.DOWN));
    assertFalse(ball.isTouching(FlixelDirectionFlags3d.WALL));
    assertTrue(ground.isTouching(FlixelDirectionFlags3d.UP));
  }

  @Test
  void collideSeparatesOnTheAxisWithTheSmallestOverlap() {
    FlixelObject3d ground = floor();
    FlixelObject3d ball = box(0.2f, 0.55f, 0.1f);
    move(ball, 0.3f, 0.45f, 0.2f);
    assertTrue(FlixelPhysics3d.collide(ball, ground));
    assertEquals(0.3f, ball.getX(), EPS);
    assertEquals(0.5f, ball.getY(), EPS);
    assertEquals(0.2f, ball.getZ(), EPS);

    FlixelObject3d wall = new FlixelObject3d(2f, 0f, 0f).setHitbox(1f, 10f, 10f).setImmovable(true);
    FlixelObject3d runner = box(0.95f, 0.1f, 0.1f);
    move(runner, 1.1f, 0.0f, 0.3f);
    assertTrue(FlixelPhysics3d.collide(runner, wall));
    assertEquals(1f, runner.getX(), EPS);
    assertEquals(0f, runner.getY(), EPS);
    assertEquals(0.3f, runner.getZ(), EPS);
    assertTrue(runner.isTouching(FlixelDirectionFlags3d.RIGHT));

    FlixelObject3d back = new FlixelObject3d(0f, 0f, -2f).setHitbox(10f, 10f, 1f).setImmovable(true);
    FlixelObject3d walker = box(0.1f, 0.2f, -0.95f);
    move(walker, 0.2f, 0.1f, -1.1f);
    assertTrue(FlixelPhysics3d.collide(walker, back));
    assertEquals(-1f, walker.getZ(), EPS);
    assertEquals(0.2f, walker.getX(), EPS);
    assertTrue(walker.isTouching(FlixelDirectionFlags3d.BACK));
    assertTrue(back.isTouching(FlixelDirectionFlags3d.FRONT));
  }

  @Test
  void everySideGetsItsOwnTouchingFlag() {
    assertSides(1f, 0f, 0f, FlixelDirectionFlags3d.RIGHT, FlixelDirectionFlags3d.LEFT);
    assertSides(-1f, 0f, 0f, FlixelDirectionFlags3d.LEFT, FlixelDirectionFlags3d.RIGHT);
    assertSides(0f, 1f, 0f, FlixelDirectionFlags3d.UP, FlixelDirectionFlags3d.DOWN);
    assertSides(0f, -1f, 0f, FlixelDirectionFlags3d.DOWN, FlixelDirectionFlags3d.UP);
    assertSides(0f, 0f, 1f, FlixelDirectionFlags3d.FRONT, FlixelDirectionFlags3d.BACK);
    assertSides(0f, 0f, -1f, FlixelDirectionFlags3d.BACK, FlixelDirectionFlags3d.FRONT);
  }

  // Moves a box toward a wall along one direction and checks the sides both of them touch.
  private static void assertSides(float dx, float dy, float dz, int moverSide, int wallSide) {
    FlixelObject3d wall = box(2f * dx, 2f * dy, 2f * dz).setImmovable(true);
    FlixelObject3d mover = box(0.9f * dx, 0.9f * dy, 0.9f * dz);
    move(mover, 1.1f * dx, 1.1f * dy, 1.1f * dz);
    assertTrue(FlixelPhysics3d.collide(mover, wall));
    assertEquals(moverSide, mover.getTouching());
    assertEquals(wallSide, wall.getTouching());
    assertEquals(dx, mover.getX(), EPS);
    assertEquals(dy, mover.getY(), EPS);
    assertEquals(dz, mover.getZ(), EPS);
  }

  @Test
  void twoImmovableObjectsAreNeverSeparated() {
    FlixelObject3d a = box(0f, 0f, 0f).setImmovable(true);
    FlixelObject3d b = box(0.6f, 0f, 0f).setImmovable(true);
    move(b, 0.5f, 0f, 0f);
    assertFalse(FlixelPhysics3d.collide(a, b));
    assertEquals(0.5f, b.getX(), EPS);
  }

  @Test
  void anElasticBallBouncesOffAnImmovableFloor() {
    FlixelObject3d ground = floor();
    FlixelObject3d ball = box(0f, 0.6f, 0f).setVelocity(0f, -4f, 0f).setElasticity(0.5f);
    move(ball, 0f, 0.4f, 0f);
    assertTrue(FlixelPhysics3d.collide(ground, ball));
    assertEquals(2f, ball.getVelocityY(), EPS);
    assertEquals(0.5f, ball.getY(), EPS);
  }

  @Test
  void twoMovableObjectsShareThePushAndTheirVelocitiesFollowMassAndElasticity() {
    FlixelObject3d light = box(-0.6f, 0f, 0f).setVelocity(2f, 0f, 0f).setElasticity(1f);
    FlixelObject3d heavy = box(0.5f, 0f, 0f).setMass(3f).setElasticity(1f);
    move(light, -0.4f, 0f, 0f);
    move(heavy, 0.5f, 0f, 0f);
    assertTrue(FlixelPhysics3d.collide(light, heavy));
    assertEquals(-0.45f, light.getX(), EPS, "each object moves half of the overlap");
    assertEquals(0.55f, heavy.getX(), EPS);
    assertEquals(-1f, light.getVelocityX(), EPS);
    assertEquals(1f, heavy.getVelocityX(), EPS);

    FlixelObject3d clay1 = box(-0.6f, 0f, 0f).setVelocity(2f, 0f, 0f);
    FlixelObject3d clay2 = box(0.5f, 0f, 0f).setMass(3f);
    move(clay1, -0.4f, 0f, 0f);
    move(clay2, 0.5f, 0f, 0f);
    assertTrue(FlixelPhysics3d.collide(clay1, clay2));
    assertEquals(1f, clay1.getVelocityX(), EPS, "without elasticity both leave with the average velocity");
    assertEquals(1f, clay2.getVelocityX(), EPS);
  }

  @Test
  void aSideThatMayNotCollideLetsObjectsThrough() {
    FlixelObject3d platform = floor().setAllowCollisions(FlixelDirectionFlags3d.DOWN);
    FlixelObject3d ball = box(0f, 0.6f, 0f);
    move(ball, 0f, 0.4f, 0f);
    assertFalse(FlixelPhysics3d.collide(ball, platform), "the top of the platform may not collide");
    assertEquals(0.4f, ball.getY(), EPS);

    FlixelObject3d oneWay = floor().setAllowCollisions(FlixelDirectionFlags3d.UP);
    FlixelObject3d lander = box(0f, 0.6f, 0f);
    move(lander, 0f, 0.4f, 0f);
    assertTrue(FlixelPhysics3d.collide(lander, oneWay));
    FlixelObject3d jumper = box(0f, -1.6f, 0f);
    move(jumper, 0f, -1.4f, 0f);
    assertFalse(FlixelPhysics3d.collide(jumper, oneWay), "a one-way platform lets things jump up through it");

    FlixelObject3d ghost = box(0f, 0.6f, 0f).setAllowCollisions(FlixelDirectionFlags3d.UP);
    move(ghost, 0f, 0.4f, 0f);
    assertFalse(FlixelPhysics3d.collide(ghost, floor()), "the mover's own side is checked too");
  }

  @Test
  void objectsPlacedDeepInsideEachOtherAreNotPushedOut() {
    FlixelObject3d ground = floor();
    FlixelObject3d stuck = box(0f, -0.2f, 0f);
    move(stuck, 0f, -0.21f, 0f);
    assertFalse(FlixelPhysics3d.collide(stuck, ground));
    assertEquals(-0.21f, stuck.getY(), EPS);
    assertTrue(FlixelPhysics3d.overlap(stuck, ground), "they still overlap");
  }

  @Test
  void objectsThatDidNotMoveAreNotSeparated() {
    FlixelObject3d a = box(0f, 0f, 0f);
    FlixelObject3d b = box(0.5f, 0f, 0f);
    assertFalse(FlixelPhysics3d.collide(a, b));
    assertEquals(0f, FlixelObject3d.computeOverlapX(a, b, false));
  }

  @Test
  void computeOverlapReportsTheSignedDepthOnEachAxis() {
    FlixelObject3d a = box(0f, 0f, 0f);
    FlixelObject3d b = box(1.2f, 0f, 0f);
    move(b, 0.8f, 0f, 0f);
    assertEquals(0.2f, FlixelObject3d.computeOverlapX(a, b, true), EPS);
    assertEquals(-0.2f, FlixelObject3d.computeOverlapX(b, a, true), EPS);
    FlixelObject3d c = box(0f, 1.2f, 0f);
    move(c, 0f, 0.8f, 0f);
    assertEquals(0.2f, FlixelObject3d.computeOverlapY(a, c, true), EPS);
    FlixelObject3d d = box(0f, 0f, 1.2f);
    move(d, 0f, 0f, 0.8f);
    assertEquals(0.2f, FlixelObject3d.computeOverlapZ(a, d, true), EPS);
    assertTrue(FlixelObject3d.separateZ(a, d));
    assertEquals(0.9f, d.getZ(), EPS);
    assertEquals(-0.1f, a.getZ(), EPS);
  }

  @Test
  void groupAgainstGroupCollidesEveryBallWithTheFloor() {
    FlixelObject3d ball1 = box(-3f, 0.6f, 0f);
    FlixelObject3d ball2 = box(3f, 0.6f, 2f);
    FlixelObject3d high = box(0f, 5f, 0f);
    move(ball1, -3f, 0.4f, 0f);
    move(ball2, 3f, 0.3f, 2f);
    move(high, 0f, 4.8f, 0f);
    int[] count = new int[1];
    assertTrue(FlixelPhysics3d.collide(group(ball1, ball2, high), group(floor()), (a, b) -> count[0]++));
    assertEquals(2, count[0]);
    assertEquals(0.5f, ball1.getY(), EPS);
    assertEquals(0.5f, ball2.getY(), EPS);
    assertEquals(4.8f, high.getY(), EPS);
  }

  @Test
  void aGroupCheckedAgainstItselfTestsEachPairOnce() {
    FlixelGroup3d<FlixelObject3d> crowd = group(box(0f, 0f, 0f), box(0.5f, 0f, 0f), box(0.25f, 0.5f, 0f),
        box(10f, 0f, 0f));
    int[] count = new int[1];
    assertTrue(FlixelPhysics3d.overlap(crowd, crowd, (a, b) -> {
      count[0]++;
      assertFalse(a == b, "an object is never checked against itself");
    }, null));
    assertEquals(3, count[0]);
    FlixelObject3d alone = box(0f, 0f, 0f);
    assertFalse(FlixelPhysics3d.overlap(alone, alone));
  }

  @Test
  void aCallbackMayCheckAgain() {
    FlixelObject3d a = box(0f, 0f, 0f);
    FlixelObject3d b = box(0.5f, 0f, 0f);
    FlixelObject3d c = box(0f, 0.5f, 0f);
    boolean[] inner = new boolean[1];
    assertTrue(FlixelPhysics3d.overlap(a, b, (first, second) -> inner[0] = FlixelPhysics3d.overlap(a, c), null));
    assertTrue(inner[0]);
  }

  @Test
  void collideWithAProcessCallbackOnlySeparatesThePairsItAccepts() {
    FlixelObject3d ball = box(0f, 0.6f, 0f);
    move(ball, 0f, 0.4f, 0f);
    assertFalse(FlixelPhysics3d.collide(ball, floor(), null, (a, b) -> false));
    assertEquals(0.4f, ball.getY(), EPS);
    assertTrue(FlixelPhysics3d.collide(ball, floor(), null, (a, b) -> true));
    assertEquals(0.5f, ball.getY(), EPS);
  }

  @Test
  void aBallDroppedWithGravityBouncesAndNeverSinksIntoTheFloor() {
    FlixelObject3d ground = floor();
    FlixelObject3d ball = box(0f, 3f, 0f).setAcceleration(0f, -9.81f, 0f).setElasticity(0.6f);
    int landings = 0;
    for (int frame = 0; frame < 600; frame++) {
      ball.update(1f / 60f);
      FlixelPhysics3d.collide(ball, ground);
      if (ball.justTouched(FlixelDirectionFlags3d.FLOOR)) {
        landings++;
      }
      assertTrue(ball.getY() >= 0.5f - EPS, "frame " + frame + " sank to " + ball.getY());
    }
    assertTrue(landings >= 2, "the ball bounced at least once before landing again");
    assertEquals(0.5f, ball.getY(), 0.05f);
  }
}
