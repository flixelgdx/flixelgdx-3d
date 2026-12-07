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
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.math.FlixelMatrix;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelModelSkinTest {

  private static final float EPSILON = 1e-4f;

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

  private FlixelModel load(String json) {
    TestGltf.write(folder, "models/strip.gltf", TestGltf.utf8(json));
    return new FlixelModel().loadModel(TestGltf.file(folder, "models/strip.gltf"));
  }

  // Where a point of the mesh lands in the world: the body node's world matrix times one joint matrix.
  private static FlixelVector3 skinned(FlixelModel model, int joint, float x, float y, float z) {
    FlixelMatrix matrix = new FlixelMatrix();
    System.arraycopy(model.getJointMatrices(1), joint * 16, matrix.val, 0, 16);
    return new FlixelVector3(x, y, z).transformPoint(matrix).transformPoint(model.getNode(1).getWorldMatrix());
  }

  @Test
  void jointMatricesCarryTheMeshToWhereItsJointsMovedIt() {
    FlixelModel model = load(TestGltf.skinnedStrip(false, "")).setPosition(5f, 0f, 0f);
    // The body node's own transform must not move a skinned mesh, as glTF asks.
    model.findNode("body").setPosition(0f, 0f, 3f);
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 64f);
    scene.add(model);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.countScene(scene);
    FlixelVector3 rest = skinned(model, 1, -0.5f, 2f, 0f);
    assertEquals(4.5f, rest.x, EPSILON);
    assertEquals(2f, rest.y, EPSILON);
    assertEquals(0f, rest.z, EPSILON, "the body node's offset is cancelled");

    model.animation.play("Bend", false);
    model.update(1f);
    renderer.countScene(scene);
    // The lower joint turned a quarter around +z at y = 1, so the top corner (-0.5, 2) swings to (-1, 0.5).
    FlixelVector3 top = skinned(model, 1, -0.5f, 2f, 0f);
    assertEquals(4f, top.x, EPSILON);
    assertEquals(0.5f, top.y, EPSILON);
    assertEquals(0f, top.z, EPSILON);
    FlixelVector3 bottom = skinned(model, 0, 0.5f, 0f, 0f);
    assertEquals(5.5f, bottom.x, EPSILON, "the upper joint did not move");
    assertEquals(0f, bottom.y, EPSILON);

    FlixelBox3 bounds = model.getSkinBounds(1);
    assertNotNull(bounds);
    // The bounds are in the body node's space, which is 3 meters forward of the model.
    assertTrue(bounds.contains(-1f, 0.5f, -3f), bounds.toString());
    assertTrue(bounds.contains(0.5f, 0f, -3f), bounds.toString());
    assertEquals(-1f, bounds.getMinX(), EPSILON, "the turned top row lies along x = -1");
    assertEquals(1.5f, bounds.getMaxY(), EPSILON, "the turned top row reaches y = 1.5");
    scene.destroy();
  }

  @Test
  void jointMatricesAreWorkedOutOncePerFrameInTheSameArray() {
    FlixelModel model = load(TestGltf.skinnedStrip(true, ""));
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 64f);
    scene.add(model);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    renderer.countScene(scene);
    float[] palette = model.getJointMatrices(1);
    assertNotNull(palette);
    assertEquals(32, palette.length);
    assertEquals(1, renderer.drawLog.getSize());
    model.findNode("lower").setAngleZ(90f);
    model.draw3d(renderer);
    assertEquals(1f, palette[16], EPSILON, "the same frame reuses the matrices it already worked out");
    renderer.countScene(scene);
    assertSame(palette, model.getJointMatrices(1), "nothing is allocated per frame");
    assertEquals(0f, palette[16], EPSILON, "the next frame sees the turned joint");
    scene.destroy();
  }

  @Test
  void aSkinWithTooManyJointsIsDrawnUnbent() {
    StringBuilder joints = new StringBuilder("2");
    for (int i = 1; i <= FlixelWgsl3d.MAX_JOINTS; i++) {
      joints.append(",3");
    }
    String json = TestGltf.skinnedStrip(false, "").replaceAll("\"inverseBindMatrices\":\\d+", "\"name\":\"big\"")
        .replace("\"joints\":[2,3]", "\"joints\":[" + joints + "]");
    FlixelModel model = load(json);
    assertEquals(FlixelWgsl3d.MAX_JOINTS + 1, model.getModelData().getSkinJointCount(0));
    assertNull(model.getJointMatrices(1));
    assertNull(model.getSkinBounds(1));
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 64f);
    scene.add(model);
    renderer.countScene(scene);
    assertEquals(1, renderer.drawLog.getSize(), "it is still drawn");
    scene.destroy();
  }

  @Test
  void aSquashedBodyNodeDrawsNothing() {
    FlixelModel model = load(TestGltf.skinnedStrip(false, ""));
    model.findNode("body").setScale(0f);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 64f);
    scene.add(model);
    renderer.countScene(scene);
    assertEquals(0, renderer.drawLog.getSize());
    scene.destroy();
  }

  @Test
  void theVertexLayoutAndEntryPointFollowTheMeshAndTheShader() {
    FlixelMesh plain = new FlixelMesh(new float[24], new int[] { 0, 1, 2 });
    FlixelMesh skinned = new FlixelMesh(new float[24], new int[] { 0, 1, 2 }, null, new short[12], new float[12]);
    FlixelMesh both = new FlixelMesh(new float[24], new int[] { 0, 1, 2 }, new float[12], new short[12],
        new float[12]);
    assertEquals(FlixelRenderer3d.LAYOUT_PLAIN, FlixelRenderer3d.layoutOf(plain, 0L));
    assertEquals(FlixelRenderer3d.LAYOUT_PLAIN, FlixelRenderer3d.layoutOf(skinned, -1L), "no joint matrices");
    assertEquals(FlixelRenderer3d.LAYOUT_SKINNED, FlixelRenderer3d.layoutOf(skinned, 0L));
    assertEquals(FlixelRenderer3d.LAYOUT_SKINNED_TANGENT, FlixelRenderer3d.layoutOf(both, 256L));
    assertEquals(FlixelRenderer3d.LAYOUT_TANGENT, FlixelRenderer3d.layoutOf(both, -1L));

    FlixelShader3d lit = FlixelShader3d.lit();
    assertEquals(FlixelWgsl3d.DEFAULT_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_PLAIN));
    assertEquals(FlixelWgsl3d.TANGENT_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_TANGENT));
    assertEquals(FlixelWgsl3d.DEFAULT_SKINNED_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_SKINNED));
    assertEquals(FlixelWgsl3d.SKINNED_TANGENT_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_SKINNED_TANGENT));
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE);
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelRenderer3d.vertexEntryFor(wave, FlixelRenderer3d.LAYOUT_SKINNED),
        "a custom vs_main without a vs_skinned draws skinned meshes unbent");
    FlixelShader3d outline = FlixelShader3d.outline();
    assertEquals(FlixelWgsl3d.SKINNED_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(outline, FlixelRenderer3d.LAYOUT_SKINNED_TANGENT));
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelRenderer3d.vertexEntryFor(outline, FlixelRenderer3d.LAYOUT_TANGENT));
  }

  @Test
  void differentLayoutsGetDifferentPipelineKeys() {
    FlixelShader3d lit = FlixelShader3d.lit();
    long plain = FlixelRenderer3d.pipelineKey(lit, FlixelRenderer3d.LAYOUT_PLAIN, FlixelRenderer3d.CULL_BACK, false,
        FlixelMaterial.AlphaMode.OPAQUE);
    long skinned = FlixelRenderer3d.pipelineKey(lit, FlixelRenderer3d.LAYOUT_SKINNED, FlixelRenderer3d.CULL_BACK,
        false, FlixelMaterial.AlphaMode.OPAQUE);
    long both = FlixelRenderer3d.pipelineKey(lit, FlixelRenderer3d.LAYOUT_SKINNED_TANGENT,
        FlixelRenderer3d.CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE);
    assertTrue(plain != skinned && skinned != both && plain != both);
  }
}
