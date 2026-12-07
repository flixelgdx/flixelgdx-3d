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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FlixelModelClipTest {

  private static final float EPSILON = 1e-5f;

  private static float[] evaluate(float[] input, float[] output, int interpolation, int count, boolean rotation,
      float time) {
    float[] out = new float[count + 2];
    FlixelModelClip.evaluate(input, output, interpolation, count, rotation, time, out, 1);
    float[] value = new float[count];
    System.arraycopy(out, 1, value, 0, count);
    return value;
  }

  @Test
  void linearTranslationsBlendStraightBetweenKeys() {
    float[] times = { 0f, 1f, 3f };
    float[] values = { 0f, 0f, 0f, 2f, 4f, 6f, 4f, 4f, 2f };
    assertArrayEquals(new float[] { 0.5f, 1f, 1.5f },
        evaluate(times, values, FlixelModelClip.LINEAR, 3, false, 0.25f), EPSILON);
    assertArrayEquals(new float[] { 3f, 4f, 4f }, evaluate(times, values, FlixelModelClip.LINEAR, 3, false, 2f),
        EPSILON);
    assertArrayEquals(new float[] { 2f, 4f, 6f }, evaluate(times, values, FlixelModelClip.LINEAR, 3, false, 1f),
        EPSILON, "a time on a key gives that key's value");
  }

  @Test
  void timesBeforeTheFirstOrAfterTheLastKeyHoldItsValue() {
    float[] times = { 1f, 2f };
    float[] values = { 5f, 7f };
    assertArrayEquals(new float[] { 5f }, evaluate(times, values, FlixelModelClip.LINEAR, 1, false, -3f));
    assertArrayEquals(new float[] { 7f }, evaluate(times, values, FlixelModelClip.LINEAR, 1, false, 9f));
    assertArrayEquals(new float[] { 4f }, evaluate(new float[] { 2f }, new float[] { 4f }, FlixelModelClip.LINEAR, 1,
        false, 3f), "a single key holds everywhere");
  }

  @Test
  void stepKeepsTheEarlierKeyUntilTheNextOne() {
    float[] times = { 0f, 1f, 2f };
    float[] values = { 1f, 5f, 9f };
    assertArrayEquals(new float[] { 1f }, evaluate(times, values, FlixelModelClip.STEP, 1, false, 0.99f));
    assertArrayEquals(new float[] { 5f }, evaluate(times, values, FlixelModelClip.STEP, 1, false, 1f));
    assertArrayEquals(new float[] { 5f }, evaluate(times, values, FlixelModelClip.STEP, 1, false, 1.5f));
  }

  @Test
  void linearRotationsSlerpAlongTheShortestArc() {
    float s = (float) Math.sin(Math.PI / 4);
    float[] times = { 0f, 1f };
    // From no turn to a quarter turn around +y.
    float[] values = { 0f, 0f, 0f, 1f, 0f, s, 0f, s };
    float[] half = evaluate(times, values, FlixelModelClip.LINEAR, 4, true, 0.5f);
    float eighth = (float) (Math.PI / 8);
    assertArrayEquals(new float[] { 0f, (float) Math.sin(eighth), 0f, (float) Math.cos(eighth) }, half, EPSILON,
        "halfway is an eighth of a turn, not a straight blend of the numbers");
    // The same end rotation written as its negative still takes the short way.
    float[] negated = { 0f, 0f, 0f, 1f, 0f, -s, 0f, -s };
    assertArrayEquals(half, evaluate(times, negated, FlixelModelClip.LINEAR, 4, true, 0.5f), EPSILON);
  }

  @Test
  void cubicSplinesFollowTheHermiteCurveOfTheirTangents() {
    float[] times = { 0f, 2f };
    // Key 0: in tangent 0, value 1, out tangent 1. Key 1: in tangent -1, value 3, out tangent 0.
    float[] values = { 0f, 1f, 1f, -1f, 3f, 0f };
    // At u = 0.5 with a span of 2: 0.5 * 1 + 0.25 * 1 + 0.5 * 3 - 0.25 * -1 = 2.5.
    assertArrayEquals(new float[] { 2.5f }, evaluate(times, values, FlixelModelClip.CUBIC_SPLINE, 1, false, 1f),
        EPSILON);
    assertArrayEquals(new float[] { 1f }, evaluate(times, values, FlixelModelClip.CUBIC_SPLINE, 1, false, 0f));
    assertArrayEquals(new float[] { 3f }, evaluate(times, values, FlixelModelClip.CUBIC_SPLINE, 1, false, 2f));
    assertArrayEquals(new float[] { 3f }, evaluate(times, values, FlixelModelClip.CUBIC_SPLINE, 1, false, 5f),
        "past the end holds the last value, not a tangent");
  }

  @Test
  void cubicSplineRotationsAreNormalized() {
    float s = (float) Math.sin(Math.PI / 4);
    float[] times = { 0f, 1f };
    float[] values = { 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, s, 0f, s, 0f, 0f, 0f, 0f };
    float[] q = evaluate(times, values, FlixelModelClip.CUBIC_SPLINE, 4, true, 0.5f);
    assertEquals(1f, q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3], EPSILON);
    assertEquals(0f, q[0], EPSILON);
    assertEquals(0.5f * s / (0.5f + 0.5f * s), q[1] / q[3], EPSILON, "the blend of the two values, normalized");
  }

  @Test
  void aZeroLengthRotationBecomesNoTurn() {
    float[] q = evaluate(new float[] { 0f, 1f }, new float[] { 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
        0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f }, FlixelModelClip.CUBIC_SPLINE, 4, true, 0.5f);
    assertArrayEquals(new float[] { 0f, 0f, 0f, 1f }, q);
  }

  @Test
  void slerpBlendsArraysInPlace() {
    float s = (float) Math.sin(Math.PI / 4);
    float[] a = { 0f, 0f, 0f, 1f };
    float[] b = { s, 0f, 0f, s };
    FlixelModelClip.slerp(a, 0, b, 0, 1f, a, 0);
    assertArrayEquals(b, a, EPSILON);
  }

  @Test
  void samplingWritesEveryChannelIntoItsPlaceOfThePose() {
    FlixelModelClip clip = new FlixelModelClip("Wave", 2, new int[] { 1, 0, 1, 1 },
        new int[] { FlixelModelClip.PATH_TRANSLATION, FlixelModelClip.PATH_ROTATION, FlixelModelClip.PATH_SCALE,
            FlixelModelClip.PATH_WEIGHTS },
        new int[] { FlixelModelClip.LINEAR, FlixelModelClip.STEP, FlixelModelClip.LINEAR, FlixelModelClip.LINEAR },
        new int[] { 3, 4, 3, 2 },
        new float[][] { { 0f, 2f }, { 0f }, { 0f, 4f }, { 1f, 3f } },
        new float[][] { { 0f, 0f, 0f, 2f, 2f, 2f }, { 0f, 1f, 0f, 0f }, { 1f, 1f, 1f, 3f, 3f, 3f },
            { 0f, 1f, 1f, 0f } });
    assertEquals("Wave", clip.getName());
    assertEquals(2, clip.getIndex());
    assertEquals(4f, clip.getDuration(), "the last key of every channel");
    assertEquals(4, clip.getChannelCount());
    assertEquals(1, clip.getChannelNode(0));
    assertEquals(FlixelModelClip.PATH_ROTATION, clip.getChannelPath(1));
    assertEquals(FlixelModelClip.STEP, clip.getChannelInterpolation(1));
    float[] pose = new float[20];
    float[] weights = new float[3];
    clip.sample(1f, pose, weights, new int[] { 0, 1 });
    assertArrayEquals(new float[] { 0f, 1f, 0f, 0f }, slice(pose, 3, 4), "node 0 is turned");
    assertArrayEquals(new float[] { 1f, 1f, 1f }, slice(pose, 10, 3), "node 1 moved half way");
    assertArrayEquals(new float[] { 1.5f, 1.5f, 1.5f }, slice(pose, 17, 3), "node 1 grew a quarter of the way");
    assertArrayEquals(new float[] { 0f, 0f, 1f }, weights, "node 1's weights start at 1");
    clip.sample(2f, pose, weights, new int[] { 0, 1 });
    assertArrayEquals(new float[] { 0f, 0.5f, 0.5f }, weights, EPSILON);
  }

  @Test
  void aClipWithoutKeysLastsNothing() {
    FlixelModelClip clip = new FlixelModelClip(null, 0, new int[0], new int[0], new int[0], new int[0], new float[0][],
        new float[0][]);
    assertNull(clip.getName());
    assertEquals(0f, clip.getDuration());
    float[] pose = { 7f };
    clip.sample(1f, pose, new float[0], new int[0]);
    assertArrayEquals(new float[] { 7f }, pose);
    FlixelModelClip.evaluate(new float[0], new float[0], FlixelModelClip.LINEAR, 1, false, 0f, pose, 0);
    assertArrayEquals(new float[] { 7f }, pose, "a channel without keys writes nothing");
  }

  private static float[] slice(float[] array, int from, int count) {
    float[] out = new float[count];
    System.arraycopy(array, from, out, 0, count);
    return out;
  }
}
