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
import org.flixelgdx.asset.FlixelAsset;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.g3d.math.FlixelRay;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.g3d.physics.FlixelRaycastHit;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

/**
 * Many copies of the same mesh and material, such as the trees of a forest, the grass of a field or the crates of a
 * warehouse, drawn with one draw command per mesh.
 *
 * <p>Think of a rubber stamp: a hundred separate {@link FlixelModel}s are a hundred drawings made by hand, while an
 * instanced model inks the stamp once and presses it wherever a copy (an <em>instance</em>) goes. Each instance has
 * its own position, rotation, scale and tint, set by its index; everything else (the mesh, the material, the shader)
 * is shared, which is what lets the GPU draw all of them at once.
 *
 * <pre>{@code
 * FlixelInstancedModel forest = new FlixelInstancedModel().loadModel(Flixel.files.internal("models/tree.glb"));
 * for (int i = 0; i < 5000; i++) {
 *   forest.addInstance(Flixel.random.nextFloat(-200f, 200f), 0f, Flixel.random.nextFloat(-200f, 200f),
 *       Flixel.random.nextFloat(0f, 360f), Flixel.random.nextFloat(0.8f, 1.2f));
 * }
 * scene.add(forest);
 * }</pre>
 *
 * <h2>How instances are stored and drawn</h2>
 *
 * <p>Each instance takes one row of {@value #FLOATS} floats in an array: the first three rows of its matrix (the fourth
 * is always {@code 0, 0, 0, 1}) and its tint. The rows are copied into a GPU vertex buffer that steps once per
 * instance, and only the rows between the first and the last one that changed since the last frame are copied again,
 * so a forest that never moves costs no upload at all. The array doubles when it is full ({@link #ensureCapacity(int)}
 * makes room up front), and the GPU buffer is only created again when the array outgrew it.
 *
 * <p>The instances live in this object's own space: the model's position, rotation and scale (its world matrix) apply
 * on top of every instance's, so moving the whole forest moves no row. The vertex shader works out each instance's
 * normal matrix from its matrix (see {@link FlixelWgsl3d}), so any scale, even a different one on each axis, lights
 * correctly.
 *
 * <h2>Culling</h2>
 *
 * <p>The model is culled as a whole: the box around every instance (measured again only after an instance changed) is
 * tested against the camera's view, and either every instance is drawn or none is. Testing each instance would mean
 * copying the visible rows into a new buffer every frame (a vertex shader cannot skip rows of a vertex buffer, and
 * storage buffers are not available in the vertex stage of every device), which would cost more than letting the GPU
 * clip the copies that are out of view. For a large world, split the instances into a few models by area (one per
 * chunk of the map), so whole chunks behind the camera are skipped.
 *
 * <h2>What is supported</h2>
 *
 * <ul>
 *   <li>Every material, shader and alpha mode, fog, the retro look, and real-time shadows: instances cast shadows
 *       (unless {@link #setCastShadows(boolean)} turns them off for the whole model) and receive them.</li>
 *   <li>Blended ({@link FlixelMaterial.AlphaMode#BLEND}) materials: the model is sorted with the other blended meshes
 *       by the center of its box, but its instances are drawn in their own order, not from back to front. Prefer
 *       {@link FlixelMaterial.AlphaMode#MASK} for leaves and grass.</li>
 *   <li>Picking: {@link #raycastInstances(FlixelRay, float, FlixelRaycastHit)} finds the instance a ray hits, by the
 *       box around its mesh, and {@link FlixelRaycastHit#getInstance()} says which one.</li>
 *   <li>A custom shader draws instances through its {@code vs_instanced} entry point, or the preamble's default when
 *       it has no vertex entry at all.</li>
 * </ul>
 *
 * <p>Not supported: outlines (an instanced draw never gets one), skinning and morph targets (a loaded file's skinned
 * meshes are skipped and its morphed meshes show their base shape), per-instance hitboxes and collisions (the model's
 * hitbox is empty, so scene raycasts and overlaps skip it), and mirrored instances (a negative scale on one axis turns
 * an instance inside out unless its material is double-sided; mirror the whole model instead, which works).
 *
 * <h2>Instancing or separate models?</h2>
 *
 * <p>Use an instanced model for many copies (dozens to tens of thousands) of the same mesh and material that need no
 * logic of their own. Use separate {@link FlixelModel}s for objects that animate, collide, get outlined or must be
 * culled one by one, or when there are only a handful of them.
 */
public class FlixelInstancedModel extends FlixelObject3d {

  /** How many floats one instance takes in the instance buffer: three matrix rows and a tint. */
  public static final int FLOATS = FlixelWgsl3d.INSTANCE_STRIDE / 4;

  // Position (3), rotation as a quaternion (4) and scale (3) of each instance.
  private static final int STATE = 10;
  private static final FlixelMesh[] NO_MESHES = {};
  private static final FlixelMaterial[] NO_MATERIALS = {};
  private static final boolean[] NO_FLAGS = {};
  private static final FlixelQuaternion SCRATCH_ROTATION = new FlixelQuaternion();
  private static final FlixelMatrix SCRATCH_MATRIX = new FlixelMatrix();
  private static final FlixelMatrix SCRATCH_INVERSE = new FlixelMatrix();
  private static final FlixelVector3 SCRATCH_VECTOR = new FlixelVector3();
  private static final FlixelVector3 SCRATCH_NORMAL = new FlixelVector3();
  private static final FlixelRay LOCAL_RAY = new FlixelRay();
  private static final FlixelBox3 SCRATCH_BOX = new FlixelBox3();

  private final FlixelInstanceBuffer instances = new FlixelInstanceBuffer(FLOATS, FlixelInstanceBuffer.KIND_MODEL);
  // The box around every instance, in this object's own space, and the box around every mesh of one instance.
  private final FlixelBox3 instanceBounds = new FlixelBox3();
  private final FlixelBox3 meshBounds = new FlixelBox3();
  private float[] state = new float[STATE * 16];
  private FlixelMesh[] meshes = NO_MESHES;
  private FlixelMaterial[] materials = NO_MATERIALS;
  @Nullable
  private FlixelModelData data;
  @Nullable
  private FlixelAsset<?> asset;
  // Which meshes this model made itself (a loaded node's mesh moved by the node's transform), to destroy them.
  private boolean[] ownedMeshes = NO_FLAGS;

  private boolean ownsData;
  private boolean boundsDirty;

  /** Creates an instanced model with no mesh and no instances. Set a mesh or load a model file before drawing it. */
  public FlixelInstancedModel() {
    super(0f, 0f, 0f);
  }

  /**
   * Creates an instanced model that draws copies of one mesh with one material.
   *
   * @param mesh The mesh every instance shows.
   * @param material How the mesh looks.
   */
  public FlixelInstancedModel(@NotNull FlixelMesh mesh, @NotNull FlixelMaterial material) {
    this();
    setMesh(mesh, material);
  }

  /**
   * Loads a glTF 2.0 model file ({@code .glb} or {@code .gltf}) and draws copies of every mesh in its default scene,
   * replacing the meshes this model showed before. The instances are kept.
   *
   * <p>The file is loaded through {@code Flixel.assets} and shared, like {@link FlixelModel#loadModel(FlixelFile)}.
   * Each node's transform in the file (from the scene's root down to the node) is baked into a copy of its meshes once,
   * here, so every instance shows the whole model as it was modeled; meshes of nodes without a transform are shared
   * with the file. Skinned meshes are skipped (with a warning), and morphed meshes show their base shape. The file's
   * materials are used as they are.
   *
   * @param file The model file.
   * @return This model, for chaining.
   * @throws FlixelGltfException If the file cannot be read, is broken, or needs something that is not supported.
   */
  public @NotNull FlixelInstancedModel loadModel(@NotNull FlixelFile file) {
    Objects.requireNonNull(file, "The model file cannot be null.");
    FlixelModelData.registerLoader();
    FlixelAsset<?> handle = Flixel.assets.get(file.getPath());
    Object content;
    try {
      content = handle.get();
    } catch (IllegalStateException e) {
      if (e.getCause() instanceof FlixelGltfException gltf) {
        throw gltf;
      }
      throw e;
    }
    if (content instanceof FlixelModelData shared && !shared.isDestroyed()) {
      handle.retain();
      useData(shared, handle, false);
    } else {
      // Without a real asset manager (before the game starts, or in a headless run), the model keeps its own copy.
      useData(FlixelModelData.load(file), null, true);
    }
    return this;
  }

  /**
   * Draws copies of one mesh with one material, replacing what the model drew before (and letting go of a loaded
   * file). The instances are kept. A skinned mesh is drawn unbent, in the pose it was modeled in.
   *
   * @param mesh The mesh every instance shows. It is not destroyed with this model, because other objects may share
   *     it.
   * @param material How the mesh looks.
   * @return This model, for chaining.
   */
  public @NotNull FlixelInstancedModel setMesh(@NotNull FlixelMesh mesh, @NotNull FlixelMaterial material) {
    Objects.requireNonNull(mesh, "The mesh cannot be null.");
    Objects.requireNonNull(material, "The material cannot be null.");
    releaseParts();
    meshes = new FlixelMesh[] { mesh };
    materials = new FlixelMaterial[] { material };
    ownedMeshes = new boolean[1];
    measureMeshes();
    return this;
  }

  /**
   * Gives every mesh of the model the same material, such as one shared by a whole forest.
   *
   * @param material The material. It is not destroyed with this model.
   * @return This model, for chaining.
   */
  public @NotNull FlixelInstancedModel setMaterial(@NotNull FlixelMaterial material) {
    Objects.requireNonNull(material, "The material cannot be null.");
    Arrays.fill(materials, material);
    return this;
  }

  /**
   * Adds an instance at a position, with no rotation, a scale of 1 and a white tint.
   *
   * @param x The x position, in meters, in this model's own space.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @return The index of the new instance, which is the number of instances before it was added.
   */
  public int addInstance(float x, float y, float z) {
    return addInstance(x, y, z, 0f, 1f);
  }

  /**
   * Adds an instance at a position, turned around the up axis and scaled the same on every axis, with a white tint.
   * This is the usual way to scatter trees or rocks.
   *
   * @param x The x position, in meters, in this model's own space.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @param angleY The turn around the y axis, in degrees.
   * @param scale The scale on every axis.
   * @return The index of the new instance, which is the number of instances before it was added.
   */
  public int addInstance(float x, float y, float z, float angleY, float scale) {
    int index = instances.add();
    if (state.length < instances.getCapacity() * STATE) {
      state = Arrays.copyOf(state, instances.getCapacity() * STATE);
    }
    int at = index * STATE;
    state[at] = x;
    state[at + 1] = y;
    state[at + 2] = z;
    float half = angleY * 0.5f * ((float) Math.PI / 180f);
    state[at + 3] = 0f;
    state[at + 4] = (float) Math.sin(half);
    state[at + 5] = 0f;
    state[at + 6] = (float) Math.cos(half);
    state[at + 7] = scale;
    state[at + 8] = scale;
    state[at + 9] = scale;
    float[] rows = instances.getData();
    int tint = index * FLOATS + 12;
    rows[tint] = 1f;
    rows[tint + 1] = 1f;
    rows[tint + 2] = 1f;
    rows[tint + 3] = 1f;
    writeMatrix(index);
    return index;
  }

  /**
   * Removes an instance. The last instance moves into its place to keep the instances packed, so its index becomes
   * {@code index}; every other index stays the same.
   *
   * @param index The instance to remove.
   * @return The index the moved instance had before, which is {@code index} itself when the last one was removed.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public int removeInstance(int index) {
    checkIndex(index);
    int last = instances.removeSwap(index);
    if (last != index) {
      System.arraycopy(state, last * STATE, state, index * STATE, STATE);
    }
    boundsDirty = true;
    return last;
  }

  /** Removes every instance. The memory they used is kept for the next ones. */
  public void clearInstances() {
    instances.clear();
    boundsDirty = true;
  }

  /**
   * Makes room for a number of instances at once, so adding them one by one never grows the arrays. Call it before
   * adding thousands of instances.
   *
   * @param capacity How many instances must fit.
   * @return This model, for chaining.
   * @throws IllegalArgumentException If {@code capacity} is negative.
   */
  public @NotNull FlixelInstancedModel ensureCapacity(int capacity) {
    if (capacity < 0) {
      throw new IllegalArgumentException("The capacity cannot be negative, but it was " + capacity + ".");
    }
    instances.ensureCapacity(capacity);
    if (state.length < instances.getCapacity() * STATE) {
      state = Arrays.copyOf(state, instances.getCapacity() * STATE);
    }
    return this;
  }

  /**
   * Moves an instance.
   *
   * @param index The instance.
   * @param x The x position, in meters, in this model's own space.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstancePosition(int index, float x, float y, float z) {
    checkIndex(index);
    int at = index * STATE;
    state[at] = x;
    state[at + 1] = y;
    state[at + 2] = z;
    writeMatrix(index);
    return this;
  }

  /**
   * Turns an instance. The quaternion is copied and normalized.
   *
   * @param index The instance.
   * @param rotation The rotation.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceRotation(int index, @NotNull FlixelQuaternion rotation) {
    checkIndex(index);
    FlixelQuaternion q = SCRATCH_ROTATION.set(rotation).normalize();
    putRotation(index, q);
    return this;
  }

  /**
   * Turns an instance with three angles in degrees, like {@link FlixelObject3d#setAngles(float, float, float)}.
   *
   * @param index The instance.
   * @param degreesX The turn around the x axis.
   * @param degreesY The turn around the y axis.
   * @param degreesZ The turn around the z axis.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceAngles(int index, float degreesX, float degreesY, float degreesZ) {
    checkIndex(index);
    putRotation(index, SCRATCH_ROTATION.setFromEuler(degreesX, degreesY, degreesZ));
    return this;
  }

  /**
   * Turns an instance with three angles in radians, like {@link FlixelObject3d#setAnglesRad(float, float, float)}.
   *
   * @param index The instance.
   * @param radiansX The turn around the x axis.
   * @param radiansY The turn around the y axis.
   * @param radiansZ The turn around the z axis.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceAnglesRad(int index, float radiansX, float radiansY,
      float radiansZ) {
    checkIndex(index);
    putRotation(index, SCRATCH_ROTATION.setFromEulerRad(radiansX, radiansY, radiansZ));
    return this;
  }

  /**
   * Scales an instance the same on every axis.
   *
   * @param index The instance.
   * @param scale The scale.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceScale(int index, float scale) {
    return setInstanceScale(index, scale, scale, scale);
  }

  /**
   * Scales an instance on each axis. Keep the scales positive: a negative one turns the instance inside out unless the
   * material is double-sided (see the class description).
   *
   * @param index The instance.
   * @param scaleX The scale on the x axis.
   * @param scaleY The scale on the y axis.
   * @param scaleZ The scale on the z axis.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceScale(int index, float scaleX, float scaleY, float scaleZ) {
    checkIndex(index);
    int at = index * STATE;
    state[at + 7] = scaleX;
    state[at + 8] = scaleY;
    state[at + 9] = scaleZ;
    writeMatrix(index);
    return this;
  }

  /**
   * Tints an instance: its base color is multiplied by this color, alpha included.
   *
   * @param index The instance.
   * @param color The tint, as it appears on screen. It is copied.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceColor(int index, @NotNull FlixelColor color) {
    return setInstanceColor(index, color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
  }

  /**
   * Tints an instance: its base color is multiplied by this color, alpha included.
   *
   * @param index The instance.
   * @param r The red amount, from 0 to 1.
   * @param g The green amount, from 0 to 1.
   * @param b The blue amount, from 0 to 1.
   * @param a The alpha, from 0 to 1.
   * @return This model, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelInstancedModel setInstanceColor(int index, float r, float g, float b, float a) {
    checkIndex(index);
    float[] rows = instances.getData();
    int at = index * FLOATS + 12;
    rows[at] = r;
    rows[at + 1] = g;
    rows[at + 2] = b;
    rows[at + 3] = a;
    instances.markChanged(index);
    return this;
  }

  /**
   * Writes the rotation of an instance into a quaternion.
   *
   * @param index The instance.
   * @param out The quaternion that receives it.
   * @return {@code out}, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelQuaternion getInstanceRotation(int index, @NotNull FlixelQuaternion out) {
    checkIndex(index);
    int at = index * STATE;
    return out.set(state[at + 3], state[at + 4], state[at + 5], state[at + 6]);
  }

  /**
   * Writes the tint of an instance into a color.
   *
   * @param index The instance.
   * @param out The color that receives it.
   * @return {@code out}, for chaining.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public @NotNull FlixelColor getInstanceColor(int index, @NotNull FlixelColor out) {
    checkIndex(index);
    float[] rows = instances.getData();
    int at = index * FLOATS + 12;
    return out.set(rows[at], rows[at + 1], rows[at + 2], rows[at + 3]);
  }

  /**
   * Returns the x position of an instance, in this model's own space.
   *
   * @param index The instance.
   * @return The x position, in meters.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public float getInstanceX(int index) {
    return stateAt(index, 0);
  }

  /**
   * Returns the y position of an instance, in this model's own space.
   *
   * @param index The instance.
   * @return The y position, in meters.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public float getInstanceY(int index) {
    return stateAt(index, 1);
  }

  /**
   * Returns the z position of an instance, in this model's own space.
   *
   * @param index The instance.
   * @return The z position, in meters.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public float getInstanceZ(int index) {
    return stateAt(index, 2);
  }

  /**
   * Returns the x scale of an instance.
   *
   * @param index The instance.
   * @return The scale on the x axis.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public float getInstanceScaleX(int index) {
    return stateAt(index, 7);
  }

  /**
   * Returns the y scale of an instance.
   *
   * @param index The instance.
   * @return The scale on the y axis.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public float getInstanceScaleY(int index) {
    return stateAt(index, 8);
  }

  /**
   * Returns the z scale of an instance.
   *
   * @param index The instance.
   * @return The scale on the z axis.
   * @throws IndexOutOfBoundsException If there is no instance at {@code index}.
   */
  public float getInstanceScaleZ(int index) {
    return stateAt(index, 9);
  }

  /**
   * Writes the box around every instance into {@code out}, in this model's own space (before its world matrix). It is
   * the box the renderer culls the model with, measured again only after an instance changed.
   *
   * @param out The box that receives it. It is empty when the model has no instances or no mesh.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelBox3 getInstanceBounds(@NotNull FlixelBox3 out) {
    return out.set(updateBounds());
  }

  /**
   * Draws every instance of every mesh, one draw command per mesh, when the model is visible and has instances. In the
   * shadow pass it draws nothing when it does not cast shadows ({@link #isCastShadows()}).
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {
    if (!visible || instances.getCount() == 0 || renderer.isShadowPass() && !isCastShadows()) {
      return;
    }
    FlixelBox3 bounds = updateBounds();
    FlixelMatrix world = getWorldMatrix();
    boolean mirrored = isWorldMirrored();
    boolean receives = isReceiveShadows();
    for (int i = 0; i < meshes.length; i++) {
      FlixelMesh mesh = meshes[i];
      FlixelMaterial material = materials[i];
      if (mesh != null && material != null) {
        renderer.submitInstances(mesh, material, world, mirrored, FlixelRenderer3d.PLAIN_EXTRAS, receives, instances,
            bounds);
      }
    }
  }

  /**
   * Finds the nearest instance a ray hits, testing the box around the model's meshes, turned, scaled and moved like
   * each instance. The box is tested, not the triangles, so a hit is a little generous around thin or round meshes.
   *
   * <p>Nothing is allocated, but every instance is tested, so call it when the player clicks, not for every instance
   * every frame.
   *
   * <pre>{@code
   * if (forest.raycastInstances(ray, 100f, hit)) {
   *   forest.setInstanceColor(hit.getInstance(), FlixelColor.RED);
   * }
   * }</pre>
   *
   * @param ray The ray, in world space.
   * @param maxDistance The farthest distance along the ray that counts, in meters.
   * @param hit Receives the nearest hit, with {@link FlixelRaycastHit#getInstance()} set to the instance. It is cleared
   *     first.
   * @return {@code true} when an instance was hit within {@code maxDistance}.
   */
  public boolean raycastInstances(@NotNull FlixelRay ray, float maxDistance, @NotNull FlixelRaycastHit hit) {
    hit.reset();
    FlixelBox3 bounds = updateBounds();
    if (bounds.isEmpty() || !(maxDistance >= 0f)) {
      return false;
    }
    FlixelMatrix world = getWorldMatrix();
    float whole = ray.intersectBox(bounds.transform(world, SCRATCH_BOX));
    if (whole == FlixelRay.MISS || whole > maxDistance) {
      return false;
    }
    int best = -1;
    float bestDistance = maxDistance;
    float normalX = 0f;
    float normalY = 0f;
    float normalZ = 0f;
    for (int i = 0, n = instances.getCount(); i < n; i++) {
      FlixelMatrix3d.mul(world, instanceMatrix(i, SCRATCH_MATRIX), SCRATCH_MATRIX);
      if (!FlixelMatrix3d.invert(SCRATCH_MATRIX, SCRATCH_INVERSE)) {
        continue;
      }
      FlixelVector3 v = SCRATCH_VECTOR.set(ray.getOriginX(), ray.getOriginY(), ray.getOriginZ())
          .transformPoint(SCRATCH_INVERSE);
      float originX = v.x;
      float originY = v.y;
      float originZ = v.z;
      v.set(ray.getDirectionX(), ray.getDirectionY(), ray.getDirectionZ()).transformDirection(SCRATCH_INVERSE);
      // The local ray is normalized again, so a local distance is the world distance times this length.
      float stretch = v.length();
      if (!(stretch > 0f) || Float.isInfinite(stretch)) {
        continue;
      }
      float distance = LOCAL_RAY.set(originX, originY, originZ, v.x, v.y, v.z).intersectBox(meshBounds,
          SCRATCH_NORMAL) / stretch;
      if (distance < 0f || distance > bestDistance || best >= 0 && distance == bestDistance) {
        continue;
      }
      best = i;
      bestDistance = distance;
      // Normals move with the inverse transpose of the matrix, so they stay at right angles to the box's sides.
      float[] m = SCRATCH_INVERSE.val;
      FlixelVector3 local = SCRATCH_NORMAL;
      normalX = m[FlixelMatrix.M00] * local.x + m[FlixelMatrix.M10] * local.y + m[FlixelMatrix.M20] * local.z;
      normalY = m[FlixelMatrix.M01] * local.x + m[FlixelMatrix.M11] * local.y + m[FlixelMatrix.M21] * local.z;
      normalZ = m[FlixelMatrix.M02] * local.x + m[FlixelMatrix.M12] * local.y + m[FlixelMatrix.M22] * local.z;
    }
    if (best < 0) {
      return false;
    }
    FlixelVector3 normal = SCRATCH_NORMAL.set(normalX, normalY, normalZ).normalize();
    hit.set(this, bestDistance, ray.getOriginX() + ray.getDirectionX() * bestDistance,
        ray.getOriginY() + ray.getDirectionY() * bestDistance, ray.getOriginZ() + ray.getDirectionZ() * bestDistance,
        normal.x, normal.y, normal.z).setInstance(best);
    return true;
  }

  /**
   * Cleans up this model for good: frees its instance buffer and the meshes it baked from a loaded file, and releases
   * the file. Meshes and materials given to {@link #setMesh(FlixelMesh, FlixelMaterial)} or
   * {@link #setMaterial(FlixelMaterial)} are let go, but not destroyed, because other objects may share them.
   */
  @Override
  public void destroy() {
    super.destroy();
    releaseParts();
    instances.destroy();
    instances.clear();
  }

  /**
   * Writes the matrix that places an instance inside this model (its position, rotation and scale) into {@code out}.
   *
   * @param index The instance.
   * @param out The matrix that receives it.
   * @return {@code out}, for chaining.
   */
  @NotNull
  FlixelMatrix instanceMatrix(int index, @NotNull FlixelMatrix out) {
    int at = index * STATE;
    SCRATCH_ROTATION.set(state[at + 3], state[at + 4], state[at + 5], state[at + 6]);
    return FlixelMatrix3d.compose(state[at], state[at + 1], state[at + 2], SCRATCH_ROTATION, state[at + 7],
        state[at + 8], state[at + 9], out);
  }

  // Stores a normalized rotation and rebuilds the instance's rows.
  private void putRotation(int index, FlixelQuaternion rotation) {
    int at = index * STATE;
    state[at + 3] = rotation.x;
    state[at + 4] = rotation.y;
    state[at + 5] = rotation.z;
    state[at + 6] = rotation.w;
    writeMatrix(index);
  }

  // Writes the first three rows of an instance's matrix into its row of the instance buffer.
  private void writeMatrix(int index) {
    float[] m = instanceMatrix(index, SCRATCH_MATRIX).val;
    float[] rows = instances.getData();
    int at = index * FLOATS;
    rows[at] = m[FlixelMatrix.M00];
    rows[at + 1] = m[FlixelMatrix.M01];
    rows[at + 2] = m[FlixelMatrix.M02];
    rows[at + 3] = m[FlixelMatrix.M03];
    rows[at + 4] = m[FlixelMatrix.M10];
    rows[at + 5] = m[FlixelMatrix.M11];
    rows[at + 6] = m[FlixelMatrix.M12];
    rows[at + 7] = m[FlixelMatrix.M13];
    rows[at + 8] = m[FlixelMatrix.M20];
    rows[at + 9] = m[FlixelMatrix.M21];
    rows[at + 10] = m[FlixelMatrix.M22];
    rows[at + 11] = m[FlixelMatrix.M23];
    instances.markChanged(index);
    boundsDirty = true;
  }

  // Measures the box around every instance again when an instance or a mesh changed since the last time.
  private FlixelBox3 updateBounds() {
    if (!boundsDirty) {
      return instanceBounds;
    }
    boundsDirty = false;
    instanceBounds.clear();
    if (meshBounds.isEmpty()) {
      return instanceBounds;
    }
    float[] rows = instances.getData();
    float centerX = meshBounds.getCenterX();
    float centerY = meshBounds.getCenterY();
    float centerZ = meshBounds.getCenterZ();
    float halfX = meshBounds.getWidth() * 0.5f;
    float halfY = meshBounds.getHeight() * 0.5f;
    float halfZ = meshBounds.getDepth() * 0.5f;
    for (int i = 0, n = instances.getCount(); i < n; i++) {
      int at = i * FLOATS;
      // A box moved by a matrix: its center moves like a point, and its half size grows by the absolute values of
      // the matrix, which gives the smallest box around the turned box.
      float x = rows[at] * centerX + rows[at + 1] * centerY + rows[at + 2] * centerZ + rows[at + 3];
      float y = rows[at + 4] * centerX + rows[at + 5] * centerY + rows[at + 6] * centerZ + rows[at + 7];
      float z = rows[at + 8] * centerX + rows[at + 9] * centerY + rows[at + 10] * centerZ + rows[at + 11];
      float ex = Math.abs(rows[at]) * halfX + Math.abs(rows[at + 1]) * halfY + Math.abs(rows[at + 2]) * halfZ;
      float ey = Math.abs(rows[at + 4]) * halfX + Math.abs(rows[at + 5]) * halfY + Math.abs(rows[at + 6]) * halfZ;
      float ez = Math.abs(rows[at + 8]) * halfX + Math.abs(rows[at + 9]) * halfY + Math.abs(rows[at + 10]) * halfZ;
      instanceBounds.extend(x - ex, y - ey, z - ez).extend(x + ex, y + ey, z + ez);
    }
    return instanceBounds;
  }

  // Measures the box around every mesh one instance shows.
  private void measureMeshes() {
    meshBounds.clear();
    for (FlixelMesh mesh : meshes) {
      FlixelBox3 box = mesh.getBounds();
      if (!box.isEmpty()) {
        meshBounds.extend(box.getMinX(), box.getMinY(), box.getMinZ()).extend(box.getMaxX(), box.getMaxY(),
            box.getMaxZ());
      }
    }
    boundsDirty = true;
  }

  // Takes the static meshes of a loaded file, each moved by its node's transform in the file.
  @SuppressWarnings("jlint:hot-path-allocation")
  private void useData(FlixelModelData loaded, @Nullable FlixelAsset<?> handle, boolean owned) {
    releaseParts();
    data = loaded;
    asset = handle;
    ownsData = owned;
    int nodeCount = loaded.getNodeCount();
    FlixelMatrix[] nodeMatrices = new FlixelMatrix[nodeCount];
    float[] trs = new float[10];
    FlixelQuaternion rotation = new FlixelQuaternion();
    int parts = 0;
    for (int i = 0; i < nodeCount; i++) {
      loaded.getNodeTransform(i, trs);
      rotation.set(trs[3], trs[4], trs[5], trs[6]);
      nodeMatrices[i] = FlixelMatrix3d.compose(trs[0], trs[1], trs[2], rotation, trs[7], trs[8], trs[9],
          new FlixelMatrix());
      int meshIndex = loaded.getNodeMesh(i);
      if (meshIndex >= 0 && loaded.isNodeInScene(i)) {
        parts += loaded.getMeshPrimitiveCount(meshIndex);
      }
    }
    // Parents come before their children in no particular order, so each node walks up its own chain.
    FlixelMatrix[] rest = new FlixelMatrix[nodeCount];
    for (int i = 0; i < nodeCount; i++) {
      FlixelMatrix matrix = new FlixelMatrix().set(nodeMatrices[i]);
      for (int parent = loaded.getNodeParent(i); parent >= 0; parent = loaded.getNodeParent(parent)) {
        FlixelMatrix3d.mul(nodeMatrices[parent], matrix, matrix);
      }
      rest[i] = matrix;
    }
    FlixelMesh[] partMeshes = new FlixelMesh[parts];
    FlixelMaterial[] partMaterials = new FlixelMaterial[parts];
    boolean[] owns = new boolean[parts];
    int at = 0;
    boolean skippedSkin = false;
    for (int i = 0; i < nodeCount; i++) {
      int meshIndex = loaded.getNodeMesh(i);
      if (meshIndex < 0 || !loaded.isNodeInScene(i)) {
        continue;
      }
      int first = loaded.getMeshFirstPrimitive(meshIndex);
      int end = first + loaded.getMeshPrimitiveCount(meshIndex);
      for (int p = first; p < end; p++) {
        FlixelMesh primitive = loaded.getPrimitive(p);
        if (primitive.isSkinned()) {
          skippedSkin = true;
          continue;
        }
        boolean moved = !isIdentity(rest[i]);
        partMeshes[at] = moved ? bake(primitive, rest[i]) : primitive;
        partMaterials[at] = loaded.getPrimitiveMaterial(p);
        owns[at] = moved;
        at++;
      }
    }
    if (skippedSkin) {
      Flixel.warn("The instanced model of '{}' skips its skinned meshes; instancing draws static meshes only.",
          loaded.getPath());
    }
    meshes = Arrays.copyOf(partMeshes, at);
    materials = Arrays.copyOf(partMaterials, at);
    ownedMeshes = Arrays.copyOf(owns, at);
    measureMeshes();
  }

  /**
   * Returns a copy of a mesh with every vertex moved by a matrix: positions as points, normals by the inverse transpose
   * (normalized again), and tangents as directions. A matrix that mirrors the mesh also flips the order of every
   * triangle's corners and the sign of every tangent, so the outside stays the front.
   */
  @SuppressWarnings("jlint:hot-path-allocation")
  static FlixelMesh bake(FlixelMesh source, FlixelMatrix matrix) {
    float[] m = matrix.val;
    FlixelMatrix inverse = new FlixelMatrix();
    float[] n = FlixelMatrix3d.invert(matrix, inverse) ? inverse.val : m;
    boolean inverted = n != m;
    float[] vertices = source.getVertices().clone();
    for (int v = 0; v < vertices.length; v += FlixelMesh.FLOATS_PER_VERTEX) {
      float x = vertices[v];
      float y = vertices[v + 1];
      float z = vertices[v + 2];
      vertices[v] = m[FlixelMatrix.M00] * x + m[FlixelMatrix.M01] * y + m[FlixelMatrix.M02] * z + m[FlixelMatrix.M03];
      vertices[v + 1] = m[FlixelMatrix.M10] * x + m[FlixelMatrix.M11] * y + m[FlixelMatrix.M12] * z
          + m[FlixelMatrix.M13];
      vertices[v + 2] = m[FlixelMatrix.M20] * x + m[FlixelMatrix.M21] * y + m[FlixelMatrix.M22] * z
          + m[FlixelMatrix.M23];
      float nx = vertices[v + 3];
      float ny = vertices[v + 4];
      float nz = vertices[v + 5];
      // The inverse transpose: row r of the result is column r of the inverse.
      float ox = inverted ? n[FlixelMatrix.M00] * nx + n[FlixelMatrix.M10] * ny + n[FlixelMatrix.M20] * nz : nx;
      float oy = inverted ? n[FlixelMatrix.M01] * nx + n[FlixelMatrix.M11] * ny + n[FlixelMatrix.M21] * nz : ny;
      float oz = inverted ? n[FlixelMatrix.M02] * nx + n[FlixelMatrix.M12] * ny + n[FlixelMatrix.M22] * nz : nz;
      float length = (float) Math.sqrt(ox * ox + oy * oy + oz * oz);
      if (length > 0f) {
        vertices[v + 3] = ox / length;
        vertices[v + 4] = oy / length;
        vertices[v + 5] = oz / length;
      }
    }
    boolean mirrored = FlixelMatrix3d.determinant(matrix) < 0f;
    int[] indices = source.getIndices();
    if (mirrored) {
      indices = indices.clone();
      for (int i = 0; i < indices.length; i += 3) {
        int swap = indices[i + 1];
        indices[i + 1] = indices[i + 2];
        indices[i + 2] = swap;
      }
    }
    float[] tangents = source.getTangents();
    if (tangents != null) {
      tangents = tangents.clone();
      for (int t = 0; t < tangents.length; t += FlixelMesh.FLOATS_PER_TANGENT) {
        float x = tangents[t];
        float y = tangents[t + 1];
        float z = tangents[t + 2];
        float tx = m[FlixelMatrix.M00] * x + m[FlixelMatrix.M01] * y + m[FlixelMatrix.M02] * z;
        float ty = m[FlixelMatrix.M10] * x + m[FlixelMatrix.M11] * y + m[FlixelMatrix.M12] * z;
        float tz = m[FlixelMatrix.M20] * x + m[FlixelMatrix.M21] * y + m[FlixelMatrix.M22] * z;
        float length = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (length > 0f) {
          tangents[t] = tx / length;
          tangents[t + 1] = ty / length;
          tangents[t + 2] = tz / length;
        }
        if (mirrored) {
          tangents[t + 3] = -tangents[t + 3];
        }
      }
    }
    return new FlixelMesh(vertices, indices, tangents);
  }

  private static boolean isIdentity(FlixelMatrix matrix) {
    float[] m = matrix.val;
    for (int i = 0; i < 16; i++) {
      float expected = i % 5 == 0 ? 1f : 0f;
      if (Math.abs(m[i] - expected) > 1e-6f) {
        return false;
      }
    }
    return true;
  }

  // Lets go of the meshes, materials and file the model drew, destroying only the meshes it baked itself.
  private void releaseParts() {
    for (int i = 0; i < meshes.length; i++) {
      if (ownedMeshes[i]) {
        meshes[i].destroy();
      }
    }
    meshes = NO_MESHES;
    materials = NO_MATERIALS;
    ownedMeshes = NO_FLAGS;
    meshBounds.clear();
    boundsDirty = true;
    if (asset != null) {
      asset.release();
      asset = null;
    }
    if (data != null && ownsData) {
      data.destroy();
    }
    data = null;
    ownsData = false;
  }

  private float stateAt(int index, int offset) {
    checkIndex(index);
    return state[index * STATE + offset];
  }

  private void checkIndex(int index) {
    if (index < 0 || index >= instances.getCount()) {
      throw new IndexOutOfBoundsException("There is no instance " + index + "; the model has "
          + instances.getCount() + ".");
    }
  }

  /**
   * Returns how many meshes one instance shows: 1 for a single mesh, or the number of static meshes of a loaded file.
   *
   * @return The number of draw commands the model records per pass.
   */
  public int getMeshCount() {
    return meshes.length;
  }

  /**
   * Returns one of the meshes an instance shows.
   *
   * @param index From 0 to {@link #getMeshCount()} minus 1.
   * @return The mesh.
   */
  public @NotNull FlixelMesh getMesh(int index) {
    return meshes[index];
  }

  /**
   * Returns the material of one of the meshes an instance shows.
   *
   * @param index From 0 to {@link #getMeshCount()} minus 1.
   * @return The material.
   */
  public @NotNull FlixelMaterial getMaterial(int index) {
    return materials[index];
  }

  /**
   * Returns how many instances the model draws.
   *
   * @return The number of instances.
   */
  public int getInstanceCount() {
    return instances.getCount();
  }

  /**
   * Returns how many instances fit before the arrays grow.
   *
   * @return The capacity, at least {@link #getInstanceCount()}.
   */
  public int getCapacity() {
    return instances.getCapacity();
  }

  public @Nullable FlixelModelData getModelData() {
    return data;
  }

  @NotNull
  FlixelInstanceBuffer getInstances() {
    return instances;
  }
}
