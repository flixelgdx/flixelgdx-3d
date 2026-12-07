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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelGltfAnimationTest {

  private static final float EPSILON = 1e-5f;
  private static final String NODES = "{\"name\":\"hips\",\"children\":[1]},{\"name\":\"face\",\"mesh\":0}";

  private FlixelLogger savedLog;

  @BeforeEach
  void silence() {
    savedLog = TestGltf.quiet();
  }

  @AfterEach
  void restore() {
    Flixel.log = savedLog;
  }

  // A file whose face node shows a triangle with two morph targets, with the given animations.
  private static String file(TestGltf.Data data, String animations) {
    int positions = data.floats("VEC3", 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    String mesh = "{\"primitives\":[{\"attributes\":{\"POSITION\":" + positions + "},"
        + "\"targets\":[{\"POSITION\":" + positions + "},{\"POSITION\":" + positions + "}]}]}";
    return data.json(NODES, mesh, ",\"animations\":[" + animations + "]");
  }

  private static void assertFails(String json, String reason) {
    FlixelGltfException e = assertThrows(FlixelGltfException.class, () -> TestGltf.parse(json));
    assertTrue(e.getMessage().contains(reason), e.getMessage());
  }

  @Test
  void channelsBecomeAClipWithTheDurationOfTheirLastKey() {
    TestGltf.Data data = new TestGltf.Data();
    int times = data.floats("SCALAR", 0f, 1f, 2.5f);
    int moves = data.floats("VEC3", 0f, 0f, 0f, 1f, 0f, 0f, 2f, 0f, 0f);
    int turnTimes = data.floats("SCALAR", 0f, 1f);
    int turns = data.floats("VEC4", 0f, 0f, 0f, 1f, 0f, 1f, 0f, 0f);
    int weights = data.floats("SCALAR", 0f, 1f, 1f, 0f);
    String json = file(data, """
        {"name":"Walk","samplers":[
          {"input":%d,"output":%d},
          {"input":%d,"output":%d,"interpolation":"STEP"},
          {"input":%d,"output":%d}],
         "channels":[
          {"sampler":0,"target":{"node":0,"path":"translation"}},
          {"sampler":1,"target":{"node":0,"path":"rotation"}},
          {"sampler":0,"target":{"node":1,"path":"scale"}},
          {"sampler":2,"target":{"node":1,"path":"weights"}}]},
        {"samplers":[],"channels":[]}
        """.formatted(times, moves, turnTimes, turns, turnTimes, weights));
    FlixelGltf gltf = TestGltf.parse(json);
    assertEquals(2, gltf.meshes[0].targets());
    assertEquals(2, gltf.clips.length);
    FlixelModelClip walk = gltf.clips[0];
    assertEquals("Walk", walk.getName());
    assertEquals(0, walk.getIndex());
    assertEquals(2.5f, walk.getDuration(), EPSILON);
    assertEquals(4, walk.getChannelCount());
    assertEquals(FlixelModelClip.STEP, walk.getChannelInterpolation(1));
    assertEquals(FlixelModelClip.PATH_WEIGHTS, walk.getChannelPath(3));
    assertEquals(1, walk.getChannelNode(3));
    float[] pose = new float[20];
    float[] morph = new float[2];
    walk.sample(1.75f, pose, morph, new int[] { 0, 0 });
    assertArrayEquals(new float[] { 1.5f, 0f, 0f }, new float[] { pose[0], pose[1], pose[2] }, EPSILON);
    assertEquals(1f, pose[4], EPSILON, "the step rotation already turned");
    assertEquals(1.5f, pose[17], EPSILON, "the shared sampler scales the face too");
    assertArrayEquals(new float[] { 1f, 0f }, morph, EPSILON);
    assertEquals(1, gltf.clips[1].getIndex());
    assertEquals(0f, gltf.clips[1].getDuration());
  }

  @Test
  void normalizedRotationsAreReadAsFractions() {
    TestGltf.Data data = new TestGltf.Data();
    int times = data.floats("SCALAR", 0f);
    int turns = data.add(TestGltf.shorts(0, 32767, 0, 0), 5122, 1, "VEC4", true);
    FlixelGltf gltf = TestGltf.parse(file(data, """
        {"samplers":[{"input":%d,"output":%d}],"channels":[{"sampler":0,"target":{"node":0,"path":"rotation"}}]}
        """.formatted(times, turns)));
    float[] pose = new float[20];
    gltf.clips[0].sample(0f, pose, new float[2], new int[2]);
    assertEquals(1f, pose[4], EPSILON);
  }

  @Test
  void unsupportedPathsChannelsWithoutANodeAndWeightsWithoutTargetsAreSkipped() {
    TestGltf.Data data = new TestGltf.Data();
    int times = data.floats("SCALAR", 0f, 1f);
    int values = data.floats("SCALAR", 0f, 1f);
    FlixelGltf gltf = TestGltf.parse(file(data, """
        {"samplers":[{"input":%d,"output":%d}],"channels":[
          {"sampler":0,"target":{"path":"pointer"}},
          {"sampler":0,"target":{"node":1,"path":"pointer"}},
          {"sampler":0,"target":{"node":0,"path":"weights"}}]}
        """.formatted(times, values)));
    assertEquals(0, gltf.clips[0].getChannelCount());
    assertEquals(0f, gltf.clips[0].getDuration());
  }

  @Test
  void brokenAnimationsFailWithAClearMessage() {
    TestGltf.Data data = new TestGltf.Data();
    int times = data.floats("SCALAR", 0f, 2f, 1f);
    int good = data.floats("SCALAR", 0f, 1f, 2f);
    int moves = data.floats("VEC3", 0f, 0f, 0f, 1f, 1f, 1f, 2f, 2f, 2f);
    int shortMoves = data.floats("VEC3", 0f, 0f, 0f);
    int vectorTimes = data.floats("VEC2", 0f, 1f);
    String base = file(data, "%s");
    assertFails(base.formatted("""
        {"samplers":[{"input":%d,"output":%d}],"channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}
        """.formatted(times, moves)), "not finite and increasing");
    assertFails(base.formatted("""
        {"samplers":[{"input":%d,"output":%d}],"channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}
        """.formatted(good, shortMoves)), "3 output values, but 3 keys of translation need 9");
    assertFails(base.formatted("""
        {"samplers":[{"input":%d,"output":%d,"interpolation":"BOUNCE"}],
         "channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}
        """.formatted(good, moves)), "unknown interpolation 'BOUNCE'");
    assertFails(base.formatted("""
        {"samplers":[],"channels":[{"target":{"node":0,"path":"translation"}}]}
        """), "has no sampler");
    assertFails(base.formatted("""
        {"samplers":[{"input":%d,"output":%d}],"channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}
        """.formatted(vectorTimes, moves)), "should have 1 components");
    assertFails(base.formatted("""
        {"samplers":[{"output":%d}],"channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}
        """.formatted(moves)), "has no input");
    assertFails(base.formatted("""
        {"samplers":[{"input":%d}],"channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]}
        """.formatted(good)), "has no output");
  }

  @Test
  void theModelDataFindsClipsByNameAndKnowsTheMorphTargetCount() {
    TestGltf.Data data = new TestGltf.Data();
    FlixelGltf gltf = TestGltf.parse(file(data, "{\"name\":\"Walk\",\"channels\":[]},{\"name\":\"Run\"}"));
    FlixelModelData model = new FlixelModelData(gltf, Flixel.assets);
    assertEquals(2, model.getClipCount());
    assertEquals(1, model.findClip("Run"));
    assertEquals(-1, model.findClip("Fly"));
    assertSame(gltf.clips[1], model.getClip(1));
    assertEquals(2, model.getMorphTargetCount(0));
    model.destroy();
  }

  @Test
  void primitivesOfOneMeshMustHaveTheSameNumberOfMorphTargets() {
    TestGltf.Data data = new TestGltf.Data();
    int positions = data.floats("VEC3", 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    String mesh = "{\"primitives\":[{\"attributes\":{\"POSITION\":" + positions + "},\"targets\":[{\"POSITION\":"
        + positions + "}]},{\"attributes\":{\"POSITION\":" + positions + "}}]}";
    assertFails(data.json(NODES, mesh, ""), "different numbers of morph targets");
  }
}
