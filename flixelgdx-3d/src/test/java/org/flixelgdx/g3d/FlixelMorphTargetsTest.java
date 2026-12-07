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
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.physics.FlixelRaycastHit;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelMorphTargetsTest {

  private static final float EPSILON = 1e-5f;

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

  /**
   * A triangle facing +z with two morph targets: Lift moves every vertex 1 meter along +z and turns the normals toward
   * +x, and Slide moves every vertex 1 meter along +x. The node's own weights are (0.5, 0) and the mesh's defaults
   * (0, 0); the clip Blink drives Lift from 0 to 1 in one second.
   */
  static String morphedTriangle(boolean normals, String nodeWeights) {
    TestGltf.Data data = new TestGltf.Data();
    int positions = data.floats("VEC3", 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    int normalAccessor = data.floats("VEC3", 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f);
    int lift = data.floats("VEC3", 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f);
    int turn = data.floats("VEC3", 1f, 0f, -1f, 1f, 0f, -1f, 1f, 0f, -1f);
    int slide = data.floats("VEC3", 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f);
    int times = data.floats("SCALAR", 0f, 1f);
    int blink = data.floats("SCALAR", 0f, 0f, 1f, 0f);
    String mesh = "{\"primitives\":[{\"attributes\":{\"POSITION\":" + positions
        + (normals ? ",\"NORMAL\":" + normalAccessor : "") + "},\"targets\":[{\"POSITION\":" + lift + ",\"NORMAL\":"
        + turn + "},{\"POSITION\":" + slide + "}]}],\"weights\":[0,0]}";
    return data.json("{\"name\":\"face\",\"mesh\":0" + nodeWeights + "}", mesh,
        ",\"animations\":[{\"name\":\"Blink\",\"samplers\":[{\"input\":" + times + ",\"output\":" + blink
            + "}],\"channels\":[{\"sampler\":0,\"target\":{\"node\":0,\"path\":\"weights\"}}]}]");
  }

  private FlixelModel load(String json) {
    TestGltf.write(folder, "models/face.gltf", TestGltf.utf8(json));
    return new FlixelModel().loadModel(TestGltf.file(folder, "models/face.gltf"));
  }

  @Test
  void blendingAddsTheWeightedDeltasAndNormalizesTheNormals() {
    float[] vertices = { 0f, 0f, 0f, 0f, 0f, 1f, 0.25f, 0.75f };
    float[] tangents = { 1f, 0f, 0f, -1f };
    FlixelMorphTargets targets = new FlixelMorphTargets(
        new float[][] { { 0f, 2f, 0f }, { 1f, 0f, 0f } },
        new float[][] { { 1f, 0f, -1f }, null },
        new float[][] { { -1f, 1f, 0f }, null });
    float[] out = new float[8];
    float[] outTangents = new float[4];
    targets.apply(vertices, tangents, new float[] { 9f, 0.5f, 0.25f }, 1, out, outTangents, new int[8]);
    assertArrayEquals(new float[] { 0.25f, 1f, 0f }, new float[] { out[0], out[1], out[2] }, EPSILON);
    float n = (float) Math.sqrt(0.5f * 0.5f + 0.5f * 0.5f);
    assertArrayEquals(new float[] { 0.5f / n, 0f, 0.5f / n }, new float[] { out[3], out[4], out[5] }, EPSILON,
        "the normal turned half way to +x and is 1 long again");
    assertArrayEquals(new float[] { 0.25f, 0.75f }, new float[] { out[6], out[7] }, "texture coordinates stay");
    assertArrayEquals(new float[] { 0.5f / n, 0.5f / n, 0f, -1f }, outTangents, EPSILON, "the handedness stays");
    assertEquals(2, targets.getCount());
    assertNull(targets.getNormals(1));
  }

  @Test
  void onlyTheEightLargestWeightsAreBlended() {
    int count = 12;
    float[][] positions = new float[count][];
    for (int t = 0; t < count; t++) {
      positions[t] = new float[] { 1f, 0f, 0f };
    }
    FlixelMorphTargets targets = new FlixelMorphTargets(positions, new float[count][], new float[count][]);
    float[] weights = { 0.01f, 1f, -2f, 0.02f, 3f, 4f, 0f, 5f, 6f, 7f, 8f, 0.03f };
    int[] picked = new int[8];
    assertEquals(8, FlixelMorphTargets.pick(weights, 0, count, picked));
    assertArrayEquals(new int[] { 10, 9, 8, 7, 5, 4, 2, 1 }, picked, "largest first, the sign does not count");
    float[] out = new float[8];
    targets.apply(new float[8], null, weights, 0, out, null, picked);
    assertEquals(8f + 7f + 6f + 5f + 4f + 3f - 2f + 1f, out[0], EPSILON, "the three smallest weights are left out");
    assertEquals(0, FlixelMorphTargets.pick(new float[] { 0f, 0f }, 0, 2, picked));
    assertEquals(2, FlixelMorphTargets.pick(new float[] { 1f, 1f }, 0, 2, picked));
    assertArrayEquals(new int[] { 0, 1 }, new int[] { picked[0], picked[1] }, "equal weights keep their order");
  }

  @Test
  void theFileGivesTheDeltasAndTheDefaultWeights() {
    FlixelGltf gltf = TestGltf.parse(morphedTriangle(true, ",\"weights\":[0.5,0]"));
    FlixelMorphTargets targets = gltf.primitives[0].targets();
    assertNotNull(targets);
    assertEquals(2, targets.getCount());
    assertArrayEquals(new float[] { 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f }, targets.getPositions(0));
    assertNotNull(targets.getNormals(0));
    assertNull(targets.getNormals(1));
    assertArrayEquals(new float[] { 0f, 0f }, gltf.meshes[0].weights());
    assertArrayEquals(new float[] { 0.5f, 0f }, gltf.nodes[0].weights());
    FlixelModelData data = new FlixelModelData(gltf, Flixel.assets);
    assertArrayEquals(new float[] { 0.5f, 0f }, data.getRestWeights(), "the node's own weights win");
    assertNotNull(data.getMorphTargets(0));
    data.destroy();
  }

  @Test
  void flatNormalsKeepThePositionDeltasButNotTheNormalOnes() {
    FlixelGltf gltf = TestGltf.parse(morphedTriangle(false, ""));
    FlixelMorphTargets targets = gltf.primitives[0].targets();
    assertNotNull(targets);
    assertEquals(9, targets.getPositions(1).length);
    assertNull(targets.getNormals(0));
  }

  @Test
  void brokenWeightsFailWithAClearMessage() {
    FlixelGltfException e = assertThrows(FlixelGltfException.class,
        () -> TestGltf.parse(morphedTriangle(true, ",\"weights\":[1]")));
    assertTrue(e.getMessage().contains("weights must be an array of 2 numbers"), e.getMessage());
    String noMesh = morphedTriangle(true, "").replace("{\"name\":\"face\",\"mesh\":0}",
        "{\"name\":\"face\",\"mesh\":0,\"children\":[1]},{\"name\":\"empty\",\"weights\":[1]}");
    e = assertThrows(FlixelGltfException.class, () -> TestGltf.parse(noMesh));
    assertTrue(e.getMessage().contains("has morph target weights but no mesh"), e.getMessage());
  }

  @Test
  void aModelBlendsItsOwnCopyOfTheMeshWhenItsWeightsChange() {
    FlixelModel model = load(morphedTriangle(true, ",\"weights\":[0.5,0]"));
    FlixelModel other = load(morphedTriangle(true, ",\"weights\":[0.5,0]"));
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    model.draw3d(renderer);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    FlixelRay ray = new FlixelRay().set(0.25f, 0.25f, 5f, 0f, 0f, -1f);
    assertTrue(model.raycastTriangles(ray, 100f, hit));
    assertEquals(4.5f, hit.getDistance(), EPSILON, "the triangle was lifted half a meter");
    model.findNode("face").setMorphWeight(0, 1f).setMorphWeight(1, 1f);
    assertTrue(model.raycastTriangles(ray.set(1.25f, 0.25f, 5f, 0f, 0f, -1f), 100f, hit));
    assertEquals(4f, hit.getDistance(), EPSILON, "lifted a meter and slid a meter along x");
    assertEquals(1f, model.updateHitbox().getHitboxOffsetZ(), EPSILON, "the hitbox follows the blended shape");
    assertTrue(other.raycastTriangles(ray.set(0.25f, 0.25f, 5f, 0f, 0f, -1f), 100f, hit));
    assertEquals(4.5f, hit.getDistance(), EPSILON, "the other model keeps its own shape");
    assertFalse(model.raycastTriangles(ray.set(0.25f, 0.25f, 5f, 0f, 0f, -1f), 100f, hit));
    model.destroy();
    other.destroy();
  }

  @Test
  void anAnimationDrivesTheWeightsAndTheBlend() {
    FlixelModel model = load(morphedTriangle(true, ""));
    model.animation.play("Blink", false);
    model.update(0.25f);
    assertEquals(0.25f, model.findNode("face").getMorphWeight(0), EPSILON);
    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(model.raycastTriangles(new FlixelRay().set(0.25f, 0.25f, 5f, 0f, 0f, -1f), 100f, hit));
    assertEquals(4.75f, hit.getDistance(), EPSILON);
    model.destroy();
  }
}
