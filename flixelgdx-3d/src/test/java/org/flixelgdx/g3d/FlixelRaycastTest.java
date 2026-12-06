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
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.collections.FlixelList;
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.g3d.physics.FlixelPhysics3d;
import org.flixelgdx.g3d.physics.FlixelRaycastHit;
import org.flixelgdx.graphics.FlixelDisplayMode;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelRaycastTest {

  private static final float EPS = 0.001f;

  @TempDir
  Path folder;

  private final FlixelGraphicsManager savedGraphics = Flixel.graphics;
  private final FlixelArray<FlixelScene3d> scenes = new FlixelArray<>(FlixelScene3d[]::new);

  @AfterEach
  void restore() {
    Flixel.graphics = savedGraphics;
    for (int i = 0; i < scenes.getSize(); i++) {
      scenes.get(i).destroy();
    }
  }

  private FlixelScene3d scene(float x, float y, float width, float height) {
    FlixelScene3d scene = new FlixelScene3d(x, y, width, height);
    scenes.add(scene);
    return scene;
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

  private static FlixelModel cube(float x, float y, float z) {
    return new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.unlit(FlixelColor.WHITE), x, y, z);
  }

  private static void assertVector(float x, float y, float z, FlixelVector3 actual) {
    assertEquals(x, actual.x, EPS, "x");
    assertEquals(y, actual.y, EPS, "y");
    assertEquals(z, actual.z, EPS, "z");
  }

  @Test
  void aRaycastPicksTheNearestObjectAndFillsTheHit() {
    FlixelScene3d scene = scene(0f, 0f, 100f, 100f);
    FlixelModel far = cube(0f, 0f, -10f);
    FlixelModel near = cube(0f, 0f, -4f);
    FlixelModel aside = cube(5f, 0f, -2f);
    scene.add(far);
    scene.add(near);
    scene.add(aside);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(scene.raycast(0f, 0f, 0f, 0f, 0f, -2f, 100f, hit));
    assertSame(near, hit.getObject());
    assertEquals(3.5f, hit.getDistance(), EPS);
    assertVector(0f, 0f, -3.5f, hit.getPoint());
    assertVector(0f, 0f, 1f, hit.getNormal());
    assertFalse(hit.isPrecise());
    assertNull(hit.getMesh());
    assertNull(hit.getNode());
    assertEquals(-1, hit.getTriangle());
  }

  @Test
  void aRaycastHonorsTheMaximumDistanceAndClearsTheHitOnAMiss() {
    FlixelScene3d scene = scene(0f, 0f, 100f, 100f);
    scene.add(cube(0f, 0f, -4f));
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 3.5f, hit), "exactly at the maximum distance counts");
    assertFalse(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 3.4f, hit));
    assertFalse(hit.hasHit());
    assertNull(hit.getObject());
    assertFalse(scene.raycast(0f, 0f, 0f, 0f, 0f, 1f, 100f, hit), "the cube is behind the ray");
    assertFalse(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, -1f, hit), "a negative distance finds nothing");
    assertThrows(IllegalArgumentException.class, () -> scene.raycast(0f, 0f, 0f, 0f, 0f, 0f, 10f, hit));
  }

  @Test
  void theFilterAndTheLifecycleFlagsDecideWhichObjectsCount() {
    FlixelScene3d scene = scene(0f, 0f, 100f, 100f);
    FlixelModel near = cube(0f, 0f, -4f);
    FlixelModel far = cube(0f, 0f, -10f);
    FlixelGroup3d<FlixelModel> group = new FlixelGroup3d<>(FlixelModel[]::new);
    group.add(near);
    scene.add(group);
    scene.add(far);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    Predicate<FlixelObject3d> notNear = object -> object != near;
    assertTrue(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 100f, notNear, false, hit));
    assertSame(far, hit.getObject());
    near.setActive(false);
    assertTrue(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 100f, hit));
    assertSame(far, hit.getObject(), "inactive objects are skipped");
    near.setActive(true);
    group.setActive(false);
    assertTrue(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 100f, hit));
    assertSame(far, hit.getObject(), "inactive groups are skipped");
    group.setActive(true);
    near.kill();
    assertTrue(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 100f, hit));
    assertSame(far, hit.getObject(), "dead objects are skipped");
    far.setHitbox(0f, 0f, 0f);
    assertFalse(scene.raycast(0f, 0f, 0f, 0f, 0f, -1f, 100f, hit), "an empty hitbox is never hit");
  }

  @Test
  void aRayStartingInsideAHitboxHitsItAtDistanceZero() {
    FlixelModel model = cube(0f, 0f, 0f);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(FlixelPhysics3d.raycast(model, new FlixelRay(0f, 0f, 0f, 1f, 0f, 0f), 10f, null, false, hit));
    assertEquals(0f, hit.getDistance());
    assertVector(-1f, 0f, 0f, hit.getNormal());
    assertFalse(FlixelPhysics3d.raycast(null, new FlixelRay(), 10f, null, false, hit));
    model.kill();
    assertFalse(FlixelPhysics3d.raycast(model, new FlixelRay(0f, 0f, 0f, 1f, 0f, 0f), 10f, null, false, hit));
  }

  @Test
  void aPreciseRaycastFindsTheTriangleAndItsNormalOnABoxMesh() {
    FlixelScene3d scene = scene(0f, 0f, 100f, 100f);
    FlixelMesh mesh = FlixelMesh.box(2f);
    FlixelModel model = new FlixelModel(mesh, FlixelMaterial.unlit(FlixelColor.WHITE), 0f, 0f, 0f);
    scene.add(model);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(scene.raycast(0.3f, 10f, 0.2f, 0f, -1f, 0f, 100f, null, true, hit));
    assertSame(model, hit.getObject());
    assertTrue(hit.isPrecise());
    assertSame(mesh, hit.getMesh());
    assertNull(hit.getNode());
    assertEquals(9f, hit.getDistance(), EPS);
    assertVector(0f, 1f, 0f, hit.getNormal());
    assertVector(0.3f, 1f, 0.2f, hit.getPoint());
    // The top face is the third face of the box, made of triangles 4 and 5.
    assertTrue(hit.getTriangle() == 4 || hit.getTriangle() == 5, "triangle " + hit.getTriangle());
    assertTrue(scene.raycast(-10f, 0.5f, 0.5f, 1f, 0f, 0f, 100f, null, true, hit));
    assertVector(-1f, 0f, 0f, hit.getNormal());
    assertEquals(9f, hit.getDistance(), EPS);
  }

  @Test
  void aPreciseRaycastFollowsTheModelsTurnAndScale() {
    FlixelScene3d scene = scene(0f, 0f, 100f, 100f);
    FlixelModel model = cube(0f, 0f, 0f).setAngleY(45f).setScale(2f);
    model.updateHitbox();
    scene.add(model);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    // Seen from above, the turned cube is a diamond whose corners reach 1.414 meters along x and z, and its hitbox
    // is the square around that diamond. A ray down through (1.2, 1.2) is inside the square but outside the diamond.
    assertTrue(scene.raycast(1.2f, 10f, 1.2f, 0f, -1f, 0f, 100f, hit), "the hitbox is hit");
    assertFalse(scene.raycast(1.2f, 10f, 1.2f, 0f, -1f, 0f, 100f, null, true, hit), "the turned cube is missed");
    assertTrue(scene.raycast(0.3f, 0f, 10f, 0f, 0f, -1f, 100f, null, true, hit));
    assertEquals(10f - ((float) Math.sqrt(2f) - 0.3f), hit.getDistance(), EPS);
    assertVector(1f / (float) Math.sqrt(2f), 0f, 1f / (float) Math.sqrt(2f), hit.getNormal());
    model.setVisible(false);
    assertFalse(scene.raycast(0.3f, 0f, 10f, 0f, 0f, -1f, 100f, null, true, hit), "a hidden model has no triangles");
    assertTrue(scene.raycast(0.3f, 0f, 10f, 0f, 0f, -1f, 100f, hit), "its hitbox still counts");
  }

  @Test
  void aPreciseRaycastOnAMirroredModelStillFacesTheRay() {
    FlixelModel model = cube(0f, 0f, 0f).setScale(-1f, 1f, 1f);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(model.raycastTriangles(new FlixelRay(0f, 0f, 5f, 0f, 0f, -1f), 100f, hit));
    assertVector(0f, 0f, 1f, hit.getNormal());
    assertEquals(4.5f, hit.getDistance(), EPS);
    assertFalse(model.raycastTriangles(new FlixelRay(0f, 0f, 5f, 0f, 0f, -1f), 4f, new FlixelRaycastHit()));
  }

  @Test
  void aPreciseRaycastFindsTheNodeOfALoadedFile() {
    FlixelAssetManager savedAssets = Flixel.assets;
    FlixelLogger savedLog = TestGltf.quiet();
    Flixel.assets = TestGltf.assets(folder);
    try {
      TestGltf.write(folder, "models/tree.gltf", TestGltf.utf8(TestGltf.hierarchy()));
      FlixelModel model = new FlixelModel().loadModel(TestGltf.file(folder, "models/tree.gltf"));
      FlixelScene3d scene = scene(0f, 0f, 100f, 100f);
      scene.add(model);
      FlixelRaycastHit hit = new FlixelRaycastHit();
      // The door node shows the triangle (1, 2, 0), (3, 2, 0), (1, 4, 0), facing +z.
      assertTrue(scene.raycast(1.5f, 2.5f, 5f, 0f, 0f, -1f, 100f, null, true, hit));
      assertSame(model, hit.getObject());
      assertSame(model.findNode("door"), hit.getNode());
      assertEquals(0, hit.getTriangle());
      assertEquals(5f, hit.getDistance(), EPS);
      assertVector(0f, 0f, 1f, hit.getNormal());
      assertFalse(scene.raycast(2.9f, 3.9f, 5f, 0f, 0f, -1f, 100f, null, true, hit),
          "inside the hitbox, past the edge");
      model.findNode("door").setVisible(false);
      assertFalse(scene.raycast(1.5f, 2.5f, 5f, 0f, 0f, -1f, 100f, null, true, hit), "a hidden node is not hit");
      model.destroy();
    } finally {
      Flixel.assets = savedAssets;
      Flixel.log = savedLog;
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = { false, true })
  void raycastScreenThroughTheCenterOfAFullSceneHitsTheObjectInFront(boolean zeroToOne) {
    useZeroToOne(zeroToOne);
    FlixelScene3d scene = scene(0f, 0f, 320f, 180f);
    FlixelModel model = cube(0f, 0f, 0f);
    scene.add(model);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(scene.raycastScreen(160f, 90f, hit));
    assertSame(model, hit.getObject());
    assertVector(0f, 0f, 0.5f, hit.getPoint());
    assertEquals(5f - FlixelCamera3d.DEFAULT_NEAR - 0.5f, hit.getDistance(), EPS);
    FlixelRay ray = new FlixelRay();
    assertTrue(scene.getScreenRay(160f, 90f, ray));
    assertEquals(-1f, ray.getDirectionZ(), EPS);
    assertEquals(5f - FlixelCamera3d.DEFAULT_NEAR, ray.getOriginZ(), EPS);
    assertFalse(scene.raycastScreen(10f, 10f, hit), "the corner of the view shows nothing");
    assertTrue(scene.raycastScreen(160f, 90f, null, true, hit));
    assertTrue(hit.isPrecise());
  }

  @ParameterizedTest
  @ValueSource(booleans = { false, true })
  void raycastScreenAccountsForASmallerSceneAwayFromTheCorner(boolean zeroToOne) {
    useZeroToOne(zeroToOne);
    FlixelScene3d scene = scene(100f, 50f, 160f, 90f);
    FlixelModel model = cube(0f, 0f, 0f);
    scene.add(model);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(scene.raycastScreen(180f, 95f, hit));
    assertSame(model, hit.getObject());
    assertFalse(scene.raycastScreen(160f, 90f, hit), "the center of the window is not the center of the scene");
    assertFalse(scene.raycastScreen(50f, 95f, hit), "left of the scene");
    assertFalse(scene.raycastScreen(180f, 200f, hit), "below the scene");
    FlixelModel right = cube(2f, 1f, 0f);
    scene.add(right);
    // Where the camera shows the second cube, in the scene's pixels.
    FlixelVector3 projected = new FlixelVector3(2f, 1f, 0.5f).project(scene.getCamera().getCombined());
    float px = 100f + (projected.x + 1f) * 0.5f * 160f;
    float py = 50f + (1f - projected.y) * 0.5f * 90f;
    assertTrue(scene.raycastScreen(px, py, hit));
    assertSame(right, hit.getObject());
    assertTrue(py < 95f, "the cube above the center shows above it, because the 2D world is y-down");
    scene.setAngle(180f);
    assertTrue(scene.raycastScreen(360f - px, 190f - py, hit), "a turned scene turns the point back");
    assertSame(right, hit.getObject());
  }

  @Test
  void raycastScreenWorksWithAnOrthographicCamera() {
    FlixelScene3d scene = scene(0f, 0f, 200f, 100f);
    scene.getCamera().setOrthographic(10f, 0.1f, 50f);
    FlixelModel model = cube(-4f, 2f, 0f);
    scene.add(model);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    // Ten meters tall and twenty wide: (-4, 2) is 60 pixels from the left and 30 from the top.
    assertTrue(scene.raycastScreen(60f, 30f, hit));
    assertSame(model, hit.getObject());
    FlixelRay ray = new FlixelRay();
    assertTrue(scene.getScreenRay(60f, 30f, ray));
    assertEquals(0f, ray.getDirectionX(), EPS);
    assertEquals(-1f, ray.getDirectionZ(), EPS);
    assertEquals(-4f, ray.getOriginX(), EPS);
  }

  @Test
  void aSceneWithoutASizeHasNoScreenRay() {
    FlixelScene3d scene = scene(0f, 0f, 0f, 0f);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertFalse(scene.raycastScreen(0f, 0f, hit));
    assertFalse(scene.getScreenRay(0f, 0f, new FlixelRay()));
  }

  @Test
  void aHitCanBeResetAndSetByHand() {
    FlixelObject3d object = new FlixelObject3d();
    FlixelRaycastHit hit = new FlixelRaycastHit().set(object, 2f, 1f, 2f, 3f, 0f, 1f, 0f);
    assertTrue(hit.hasHit());
    assertEquals(2f, hit.getDistance());
    hit.setTriangle(null, FlixelMesh.box(1f), 3);
    assertTrue(hit.isPrecise());
    hit.reset();
    assertFalse(hit.hasHit());
    assertFalse(hit.isPrecise());
    assertVector(0f, 0f, 0f, hit.getPoint());
  }
}
