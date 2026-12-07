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

import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelObject3dTest {

  private static final float EPS = 0.0001f;

  private static final class CountingObject extends FlixelObject3d {
    int localBuilds;
    int worldBuilds;

    @Override
    protected void rebuildLocalMatrix(FlixelMatrix out) {
      localBuilds++;
      super.rebuildLocalMatrix(out);
    }

    @Override
    protected void rebuildWorldMatrix(FlixelMatrix out) {
      worldBuilds++;
      super.rebuildWorldMatrix(out);
    }
  }

  private static FlixelVector3 worldPos(FlixelObject3d o) {
    return o.getWorldPosition(new FlixelVector3());
  }

  @Test
  void constructorsAndPosition() {
    FlixelObject3d o = new FlixelObject3d(1f, 2f, 3f);
    assertEquals(1f, o.getX());
    assertEquals(2f, o.getY());
    assertEquals(3f, o.getZ());
    assertEquals(1f, o.getLastX());
    assertEquals(2f, o.getLastY());
    assertEquals(3f, o.getLastZ());
    assertSame(o, o.setX(4f).setY(5f).setZ(6f).translate(1f, 1f, 1f));
    assertTrue(worldPos(o).isEqual(new FlixelVector3(5f, 6f, 7f)));
    FlixelObject3d origin = new FlixelObject3d();
    assertTrue(worldPos(origin).isZero());
    assertEquals(1f, origin.getScaleX());
  }

  @Test
  void matricesAreOnlyRebuiltAfterAChange() {
    CountingObject o = new CountingObject();
    assertTrue(o.isLocalDirty());
    assertTrue(o.isWorldDirty());
    o.getWorldMatrix();
    o.getWorldMatrix();
    o.getLocalMatrix();
    assertEquals(1, o.localBuilds);
    assertEquals(1, o.worldBuilds);
    assertFalse(o.isLocalDirty());
    assertFalse(o.isWorldDirty());

    o.getX();
    o.getAngleY();
    o.setPosition(0f, 0f, 0f);
    o.setScale(1f);
    o.setAngles(0f, 0f, 0f);
    o.rotate(0f, 1f, 0f, 0f);
    o.update(1f);
    assertFalse(o.isLocalDirty());
    o.getWorldMatrix();
    assertEquals(1, o.localBuilds);

    o.setX(2f);
    assertTrue(o.isLocalDirty());
    assertTrue(o.isWorldDirty());
    o.setY(3f);
    o.getWorldMatrix();
    assertEquals(2, o.localBuilds);
    assertEquals(2, o.worldBuilds);
  }

  @Test
  void localMatrixMatchesCompose() {
    FlixelObject3d o = new FlixelObject3d(1f, 2f, 3f).setScale(2f, 3f, 4f).setAngles(10f, 20f, 30f);
    FlixelQuaternion q = new FlixelQuaternion().setFromEuler(10f, 20f, 30f);
    FlixelMatrix expected = FlixelMatrix3d.compose(1f, 2f, 3f, q, 2f, 3f, 4f, new FlixelMatrix());
    assertArrayEquals(expected.val, o.getLocalMatrix().val, EPS);
    assertArrayEquals(expected.val, o.getWorldMatrix().val, EPS);
    assertEquals(2f, o.getScaleX());
    assertEquals(3f, o.getScaleY());
    assertEquals(4f, o.getScaleZ());
  }

  @Test
  void childWorldIsParentWorldTimesChildLocal() {
    FlixelObject3d parent = new FlixelObject3d(10f, 0f, 0f).setAngleY(90f).setScale(2f);
    FlixelObject3d child = new FlixelObject3d(1f, 0f, 0f);
    assertSame(parent, parent.addChild(child));
    assertSame(parent, child.getParent());
    assertEquals(1, parent.getChildren().getSize());
    FlixelMatrix expected = new FlixelMatrix(parent.getWorldMatrix()).mul(child.getLocalMatrix());
    assertArrayEquals(expected.val, child.getWorldMatrix().val, EPS);
    assertTrue(worldPos(child).isEqual(new FlixelVector3(10f, 0f, -2f), EPS));
  }

  @Test
  void movingAParentMarksEveryDescendantDirty() {
    FlixelObject3d root = new FlixelObject3d();
    CountingObject middle = new CountingObject();
    CountingObject leaf = new CountingObject();
    root.addChild(middle);
    middle.addChild(leaf);
    leaf.getWorldMatrix();
    assertFalse(root.isWorldDirty());
    assertFalse(middle.isWorldDirty());
    assertFalse(leaf.isWorldDirty());
    int leafLocalBuilds = leaf.localBuilds;

    root.setPosition(0f, 5f, 0f);
    assertTrue(middle.isWorldDirty());
    assertTrue(leaf.isWorldDirty());
    assertFalse(middle.isLocalDirty());
    assertFalse(leaf.isLocalDirty());
    assertTrue(worldPos(leaf).isEqual(new FlixelVector3(0f, 5f, 0f)));
    assertEquals(leafLocalBuilds, leaf.localBuilds);

    root.setPosition(0f, 6f, 0f);
    root.setPosition(0f, 7f, 0f);
    assertTrue(worldPos(leaf).isEqual(new FlixelVector3(0f, 7f, 0f)));
  }

  @Test
  void reparentingAndRemovingChildren() {
    FlixelObject3d a = new FlixelObject3d(5f, 0f, 0f);
    FlixelObject3d b = new FlixelObject3d(0f, 5f, 0f);
    FlixelObject3d child = new FlixelObject3d(1f, 0f, 0f);
    a.addChild(child);
    a.addChild(child);
    assertEquals(1, a.getChildren().getSize());
    b.addChild(child);
    assertSame(b, child.getParent());
    assertEquals(0, a.getChildren().getSize());
    assertTrue(worldPos(child).isEqual(new FlixelVector3(1f, 5f, 0f)));
    a.removeChild(child);
    assertSame(b, child.getParent());
    b.removeChild(child);
    assertNull(child.getParent());
    assertTrue(worldPos(child).isEqual(new FlixelVector3(1f, 0f, 0f)));
    assertNull(new FlixelObject3d().removeChild(child).getChildren());
  }

  @Test
  void addChildRejectsLoops() {
    FlixelObject3d a = new FlixelObject3d();
    FlixelObject3d b = new FlixelObject3d();
    FlixelObject3d c = new FlixelObject3d();
    a.addChild(b);
    b.addChild(c);
    assertThrows(IllegalArgumentException.class, () -> a.addChild(a));
    assertThrows(IllegalArgumentException.class, () -> c.addChild(a));
  }

  @Test
  void quarterTurnAroundYMapsPlusXToMinusZ() {
    FlixelObject3d o = new FlixelObject3d().setAngleY(90f);
    FlixelVector3 p = new FlixelVector3(1f, 0f, 0f).transformPoint(o.getWorldMatrix());
    assertTrue(p.isEqual(new FlixelVector3(0f, 0f, -1f), EPS));
  }

  @Test
  void angleSettersInDegreesAndRadiansAgree() {
    FlixelObject3d deg = new FlixelObject3d().setAngleX(10f).setAngleY(20f).setAngleZ(30f);
    FlixelObject3d rad = new FlixelObject3d()
        .setAngleXRad(10f * FlixelMath.DEG_TO_RAD)
        .setAngleYRad(20f * FlixelMath.DEG_TO_RAD)
        .setAngleZRad(30f * FlixelMath.DEG_TO_RAD);
    assertArrayEquals(deg.getLocalMatrix().val, rad.getLocalMatrix().val, EPS);
    FlixelObject3d all = new FlixelObject3d()
        .setAnglesRad(10f * FlixelMath.DEG_TO_RAD, 20f * FlixelMath.DEG_TO_RAD, 30f * FlixelMath.DEG_TO_RAD);
    assertArrayEquals(deg.getLocalMatrix().val, all.getLocalMatrix().val, EPS);
    assertEquals(10f, deg.getAngleX(), EPS);
    assertEquals(20f, deg.getAngleY(), EPS);
    assertEquals(30f, deg.getAngleZ(), EPS);
    assertEquals(10f * FlixelMath.DEG_TO_RAD, deg.getAngleXRad(), EPS);
    assertEquals(20f * FlixelMath.DEG_TO_RAD, deg.getAngleYRad(), EPS);
    assertEquals(30f * FlixelMath.DEG_TO_RAD, deg.getAngleZRad(), EPS);
  }

  @Test
  void anglesAreKeptAsSetEvenPastAFullTurn() {
    FlixelObject3d o = new FlixelObject3d().setAngleY(400f);
    assertEquals(400f, o.getAngleY());
    FlixelVector3 p = new FlixelVector3(1f, 0f, 0f).transformPoint(o.getWorldMatrix());
    FlixelVector3 expected = new FlixelVector3(1f, 0f, 0f).rotate(new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 40f));
    assertTrue(p.isEqual(expected, EPS));
  }

  @Test
  void rotateTurnsAroundTheLocalAxis() {
    FlixelObject3d o = new FlixelObject3d().setAngleX(90f);
    o.rotate(0f, 1f, 0f, 90f);
    FlixelQuaternion expected = new FlixelQuaternion().setFromAxis(1f, 0f, 0f, 90f)
        .mul(new FlixelQuaternion().setFromAxis(0f, 1f, 0f, 90f));
    assertTrue(o.getRotation(new FlixelQuaternion()).isSameRotation(expected, EPS));
    FlixelObject3d rad = new FlixelObject3d().setAngleX(90f).rotateRad(0f, 1f, 0f, FlixelMath.HALF_PI);
    assertTrue(rad.getRotation(new FlixelQuaternion()).isSameRotation(expected, EPS));
  }

  @Test
  void anglesAreReadBackAfterAQuaternionChange() {
    FlixelObject3d o = new FlixelObject3d();
    o.rotate(0f, 1f, 0f, 30f);
    assertEquals(30f, o.getAngleY(), 0.01f);
    o.setRotation(new FlixelQuaternion().setFromEuler(15f, 25f, 35f));
    assertEquals(15f, o.getAngleX(), 0.01f);
    o.setAngleZ(5f);
    assertEquals(15f, o.getAngleX(), 0.01f);
    assertEquals(25f, o.getAngleY(), 0.01f);
    assertEquals(5f, o.getAngleZ(), EPS);
  }

  @Test
  void lookAtPointsPlusZAtTheTarget() {
    FlixelObject3d o = new FlixelObject3d(1f, 2f, 3f);
    assertSame(o, o.lookAt(4f, 2f, 3f));
    FlixelVector3 forward = new FlixelVector3(0f, 0f, 1f).transformDirection(o.getWorldMatrix());
    assertTrue(forward.isEqual(new FlixelVector3(1f, 0f, 0f), EPS));
    FlixelVector3 up = new FlixelVector3(0f, 1f, 0f).transformDirection(o.getWorldMatrix());
    assertTrue(up.isEqual(new FlixelVector3(0f, 1f, 0f), EPS));
    FlixelQuaternion before = o.getRotation(new FlixelQuaternion());
    o.lookAt(1f, 2f, 3f);
    assertTrue(o.getRotation(new FlixelQuaternion()).isEqual(before));
  }

  @Test
  void lookAtUsesWorldSpaceUnderARotatedParent() {
    FlixelObject3d parent = new FlixelObject3d(0f, 0f, -10f).setAngleY(90f);
    FlixelObject3d child = new FlixelObject3d(0f, 0f, 0f);
    parent.addChild(child);
    child.lookAt(0f, 0f, 0f);
    FlixelVector3 forward = new FlixelVector3(0f, 0f, 1f).transformDirection(child.getWorldMatrix());
    assertTrue(forward.isEqual(new FlixelVector3(0f, 0f, 1f), EPS));
  }

  @Test
  void velocityMovesTheObject() {
    FlixelObject3d o = new FlixelObject3d().setVelocity(1f, 2f, -3f);
    o.update(0.5f);
    o.update(0.5f);
    assertTrue(worldPos(o).isEqual(new FlixelVector3(1f, 2f, -3f), EPS));
    assertEquals(0.5f, o.getLastX(), EPS);
    assertEquals(1f, o.getLastY(), EPS);
    assertEquals(-1.5f, o.getLastZ(), EPS);
  }

  @Test
  void accelerationIntegratesLikeFlixelObject() {
    FlixelObject3d o = new FlixelObject3d().setAcceleration(0f, -10f, 0f);
    for (int i = 0; i < 4; i++) {
      o.update(0.25f);
    }
    assertEquals(-10f, o.getVelocityY(), EPS);
    assertEquals(-5f, o.getY(), EPS);
    o.setAccelerationX(2f).setAccelerationY(0f).setAccelerationZ(4f);
    assertEquals(2f, o.getAccelerationX());
    assertEquals(0f, o.getAccelerationY());
    assertEquals(4f, o.getAccelerationZ());
  }

  @Test
  void dragStopsWithoutReversing() {
    FlixelObject3d o = new FlixelObject3d().setVelocity(2f, -2f, 0.5f).setDrag(1f, 1f, 1f);
    o.update(1f);
    assertEquals(1f, o.getVelocityX(), EPS);
    assertEquals(-1f, o.getVelocityY(), EPS);
    assertEquals(0f, o.getVelocityZ(), EPS);
    o.update(5f);
    assertEquals(0f, o.getVelocityX(), EPS);
    assertEquals(0f, o.getVelocityY(), EPS);
    assertEquals(1f, o.getDragX());
    assertEquals(1f, o.getDragY());
    assertEquals(1f, o.getDragZ());
  }

  @Test
  void maxVelocityClampsBothDirections() {
    FlixelObject3d o = new FlixelObject3d().setAcceleration(100f, -100f, 0f).setMaxVelocity(3f, 3f, 3f);
    o.update(1f);
    assertEquals(3f, o.getVelocityX(), EPS);
    assertEquals(-3f, o.getVelocityY(), EPS);
    assertEquals(3f, o.getMaxVelocityX());
    assertEquals(3f, o.getMaxVelocityY());
    assertEquals(3f, o.getMaxVelocityZ());
    FlixelObject3d free = new FlixelObject3d().setVelocityX(50000f);
    assertEquals(50000f, free.computeVelocity(50000f, 0f, 0f, FlixelObject3d.UNLIMITED_VELOCITY, 1f));
  }

  @Test
  void movesFalseFreezesMotion() {
    FlixelObject3d o = new FlixelObject3d().setVelocity(1f, 1f, 1f).setMoves(false);
    assertFalse(o.getMoves());
    o.update(1f);
    assertTrue(worldPos(o).isZero());
  }

  @Test
  void angularVelocitySpinsTheObject() {
    FlixelObject3d o = new FlixelObject3d().setAngularVelocity(0f, 90f, 0f);
    o.update(0.5f);
    o.update(0.5f);
    assertEquals(90f, o.getAngleY(), EPS);
    assertEquals(90f, o.getAngularVelocityY());
    FlixelVector3 p = new FlixelVector3(1f, 0f, 0f).transformPoint(o.getWorldMatrix());
    assertTrue(p.isEqual(new FlixelVector3(0f, 0f, -1f), EPS));
    FlixelObject3d rad = new FlixelObject3d().setAngularVelocityRad(FlixelMath.HALF_PI, 0f, 0f);
    assertEquals(90f, rad.getAngularVelocityX(), EPS);
    assertEquals(0f, rad.getAngularVelocityZ());
  }

  @Test
  void angularAccelerationDragAndMax() {
    FlixelObject3d o = new FlixelObject3d()
        .setAngularAcceleration(0f, 0f, 100f)
        .setMaxAngularVelocity(1000f, 1000f, 20f)
        .setAngularDrag(5f, 6f, 7f);
    o.update(1f);
    assertEquals(20f, o.getAngularVelocityZ(), EPS);
    assertEquals(100f, o.getAngularAccelerationZ());
    assertEquals(0f, o.getAngularAccelerationX());
    assertEquals(0f, o.getAngularAccelerationY());
    assertEquals(5f, o.getAngularDragX());
    assertEquals(6f, o.getAngularDragY());
    assertEquals(7f, o.getAngularDragZ());
    assertEquals(1000f, o.getMaxAngularVelocityX());
    assertEquals(1000f, o.getMaxAngularVelocityY());
    assertEquals(20f, o.getMaxAngularVelocityZ());
    o.setAngularAcceleration(0f, 0f, 0f);
    o.update(10f);
    assertEquals(0f, o.getAngularVelocityZ(), EPS);
  }

  @Test
  void destroyResetsAndDetaches() {
    FlixelObject3d parent = new FlixelObject3d();
    FlixelObject3d o = new FlixelObject3d(1f, 2f, 3f).setVelocity(1f, 1f, 1f).setAngleY(45f).setScale(3f);
    FlixelObject3d child = new FlixelObject3d(1f, 0f, 0f);
    parent.addChild(o);
    o.addChild(child);
    o.destroy();
    assertNull(o.getParent());
    assertNull(child.getParent());
    assertEquals(0, parent.getChildren().getSize());
    assertEquals(0, o.getChildren().getSize());
    assertTrue(worldPos(o).isZero());
    assertEquals(0f, o.getVelocityX());
    assertEquals(0f, o.getAngleY());
    assertEquals(1f, o.getScaleX());
    assertTrue(o.getMoves());
    assertFalse(o.exists);
    assertTrue(worldPos(child).isEqual(new FlixelVector3(1f, 0f, 0f)));
  }

  @Test
  void anOddNumberOfNegativeScalesMirrorsTheWorldMatrix() {
    FlixelObject3d parent = new FlixelObject3d();
    FlixelObject3d child = new FlixelObject3d(1f, 2f, 3f);
    parent.addChild(child);
    assertFalse(child.isWorldMirrored());
    child.setScale(-1f, 1f, 1f);
    assertTrue(child.isWorldDirty());
    assertTrue(child.isWorldMirrored());
    assertFalse(child.isWorldDirty(), "asking rebuilds the world matrix first");
    parent.setScale(1f, -2f, 1f);
    assertFalse(child.isWorldMirrored(), "the parent's flip cancels the child's");
    assertTrue(parent.isWorldMirrored());
    parent.rotate(0f, 1f, 0f, 90f).setPosition(4f, 0f, 0f);
    assertFalse(child.isWorldMirrored(), "turning and moving never mirror");
    child.setScale(1f);
    assertTrue(child.isWorldMirrored());
  }

  @Test
  void objectsCastAndReceiveShadowsByDefaultAndCanOptOut() {
    FlixelObject3d object = new FlixelObject3d();
    assertTrue(object.isCastShadows());
    assertTrue(object.isReceiveShadows());
    assertSame(object, object.setCastShadows(false).setReceiveShadows(false));
    assertFalse(object.isCastShadows());
    assertFalse(object.isReceiveShadows());
    FlixelModel model = new FlixelModel().setCastShadows(false).setReceiveShadows(true);
    assertFalse(model.isCastShadows());
    assertTrue(model.isReceiveShadows());
    FlixelSprite3d sprite = new FlixelSprite3d().setReceiveShadows(false).setCastShadows(true);
    assertTrue(sprite.isCastShadows());
    assertFalse(sprite.isReceiveShadows());
  }
}
