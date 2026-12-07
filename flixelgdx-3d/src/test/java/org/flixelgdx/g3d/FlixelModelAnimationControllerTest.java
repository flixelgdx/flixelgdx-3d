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

import org.flixelgdx.Flixel;
import org.flixelgdx.asset.FlixelAssetManager;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelModelAnimationControllerTest {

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

  /**
   * A file with a hips node holding a face node whose triangle has two morph targets, and the clips Slide (the hips
   * move from x 0 to 2 in 2 seconds), Turn (the hips turn a quarter around y in 1 second) and Blink (the face's first
   * weight goes from 0 to 1 in 1 second).
   */
  static String animatedFile() {
    TestGltf.Data data = new TestGltf.Data();
    int positions = data.floats("VEC3", 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    int twoSeconds = data.floats("SCALAR", 0f, 2f);
    int oneSecond = data.floats("SCALAR", 0f, 1f);
    int slide = data.floats("VEC3", 0f, 0f, 0f, 2f, 0f, 0f);
    float s = (float) Math.sin(Math.PI / 4);
    int turn = data.floats("VEC4", 0f, 0f, 0f, 1f, 0f, s, 0f, s);
    int blink = data.floats("SCALAR", 0f, 0f, 1f, 0f);
    String mesh = "{\"primitives\":[{\"attributes\":{\"POSITION\":" + positions + "},"
        + "\"targets\":[{\"POSITION\":" + positions + "},{\"POSITION\":" + positions + "}]}]}";
    return data.json("{\"name\":\"hips\",\"children\":[1]},{\"name\":\"face\",\"mesh\":0,\"translation\":[0,1,0]}",
        mesh, """
            ,"animations":[
             {"name":"Slide","samplers":[{"input":%d,"output":%d}],
              "channels":[{"sampler":0,"target":{"node":0,"path":"translation"}}]},
             {"name":"Turn","samplers":[{"input":%d,"output":%d}],
              "channels":[{"sampler":0,"target":{"node":0,"path":"rotation"}}]},
             {"name":"Blink","samplers":[{"input":%d,"output":%d}],
              "channels":[{"sampler":0,"target":{"node":1,"path":"weights"}}]}]
            """.formatted(twoSeconds, slide, oneSecond, turn, oneSecond, blink));
  }

  private FlixelModel load() {
    TestGltf.write(folder, "models/animated.gltf", TestGltf.utf8(animatedFile()));
    return new FlixelModel().loadModel(TestGltf.file(folder, "models/animated.gltf"));
  }

  private static float hipsX(FlixelModel model) {
    return model.getNode(0).getX();
  }

  private static float turnY(FlixelModel model) {
    return model.getNode(0).getRotation(new FlixelQuaternion()).y;
  }

  @Test
  void aLoopingClipStartsOverAtItsEnd() {
    FlixelModel model = load();
    assertEquals(3, model.animation.getClipCount());
    assertTrue(model.animation.play("Slide"));
    assertEquals("Slide", model.animation.getCurrentAnim());
    assertTrue(model.animation.isLooping());
    model.update(0.5f);
    assertEquals(0.5f, hipsX(model), EPSILON);
    model.update(2f);
    assertEquals(0.5f, model.animation.getTime(), EPSILON);
    assertEquals(0.5f, hipsX(model), EPSILON, "2.5 seconds into a 2 second loop");
    assertFalse(model.animation.isFinished());
    model.destroy();
  }

  @Test
  void aClipThatDoesNotLoopHoldsItsLastPoseAndSignalsOnce() {
    FlixelModel model = load();
    int[] finished = new int[1];
    FlixelModelClip[] which = new FlixelModelClip[1];
    model.animation.onAnimationFinished.add(clip -> {
      finished[0]++;
      which[0] = clip;
    });
    model.animation.play("Slide", false);
    model.update(1.5f);
    assertEquals(0, finished[0]);
    model.update(1.5f);
    assertEquals(2f, hipsX(model), EPSILON);
    assertTrue(model.animation.isFinished());
    assertEquals(1, finished[0]);
    assertSame(model.getModelData().getClip(0), which[0]);
    model.update(1f);
    assertEquals(1, finished[0], "the signal is dispatched once");
    model.animation.play("Slide", false, false);
    assertEquals(0f, model.animation.getTime(), "a finished clip starts over even without a forced restart");
    model.update(3f);
    assertEquals(2, finished[0]);
    model.destroy();
  }

  @Test
  void theSpeedScalesTimeAndANegativeSpeedPlaysBackward() {
    FlixelModel model = load();
    model.animation.setSpeed(2f);
    assertEquals(2f, model.animation.getSpeed());
    model.animation.play("Slide");
    model.update(0.25f);
    assertEquals(0.5f, model.animation.getTime(), EPSILON);
    assertEquals(0.5f, hipsX(model), EPSILON);
    model.animation.setSpeed(-1f);
    model.animation.play("Slide", false);
    assertEquals(2f, model.animation.getTime(), "playing backward starts at the end");
    assertEquals(2f, hipsX(model), EPSILON);
    model.update(0.5f);
    assertEquals(1.5f, hipsX(model), EPSILON);
    model.update(5f);
    assertEquals(0f, hipsX(model), EPSILON);
    assertTrue(model.animation.isFinished());
    assertThrows(IllegalArgumentException.class, () -> model.animation.setSpeed(Float.NaN));
    model.destroy();
  }

  @Test
  void pausingHoldsThePoseAndSettingTheTimePosesAtOnce() {
    FlixelModel model = load();
    model.animation.play("Slide");
    model.animation.pause();
    assertTrue(model.animation.isPaused());
    model.update(1f);
    assertEquals(0f, hipsX(model), EPSILON);
    model.animation.setTime(1.5f);
    assertEquals(1.5f, hipsX(model), EPSILON, "a paused model shows the new time right away");
    model.animation.setTime(-0.5f);
    assertEquals(1.5f, model.animation.getTime(), EPSILON, "a looping clip wraps the time");
    model.animation.resume();
    model.update(0.25f);
    assertEquals(1.75f, hipsX(model), EPSILON);
    assertThrows(IllegalArgumentException.class, () -> model.animation.setTime(Float.POSITIVE_INFINITY));
    model.destroy();
  }

  @Test
  void clipsArePlayedByIndexAndUnknownClipsChangeNothing() {
    FlixelModel model = load();
    assertTrue(model.animation.play(1));
    assertEquals("Turn", model.animation.getCurrentAnim());
    assertFalse(model.animation.play("Fly"));
    assertEquals("Turn", model.animation.getCurrentAnim());
    assertThrows(IllegalArgumentException.class, () -> model.animation.play(3));
    assertThrows(IllegalArgumentException.class, () -> model.animation.play(-1, true));
    assertThrows(IllegalArgumentException.class, () -> model.animation.play("Slide", -1f));
    model.animation.play(0, false);
    assertFalse(model.animation.isLooping());
    model.animation.stop();
    assertNull(model.animation.getCurrent());
    assertEquals("", model.animation.getCurrentAnim());
    assertTrue(model.animation.isFinished());
    model.update(1f);
    FlixelModel empty = new FlixelModel();
    assertFalse(empty.animation.play("Slide"));
    assertEquals(0, empty.animation.getClipCount());
    assertThrows(IllegalArgumentException.class, () -> empty.animation.play(0));
    empty.animation.setTime(1f);
    empty.update(1f);
    model.destroy();
  }

  @Test
  void playingTheSameClipWithAFadeKeepsItGoing() {
    FlixelModel model = load();
    model.animation.play("Slide", 0.5f);
    assertFalse(model.animation.isFading(), "nothing played before, so there is nothing to fade from");
    model.update(1f);
    model.animation.play("Slide", 0.5f);
    assertEquals(1f, model.animation.getTime(), EPSILON);
    model.animation.play("Slide");
    assertEquals(0f, model.animation.getTime(), "play(name) restarts like the 2D controller");
    model.destroy();
  }

  @Test
  void aCrossfadeMixesTheOldClipIntoTheNewOne() {
    FlixelModel model = load();
    model.animation.play("Slide");
    model.update(1f);
    assertEquals(1f, hipsX(model), EPSILON);
    model.animation.play("Turn", 1f);
    assertTrue(model.animation.isFading());
    assertEquals(0f, model.animation.getFadeWeight());
    assertEquals(1f, hipsX(model), EPSILON, "the fade starts from the old pose");
    model.update(0.5f);
    assertEquals(0.5f, model.animation.getFadeWeight(), EPSILON);
    // The slide is at 1.5 m and the turn does not move the hips, so it counts as the rest position 0.
    assertEquals(0.75f, hipsX(model), EPSILON);
    // The turn is at an eighth of a turn and the slide does not turn the hips, so the mix is a sixteenth.
    assertEquals((float) Math.sin(Math.PI / 16), turnY(model), EPSILON);
    model.update(0.6f);
    assertFalse(model.animation.isFading());
    assertEquals(1f, model.animation.getFadeWeight());
    assertEquals((float) Math.sin(0.1 * Math.PI / 4), turnY(model), EPSILON, "the looping turn wrapped to 0.1 s");
    float x = hipsX(model);
    model.getNode(0).setX(3f);
    model.update(0.1f);
    assertEquals(3f, hipsX(model), "after the fade the turn alone plays, and it leaves the position alone");
    assertFalse(x == 3f);
    model.destroy();
  }

  @Test
  void partsNoClipAnimatesKeepTheirOwnTransform() {
    FlixelModel model = load();
    model.getNode(0).setScale(2f);
    model.getNode(1).setPosition(0f, 5f, 0f);
    model.animation.play("Slide");
    model.update(0.5f);
    FlixelVector3 scale = new FlixelVector3(model.getNode(0).getScaleX(), model.getNode(0).getScaleY(),
        model.getNode(0).getScaleZ());
    assertEquals(2f, scale.x);
    assertEquals(5f, model.getNode(1).getY());
    model.destroy();
  }

  @Test
  void morphWeightsAreAnimatedAndSetPerNode() {
    FlixelModel model = load();
    FlixelModelNode face = model.getNode(1);
    assertEquals(2, face.getMorphWeightCount());
    assertEquals(0, model.getNode(0).getMorphWeightCount());
    model.animation.play("Blink");
    model.update(0.25f);
    assertEquals(0.25f, face.getMorphWeight(0), EPSILON);
    assertEquals(0f, face.getMorphWeight(1), EPSILON);
    int version = face.getMorphVersion();
    model.animation.pause();
    model.update(1f);
    assertEquals(version, face.getMorphVersion(), "a paused clip changes nothing");
    face.setMorphWeight(1, 0.5f);
    assertEquals(version + 1, face.getMorphVersion());
    face.setMorphWeight(1, 0.5f);
    assertEquals(version + 1, face.getMorphVersion(), "the same weight is not a change");
    assertThrows(IllegalArgumentException.class, () -> face.setMorphWeight(2, 1f));
    assertThrows(IllegalArgumentException.class, () -> face.setMorphWeight(-1, 1f));
    assertThrows(IllegalArgumentException.class, () -> face.setMorphWeight(0, Float.NaN));
    model.destroy();
  }

  @Test
  void aCrossfadeBlendsMorphWeightsToo() {
    FlixelModel model = load();
    model.animation.play("Blink", false);
    model.update(1f);
    assertEquals(1f, model.getNode(1).getMorphWeight(0), EPSILON);
    model.animation.play("Slide", 1f);
    model.update(0.25f);
    assertEquals(0.75f, model.getNode(1).getMorphWeight(0), EPSILON, "the blink holds 1 and the rest weight is 0");
    model.destroy();
  }

  @Test
  void playingAllocatesNothingAfterTheFirstFrames() {
    FlixelModel model = load();
    model.animation.play("Slide");
    model.animation.play("Turn", 100f);
    for (int i = 0; i < 200; i++) {
      model.update(0.016f);
      model.getNode(1).getWorldMatrix();
    }
    ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    long before = bean.getCurrentThreadAllocatedBytes();
    for (int i = 0; i < 1000; i++) {
      model.update(0.016f);
      model.getNode(1).getWorldMatrix();
    }
    long used = bean.getCurrentThreadAllocatedBytes() - before;
    assertTrue(model.animation.isFading());
    assertTrue(used < 4096, "updating 1000 times allocated " + used + " bytes");
    model.destroy();
  }

  @Test
  void loadingAnotherFileOrAMeshStopsPlaying() {
    FlixelModel model = load();
    model.animation.play("Slide");
    model.setMesh(FlixelMesh.box(1f));
    assertNull(model.animation.getCurrent());
    assertEquals(0, model.animation.getClipCount());
    model.destroy();
  }
}
