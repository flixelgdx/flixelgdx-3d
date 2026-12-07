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
 * The morph targets of one mesh primitive, and the code that blends them into a copy of its vertices.
 *
 * <p>A morph target is another shape of the same mesh, stored as how far each vertex moves to reach it (its
 * <em>deltas</em>), like a smile on a face. With weights, the shape is the mesh's own vertices plus every target's
 * deltas times its weight. The blend happens on the CPU, into a copy of the vertices that each model node keeps,
 * which is then uploaded again; see the class description of {@link FlixelModel} for why.
 *
 * <h2>The cap on active targets</h2>
 *
 * <p>glTF allows any number of targets, but blending costs time for every vertex of every target that counts. Only
 * the {@value #MAX_ACTIVE} targets with the largest weights (ignoring the sign) are blended in; the others are skipped
 * as if their weight was 0. Faces rarely mix more than a few shapes at once, so this keeps the cost bounded without a
 * visible difference in practice.
 */
final class FlixelMorphTargets {

  /** The most targets blended into one shape at the same time. */
  static final int MAX_ACTIVE = 8;

  private final float[][] positions;
  private final float[][] normals;
  private final float[][] tangents;

  /**
   * Creates the morph targets of a primitive.
   *
   * @param positions The position deltas of each target, three floats per vertex, or {@code null} entries for a target
   *     that does not move positions.
   * @param normals The normal deltas of each target, three floats per vertex, or {@code null} entries.
   * @param tangents The tangent deltas of each target (the direction only), three floats per vertex, or {@code null}
   *     entries.
   */
  FlixelMorphTargets(float @NotNull [][] positions, float @NotNull [][] normals, float @NotNull [][] tangents) {
    this.positions = positions;
    this.normals = normals;
    this.tangents = tangents;
  }

  /**
   * Blends the targets into copies of a primitive's vertices and tangents, without allocating.
   *
   * <p>Positions, normals and tangent directions get the weighted deltas of at most {@value #MAX_ACTIVE} targets (those
   * with the largest weights); normals and tangent directions that moved are made 1 long again. Texture coordinates
   * and the tangents' handedness are copied as they are.
   *
   * @param vertices The primitive's own vertices, {@value FlixelMesh#FLOATS_PER_VERTEX} floats each.
   * @param baseTangents The primitive's own tangents, or {@code null}.
   * @param weights The weights of the targets, one per target, starting at {@code at}.
   * @param at Where the weights start in {@code weights}.
   * @param out The array that receives the blended vertices, as long as {@code vertices}.
   * @param outTangents The array that receives the blended tangents, or {@code null} when there are none.
   * @param picked A scratch array of at least {@value #MAX_ACTIVE} ints.
   */
  void apply(float @NotNull [] vertices, float @Nullable [] baseTangents, float @NotNull [] weights, int at,
      float @NotNull [] out, float @Nullable [] outTangents, int @NotNull [] picked) {
    System.arraycopy(vertices, 0, out, 0, vertices.length);
    if (baseTangents != null && outTangents != null) {
      System.arraycopy(baseTangents, 0, outTangents, 0, baseTangents.length);
    }
    int count = pick(weights, at, positions.length, picked);
    int vertexCount = vertices.length / FlixelMesh.FLOATS_PER_VERTEX;
    boolean normalsMoved = false;
    boolean tangentsMoved = false;
    for (int i = 0; i < count; i++) {
      int target = picked[i];
      float weight = weights[at + target];
      add(positions[target], weight, out, 0, FlixelMesh.FLOATS_PER_VERTEX, vertexCount);
      if (normals[target] != null) {
        add(normals[target], weight, out, 3, FlixelMesh.FLOATS_PER_VERTEX, vertexCount);
        normalsMoved = true;
      }
      if (tangents[target] != null && outTangents != null) {
        add(tangents[target], weight, outTangents, 0, FlixelMesh.FLOATS_PER_TANGENT, vertexCount);
        tangentsMoved = true;
      }
    }
    if (normalsMoved) {
      normalize(out, 3, FlixelMesh.FLOATS_PER_VERTEX, vertexCount);
    }
    if (tangentsMoved) {
      normalize(outTangents, 0, FlixelMesh.FLOATS_PER_TANGENT, vertexCount);
    }
  }

  /**
   * Picks the targets that count: those with a weight other than 0, at most {@value #MAX_ACTIVE} of them, the largest
   * weights (ignoring the sign) first. Targets with the same weight keep their order.
   *
   * @param weights The weights.
   * @param at Where they start in {@code weights}.
   * @param count The number of targets.
   * @param picked Receives the indices of the picked targets.
   * @return How many targets were picked.
   */
  static int pick(float[] weights, int at, int count, int[] picked) {
    int n = 0;
    for (int t = 0; t < count; t++) {
      float size = Math.abs(weights[at + t]);
      if (!(size > 0f)) {
        continue;
      }
      // An insertion into the sorted list of the largest weights so far; a full list drops its smallest one.
      int place = n;
      while (place > 0 && Math.abs(weights[at + picked[place - 1]]) < size) {
        place--;
      }
      if (place >= MAX_ACTIVE) {
        continue;
      }
      for (int j = Math.min(n, MAX_ACTIVE - 1); j > place; j--) {
        picked[j] = picked[j - 1];
      }
      picked[place] = t;
      n = Math.min(n + 1, MAX_ACTIVE);
    }
    return n;
  }

  // Adds three weighted floats per vertex into an array that holds stride floats per vertex, from float first on.
  private static void add(float @Nullable [] deltas, float weight, float[] into, int first, int stride, int count) {
    if (deltas == null) {
      return;
    }
    for (int v = 0; v < count; v++) {
      int to = v * stride + first;
      int from = v * 3;
      into[to] += deltas[from] * weight;
      into[to + 1] += deltas[from + 1] * weight;
      into[to + 2] += deltas[from + 2] * weight;
    }
  }

  // Makes three floats per vertex, from float first on, 1 long again (or leaves them when they have no length).
  private static void normalize(float[] values, int first, int stride, int count) {
    for (int v = 0; v < count; v++) {
      int at = v * stride + first;
      float x = values[at];
      float y = values[at + 1];
      float z = values[at + 2];
      float length = (float) Math.sqrt(x * x + y * y + z * z);
      if (length > 0f) {
        values[at] = x / length;
        values[at + 1] = y / length;
        values[at + 2] = z / length;
      }
    }
  }

  /**
   * Returns a copy of the targets with one entry per index instead of one per vertex, for a primitive whose vertices
   * were split per triangle (flat normals).
   *
   * @param indices The vertex each new vertex copies.
   * @return The expanded targets.
   */
  @SuppressWarnings("jlint:hot-path-allocation")
  @NotNull
  FlixelMorphTargets expand(int @NotNull [] indices) {
    int count = positions.length;
    float[][] outPositions = new float[count][];
    float[][] outNormals = new float[count][];
    float[][] outTangents = new float[count][];
    for (int t = 0; t < count; t++) {
      outPositions[t] = expand(positions[t], indices);
      outNormals[t] = expand(normals[t], indices);
      outTangents[t] = expand(tangents[t], indices);
    }
    return new FlixelMorphTargets(outPositions, outNormals, outTangents);
  }

  private static float @Nullable [] expand(float @Nullable [] deltas, int[] indices) {
    if (deltas == null) {
      return null;
    }
    float[] out = new float[indices.length * 3];
    for (int i = 0; i < indices.length; i++) {
      System.arraycopy(deltas, indices[i] * 3, out, i * 3, 3);
    }
    return out;
  }

  /**
   * Returns the position deltas of a target, for tests and tools.
   *
   * @param target The target index.
   * @return Three floats per vertex, or {@code null} when the target does not move positions.
   */
  float @Nullable [] getPositions(int target) {
    return positions[target];
  }

  /**
   * Returns the normal deltas of a target.
   *
   * @param target The target index.
   * @return Three floats per vertex, or {@code null} when the target does not move normals.
   */
  float @Nullable [] getNormals(int target) {
    return normals[target];
  }

  /**
   * Returns the number of targets.
   *
   * @return The target count.
   */
  int getCount() {
    return positions.length;
  }
}
