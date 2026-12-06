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
 */
public final class FlixelModelNode extends FlixelObject3d {

  private final FlixelModel model;
  @Nullable
  private final String name;
  private final int index;
  private final int mesh;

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
