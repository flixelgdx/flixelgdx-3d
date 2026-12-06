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
import org.flixelgdx.asset.FlixelNoopAssetManager;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelModelTest {

  @TempDir
  Path folder;

  private FlixelAssetManager savedAssets;
  private FlixelLogger savedLog;

  @BeforeEach
  void install() {
    savedAssets = Flixel.assets;
    savedLog = TestGltf.quiet();
    Flixel.assets = TestGltf.assets(folder);
  }

  @AfterEach
  void restore() {
    Flixel.assets = savedAssets;
    Flixel.log = savedLog;
  }

  private FlixelModel load(String path, String json) {
    TestGltf.write(folder, path, TestGltf.utf8(json));
    return new FlixelModel().loadModel(TestGltf.file(folder, path));
  }

  @Test
  void aModelDrawsItsMeshWithItsMaterialOnlyWhenItHasBothAndIsVisible() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = FlixelMaterial.unlit(FlixelColor.RED);
    FlixelModel model = new FlixelModel(mesh, material);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount());
    model.setVisible(false);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "a hidden model draws nothing");
    model.setVisible(true);
    model.setMesh(null).draw3d(renderer);
    model.setMesh(mesh).setMaterial(null).draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "a model without a mesh or a material draws nothing");
  }

  @Test
  void typedSettersKeepTheChainOnTheModel() {
    FlixelModel model = new FlixelModel(null, null, 1f, 2f, 3f)
        .setPosition(1f, 2f, 3f)
        .setX(4f)
        .setY(5f)
        .setZ(6f)
        .translate(1f, 1f, 1f)
        .setScale(2f)
        .setScale(2f, 2f, 2f)
        .setRotation(new FlixelQuaternion())
        .rotate(0f, 1f, 0f, 45f)
        .rotateRad(0f, 1f, 0f, 0f)
        .setAngles(0f, 10f, 0f)
        .setAnglesRad(0f, 0f, 0f)
        .setAngleX(1f)
        .setAngleXRad(0f)
        .setAngleY(2f)
        .setAngleYRad(0f)
        .setAngleZ(3f)
        .setAngleZRad(0f)
        .setVelocity(1f, 0f, 0f)
        .lookAt(0f, 0f, 0f);
    assertEquals(5f, model.getX());
    assertEquals(2f, model.getScaleY());
    assertEquals(1f, model.getVelocityX());
  }

  @Test
  void destroyingLetsGoOfTheSharedMeshAndMaterialWithoutDestroyingThem() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = new FlixelMaterial();
    FlixelModel model = new FlixelModel(mesh, material);
    assertSame(mesh, model.getMesh());
    assertSame(material, model.getMaterial());
    model.destroy();
    assertNull(model.getMesh());
    assertNull(model.getMaterial());
    assertEquals(false, mesh.isDestroyed());
    assertEquals(false, material.isDestroyed());
  }

  @Test
  void aLoadedModelPlacesEachNodeBelowItsParentAndTheModel() {
    FlixelModel model = load("models/tree.gltf", TestGltf.hierarchy()).setPosition(0f, 0f, -5f);
    assertEquals(3, model.getNodeCount());
    FlixelModelNode body = model.findNode("body");
    FlixelModelNode door = model.findNode("door");
    assertNotNull(body);
    assertNotNull(door);
    assertNull(model.findNode("window"));
    assertSame(door, model.getNode(1));
    assertSame(model, door.getModel());
    assertEquals("door", door.getName());
    assertEquals(1, door.getIndex());
    assertEquals(0, door.getMesh());
    assertEquals(-1, body.getMesh());
    assertEquals(2f, body.getScaleX());
    FlixelVector3 where = door.getWorldPosition(new FlixelVector3());
    assertEquals(1f, where.x, 1e-5f);
    assertEquals(2f, where.y, 1e-5f, "the door's 1 meter up is scaled by the body");
    assertEquals(-5f, where.z, 1e-5f);
    model.translate(1f, 0f, 0f);
    door.setPosition(0f, 0f, 0f);
    door.getWorldPosition(where);
    assertEquals(2f, where.x, 1e-5f, "moving the model moves its nodes");
    assertEquals(0f, where.y, 1e-5f);
  }

  @Test
  void aLoadedModelDrawsTheMeshesOfItsVisibleSceneNodes() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    FlixelModel model = load("models/tree.gltf", TestGltf.hierarchy());
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "the spare node is outside the scene");
    model.findNode("door").setVisible(false);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "a hidden node is not drawn");
    model.findNode("door").setVisible(true);
    model.findNode("body").setVisible(false);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "hiding a node hides the nodes below it");
    model.findNode("body").setVisible(true);
    model.setVisible(false);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount());
    model.setVisible(true);
    model.draw3d(renderer);
    assertEquals(2, renderer.getDrawCount());
  }

  @Test
  void materialsCanBeReplacedOnTheWholeModelOrOneMesh() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    FlixelModel model = load("models/tree.gltf", TestGltf.hierarchy());
    FlixelModelData data = model.getModelData();
    assertNotNull(data);
    assertEquals(1, model.getMeshCount());
    assertEquals(0, model.getMaterialCount());
    assertNull(model.getMesh());
    FlixelMaterial red = FlixelMaterial.unlit(FlixelColor.RED);
    assertSame(model, model.setMaterial(red));
    assertSame(red, model.getMaterial());
    model.setMaterial("shape", null);
    model.setMaterial("shape", FlixelMaterial.lit(FlixelColor.BLUE)).setMaterial(null);
    assertNull(model.getMaterial());
    assertThrows(IllegalArgumentException.class, () -> model.setMaterial("wheel", red));
    assertThrows(IllegalArgumentException.class, () -> new FlixelModel().setMaterial("shape", red));
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount());
    assertFalse(data.getPrimitiveMaterial(0).isDestroyed(), "replacing a material does not destroy the file's");
  }

  @Test
  void loadingAgainOrSettingAMeshReplacesTheFile() {
    FlixelModel model = load("models/tree.gltf", TestGltf.hierarchy());
    FlixelModelNode oldDoor = model.findNode("door");
    load("models/tri.gltf", TestGltf.triangle());
    model.loadModel(TestGltf.file(folder, "models/tri.gltf"));
    assertEquals(1, model.getNodeCount());
    assertNull(model.findNode("door"));
    assertNotNull(oldDoor);
    assertEquals(2, Flixel.assets.peek("models/tri.gltf").getRefCount(), "both models hold the file");
    assertEquals(0, Flixel.assets.peek("models/tree.gltf").getRefCount(), "the first file was released");
    FlixelMesh box = FlixelMesh.box(1f);
    model.setMesh(box);
    assertNull(model.getModelData());
    assertEquals(0, model.getNodeCount());
    assertEquals(1, model.getMeshCount());
    assertEquals(0, model.getMaterialCount());
    assertSame(box, model.getMesh());
  }

  @Test
  void aBrokenFileThrowsTheGltfErrorWithItsName() {
    TestGltf.write(folder, "models/broken.gltf", TestGltf.utf8("{\"asset\":{\"version\":\"1.0\"}}"));
    FlixelGltfException e = assertThrows(FlixelGltfException.class,
        () -> new FlixelModel().loadModel(TestGltf.file(folder, "models/broken.gltf")));
    assertTrue(e.getMessage().contains("'models/broken.gltf'"));
    assertTrue(e.getMessage().contains("only glTF 2.0"));
  }

  @Test
  void withoutAnAssetManagerTheModelKeepsItsOwnCopy() {
    Flixel.assets = FlixelNoopAssetManager.INSTANCE;
    FlixelModel model = new FlixelModel().loadModel(TestGltf.file("models/tri.gltf",
        TestGltf.utf8(TestGltf.triangle())));
    FlixelModelData data = model.getModelData();
    assertNotNull(data);
    model.destroy();
    assertTrue(data.isDestroyed(), "a copy owned by the model is destroyed with it");
    assertNull(model.getModelData());
    assertEquals(0, model.getNodeCount());
  }
}
