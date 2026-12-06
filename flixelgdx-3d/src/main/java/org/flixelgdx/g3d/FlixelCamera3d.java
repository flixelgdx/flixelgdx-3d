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
import org.flixelgdx.g3d.math.FlixelFrustum;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;

/**
 * The eye a {@link FlixelScene3d} is seen through.
 *
 * <p>A camera is a 3D object like any other, so it is moved, turned and parented with the same methods (it can even
 * ride on a car by being attached to it with {@link FlixelObject3d#addChild(FlixelObject3d)}). It looks down its own
 * {@code -z} axis with {@code +y} up, the usual convention for cameras in a right-handed, y-up world. That is the
 * opposite of a model, whose front is {@code +z}, so the camera has its own {@link #lookAt(float, float, float)} that
 * points its lens (not its back) at the target.
 *
 * <pre>{@code
 * FlixelCamera3d camera = scene.getCamera();
 * camera.setPosition(0f, 2f, 6f).lookAt(0f, 0f, 0f);
 * camera.setPerspective(70f, 0.1f, 200f); // A wider lens that sees up to 200 meters.
 * }</pre>
 *
 * <h2>Projection</h2>
 *
 * <p>A <b>perspective</b> camera (the default) works like a real lens: far things look smaller. Its field of view is
 * the vertical angle it sees, in degrees ({@link #setFov(float)}) or radians ({@link #setFovRad(float)}). An
 * <b>orthographic</b> camera keeps things the same size at any distance, which suits isometric and strategy views;
 * {@link #setOrthographic(float, float, float)} sets how many meters of the world it shows from bottom to top. Either
 * way only what lies between the near and far planes is drawn, and the width comes from the aspect ratio, which the
 * scene sets to its own width divided by its height before every frame.
 *
 * <h2>Matrices</h2>
 *
 * <p>The renderer needs three matrices: the view matrix ({@link #getView()}, which moves the world in front of the
 * camera), the projection ({@link #getProjection()}) and their product ({@link #getCombined()}). Like an object's
 * own matrices, each one is rebuilt only when something it depends on changed, so a camera that stands still costs
 * nothing. The projection uses the depth range of the active renderer ({@code Flixel.graphics.isDepthZeroToOne()}).
 * The {@link #getFrustum() frustum}, the six planes around what the camera sees, is cached the same way.
 */
public class FlixelCamera3d extends FlixelObject3d {

  /** The vertical field of view a new camera starts with, in degrees. */
  public static final float DEFAULT_FOV = 60f;

  /** The distance to the near plane a new camera starts with, in meters. */
  public static final float DEFAULT_NEAR = 0.1f;

  /** The distance to the far plane a new camera starts with, in meters. */
  public static final float DEFAULT_FAR = 1000f;

  private final FlixelMatrix view = new FlixelMatrix();
  private final FlixelMatrix projection = new FlixelMatrix();
  private final FlixelMatrix combined = new FlixelMatrix();
  private final FlixelFrustum frustum = new FlixelFrustum();
  private float fov = DEFAULT_FOV;
  private float near = DEFAULT_NEAR;
  private float far = DEFAULT_FAR;
  private float aspect = 16f / 9f;
  private float orthoHeight = 10f;

  private boolean orthographic;
  private boolean depthZeroToOne;
  private boolean viewDirty = true;
  private boolean projectionDirty = true;
  private boolean combinedDirty = true;
  private boolean frustumDirty = true;

  /** Creates a perspective camera at the origin, looking down {@code -z}. */
  public FlixelCamera3d() {
    this(0f, 0f, 0f);
  }

  /**
   * Creates a perspective camera at the given position, looking down {@code -z}.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   */
  public FlixelCamera3d(float x, float y, float z) {
    super(x, y, z);
  }

  /**
   * Turns the camera so that it looks at a point, keeping its up direction as close to the world's {@code +y} as
   * possible.
   *
   * <p>Unlike {@link FlixelObject3d#lookAt(float, float, float)}, which turns an object's {@code +z} front toward the
   * target, this points the camera's {@code -z} viewing direction at it. If the target is exactly at the camera's
   * position, nothing changes.
   *
   * @param targetX The x position to look at, in world space.
   * @param targetY The y position to look at, in world space.
   * @param targetZ The z position to look at, in world space.
   * @return This camera, for chaining.
   */
  @Override
  public @NotNull FlixelCamera3d lookAt(float targetX, float targetY, float targetZ) {
    float[] w = getWorldMatrix().val;
    float eyeX = w[FlixelMatrix.M03];
    float eyeY = w[FlixelMatrix.M13];
    float eyeZ = w[FlixelMatrix.M23];
    // Pointing +z at the mirror image of the target, behind the camera, points -z at the target itself.
    super.lookAt(2f * eyeX - targetX, 2f * eyeY - targetY, 2f * eyeZ - targetZ);
    return this;
  }

  /**
   * Makes this a perspective camera with a vertical field of view in degrees.
   *
   * @param fov The vertical field of view, in degrees, between 0 and 180 (not included).
   * @param near The distance to the near plane, in meters. Must be greater than zero.
   * @param far The distance to the far plane, in meters. Must be greater than {@code near}.
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If a value is out of range.
   */
  public @NotNull FlixelCamera3d setPerspective(float fov, float near, float far) {
    checkFov(fov);
    checkPlanes(near, far, true);
    this.fov = fov;
    this.near = near;
    this.far = far;
    this.orthographic = false;
    projectionDirty = true;
    return this;
  }

  /**
   * Makes this a perspective camera with a vertical field of view in radians.
   *
   * @param fov The vertical field of view, in radians, between 0 and pi (not included).
   * @param near The distance to the near plane, in meters. Must be greater than zero.
   * @param far The distance to the far plane, in meters. Must be greater than {@code near}.
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If a value is out of range.
   * @see #setPerspective(float, float, float)
   */
  public @NotNull FlixelCamera3d setPerspectiveRad(float fov, float near, float far) {
    return setPerspective(fov * FlixelMath.RAD_TO_DEG, near, far);
  }

  /**
   * Makes this an orthographic camera, which keeps things the same size at any distance.
   *
   * @param height How many meters of the world the camera shows from the bottom to the top of the view. The width
   *     follows from the aspect ratio.
   * @param near The distance to the near plane, in meters. May be zero or negative to also see things just behind
   *     the camera.
   * @param far The distance to the far plane, in meters. Must be greater than {@code near}.
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If the height is not positive or {@code far} is not past {@code near}.
   */
  public @NotNull FlixelCamera3d setOrthographic(float height, float near, float far) {
    if (!(height > 0f)) {
      throw new IllegalArgumentException("An orthographic camera needs a height greater than zero.");
    }
    checkPlanes(near, far, false);
    this.orthoHeight = height;
    this.near = near;
    this.far = far;
    this.orthographic = true;
    projectionDirty = true;
    return this;
  }

  /**
   * Returns the view matrix, which moves the world so that the camera sits at the origin looking down {@code -z}.
   *
   * <p>It is the inverse of the camera's world matrix, rebuilt only after the camera (or one of its parents) moved.
   * The matrix belongs to the camera; read it, but do not change it.
   *
   * @return The view matrix.
   */
  public @NotNull FlixelMatrix getView() {
    getWorldMatrix();
    if (viewDirty) {
      if (!FlixelMatrix3d.invert(getWorldMatrix(), view)) {
        view.idt();
      }
      viewDirty = false;
      combinedDirty = true;
    }
    return view;
  }

  /**
   * Returns the projection matrix, rebuilt only after a projection setting, the aspect ratio or the renderer's depth
   * range changed. The matrix belongs to the camera; read it, but do not change it.
   *
   * @return The projection matrix.
   */
  public @NotNull FlixelMatrix getProjection() {
    boolean zeroToOne = Flixel.graphics.isDepthZeroToOne();
    if (zeroToOne != depthZeroToOne) {
      depthZeroToOne = zeroToOne;
      projectionDirty = true;
    }
    if (projectionDirty) {
      if (orthographic) {
        float halfHeight = orthoHeight * 0.5f;
        float halfWidth = halfHeight * aspect;
        FlixelMatrix3d.ortho(-halfWidth, halfWidth, -halfHeight, halfHeight, near, far, depthZeroToOne, projection);
      } else {
        FlixelMatrix3d.perspective(fov, aspect, near, far, depthZeroToOne, projection);
      }
      projectionDirty = false;
      combinedDirty = true;
    }
    return projection;
  }

  /**
   * Returns the projection times the view, which takes a point in world space straight to the screen. Rebuilt only
   * when one of the two changed. The matrix belongs to the camera; read it, but do not change it.
   *
   * @return The combined view-projection matrix.
   */
  public @NotNull FlixelMatrix getCombined() {
    getView();
    getProjection();
    if (combinedDirty) {
      FlixelMatrix3d.mul(projection, view, combined);
      combinedDirty = false;
      frustumDirty = true;
    }
    return combined;
  }

  /**
   * Returns the six planes around what this camera sees, rebuilding them first only if the camera moved, turned or
   * changed its lens since the last call.
   *
   * <p>The renderer uses it to skip meshes that are out of view (see {@link FlixelScene3d#setFrustumCulling(boolean)}),
   * and game code can use it the same way, for example to stop updating enemies the player cannot see. The planes
   * follow the depth range of the active renderer, like {@link #getProjection()}.
   *
   * <p>The returned frustum belongs to this camera and is reused. Read it, but do not change it.
   *
   * @return The frustum, in world space.
   */
  public @NotNull FlixelFrustum getFrustum() {
    getCombined();
    if (frustumDirty) {
      frustum.set(combined, depthZeroToOne);
      frustumDirty = false;
    }
    return frustum;
  }

  @Override
  public void destroy() {
    super.destroy();
    fov = DEFAULT_FOV;
    near = DEFAULT_NEAR;
    far = DEFAULT_FAR;
    orthographic = false;
    projectionDirty = true;
  }

  @Override
  protected void rebuildWorldMatrix(@NotNull FlixelMatrix out) {
    super.rebuildWorldMatrix(out);
    viewDirty = true;
  }

  private static void checkFov(float degrees) {
    if (!(degrees > 0f && degrees < 180f)) {
      throw new IllegalArgumentException("The field of view must be between 0 and 180 degrees, not " + degrees + ".");
    }
  }

  private static void checkPlanes(float near, float far, boolean perspective) {
    if (perspective && !(near > 0f)) {
      throw new IllegalArgumentException("A perspective camera needs a near plane greater than zero.");
    }
    if (!(far > near)) {
      throw new IllegalArgumentException("The far plane must be farther than the near plane.");
    }
  }

  @Override
  public @NotNull FlixelCamera3d setPosition(float x, float y, float z) {
    super.setPosition(x, y, z);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setX(float x) {
    super.setX(x);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setY(float y) {
    super.setY(y);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setZ(float z) {
    super.setZ(z);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d translate(float dx, float dy, float dz) {
    super.translate(dx, dy, dz);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setScale(float scale) {
    super.setScale(scale);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setScale(float scaleX, float scaleY, float scaleZ) {
    super.setScale(scaleX, scaleY, scaleZ);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setRotation(@NotNull FlixelQuaternion rotation) {
    super.setRotation(rotation);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d rotate(float axisX, float axisY, float axisZ, float degrees) {
    super.rotate(axisX, axisY, axisZ, degrees);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d rotateRad(float axisX, float axisY, float axisZ, float radians) {
    super.rotateRad(axisX, axisY, axisZ, radians);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngles(float degreesX, float degreesY, float degreesZ) {
    super.setAngles(degreesX, degreesY, degreesZ);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAnglesRad(float radiansX, float radiansY, float radiansZ) {
    super.setAnglesRad(radiansX, radiansY, radiansZ);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngleX(float degrees) {
    super.setAngleX(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngleXRad(float radians) {
    super.setAngleXRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngleY(float degrees) {
    super.setAngleY(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngleYRad(float radians) {
    super.setAngleYRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngleZ(float degrees) {
    super.setAngleZ(degrees);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAngleZRad(float radians) {
    super.setAngleZRad(radians);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setVelocity(float velocityX, float velocityY, float velocityZ) {
    super.setVelocity(velocityX, velocityY, velocityZ);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setHitbox(float width, float height, float depth) {
    super.setHitbox(width, height, depth);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setHitbox(
      float width, float height, float depth, float offsetX, float offsetY, float offsetZ) {
    super.setHitbox(width, height, depth, offsetX, offsetY, offsetZ);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setImmovable(boolean immovable) {
    super.setImmovable(immovable);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setElasticity(float elasticity) {
    super.setElasticity(elasticity);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setMass(float mass) {
    super.setMass(mass);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setAllowCollisions(int allowCollisions) {
    super.setAllowCollisions(allowCollisions);
    return this;
  }

  @Override
  public @NotNull FlixelCamera3d setSolid(boolean solid) {
    super.setSolid(solid);
    return this;
  }

  /**
   * Sets the vertical field of view of a perspective camera. A smaller angle zooms in, like a telephoto lens.
   *
   * @param fov The field of view, in degrees, between 0 and 180 (not included).
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If the angle is out of range.
   */
  public @NotNull FlixelCamera3d setFov(float fov) {
    checkFov(fov);
    if (this.fov != fov) {
      this.fov = fov;
      projectionDirty = true;
    }
    return this;
  }

  /**
   * Returns the vertical field of view of a perspective camera.
   *
   * @return The field of view, in radians.
   */
  public float getFovRad() {
    return fov * FlixelMath.DEG_TO_RAD;
  }

  /**
   * Sets the vertical field of view of a perspective camera.
   *
   * @param fov The field of view, in radians, between 0 and pi (not included).
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If the angle is out of range.
   * @see #setFov(float)
   */
  public @NotNull FlixelCamera3d setFovRad(float fov) {
    return setFov(fov * FlixelMath.RAD_TO_DEG);
  }

  /**
   * Sets the distance to the near plane. Anything closer to the camera is not drawn.
   *
   * @param near The distance, in meters. A perspective camera needs it above zero.
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If the value is out of range or not closer than the far plane.
   */
  public @NotNull FlixelCamera3d setNear(float near) {
    checkPlanes(near, far, !orthographic);
    if (this.near != near) {
      this.near = near;
      projectionDirty = true;
    }
    return this;
  }

  /**
   * Sets the distance to the far plane. Anything farther from the camera is not drawn.
   *
   * @param far The distance, in meters. Must be greater than the near plane.
   * @return This camera, for chaining.
   * @throws IllegalArgumentException If the value is not farther than the near plane.
   */
  public @NotNull FlixelCamera3d setFar(float far) {
    checkPlanes(near, far, !orthographic);
    if (this.far != far) {
      this.far = far;
      projectionDirty = true;
    }
    return this;
  }

  /**
   * Sets the aspect ratio, the width of the view divided by its height.
   *
   * <p>A scene sets this to its own size before every frame, so you only need it for a camera used on its own.
   *
   * @param aspect The aspect ratio. Values that are not positive are ignored.
   * @return This camera, for chaining.
   */
  public @NotNull FlixelCamera3d setAspect(float aspect) {
    if (aspect > 0f && this.aspect != aspect) {
      this.aspect = aspect;
      projectionDirty = true;
    }
    return this;
  }

  /**
   * Returns the vertical field of view of a perspective camera.
   *
   * @return The field of view, in degrees.
   */
  public float getFov() {
    return fov;
  }

  public float getNear() {
    return near;
  }

  public float getFar() {
    return far;
  }

  public float getAspect() {
    return aspect;
  }

  /**
   * Returns how many meters of the world an orthographic camera shows from bottom to top.
   *
   * @return The orthographic height, in meters.
   */
  public float getOrthoHeight() {
    return orthoHeight;
  }

  public boolean isOrthographic() {
    return orthographic;
  }
}
