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

import java.util.Objects;

/**
 * One node of a loaded model's tree, such as a door, a wheel or a turret, which can be moved on its own.
 *
 * <p>A model file is like a toy built from parts: the car body holds four wheels, and each wheel turns around its own
 * axle. Every part is a node. A {@link FlixelModel} loaded from a file makes one node object per node of the file,
 * attached to each other (and to the model) the same way, so moving the model moves every node and moving a node
 * moves the nodes attached to it. A node's position, rotation and scale are relative to its parent node, or to the
 * model for a root node, and start as the file gives them.
 *
 * <pre>{@code
 * FlixelModel car = new FlixelModel().loadModel(Flixel.files.internal("models/car.glb"));
 * FlixelModelNode wheel = car.findNode("FrontLeftWheel");
 * if (wheel != null) {
 *   wheel.rotate(1f, 0f, 0f, 90f * elapsed); // Spins the wheel around its own x axis.
 * }
 * }</pre>
 *
 * <p>Nodes belong to their model: do not add them to a scene or a group, and do not destroy them yourself. Making a
 * node invisible ({@code visible = false}) hides its meshes and those of every node below it.
 *
 * <h2>Animations</h2>
 *
 * <p>While the model plays an animation clip ({@link FlixelModel#animation}), the clip sets the position, rotation,
 * scale and morph target weights it animates on the nodes it moves, every update. Moving such a node yourself only
 * lasts until the next update; parts the playing clips do not animate stay where you put them.
 *
 * <h2>Morph targets</h2>
 *
 * <p>A node whose mesh has morph targets (other shapes its vertices can lean toward, such as a smile or a blink) has
 * one weight per target, set with {@link #setMorphWeight(int, float)} or by an animation. A weight of 0 leaves the
 * shape alone and 1 moves it all the way to the target. The weights belong to this model's node, so two models of the
 * same file can make different faces.
 */
public final class FlixelModelNode extends FlixelObject3d {

  private static final float[] NO_WEIGHTS = {};

  private final FlixelModel model;
  @Nullable
  private final String name;
  private final int index;
  private final int mesh;
  private float[] morphWeights = NO_WEIGHTS;
  private int morphVersion;

  /**
   * Creates a node of a model.
   *
   * @param model The model the node belongs to.
   * @param index The node's index in the file.
   * @param name The node's name in the file, if it has one.
   * @param mesh The index of the mesh the node shows, or -1.
   */
  FlixelModelNode(@NotNull FlixelModel model, int index, @Nullable String name, int mesh) {
    this.model = model;
    this.index = index;
    this.name = name;
    this.mesh = mesh;
  }

  /**
   * Sets how far the node's mesh leans toward one of its morph targets.
   *
   * @param target The morph target index, from 0 to {@link #getMorphWeightCount()} minus 1.
   * @param weight The weight: 0 leaves the shape alone and 1 moves it all the way to the target. Other values are
   *     allowed, like in glTF, and push the shape less or further.
   * @return This node, for chaining.
   * @throws IllegalArgumentException If {@code target} is out of range or {@code weight} is not a finite number.
   */
  public @NotNull FlixelModelNode setMorphWeight(int target, float weight) {
    if (target < 0 || target >= morphWeights.length) {
      throw new IllegalArgumentException("The node has " + morphWeights.length + " morph targets, so " + target
          + " is not one of them.");
    }
    if (Float.isNaN(weight) || Float.isInfinite(weight)) {
      throw new IllegalArgumentException("A morph target weight must be a finite number, but it was " + weight + ".");
    }
    if (morphWeights[target] != weight) {
      morphWeights[target] = weight;
      morphVersion++;
    }
    return this;
  }

  /**
   * Returns how far the node's mesh leans toward one of its morph targets.
   *
   * @param target The morph target index, from 0 to {@link #getMorphWeightCount()} minus 1.
   * @return The weight.
   */
  public float getMorphWeight(int target) {
    return morphWeights[target];
  }

  /**
   * Gives the node its own array of morph target weights, filled from the file's weights. Called once when the model
   * loads the file.
   *
   * @param source The weights of every node of the file.
   * @param at Where this node's weights start in {@code source}.
   * @param count How many weights the node has.
   */
  void initMorphWeights(float @NotNull [] source, int at, int count) {
    morphWeights = count == 0 ? NO_WEIGHTS : new float[count];
    System.arraycopy(Objects.requireNonNull(source), at, morphWeights, 0, count);
    morphVersion++;
  }

  /**
   * Copies every morph target weight from an array, as an animation does, and remembers that they changed only when
   * one of them did.
   *
   * @param source The array to copy from.
   * @param at Where this node's weights start in {@code source}.
   */
  void setMorphWeights(float @NotNull [] source, int at) {
    float[] own = morphWeights;
    boolean changed = false;
    for (int i = 0; i < own.length; i++) {
      float weight = source[at + i];
      if (own[i] != weight) {
        own[i] = weight;
        changed = true;
      }
    }
    if (changed) {
      morphVersion++;
    }
  }

  /**
   * Returns the number of morph targets of the node's mesh, which is the number of weights it has.
   *
   * @return The morph target count, 0 when the node has no mesh or its mesh has no morph targets.
   */
  public int getMorphWeightCount() {
    return morphWeights.length;
  }

  /**
   * Returns the node's own array of morph target weights. It belongs to the node: read it, but do not change it.
   *
   * @return One weight per morph target.
   */
  float[] getMorphWeights() {
    return morphWeights;
  }

  /**
   * Returns a number that changes every time a morph target weight of this node changes, so the model knows when to
   * move its vertices again.
   *
   * @return The version of the weights.
   */
  int getMorphVersion() {
    return morphVersion;
  }

  public @NotNull FlixelModel getModel() {
    return model;
  }

  public @Nullable String getName() {
    return name;
  }

  /**
   * Returns the node's index in the file, the same index {@link FlixelModelData} uses.
   *
   * @return The node index.
   */
  public int getIndex() {
    return index;
  }

  /**
   * Returns the mesh the node shows.
   *
   * @return The mesh index in {@link FlixelModelData}, or -1 when the node shows nothing itself.
   */
  public int getMesh() {
    return mesh;
  }
}
