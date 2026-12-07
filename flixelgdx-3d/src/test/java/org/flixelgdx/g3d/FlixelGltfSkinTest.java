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
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.math.FlixelMatrix;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelGltfSkinTest {

  private static final float EPSILON = 1e-5f;
  // The root holds the skinned mesh node and the two joints of its skin.
  private static final String NODES =
      "{\"name\":\"root\",\"children\":[1,2]},{\"name\":\"body\",\"mesh\":0,\"skin\":0},"
          + "{\"name\":\"upper\",\"children\":[3],\"translation\":[0,1,0]},{\"name\":\"lower\",\"translation\":[0,1,0]}";

  private FlixelLogger savedLog;

  @BeforeEach
  void silence() {
    savedLog = TestGltf.quiet();
  }

  @AfterEach
  void restore() {
    Flixel.log = savedLog;
  }

  /**
   * A skinned triangle (with or without normals) whose joints and weights are given as accessors, and a skin of the
   * upper and lower nodes whose inverse bind matrices move the mesh down by 1 and 2 meters.
   */
  private static String file(TestGltf.Data data, int joints, int weights, boolean normals, String skins) {
    int positions = data.floats("VEC3", 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    int normalAccessor = data.floats("VEC3", 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f);
    String mesh = "{\"primitives\":[{\"attributes\":{\"POSITION\":" + positions
        + (normals ? ",\"NORMAL\":" + normalAccessor : "") + ",\"JOINTS_0\":" + joints + ",\"WEIGHTS_0\":" + weights
        + "}}]}";
    return data.json(NODES, mesh, ",\"skins\":[" + skins + "]");
  }

  private static int inverseBinds(TestGltf.Data data) {
    return data.floats("MAT4", 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, -1f, 0f, 1f,
        1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, -2f, 0f, 1f);
  }

  private static String skin(int inverseBinds) {
    return "{\"name\":\"arm\",\"joints\":[2,3],\"skeleton\":2,\"inverseBindMatrices\":" + inverseBinds + "}";
  }

  @Test
  void eightBitJointsAndFloatWeightsAreReadAndWeightsAddUpToOne() {
    TestGltf.Data data = new TestGltf.Data();
    int joints = data.add(TestGltf.bytes(0, 1, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0), 5121, 3, "VEC4", false);
    int weights = data.floats("VEC4", 2f, 2f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
    FlixelGltf gltf = TestGltf.parse(file(data, joints, weights, true, skin(inverseBinds(data))));
    FlixelGltf.Primitive primitive = gltf.primitives[0];
    assertArrayEquals(new short[] { 0, 1, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0 }, primitive.joints());
    assertArrayEquals(new float[] { 0.5f, 0.5f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f }, primitive.weights(),
        EPSILON, "the last vertex had no weight, so its first joint takes it all");
    FlixelGltf.Skin skin = gltf.skins[0];
    assertEquals("arm", skin.name());
    assertArrayEquals(new int[] { 2, 3 }, skin.joints());
    assertEquals(2, skin.skeleton());
    assertEquals(-2f, skin.inverseBinds()[16 + 13], EPSILON);
    assertEquals(0, gltf.nodes[1].skin());
  }

  @Test
  void sixteenBitJointsAndNormalizedWeightsAreReadToo() {
    TestGltf.Data data = new TestGltf.Data();
    int joints = data.add(TestGltf.shorts(1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0), 5123, 3, "VEC4", false);
    int weights = data.add(TestGltf.bytes(255, 0, 0, 0, 51, 204, 0, 0, 0, 255, 0, 0), 5121, 3, "VEC4", true);
    FlixelGltf gltf = TestGltf.parse(file(data, joints, weights, true, "{\"joints\":[2,3]}"));
    assertEquals(1, gltf.primitives[0].joints()[0]);
    assertEquals(0.2f, gltf.primitives[0].weights()[4], 1e-3f);
    assertEquals(0.8f, gltf.primitives[0].weights()[5], 1e-3f);
    float[] identity = new float[32];
    for (int j = 0; j < 2; j++) {
      identity[j * 16] = 1f;
      identity[j * 16 + 5] = 1f;
      identity[j * 16 + 10] = 1f;
      identity[j * 16 + 15] = 1f;
    }
    assertArrayEquals(identity, gltf.skins[0].inverseBinds(), "no inverse bind matrices means identities");
    assertEquals(-1, gltf.skins[0].skeleton());
  }

  @Test
  void flatNormalsCopyTheJointsAndWeightsOfEveryCorner() {
    TestGltf.Data data = new TestGltf.Data();
    int joints = data.add(TestGltf.bytes(0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0), 5121, 3, "VEC4", false);
    int weights = data.floats("VEC4", 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f);
    FlixelGltf.Primitive primitive =
        TestGltf.parse(file(data, joints, weights, false, skin(inverseBinds(data)))).primitives[0];
    assertEquals(3, primitive.joints().length / 4);
    assertEquals(1, primitive.joints()[8]);
    assertEquals(12, primitive.weights().length);
  }

  @Test
  void brokenSkinsFailWithAClearMessage() {
    TestGltf.Data data = new TestGltf.Data();
    int farJoints = data.add(TestGltf.bytes(0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 5121, 3, "VEC4", false);
    int weights = data.floats("VEC4", 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f);
    int floatJoints = data.floats("VEC4", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
    int joints = data.add(TestGltf.bytes(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 5121, 3, "VEC4", false);
    int byteWeights = data.add(TestGltf.bytes(1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0), 5121, 3, "VEC4", false);
    int oneMatrix = data.floats("MAT4", 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f);
    assertFails(file(data, farJoints, weights, true, "{\"joints\":[2,3]}"), "uses joint 2");
    assertFails(file(data, floatJoints, weights, true, "{\"joints\":[2,3]}"), "unsigned 8-bit or 16-bit integers");
    assertFails(file(data, joints, byteWeights, true, "{\"joints\":[2,3]}"), "floats or normalized");
    assertFails(file(data, joints, weights, true, "{\"joints\":[]}"), "has no joints");
    assertFails(file(data, joints, weights, true, "{\"joints\":[2,9]}"), "joints points to");
    assertFails(file(data, joints, weights, true, "{\"joints\":[2,3],\"inverseBindMatrices\":" + oneMatrix + "}"),
        "needs 2 float inverse bind matrices");
    assertFails(file(data, joints, weights, true, "{\"joints\":[2,3]}").replace("\"skin\":0", "\"skin\":1"),
        "skin points to");
  }

  @Test
  void onlyJointsOrOnlyWeightsLeaveTheMeshUnskinned() {
    TestGltf.Data data = new TestGltf.Data();
    int joints = data.add(TestGltf.bytes(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 5121, 3, "VEC4", false);
    int weights = data.floats("VEC4", 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f);
    String json = file(data, joints, weights, true, "{\"joints\":[2,3]}").replace(",\"WEIGHTS_0\":" + weights, "");
    FlixelGltf.Primitive primitive = TestGltf.parse(json).primitives[0];
    assertNull(primitive.joints());
    assertNull(primitive.weights());
    String eight = file(data, joints, weights, true, "{\"joints\":[2,3]}").replace("\"JOINTS_0\"",
        "\"JOINTS_1\":" + joints + ",\"JOINTS_0\"");
    assertEquals(12, TestGltf.parse(eight).primitives[0].joints().length, "only the first four influences are read");
  }

  @Test
  void theModelDataKeepsTheSkinsAndTheBoxAroundWhatEachJointPulls() {
    TestGltf.Data data = new TestGltf.Data();
    int joints = data.add(TestGltf.bytes(0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0), 5121, 3, "VEC4", false);
    int weights = data.floats("VEC4", 0.5f, 0.5f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f);
    FlixelModelData model = new FlixelModelData(TestGltf.parse(file(data, joints, weights, true,
        skin(inverseBinds(data)))), Flixel.assets);
    assertEquals(1, model.getSkinCount());
    assertEquals(0, model.findSkin("arm"));
    assertEquals(2, model.getSkinJointCount(0));
    assertEquals(3, model.getSkinJoint(0, 1));
    assertEquals(0, model.getNodeSkin(1));
    FlixelMatrix matrix = model.getSkinInverseBind(0, 1, new FlixelMatrix());
    assertEquals(-2f, matrix.val[FlixelMatrix.M13], EPSILON);
    assertTrue(model.getPrimitive(0).isSkinned());
    float[] boxes = model.getNodeJointBoxes(1);
    // Joint 0 pulls the first and last vertices (y 0 and 1), moved down by 1.
    assertArrayEquals(new float[] { 0f, -1f, 0f, 0f, 0f, 0f }, slice(boxes, 0, 6), EPSILON);
    // Joint 1 pulls the first two vertices (y 0), moved down by 2.
    assertArrayEquals(new float[] { 0f, -2f, 0f, 1f, -2f, 0f }, slice(boxes, 6, 6), EPSILON);
    assertNull(model.getNodeJointBoxes(0), "the root has no skin");
    assertEquals(32, model.getSkinInverseBinds(0).length);
    model.destroy();
  }

  @Test
  void skinnedMeshesCheckTheirJointsAndWeights() {
    float[] vertices = new float[16];
    int[] indices = { 0, 1, 1 };
    FlixelMesh mesh = new FlixelMesh(vertices, indices, null, new short[8], new float[8]);
    assertTrue(mesh.isSkinned());
    assertEquals(8, mesh.getJoints().length);
    assertEquals(8, mesh.getWeights().length);
    assertFalse(new FlixelMesh(vertices, indices).isSkinned());
    assertThrows(IllegalArgumentException.class, () -> new FlixelMesh(vertices, indices, null, new short[8], null));
    assertThrows(IllegalArgumentException.class, () -> new FlixelMesh(vertices, indices, null, null, new float[8]));
    assertThrows(IllegalArgumentException.class,
        () -> new FlixelMesh(vertices, indices, null, new short[4], new float[8]));
    assertThrows(IllegalArgumentException.class,
        () -> new FlixelMesh(vertices, indices, null, new short[8], new float[4]));
  }

  @Test
  void normalizingWeightsDropsNegativesAndFixesEmptyVertices() {
    float[] weights = { 1f, 3f, -2f, 0f, 0f, 0f, 0f, 0f, Float.POSITIVE_INFINITY, 1f, 0f, 0f };
    FlixelMesh.normalizeWeights(weights);
    assertArrayEquals(new float[] { 0.25f, 0.75f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f }, weights, EPSILON);
  }

  private static void assertFails(String json, String reason) {
    FlixelGltfException e = assertThrows(FlixelGltfException.class, () -> TestGltf.parse(json));
    assertTrue(e.getMessage().contains(reason), e.getMessage());
  }

  private static float[] slice(float[] array, int from, int count) {
    float[] out = new float[count];
    System.arraycopy(array, from, out, 0, count);
    return out;
  }
}
