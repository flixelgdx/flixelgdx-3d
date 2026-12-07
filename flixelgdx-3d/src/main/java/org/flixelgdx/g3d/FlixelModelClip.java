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

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One animation of a glTF model file, such as "Walk" or "Jump": how some of its nodes move over time.
 *
 * <p>Think of a clip as the sheet music for a puppet. Every line of the sheet (a <em>channel</em>) names one string of
 * the puppet (a node) and what that string does over time: where the node is, how it is turned, how large it is, or
 * how far its mesh leans toward each of its morph targets. Each line lists a few moments (key times) with a value for
 * each, and the player fills in the moments between them. The sheet itself never changes, so every model showing the
 * same file shares one copy of it; each model plays it at its own time through its
 * {@link FlixelModelAnimationController}.
 *
 * <pre>{@code
 * FlixelModel fox = new FlixelModel().loadModel(Flixel.files.internal("models/fox.glb"));
 * fox.animation.play("Run");
 *
 * FlixelModelData data = fox.getModelData();
 * FlixelModelClip run = data.getClip(data.findClip("Run"));
 * float seconds = run.getDuration(); // How long one run cycle lasts.
 * }</pre>
 *
 * <h2>Filling in the moments between keys</h2>
 *
 * <p>Each channel says how its values are filled in between two keys, as glTF defines it:
 *
 * <ul>
 *   <li>{@code STEP} keeps the value of the earlier key until the next one, like a flip book.</li>
 *   <li>{@code LINEAR} blends straight from one value to the next. Rotations blend along the shortest arc
 *       (spherical linear interpolation), so a turn keeps an even speed.</li>
 *   <li>{@code CUBICSPLINE} follows a smooth curve through the values, shaped by an in and an out tangent stored with
 *       every key (a cubic Hermite spline). Rotations are normalized afterward.</li>
 * </ul>
 *
 * <p>Before the first key, every channel holds its first value, and after its last key, its last value.
 */
public final class FlixelModelClip {

  /** A channel that moves its node. */
  static final int PATH_TRANSLATION = 0;

  /** A channel that turns its node. */
  static final int PATH_ROTATION = 1;

  /** A channel that scales its node. */
  static final int PATH_SCALE = 2;

  /** A channel that sets the morph target weights of its node's mesh. */
  static final int PATH_WEIGHTS = 3;

  /** Keeps the value of the earlier key until the next key. */
  static final int STEP = 0;

  /** Blends straight from one key to the next (spherically for rotations). */
  static final int LINEAR = 1;

  /** Follows a cubic Hermite spline through the keys, with in and out tangents stored with every key. */
  static final int CUBIC_SPLINE = 2;

  /** The floats of one node in a pose: translation (3), rotation as x, y, z, w (4) and scale (3). */
  static final int POSE_FLOATS = 10;

  @Nullable
  private final String name;
  private final int index;
  private final float duration;
  private final int[] nodes;
  private final int[] paths;
  private final int[] interpolations;
  private final int[] components;
  private final float[][] inputs;
  private final float[][] outputs;

  /**
   * Creates a clip from channels that were already checked.
   *
   * @param name The clip's name in the file, or {@code null}.
   * @param index The clip's index in the file.
   * @param nodes The node each channel moves.
   * @param paths What each channel changes, one of the {@code PATH_} values.
   * @param interpolations How each channel fills in between keys, one of {@link #STEP}, {@link #LINEAR} and
   *     {@link #CUBIC_SPLINE}.
   * @param components The number of floats of one value of each channel: 3 for a translation or a scale, 4 for a
   *     rotation, and the number of morph targets for weights.
   * @param inputs The key times of each channel, in seconds, never decreasing.
   * @param outputs The values of each channel, one value per key (three per key for {@link #CUBIC_SPLINE}: the in
   *     tangent, the value and the out tangent).
   */
  FlixelModelClip(@Nullable String name, int index, int[] nodes, int[] paths, int[] interpolations,
      int[] components, float[][] inputs, float[][] outputs) {
    this.name = name;
    this.index = index;
    this.nodes = nodes;
    this.paths = paths;
    this.interpolations = interpolations;
    this.components = components;
    this.inputs = inputs;
    this.outputs = outputs;
    float end = 0f;
    for (float[] input : inputs) {
      if (input.length > 0) {
        end = Math.max(end, input[input.length - 1]);
      }
    }
    this.duration = end;
  }

  /**
   * Writes the value of every channel at a time into a pose, without allocating.
   *
   * @param time The time in seconds. Times before the first key or after the last key hold the first or last value.
   * @param pose The pose to write into, {@value #POSE_FLOATS} floats per node.
   * @param weights The morph target weights to write into.
   * @param weightStarts Where the weights of each node start in {@code weights}.
   */
  void sample(float time, float @NotNull [] pose, float @NotNull [] weights, int @NotNull [] weightStarts) {
    for (int c = 0; c < nodes.length; c++) {
      int node = nodes[c];
      int path = paths[c];
      float[] out;
      int at;
      if (path == PATH_WEIGHTS) {
        out = weights;
        at = weightStarts[node];
      } else {
        out = pose;
        at = node * POSE_FLOATS + (path == PATH_TRANSLATION ? 0 : path == PATH_ROTATION ? 3 : 7);
      }
      evaluate(inputs[c], outputs[c], interpolations[c], components[c], path == PATH_ROTATION, time, out, at);
    }
  }

  /**
   * Writes the value of one channel at a time into an array.
   *
   * @param input The key times, never decreasing.
   * @param output The values (see the constructor).
   * @param interpolation {@link #STEP}, {@link #LINEAR} or {@link #CUBIC_SPLINE}.
   * @param count The number of floats in one value.
   * @param rotation {@code true} when the values are quaternions (x, y, z, w), which blend along the shortest arc and
   *     are normalized.
   * @param time The time in seconds.
   * @param out The array that receives the value.
   * @param at Where the value starts in {@code out}.
   */
  static void evaluate(float[] input, float[] output, int interpolation, int count, boolean rotation, float time,
      float[] out, int at) {
    int keys = input.length;
    if (keys == 0) {
      return;
    }
    boolean cubic = interpolation == CUBIC_SPLINE;
    if (keys == 1 || !(time > input[0])) {
      copyValue(output, cubic, 0, count, out, at);
      return;
    }
    if (time >= input[keys - 1]) {
      copyValue(output, cubic, keys - 1, count, out, at);
      return;
    }
    // The last key at or before the time: input[k] <= time < input[k + 1].
    int low = 0;
    int high = keys - 1;
    while (high - low > 1) {
      int middle = (low + high) >>> 1;
      if (input[middle] <= time) {
        low = middle;
      } else {
        high = middle;
      }
    }
    int k = low;
    float t0 = input[k];
    float span = input[k + 1] - t0;
    float u = span > 0f ? (time - t0) / span : 0f;
    if (interpolation == STEP || !(span > 0f)) {
      copyValue(output, cubic, k, count, out, at);
      return;
    }
    if (cubic) {
      float u2 = u * u;
      float u3 = u2 * u;
      float h00 = 2f * u3 - 3f * u2 + 1f;
      float h10 = (u3 - 2f * u2 + u) * span;
      float h01 = -2f * u3 + 3f * u2;
      float h11 = (u3 - u2) * span;
      // Key i stores its in tangent, its value and its out tangent, one after another.
      int value0 = (k * 3 + 1) * count;
      int out0 = (k * 3 + 2) * count;
      int in1 = (k * 3 + 3) * count;
      int value1 = (k * 3 + 4) * count;
      for (int i = 0; i < count; i++) {
        out[at + i] = h00 * output[value0 + i] + h10 * output[out0 + i] + h01 * output[value1 + i]
            + h11 * output[in1 + i];
      }
      if (rotation) {
        normalize(out, at);
      }
      return;
    }
    int a = k * count;
    int b = a + count;
    if (rotation) {
      slerp(output, a, output, b, u, out, at);
      return;
    }
    for (int i = 0; i < count; i++) {
      float from = output[a + i];
      out[at + i] = from + (output[b + i] - from) * u;
    }
  }

  // Copies the value of key k (the middle of its three entries for a cubic spline).
  private static void copyValue(float[] output, boolean cubic, int k, int count, float[] out, int at) {
    System.arraycopy(output, (cubic ? k * 3 + 1 : k) * count, out, at, count);
  }

  /**
   * Blends two quaternions stored in arrays along the shortest arc and writes the result into a third.
   *
   * @param from The array holding the first rotation.
   * @param fromAt Where it starts.
   * @param to The array holding the second rotation.
   * @param toAt Where it starts.
   * @param alpha How far to blend, from 0 (the first) to 1 (the second).
   * @param out The array that receives the blend; it may be {@code from} or {@code to}.
   * @param at Where the blend starts in {@code out}.
   */
  static void slerp(float[] from, int fromAt, float[] to, int toAt, float alpha, float[] out, int at) {
    float bx = to[toAt];
    float by = to[toAt + 1];
    float bz = to[toAt + 2];
    float bw = to[toAt + 3];
    float ax = from[fromAt];
    float ay = from[fromAt + 1];
    float az = from[fromAt + 2];
    float aw = from[fromAt + 3];
    float d = ax * bx + ay * by + az * bz + aw * bw;
    if (d < 0f) {
      bx = -bx;
      by = -by;
      bz = -bz;
      bw = -bw;
      d = -d;
    }
    float s0;
    float s1;
    if (d > 0.9995f) {
      s0 = 1f - alpha;
      s1 = alpha;
    } else {
      float theta = (float) Math.acos(d);
      float sin = (float) Math.sin(theta);
      s0 = (float) Math.sin((1f - alpha) * theta) / sin;
      s1 = (float) Math.sin(alpha * theta) / sin;
    }
    out[at] = ax * s0 + bx * s1;
    out[at + 1] = ay * s0 + by * s1;
    out[at + 2] = az * s0 + bz * s1;
    out[at + 3] = aw * s0 + bw * s1;
    normalize(out, at);
  }

  // Scales the quaternion that starts at index at to a length of 1, or makes it the identity when it has no length.
  private static void normalize(float[] q, int at) {
    float length = (float) Math.sqrt(q[at] * q[at] + q[at + 1] * q[at + 1] + q[at + 2] * q[at + 2]
        + q[at + 3] * q[at + 3]);
    if (length > 0f) {
      q[at] /= length;
      q[at + 1] /= length;
      q[at + 2] /= length;
      q[at + 3] /= length;
    } else {
      q[at] = 0f;
      q[at + 1] = 0f;
      q[at + 2] = 0f;
      q[at + 3] = 1f;
    }
  }

  /**
   * Returns the node a channel moves.
   *
   * @param channel The channel index.
   * @return The node index in the file.
   */
  int getChannelNode(int channel) {
    return nodes[channel];
  }

  /**
   * Returns what a channel changes.
   *
   * @param channel The channel index.
   * @return One of the {@code PATH_} values.
   */
  int getChannelPath(int channel) {
    return paths[channel];
  }

  /**
   * Returns how a channel fills in between keys.
   *
   * @param channel The channel index.
   * @return {@link #STEP}, {@link #LINEAR} or {@link #CUBIC_SPLINE}.
   */
  int getChannelInterpolation(int channel) {
    return interpolations[channel];
  }

  /**
   * Returns the number of channels, the lines of the sheet music, each moving one part of one node.
   *
   * @return The channel count.
   */
  public int getChannelCount() {
    return nodes.length;
  }

  /**
   * Returns the name of the clip.
   *
   * @return The name in the file, or {@code null} when it has none.
   */
  public @Nullable String getName() {
    return name;
  }

  /**
   * Returns the index of the clip in the file, which {@link FlixelModelAnimationController#play(int)} also takes.
   *
   * @return The clip index.
   */
  public int getIndex() {
    return index;
  }

  /**
   * Returns how long the clip lasts: the time of its last key over every channel.
   *
   * @return The duration in seconds, 0 for a clip whose keys all sit at time 0.
   */
  public float getDuration() {
    return duration;
  }
}
