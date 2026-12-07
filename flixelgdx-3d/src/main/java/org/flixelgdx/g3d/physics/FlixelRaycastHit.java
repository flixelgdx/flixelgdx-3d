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
package org.flixelgdx.g3d.physics;

import org.flixelgdx.g3d.FlixelInstancedModel;
import org.flixelgdx.g3d.FlixelMesh;
import org.flixelgdx.g3d.FlixelModel;
import org.flixelgdx.g3d.FlixelModelNode;
import org.flixelgdx.g3d.FlixelObject3d;
import org.flixelgdx.g3d.FlixelScene3d;
import org.flixelgdx.g3d.IFlixelBasic3d;
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * What a raycast found: the object, where the ray hit it, which way the surface faces there, and how far away it is.
 *
 * <p>A raycast fills a hit you keep, instead of creating a new result every time, so picking with the mouse every
 * frame creates no garbage. Think of it as a reusable form: each raycast wipes it and fills it in again.
 *
 * <pre>{@code
 * private final FlixelRaycastHit hit = new FlixelRaycastHit(); // Created once.
 *
 * public void update(float elapsed) {
 *   super.update(elapsed);
 *   if (Flixel.mouse.justPressed(FlixelMouseButton.LEFT)
 *       && scene.raycastScreen(Flixel.mouse.getWorldX(), Flixel.mouse.getWorldY(), hit)) {
 *     hit.getObject().kill(); // Whatever was clicked disappears.
 *   }
 * }
 * }</pre>
 *
 * <p>A hit against a hitbox fills the object, the point, the normal and the distance. A precise hit against the
 * triangles of a {@link FlixelModel} also fills the mesh, the triangle's index in it, and, for a model loaded from a
 * file, the {@link FlixelModelNode} that shows the mesh. When nothing was hit, {@link #getObject()} is {@code null}.
 *
 * @see FlixelScene3d#raycast(float, float, float, float, float, float, float, FlixelRaycastHit)
 * @see FlixelPhysics3d#raycast(IFlixelBasic3d, FlixelRay, float, Predicate, boolean, FlixelRaycastHit)
 */
public class FlixelRaycastHit {

  private final FlixelVector3 point = new FlixelVector3();
  private final FlixelVector3 normal = new FlixelVector3();
  @Nullable
  private FlixelObject3d object;
  @Nullable
  private FlixelModelNode node;
  @Nullable
  private FlixelMesh mesh;
  private float distance;
  private int triangle = -1;
  private int instance = -1;

  /** Creates an empty hit. */
  public FlixelRaycastHit() {}

  /**
   * Clears the hit, as if nothing was hit.
   *
   * @return This hit, for chaining.
   */
  public @NotNull FlixelRaycastHit reset() {
    object = null;
    node = null;
    mesh = null;
    distance = 0f;
    triangle = -1;
    instance = -1;
    point.setZero();
    normal.setZero();
    return this;
  }

  /**
   * Records a hit against an object. The mesh, node and triangle are cleared; a precise hit sets them afterwards
   * with {@link #setTriangle(FlixelModelNode, FlixelMesh, int)}.
   *
   * @param object The object that was hit.
   * @param distance The distance from the ray's origin, in meters.
   * @param pointX The x of the point that was hit, in world space.
   * @param pointY The y of the point that was hit, in world space.
   * @param pointZ The z of the point that was hit, in world space.
   * @param normalX The x of the unit normal of the surface that was hit.
   * @param normalY The y of the unit normal of the surface that was hit.
   * @param normalZ The z of the unit normal of the surface that was hit.
   * @return This hit, for chaining.
   */
  public @NotNull FlixelRaycastHit set(@NotNull FlixelObject3d object, float distance, float pointX, float pointY,
      float pointZ, float normalX, float normalY, float normalZ) {
    this.object = object;
    this.distance = distance;
    point.set(pointX, pointY, pointZ);
    normal.set(normalX, normalY, normalZ);
    node = null;
    mesh = null;
    triangle = -1;
    instance = -1;
    return this;
  }

  /**
   * Records which triangle a precise hit found.
   *
   * @param node The node of a loaded model file that shows the mesh, or {@code null} for a model with a single mesh.
   * @param mesh The mesh that was hit.
   * @param triangle The index of the triangle in the mesh: the triangle made of indices {@code 3 * triangle} to
   *     {@code 3 * triangle + 2}.
   * @return This hit, for chaining.
   */
  public @NotNull FlixelRaycastHit setTriangle(@Nullable FlixelModelNode node, @NotNull FlixelMesh mesh,
      int triangle) {
    this.node = node;
    this.mesh = mesh;
    this.triangle = triangle;
    return this;
  }

  /**
   * Returns whether a raycast filled this hit.
   *
   * @return {@code true} when {@link #getObject()} is not {@code null}.
   */
  public boolean hasHit() {
    return object != null;
  }

  /**
   * Returns whether the hit was found against a model's triangles rather than against a hitbox.
   *
   * @return {@code true} when {@link #getTriangle()} is a triangle index.
   */
  public boolean isPrecise() {
    return triangle >= 0;
  }

  /**
   * Returns the object that was hit: the object or group member the raycast tested, which for a precise hit is the
   * {@link FlixelModel}, not one of its nodes.
   *
   * @return The object, or {@code null} when nothing was hit.
   */
  public @Nullable FlixelObject3d getObject() {
    return object;
  }

  /**
   * Returns the point that was hit, in world space. The vector belongs to this hit; read it or copy it.
   *
   * @return The live point.
   */
  public @NotNull FlixelVector3 getPoint() {
    return point;
  }

  /**
   * Returns the unit normal of the surface that was hit, pointing back toward the ray's origin. A ray that started
   * inside a hitbox gets the reverse of its own direction. The vector belongs to this hit; read it or copy it.
   *
   * @return The live normal.
   */
  public @NotNull FlixelVector3 getNormal() {
    return normal;
  }

  /**
   * Returns how far the hit is from the ray's origin, in meters.
   *
   * @return The distance, 0 when the ray started inside the hitbox.
   */
  public float getDistance() {
    return distance;
  }

  /**
   * Returns the node of a loaded model file whose mesh a precise hit found.
   *
   * @return The node, or {@code null} for a hitbox hit or a model with a single mesh.
   */
  public @Nullable FlixelModelNode getNode() {
    return node;
  }

  /**
   * Returns the mesh a precise hit found.
   *
   * @return The mesh, or {@code null} for a hitbox hit.
   */
  public @Nullable FlixelMesh getMesh() {
    return mesh;
  }

  /**
   * Returns the index of the triangle a precise hit found, in {@link #getMesh()}.
   *
   * @return The triangle index, or {@code -1} for a hitbox hit.
   */
  public int getTriangle() {
    return triangle;
  }

  /**
   * Records which instance of an {@link FlixelInstancedModel} was hit, as
   * {@link FlixelInstancedModel#raycastInstances(FlixelRay, float, FlixelRaycastHit)} does.
   *
   * @param instance The index of the instance.
   * @return This hit, for chaining.
   */
  public @NotNull FlixelRaycastHit setInstance(int instance) {
    this.instance = instance;
    return this;
  }

  /**
   * Returns the index of the instance a hit found, for hits on an {@link FlixelInstancedModel}.
   *
   * @return The instance index, or {@code -1} for every other hit.
   */
  public int getInstance() {
    return instance;
  }
}
