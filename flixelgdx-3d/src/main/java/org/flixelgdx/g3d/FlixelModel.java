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

import org.flixelgdx.FlixelSprite;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A 3D object drawn from a mesh with a material, the 3D counterpart of a {@link FlixelSprite}.
 *
 * <p>A sprite is a picture placed in a 2D world; a model is a shape ({@link FlixelMesh}) painted with a
 * {@link FlixelMaterial} and placed in a 3D world. Everything else comes from {@link FlixelObject3d}: position,
 * rotation, scale, arcade motion and parenting. Every setter returns the model itself, so chains stay typed.
 *
 * <pre>{@code
 * FlixelModel crate = new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.ORANGE))
 *     .setPosition(0f, 0.5f, -3f)
 *     .setAngleY(30f);
 * scene.add(crate);
 * }</pre>
 *
 * <p>Meshes and materials can be shared by many models, like one sheet of sprite art used by many sprites. That is
 * why {@link #destroy()} leaves them alone: destroy them yourself when no model needs them anymore.
 */
public class FlixelModel extends FlixelObject3d {

  @Nullable
  private FlixelMesh mesh;
  @Nullable
  private FlixelMaterial material;

  /**
   * Creates a model at the origin.
   *
   * @param mesh The shape to draw, or {@code null} to draw nothing until one is set.
   * @param material How the surface looks, or {@code null} to draw nothing until one is set.
   */
  public FlixelModel(@Nullable FlixelMesh mesh, @Nullable FlixelMaterial material) {
    this(mesh, material, 0f, 0f, 0f);
  }

  /**
   * Creates a model at the given position.
   *
   * @param mesh The shape to draw, or {@code null} to draw nothing until one is set.
   * @param material How the surface looks, or {@code null} to draw nothing until one is set.
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   */
  public FlixelModel(@Nullable FlixelMesh mesh, @Nullable FlixelMaterial material, float x, float y, float z) {
    super(x, y, z);
    this.mesh = mesh;
    this.material = material;
  }

  /**
   * Draws the mesh with the material at this model's place in the world, when it is visible and has both.
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {
    if (visible && mesh != null && material != null) {
      renderer.drawMesh(mesh, material, getWorldMatrix());
    }
  }

  /**
   * Cleans up this model for good. The mesh and the material are let go, but not destroyed, because other models may
   * share them.
   */
  @Override
  public void destroy() {
    super.destroy();
    mesh = null;
    material = null;
  }

  @Override
  public @NotNull FlixelModel setPosition(float x, float y, float z) {
    super.setPosition(x, y, z);
    return this;
  }

  @Override
  public @NotNull FlixelModel setX(float x) {
    super.setX(x);
    return this;
  }

  @Override
  public @NotNull FlixelModel setY(float y) {
    super.setY(y);
    return this;
  }

  @Override
  public @NotNull FlixelModel setZ(float z) {
    super.setZ(z);
    return this;
  }

  @Override
  public @NotNull FlixelModel translate(float dx, float dy, float dz) {
    super.translate(dx, dy, dz);
    return this;
  }

  @Override
  public @NotNull FlixelModel setScale(float scale) {
    super.setScale(scale);
    return this;
  }

  @Override
  public @NotNull FlixelModel setScale(float scaleX, float scaleY, float scaleZ) {
    super.setScale(scaleX, scaleY, scaleZ);
    return this;
  }

  @Override
  public @NotNull FlixelModel setRotation(@NotNull FlixelQuaternion rotation) {
    super.setRotation(rotation);
    return this;
  }

  @Override
  public @NotNull FlixelModel rotate(float axisX, float axisY, float axisZ, float degrees) {
    super.rotate(axisX, axisY, axisZ, degrees);
    return this;
  }

  @Override
  public @NotNull FlixelModel rotateRad(float axisX, float axisY, float axisZ, float radians) {
    super.rotateRad(axisX, axisY, axisZ, radians);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngles(float degreesX, float degreesY, float degreesZ) {
    super.setAngles(degreesX, degreesY, degreesZ);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAnglesRad(float radiansX, float radiansY, float radiansZ) {
    super.setAnglesRad(radiansX, radiansY, radiansZ);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngleX(float degrees) {
    super.setAngleX(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngleXRad(float radians) {
    super.setAngleXRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngleY(float degrees) {
    super.setAngleY(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngleYRad(float radians) {
    super.setAngleYRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngleZ(float degrees) {
    super.setAngleZ(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAngleZRad(float radians) {
    super.setAngleZRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelModel setVelocity(float velocityX, float velocityY, float velocityZ) {
    super.setVelocity(velocityX, velocityY, velocityZ);
    return this;
  }

  @Override
  public @NotNull FlixelModel lookAt(float targetX, float targetY, float targetZ) {
    super.lookAt(targetX, targetY, targetZ);
    return this;
  }

  public @Nullable FlixelMesh getMesh() {
    return mesh;
  }

  public @NotNull FlixelModel setMesh(@Nullable FlixelMesh mesh) {
    this.mesh = mesh;
    return this;
  }

  public @Nullable FlixelMaterial getMaterial() {
    return material;
  }

  public @NotNull FlixelModel setMaterial(@Nullable FlixelMaterial material) {
    this.material = material;
    return this;
  }
}
