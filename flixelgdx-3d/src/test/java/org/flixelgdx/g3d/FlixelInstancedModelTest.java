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

import com.sun.management.ThreadMXBean;

import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.physics.FlixelRaycastHit;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelInstancedModelTest {

  private static final float EPSILON = 1e-5f;

  private static FlixelRenderer3d logging() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    return renderer;
  }

  private static FlixelInstancedModel boxes() {
    return new FlixelInstancedModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE));
  }

  @Test
  void instancesAreAddedSetAndReadBackByIndex() {
    FlixelInstancedModel model = boxes();
    assertEquals(0, model.addInstance(1f, 2f, 3f));
    assertEquals(1, model.addInstance(4f, 5f, 6f, 90f, 2f));
    assertEquals(2, model.getInstanceCount());
    assertEquals(1f, model.getInstanceX(0));
    assertEquals(5f, model.getInstanceY(1));
    assertEquals(6f, model.getInstanceZ(1));
    assertEquals(2f, model.getInstanceScaleX(1));
    model.setInstancePosition(0, -1f, -2f, -3f).setInstanceScale(0, 1f, 3f, 4f);
    assertEquals(-3f, model.getInstanceZ(0));
    assertEquals(3f, model.getInstanceScaleY(0));
    assertEquals(4f, model.getInstanceScaleZ(0));
    FlixelQuaternion turned = model.getInstanceRotation(1, new FlixelQuaternion());
    assertTrue(turned.isSameRotation(new FlixelQuaternion().setFromEuler(0f, 90f, 0f), EPSILON));
    model.setInstanceAngles(0, 0f, 0f, 45f);
    assertTrue(model.getInstanceRotation(0, turned).isSameRotation(new FlixelQuaternion().setFromEuler(0f, 0f, 45f),
        EPSILON));
    model.setInstanceAnglesRad(0, (float) Math.PI, 0f, 0f);
    assertTrue(model.getInstanceRotation(0, turned).isSameRotation(new FlixelQuaternion().setFromEuler(180f, 0f, 0f),
        EPSILON));
    model.setInstanceRotation(0, new FlixelQuaternion(0f, 0f, 0f, 2f));
    assertEquals(1f, model.getInstanceRotation(0, turned).w, EPSILON, "the rotation is normalized");
    FlixelColor color = model.getInstanceColor(0, new FlixelColor());
    assertEquals(1f, color.getRed(), "new instances are white");
    model.setInstanceColor(0, FlixelColor.RED);
    model.getInstanceColor(0, color);
    assertEquals(1f, color.getRed());
    assertEquals(0f, color.getGreen());
    assertThrows(IndexOutOfBoundsException.class, () -> model.getInstanceX(2));
    assertThrows(IndexOutOfBoundsException.class, () -> model.setInstancePosition(-1, 0f, 0f, 0f));
    assertThrows(IllegalArgumentException.class, () -> model.ensureCapacity(-1));
    model.destroy();
  }

  @Test
  void eachRowHoldsTheFirstThreeRowsOfTheInstanceMatrixAndItsTint() {
    FlixelInstancedModel model = boxes();
    model.addInstance(0f, 0f, 0f);
    model.setInstancePosition(0, 1f, 2f, 3f).setInstanceAngles(0, 10f, 20f, 30f).setInstanceScale(0, 2f, 3f, 4f)
        .setInstanceColor(0, 0.1f, 0.2f, 0.3f, 0.4f);
    FlixelMatrix expected = FlixelMatrix3d.compose(1f, 2f, 3f, new FlixelQuaternion().setFromEuler(10f, 20f, 30f),
        2f, 3f, 4f, new FlixelMatrix());
    float[] rows = model.getInstances().getData();
    for (int row = 0; row < 3; row++) {
      for (int column = 0; column < 4; column++) {
        assertEquals(expected.val[column * 4 + row], rows[row * 4 + column], EPSILON, "row " + row + " col " + column);
      }
    }
    assertEquals(0.1f, rows[12]);
    assertEquals(0.4f, rows[15]);
    model.destroy();
  }

  @Test
  void theArraysGrowOnlyWhenNeededAndOnlyChangedRowsWaitForUpload() {
    FlixelInstancedModel model = boxes().ensureCapacity(100);
    int capacity = model.getCapacity();
    assertTrue(capacity >= 100);
    for (int i = 0; i < capacity; i++) {
      model.addInstance(i, 0f, 0f);
    }
    assertEquals(capacity, model.getCapacity(), "filling the capacity does not grow it");
    model.addInstance(0f, 0f, 0f);
    assertEquals(capacity * 2, model.getCapacity());
    FlixelInstanceBuffer buffer = model.getInstances();
    buffer.clear();
    for (int i = 0; i < 10; i++) {
      model.addInstance(i, 0f, 0f);
    }
    assertEquals(0, buffer.getDirtyStart());
    assertEquals(10, buffer.getDirtyEnd());
    buffer.markAllChanged();
    buffer.clear();
    for (int i = 0; i < 10; i++) {
      model.addInstance(i, 0f, 0f);
    }
    // Pretend the rows were uploaded, then change two of them.
    buffer.clear();
    for (int i = 0; i < 10; i++) {
      buffer.add();
    }
    model.setInstanceColor(7, FlixelColor.BLUE);
    model.setInstancePosition(4, 0f, 1f, 0f);
    assertEquals(4, buffer.getDirtyStart());
    assertEquals(8, buffer.getDirtyEnd());
    model.destroy();
  }

  @Test
  void removingMovesTheLastInstanceIntoTheHole() {
    FlixelInstancedModel model = boxes();
    model.addInstance(0f, 0f, 0f);
    model.addInstance(1f, 0f, 0f);
    model.addInstance(2f, 0f, 0f, 0f, 3f);
    assertEquals(2, model.removeInstance(0));
    assertEquals(2, model.getInstanceCount());
    assertEquals(2f, model.getInstanceX(0));
    assertEquals(3f, model.getInstanceScaleY(0));
    assertEquals(1, model.removeInstance(1));
    assertEquals(1, model.getInstanceCount());
    model.clearInstances();
    assertEquals(0, model.getInstanceCount());
    assertTrue(model.getInstanceBounds(new FlixelBox3()).isEmpty());
    model.destroy();
  }

  @Test
  void theBoundsSurroundEveryTurnedAndScaledInstance() {
    FlixelInstancedModel model = boxes();
    model.addInstance(10f, 0f, 0f);
    model.addInstance(-5f, 1f, 0f, 45f, 2f);
    FlixelBox3 box = model.getInstanceBounds(new FlixelBox3());
    float reach = (float) Math.sqrt(2.0);
    assertEquals(-5f - reach, box.getMinX(), 1e-4f);
    assertEquals(10.5f, box.getMaxX(), 1e-4f);
    assertEquals(2f, box.getMaxY(), 1e-4f);
    assertEquals(-reach, box.getMinZ(), 1e-4f);
    model.setInstancePosition(0, 0f, 0f, 0f);
    assertEquals(0.5f, model.getInstanceBounds(box).getMaxX(), 1e-4f, "measured again after a move");
    model.destroy();
  }

  @Test
  void allInstancesOfAMeshAreOneDrawAndTheModelIsCulledAsAWhole() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    scene.getCamera().setPosition(0f, 0f, 10f).lookAt(0f, 0f, 0f);
    FlixelInstancedModel model = boxes();
    for (int i = 0; i < 500; i++) {
      model.addInstance(i % 10, 0f, -(i / 10f));
    }
    scene.add(model);
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    assertEquals(1, renderer.drawLog.getSize(), "500 instances are one draw");
    assertEquals(1, scene.getDrawnCount());
    for (int i = 0; i < 500; i++) {
      model.setInstancePosition(i, 0f, 0f, 100f + i);
    }
    renderer.drawLog.clear();
    renderer.countScene(scene);
    assertEquals(0, renderer.drawLog.getSize(), "every instance is behind the camera");
    assertEquals(1, scene.getCulledCount());
    model.setInstancePosition(250, 0f, 0f, 0f);
    renderer.drawLog.clear();
    renderer.countScene(scene);
    assertEquals(1, renderer.drawLog.getSize(), "one instance in view draws the whole batch");
    model.setVisible(false);
    renderer.drawLog.clear();
    renderer.countScene(scene);
    assertEquals(0, renderer.drawLog.getSize());
    scene.destroy();
  }

  @Test
  void blendedInstancesAreSortedAsOneMeshAndNeverOutlined() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelMaterial glass = FlixelMaterial.unlit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    FlixelMaterial near = FlixelMaterial.unlit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    FlixelMaterial outlined = FlixelMaterial.toon(FlixelColor.WHITE).setOutline(FlixelColor.BLACK, 0.1f);
    FlixelInstancedModel far = new FlixelInstancedModel(FlixelMesh.box(1f), glass);
    far.addInstance(0f, 0f, -20f);
    far.addInstance(1f, 0f, -22f);
    FlixelInstancedModel solid = new FlixelInstancedModel(FlixelMesh.box(1f), outlined);
    solid.addInstance(0f, 0f, -5f);
    scene.add(new FlixelModel(FlixelMesh.box(1f), near, 0f, 0f, -2f));
    scene.add(far);
    scene.add(solid);
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    assertEquals(3, renderer.drawLog.getSize());
    assertSame(outlined, renderer.drawLog.get(0));
    assertSame(glass, renderer.drawLog.get(1), "the far batch is drawn before the near glass");
    assertSame(near, renderer.drawLog.get(2));
    assertEquals(0, renderer.getOutlineCount(), "instanced draws get no outline");
    scene.destroy();
  }

  @Test
  void aRayFindsTheNearestInstanceAndSaysWhichOne() {
    FlixelInstancedModel model = boxes();
    model.addInstance(0f, 0f, -10f);
    model.addInstance(0f, 0f, -5f, 0f, 2f);
    model.addInstance(5f, 0f, -3f);
    model.setPosition(0f, 1f, 0f);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    FlixelRay ray = new FlixelRay().set(0f, 1f, 0f, 0f, 0f, -1f);
    assertTrue(model.raycastInstances(ray, 100f, hit));
    assertEquals(1, hit.getInstance());
    assertSame(model, hit.getObject());
    assertEquals(4f, hit.getDistance(), 1e-4f);
    assertEquals(1f, hit.getNormal().z, 1e-4f);
    assertFalse(model.raycastInstances(ray, 3f, hit), "too short");
    assertEquals(-1, hit.getInstance());
    assertFalse(model.raycastInstances(new FlixelRay().set(0f, 50f, 0f, 0f, 1f, 0f), 100f, hit));
    model.setInstanceScale(1, 0f);
    assertTrue(model.raycastInstances(ray, 100f, hit), "a squashed instance is skipped");
    assertEquals(0, hit.getInstance());
    assertEquals(9.5f, hit.getDistance(), 1e-4f);
    hit.set(model, 1f, 0f, 0f, 0f, 0f, 1f, 0f);
    assertEquals(-1, hit.getInstance(), "a new hit forgets the instance");
    model.destroy();
  }

  @Test
  void aLoadedFileBakesEachNodeTransformIntoItsOwnMeshCopy() {
    FlixelInstancedModel model = new FlixelInstancedModel()
        .loadModel(TestGltf.file("models/instanced.gltf", TestGltf.utf8(TestGltf.hierarchy())));
    assertEquals(1, model.getMeshCount(), "the node outside the scene is not drawn");
    FlixelMesh baked = model.getMesh(0);
    // The body moves by 1 on x and scales by 2, and the door moves by 1 on y inside it.
    assertEquals(1f, baked.getVertices()[0], EPSILON);
    assertEquals(2f, baked.getVertices()[1], EPSILON);
    assertEquals(3f, baked.getVertices()[FlixelMesh.FLOATS_PER_VERTEX], EPSILON);
    assertSame(model.getModelData().getPrimitiveMaterial(0), model.getMaterial(0));
    FlixelMaterial paint = FlixelMaterial.unlit(FlixelColor.RED);
    model.setMaterial(paint);
    assertSame(paint, model.getMaterial(0));
    model.destroy();
    assertTrue(baked.isDestroyed(), "the baked copy belongs to the model");
    assertNull(model.getModelData());
    assertEquals(0, model.getMeshCount());
  }

  @Test
  void aMirroringBakeFlipsTheTrianglesAndTheTangents() {
    FlixelMesh source = FlixelMesh.box(1f).generateTangents();
    FlixelMatrix flip = new FlixelMatrix();
    flip.val[0] = -1f;
    FlixelMesh baked = FlixelInstancedModel.bake(source, flip);
    assertEquals(source.getIndices()[1], baked.getIndices()[2]);
    assertEquals(source.getIndices()[2], baked.getIndices()[1]);
    assertEquals(-source.getVertices()[0], baked.getVertices()[0], EPSILON);
    assertEquals(-source.getVertices()[3], baked.getVertices()[3], EPSILON, "normals mirror too");
    assertEquals(-source.getTangents()[3], baked.getTangents()[3], EPSILON);
    FlixelInstancedModel model = new FlixelInstancedModel(source, FlixelMaterial.lit(FlixelColor.WHITE));
    model.destroy();
    assertFalse(source.isDestroyed(), "a mesh that was given is never destroyed");
  }

  @Test
  void updatingTenThousandInstancesEveryFrameAllocatesNothing() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelInstancedModel model = boxes().ensureCapacity(10_000);
    for (int i = 0; i < 10_000; i++) {
      model.addInstance(i % 100, 0f, -(i / 100f));
    }
    scene.add(model);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    for (int frame = 0; frame < 20; frame++) {
      moveAll(model, frame);
      renderer.countScene(scene);
    }
    ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    long before = bean.getCurrentThreadAllocatedBytes();
    for (int frame = 0; frame < 30; frame++) {
      moveAll(model, frame);
      renderer.countScene(scene);
    }
    long used = bean.getCurrentThreadAllocatedBytes() - before;
    assertEquals(1, scene.getDrawnCount());
    assertTrue(used < 4096, "30 frames of 10000 moving instances allocated " + used + " bytes");
    scene.destroy();
  }

  private static void moveAll(FlixelInstancedModel model, int frame) {
    for (int i = 0, n = model.getInstanceCount(); i < n; i++) {
      model.setInstancePosition(i, i % 100, frame * 0.01f, -(i / 100f));
      model.setInstanceAngles(i, 0f, frame + i, 0f);
    }
  }
}
