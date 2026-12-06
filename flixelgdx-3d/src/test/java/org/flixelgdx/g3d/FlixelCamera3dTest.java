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
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.collections.FlixelList;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.graphics.FlixelDisplayMode;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelCamera3dTest {

  private static final float EPSILON = 1e-4f;

  private final FlixelGraphicsManager savedGraphics = Flixel.graphics;

  @AfterEach
  void restore() {
    Flixel.graphics = savedGraphics;
  }

  private static void assertMatrix(FlixelMatrix expected, FlixelMatrix actual) {
    for (int i = 0; i < 16; i++) {
      assertEquals(expected.val[i], actual.val[i], EPSILON, "value " + i);
    }
  }

  private static void useZeroToOne(boolean zeroToOne) {
    Flixel.graphics = new FlixelGraphicsManager() {
      @Override
      public boolean isDepthZeroToOne() {
        return zeroToOne;
      }

      @Override
      public FlixelList<FlixelDisplayMode> getDisplayModes() {
        return new FlixelArray<>();
      }
    };
  }

  @Test
  void aNewCameraLooksDownNegativeZ() {
    FlixelCamera3d camera = new FlixelCamera3d(0f, 0f, 5f);
    assertMatrix(new FlixelMatrix().idt().translate(0f, 0f, -5f), camera.getView());
    FlixelVector3 point = new FlixelVector3(0f, 0f, 0f).transformPoint(camera.getView());
    assertEquals(-5f, point.z, EPSILON);
    assertFalse(camera.isOrthographic());
    assertEquals(FlixelCamera3d.DEFAULT_FOV, camera.getFov());
  }

  @Test
  void lookAtPointsTheLensAtTheTargetAndMatchesTheMathHelper() {
    FlixelCamera3d camera = new FlixelCamera3d(3f, 4f, 5f).lookAt(1f, 0f, -2f);
    FlixelMatrix expected = FlixelMatrix3d.lookAt(3f, 4f, 5f, 1f, 0f, -2f, 0f, 1f, 0f, new FlixelMatrix());
    assertMatrix(expected, camera.getView());
    FlixelVector3 target = new FlixelVector3(1f, 0f, -2f).transformPoint(camera.getView());
    assertEquals(0f, target.x, EPSILON);
    assertEquals(0f, target.y, EPSILON);
    assertTrue(target.z < 0f, "the target is in front of the camera");
  }

  @Test
  void lookAtFromInsideAParentStillAimsInWorldSpace() {
    FlixelObject3d rig = new FlixelObject3d(10f, 0f, 0f).setAngleY(90f);
    FlixelCamera3d camera = new FlixelCamera3d(0f, 2f, 0f);
    rig.addChild(camera);
    camera.lookAt(10f, 0f, -8f);
    FlixelVector3 eye = camera.getWorldPosition(new FlixelVector3());
    FlixelMatrix expected = FlixelMatrix3d.lookAt(eye.x, eye.y, eye.z, 10f, 0f, -8f, 0f, 1f, 0f, new FlixelMatrix());
    assertMatrix(expected, camera.getView());
  }

  @Test
  void lookingAtItsOwnPositionChangesNothing() {
    FlixelCamera3d camera = new FlixelCamera3d(1f, 2f, 3f);
    FlixelMatrix before = new FlixelMatrix().set(camera.getView());
    camera.lookAt(1f, 2f, 3f);
    assertMatrix(before, camera.getView());
  }

  @Test
  void thePerspectiveProjectionFollowsTheRendererDepthRange() {
    FlixelCamera3d camera = new FlixelCamera3d().setPerspective(70f, 0.5f, 50f).setAspect(2f);
    useZeroToOne(true);
    assertMatrix(FlixelMatrix3d.perspective(70f, 2f, 0.5f, 50f, true, new FlixelMatrix()), camera.getProjection());
    useZeroToOne(false);
    assertMatrix(FlixelMatrix3d.perspective(70f, 2f, 0.5f, 50f, false, new FlixelMatrix()), camera.getProjection());
  }

  @Test
  void theOrthographicProjectionShowsTheHeightAndAspect() {
    useZeroToOne(true);
    FlixelCamera3d camera = new FlixelCamera3d().setAspect(2f).setOrthographic(10f, -1f, 100f);
    assertTrue(camera.isOrthographic());
    assertEquals(10f, camera.getOrthoHeight());
    assertMatrix(FlixelMatrix3d.ortho(-10f, 10f, -5f, 5f, -1f, 100f, true, new FlixelMatrix()),
        camera.getProjection());
    camera.setPerspective(60f, 0.1f, 10f);
    assertFalse(camera.isOrthographic());
  }

  @Test
  void theCombinedMatrixIsProjectionTimesViewAndIsCached() {
    useZeroToOne(true);
    FlixelCamera3d camera = new FlixelCamera3d(0f, 1f, 4f).lookAt(0f, 0f, 0f);
    FlixelMatrix combined = camera.getCombined();
    FlixelMatrix expected = FlixelMatrix3d.mul(camera.getProjection(), camera.getView(), new FlixelMatrix());
    assertMatrix(expected, combined);
    assertSame(combined, camera.getCombined());
    float before = combined.val[FlixelMatrix.M03];
    camera.translate(2f, 0f, 0f);
    assertNotEquals(before, camera.getCombined().val[FlixelMatrix.M03], EPSILON);
    assertMatrix(FlixelMatrix3d.mul(camera.getProjection(), camera.getView(), new FlixelMatrix()),
        camera.getCombined());
  }

  @Test
  void movingAParentMovesTheView() {
    FlixelObject3d car = new FlixelObject3d();
    FlixelCamera3d camera = new FlixelCamera3d(0f, 0f, 5f);
    car.addChild(camera);
    camera.getView();
    car.setPosition(3f, 0f, 0f);
    FlixelVector3 origin = new FlixelVector3(3f, 0f, 0f).transformPoint(camera.getView());
    assertEquals(0f, origin.x, EPSILON);
    assertEquals(-5f, origin.z, EPSILON);
  }

  @Test
  void radiansAndDegreesDescribeTheSameFieldOfView() {
    FlixelCamera3d camera = new FlixelCamera3d().setFovRad(FlixelMath.PI / 2f);
    assertEquals(90f, camera.getFov(), EPSILON);
    assertEquals(FlixelMath.PI / 2f, camera.getFovRad(), EPSILON);
    camera.setPerspectiveRad(FlixelMath.PI / 3f, 1f, 2f);
    assertEquals(60f, camera.getFov(), EPSILON);
    assertEquals(1f, camera.getNear());
    assertEquals(2f, camera.getFar());
  }

  @Test
  void outOfRangeSettingsAreRejected() {
    FlixelCamera3d camera = new FlixelCamera3d();
    assertThrows(IllegalArgumentException.class, () -> camera.setFov(0f));
    assertThrows(IllegalArgumentException.class, () -> camera.setFov(180f));
    assertThrows(IllegalArgumentException.class, () -> camera.setPerspective(60f, 0f, 10f));
    assertThrows(IllegalArgumentException.class, () -> camera.setPerspective(60f, 1f, 1f));
    assertThrows(IllegalArgumentException.class, () -> camera.setNear(-1f));
    assertThrows(IllegalArgumentException.class, () -> camera.setFar(0.01f));
    assertThrows(IllegalArgumentException.class, () -> camera.setOrthographic(0f, 0f, 1f));
    assertThrows(IllegalArgumentException.class, () -> camera.setOrthographic(1f, 5f, 1f));
    camera.setNear(2f).setFar(20f);
    assertEquals(2f, camera.getNear());
    assertEquals(20f, camera.getFar());
    camera.setAspect(0f).setAspect(-3f);
    assertEquals(16f / 9f, camera.getAspect(), EPSILON);
  }

  @Test
  void typedSettersKeepTheChainOnTheCamera() {
    FlixelCamera3d camera = new FlixelCamera3d()
        .setPosition(1f, 2f, 3f)
        .setX(4f)
        .setY(5f)
        .setZ(6f)
        .translate(1f, 1f, 1f)
        .setScale(1f)
        .setScale(1f, 1f, 1f)
        .setRotation(new FlixelQuaternion())
        .rotate(0f, 1f, 0f, 90f)
        .rotateRad(0f, 1f, 0f, 0f)
        .setAngles(0f, 0f, 0f)
        .setAnglesRad(0f, 0f, 0f)
        .setAngleX(10f)
        .setAngleXRad(0f)
        .setAngleY(20f)
        .setAngleYRad(0f)
        .setAngleZ(30f)
        .setAngleZRad(0f)
        .setVelocity(0f, 0f, 0f);
    assertEquals(5f, camera.getX());
    assertEquals(6f, camera.getY());
    assertEquals(7f, camera.getZ());
  }

  @Test
  void destroyingResetsTheLens() {
    FlixelCamera3d camera = new FlixelCamera3d().setOrthographic(4f, 0f, 9f);
    camera.destroy();
    assertFalse(camera.isOrthographic());
    assertEquals(FlixelCamera3d.DEFAULT_NEAR, camera.getNear());
    assertEquals(FlixelCamera3d.DEFAULT_FAR, camera.getFar());
  }

  @Test
  void theFrustumIsCachedAndFollowsTheCamera() {
    FlixelCamera3d camera = new FlixelCamera3d(0f, 0f, 0f);
    assertSame(camera.getFrustum(), camera.getFrustum());
    assertTrue(camera.getFrustum().containsPoint(0f, 0f, -10f));
    assertFalse(camera.getFrustum().containsPoint(0f, 0f, 10f));
    camera.lookAt(0f, 0f, 10f);
    assertTrue(camera.getFrustum().containsPoint(0f, 0f, 10f), "turning the camera rebuilds the planes");
    camera.setFar(5f);
    assertFalse(camera.getFrustum().containsPoint(0f, 0f, 10f), "a nearer far plane rebuilds them too");
  }
}
