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
import org.flixelgdx.asset.FlixelAssetManager;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.physics.FlixelDirectionFlags3d;
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.util.FlixelColor;
import org.flixelgdx.util.FlixelDirectionFlags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelHitboxTest {

  private static final float EPS = 0.0001f;

  @TempDir
  Path folder;

  @Test
  void aNewObjectHasAnEmptyHitboxAndOverlapsNothing() {
    FlixelObject3d a = new FlixelObject3d();
    FlixelObject3d b = new FlixelObject3d();
    assertTrue(a.isHitboxEmpty());
    assertFalse(a.overlaps(b));
    assertEquals(FlixelDirectionFlags3d.ANY, a.getAllowCollisions());
    assertEquals(1f, a.getMass());
    assertEquals(0f, a.getElasticity());
    assertFalse(a.isImmovable());
    assertTrue(a.isSolid());
  }

  @Test
  void theHitboxIsCenteredOnThePositionPlusTheOffset() {
    FlixelObject3d o = new FlixelObject3d(1f, 2f, 3f).setHitbox(2f, 4f, 6f, 0f, 1f, -1f);
    FlixelBox3 box = o.getHitbox(new FlixelBox3());
    assertEquals(0f, box.getMinX(), EPS);
    assertEquals(1f, box.getMinY(), EPS);
    assertEquals(-1f, box.getMinZ(), EPS);
    assertEquals(2f, box.getMaxX(), EPS);
    assertEquals(5f, box.getMaxY(), EPS);
    assertEquals(5f, box.getMaxZ(), EPS);
    assertEquals(2f, o.getWidth());
    assertEquals(4f, o.getHeight());
    assertEquals(6f, o.getDepth());
    assertEquals(0f, o.getHitboxOffsetX());
    assertEquals(1f, o.getHitboxOffsetY());
    assertEquals(-1f, o.getHitboxOffsetZ());
    assertFalse(o.isHitboxEmpty());
  }

  @Test
  void theHitboxDoesNotTurnOrScaleWithTheObject() {
    FlixelObject3d o = new FlixelObject3d().setHitbox(1f, 2f, 3f).setAngleY(90f).setScale(5f);
    FlixelBox3 box = o.getHitbox(new FlixelBox3());
    assertEquals(1f, box.getWidth(), EPS);
    assertEquals(2f, box.getHeight(), EPS);
    assertEquals(3f, box.getDepth(), EPS);
  }

  @Test
  void aNegativeOrBrokenSizeIsRejected() {
    FlixelObject3d o = new FlixelObject3d();
    assertThrows(IllegalArgumentException.class, () -> o.setHitbox(-1f, 1f, 1f));
    assertThrows(IllegalArgumentException.class, () -> o.setHitbox(1f, Float.NaN, 1f));
    assertThrows(IllegalArgumentException.class, () -> o.setHitbox(1f, 1f, -0.5f));
  }

  @Test
  void overlapsIsTrueForCrossingBoxesAndFalseForApartOrTouchingBoxes() {
    FlixelObject3d a = new FlixelObject3d(0f, 0f, 0f).setHitbox(1f, 1f, 1f);
    FlixelObject3d b = new FlixelObject3d(0.9f, 0.5f, -0.5f).setHitbox(1f, 1f, 1f);
    assertTrue(a.overlaps(b));
    assertTrue(b.overlaps(a));
    b.setPosition(1f, 0f, 0f);
    assertFalse(a.overlaps(b), "boxes that share a side only touch");
    b.setPosition(0f, 1f, 0f);
    assertFalse(a.overlaps(b));
    b.setPosition(0f, 0f, 1f);
    assertFalse(a.overlaps(b));
    b.setPosition(0f, 0f, 3f);
    assertFalse(a.overlaps(b));
    b.setPosition(0f, 0f, 0.5f);
    assertTrue(a.overlaps(b));
    assertFalse(a.overlaps(null));
    b.kill();
    assertFalse(a.overlaps(b), "a dead object overlaps nothing");
  }

  @Test
  void overlapsPointCountsTheSurface() {
    FlixelObject3d o = new FlixelObject3d(1f, 1f, 1f).setHitbox(2f, 2f, 2f);
    assertTrue(o.overlapsPoint(1f, 1f, 1f));
    assertTrue(o.overlapsPoint(2f, 0f, 1f));
    assertFalse(o.overlapsPoint(2.01f, 1f, 1f));
    assertFalse(o.overlapsPoint(1f, 1f, -0.5f));
  }

  @Test
  void touchingFlagsMoveToWasTouchingAndClearOnUpdate() {
    FlixelObject3d o = new FlixelObject3d();
    o.touching = FlixelDirectionFlags3d.DOWN | FlixelDirectionFlags3d.FRONT;
    assertTrue(o.isTouching(FlixelDirectionFlags3d.FLOOR));
    assertTrue(o.isTouching(FlixelDirectionFlags3d.WALL));
    assertFalse(o.isTouching(FlixelDirectionFlags3d.CEILING));
    assertTrue(o.justTouched(FlixelDirectionFlags3d.FLOOR));
    o.update(0.1f);
    assertEquals(FlixelDirectionFlags3d.NONE, o.getTouching());
    assertEquals(FlixelDirectionFlags3d.DOWN | FlixelDirectionFlags3d.FRONT, o.getWasTouching());
    o.touching = FlixelDirectionFlags3d.DOWN;
    assertFalse(o.justTouched(FlixelDirectionFlags3d.FLOOR), "it was already touching the floor");
    assertTrue(o.isTouching(FlixelDirectionFlags3d.FLOOR));
  }

  @Test
  void theFlagsShareTheValuesOfThe2dFlagsAndCoverSixSides() {
    assertEquals(FlixelDirectionFlags.LEFT, FlixelDirectionFlags3d.LEFT);
    assertEquals(FlixelDirectionFlags.UP, FlixelDirectionFlags3d.UP);
    int[] sides = {
        FlixelDirectionFlags3d.LEFT, FlixelDirectionFlags3d.RIGHT, FlixelDirectionFlags3d.UP,
        FlixelDirectionFlags3d.DOWN, FlixelDirectionFlags3d.FRONT, FlixelDirectionFlags3d.BACK
    };
    int all = 0;
    for (int side : sides) {
      assertEquals(0, all & side, "every side has its own bit");
      all |= side;
    }
    assertEquals(FlixelDirectionFlags3d.ANY, all);
    assertEquals(FlixelDirectionFlags3d.ANY,
        FlixelDirectionFlags3d.FLOOR | FlixelDirectionFlags3d.CEILING | FlixelDirectionFlags3d.WALL);
  }

  @Test
  void setSolidSwitchesBetweenEverySideAndNone() {
    FlixelObject3d o = new FlixelObject3d().setSolid(false);
    assertFalse(o.isSolid());
    assertEquals(FlixelDirectionFlags3d.NONE, o.getAllowCollisions());
    o.setSolid(true);
    assertEquals(FlixelDirectionFlags3d.ANY, o.getAllowCollisions());
  }

  @Test
  void destroyResetsTheHitboxAndThePhysicsSettings() {
    FlixelObject3d o = new FlixelObject3d().setHitbox(1f, 1f, 1f, 1f, 1f, 1f).setImmovable(true).setElasticity(0.5f)
        .setMass(3f).setAllowCollisions(FlixelDirectionFlags3d.UP);
    o.touching = FlixelDirectionFlags3d.UP;
    o.destroy();
    assertTrue(o.isHitboxEmpty());
    assertEquals(0f, o.getHitboxOffsetY());
    assertFalse(o.isImmovable());
    assertEquals(0f, o.getElasticity());
    assertEquals(1f, o.getMass());
    assertEquals(FlixelDirectionFlags3d.ANY, o.getAllowCollisions());
    assertEquals(FlixelDirectionFlags3d.NONE, o.getTouching());
  }

  @Test
  void aModelSizesItsHitboxToItsMesh() {
    FlixelModel model = new FlixelModel(FlixelMesh.box(1f, 2f, 3f), FlixelMaterial.unlit(FlixelColor.WHITE), 5f, 0f,
        0f);
    assertEquals(1f, model.getWidth(), EPS);
    assertEquals(2f, model.getHeight(), EPS);
    assertEquals(3f, model.getDepth(), EPS);
    assertEquals(0f, model.getHitboxOffsetX(), EPS);
    assertTrue(model.overlapsPoint(5.4f, 0.9f, 1.4f));
  }

  @Test
  void updateHitboxFollowsTheScaleAndTheTurnOnlyWhenAsked() {
    FlixelModel model = new FlixelModel(FlixelMesh.box(1f, 2f, 3f), FlixelMaterial.unlit(FlixelColor.WHITE));
    model.setScale(2f).setAngleY(90f);
    assertEquals(1f, model.getWidth(), EPS, "turning and scaling keeps the hitbox until it is measured again");
    model.updateHitbox();
    assertEquals(6f, model.getWidth(), EPS);
    assertEquals(4f, model.getHeight(), EPS);
    assertEquals(2f, model.getDepth(), EPS);
  }

  @Test
  void aMeshAwayFromTheOriginGetsAnOffset() {
    FlixelMesh mesh = new FlixelMesh(new float[] {
        2f, 0f, 0f, 0f, 0f, 1f, 0f, 0f,
        4f, 0f, 0f, 0f, 0f, 1f, 0f, 0f,
        2f, 1f, 0f, 0f, 0f, 1f, 0f, 0f
    }, new int[] { 0, 1, 2 });
    FlixelModel model = new FlixelModel(mesh, FlixelMaterial.unlit(FlixelColor.WHITE), 10f, 0f, 0f);
    assertEquals(2f, model.getWidth(), EPS);
    assertEquals(3f, model.getHitboxOffsetX(), EPS);
    assertEquals(0.5f, model.getHitboxOffsetY(), EPS);
    assertEquals(0f, model.getDepth(), EPS);
  }

  @Test
  void aModelWithoutAMeshHasAnEmptyHitbox() {
    FlixelModel model = new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.unlit(FlixelColor.WHITE));
    model.setMesh(null);
    assertTrue(model.isHitboxEmpty());
    assertTrue(new FlixelModel().isHitboxEmpty());
  }

  @Test
  void aLoadedFileSizesTheHitboxToTheMeshesOfItsScene() {
    FlixelAssetManager savedAssets = Flixel.assets;
    FlixelLogger savedLog = TestGltf.quiet();
    Flixel.assets = TestGltf.assets(folder);
    try {
      TestGltf.write(folder, "models/tree.gltf", TestGltf.utf8(TestGltf.hierarchy()));
      FlixelModel model = new FlixelModel().setPosition(0f, 0f, -5f)
          .loadModel(TestGltf.file(folder, "models/tree.gltf"));
      assertEquals(2f, model.getWidth(), EPS);
      assertEquals(2f, model.getHeight(), EPS);
      assertEquals(0f, model.getDepth(), EPS);
      assertEquals(2f, model.getHitboxOffsetX(), EPS);
      assertEquals(3f, model.getHitboxOffsetY(), EPS);
      assertEquals(0f, model.getHitboxOffsetZ(), EPS);
      model.destroy();
    } finally {
      Flixel.assets = savedAssets;
      Flixel.log = savedLog;
    }
  }

  @Test
  void typedPhysicsSettersKeepTheChainOnModelsAndCameras() {
    FlixelModel model = new FlixelModel()
        .setHitbox(1f, 1f, 1f)
        .setHitbox(1f, 2f, 3f, 0f, 0f, 0f)
        .setImmovable(true)
        .setElasticity(0.5f)
        .setMass(2f)
        .setAllowCollisions(FlixelDirectionFlags3d.UP)
        .setSolid(true);
    assertEquals(2f, model.getMass());
    assertSame(model, model.updateHitbox());
    FlixelCamera3d camera = new FlixelCamera3d()
        .setHitbox(1f, 1f, 1f)
        .setHitbox(1f, 2f, 3f, 0f, 0f, 0f)
        .setImmovable(true)
        .setElasticity(0.5f)
        .setMass(2f)
        .setAllowCollisions(FlixelDirectionFlags3d.UP)
        .setSolid(false);
    assertEquals(3f, camera.getDepth());
    assertTrue(camera.isImmovable());
    assertFalse(camera.isSolid());
  }
}
