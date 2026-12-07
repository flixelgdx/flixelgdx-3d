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
import org.flixelgdx.FlixelSprite;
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

import java.util.Objects;

/**
 * A 3D object drawn from a mesh with a material, or from a whole glTF model file, the 3D counterpart of a
 * {@link FlixelSprite}.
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
 *
 * <h2>Loading a model file</h2>
 *
 * <p>{@link #loadModel(FlixelFile)} loads a glTF 2.0 file ({@code .glb} or {@code .gltf}), the format most 3D tools
 * export. Like {@code loadGraphic(...)} on a sprite, the file is loaded once through {@code Flixel.assets} and shared
 * ({@link FlixelModelData}), so a hundred trees cost one copy of the tree on the GPU.
 *
 * <pre>{@code
 * FlixelModel duck = new FlixelModel().loadModel(Flixel.files.internal("models/duck.glb")).setPosition(0f, 0f, -2f);
 * scene.add(duck);
 *
 * // Move one part of the model, and paint one of its meshes gold.
 * FlixelModelNode head = duck.findNode("Head");
 * duck.setMaterial("Beak", FlixelMaterial.lit(FlixelColor.YELLOW));
 * }</pre>
 *
 * <p>A file holds a tree of nodes, each with its own transform and maybe a mesh. The model creates one
 * {@link FlixelModelNode} per node and attaches them to itself with {@link #addChild(FlixelObject3d)}, so each node's
 * world matrix is the model's world matrix times the node transforms above it, rebuilt only after something moved.
 * {@link #draw3d(FlixelRenderer3d)} then draws every mesh of every node in the file's default scene with that node's
 * world matrix. The nodes are not added to the scene: the model draws them, and they draw nothing on their own.
 *
 * <h2>Animations</h2>
 *
 * <p>Clips stored in the file (a walk, a jump, a blink) play with {@link #animation}, which moves the model's nodes
 * every {@link #update(float)}:
 *
 * <pre>{@code
 * FlixelModel fox = new FlixelModel().loadModel(Flixel.files.internal("models/fox.glb"));
 * fox.animation.play("Run");
 * }</pre>
 *
 * <p>Skinned meshes (a character's body bent by its skeleton) are bent on the GPU: each frame the model works out one
 * matrix per joint from where the animation put the joints, uploads them once, and every primitive of the skin (and its
 * shadow) is bent by them. Frustum culling uses the box around every joint's share of the mesh, moved with its joint,
 * which always holds the bent mesh. The hitbox and precise raycasts still use the pose the mesh was modeled in.
 *
 * <p>Morph targets (a smile, a blink) are blended on the CPU into this model's own copy of the morphed primitives
 * whenever a node's weights change ({@link FlixelModelNode#setMorphWeight(int, float)} or an animation), then uploaded
 * again, so the scene, the shadows, raycasts and the hitbox all see the blended shape. At most
 * {@value FlixelMorphTargets#MAX_ACTIVE} targets with the largest weights are blended at once.
 *
 * <h2>Hitbox</h2>
 *
 * <p>Like a sprite that takes the size of its graphic, a model sizes its hitbox (see {@link FlixelObject3d}) to the
 * box around its mesh, or around every mesh of a loaded file, whenever a mesh is set or a file is loaded. Turning or
 * scaling the model later does not change the hitbox; call {@link #updateHitbox()} to measure it again.
 *
 * <h2>Precise raycasts</h2>
 *
 * <p>{@link #raycastTriangles(FlixelRay, float, FlixelRaycastHit)} tests a ray against the triangles the model draws,
 * for precise picking. It reads the positions and indices every {@link FlixelMesh} already keeps in memory (to upload
 * them again after a GPU loss), so it costs no extra memory.
 */
public class FlixelModel extends FlixelObject3d {

  private static final FlixelModelNode[] NO_NODES = {};
  private static final FlixelMaterial[] NO_MATERIALS = {};
  private static final FlixelBox3 SCRATCH_BOUNDS = new FlixelBox3();
  private static final FlixelBox3 SCRATCH_PART = new FlixelBox3();
  private static final FlixelMatrix SCRATCH_INVERSE = new FlixelMatrix();
  private static final FlixelRay LOCAL_RAY = new FlixelRay();
  private static final FlixelVector3 SCRATCH_VECTOR = new FlixelVector3();
  private static final FlixelMatrix SCRATCH_JOINT = new FlixelMatrix();
  private static final FlixelMatrix SCRATCH_BIND = new FlixelMatrix();
  private static final FlixelBox3 SCRATCH_JOINT_BOX = new FlixelBox3();
  private static final float[][] NO_PALETTES = {};
  private static final long[] NO_OFFSETS = {};
  private static final int[] NO_FRAMES = {};
  private static final FlixelBox3[] NO_BOXES = {};
  private static final FlixelMesh[][] NO_MORPHS = {};
  private static final int[] PICKED = new int[FlixelMorphTargets.MAX_ACTIVE];

  /**
   * Plays the animation clips of the loaded model file on this model, like a sprite's {@code animation} plays its
   * frames. Each model has its own, so models of the same file can play different clips at different times.
   *
   * <pre>{@code
   * fox.animation.play("Run");          // Loops.
   * fox.animation.play("Walk", 0.25f);  // Blends from the run into a walk over a quarter of a second.
   * }</pre>
   *
   * <p>It does nothing until a file with animations is loaded. {@link #update(float)} moves it forward.
   */
  @NotNull
  public final FlixelModelAnimationController animation = new FlixelModelAnimationController(this);

  @Nullable
  private FlixelMesh mesh;
  @Nullable
  private FlixelMaterial material;
  @Nullable
  private FlixelModelData data;
  @Nullable
  private FlixelAsset<?> asset;
  private final FlixelOutline outline = new FlixelOutline();
  private FlixelModelNode[] nodes = NO_NODES;
  private FlixelMaterial[] partMaterials = NO_MATERIALS;
  // For every skinned node of a loaded file (null for the others): its joint matrices, where they were uploaded, the
  // frame they were computed in, and the box around the bent mesh in the node's space.
  private float[][] palettes = NO_PALETTES;
  private long[] paletteOffsets = NO_OFFSETS;
  private int[] paletteFrames = NO_FRAMES;
  private FlixelBox3[] skinBounds = NO_BOXES;
  // For every skinned node, the box each joint pulls (the file's, or this model's own when morph targets move them).
  private float[][] jointBoxes = NO_PALETTES;
  // For every node whose mesh has morph targets (null for the others): one blended copy of each primitive that has
  // targets (null for those that do not), and the version of the node's weights they were last blended with.
  private FlixelMesh[][] morphMeshes = NO_MORPHS;
  private int[] morphVersions = NO_FRAMES;

  private boolean ownsData;

  /** Creates an empty model at the origin. It draws nothing until a file is loaded or a mesh and material are set. */
  public FlixelModel() {
    this(null, null, 0f, 0f, 0f);
  }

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
    if (mesh != null) {
      updateHitbox();
    }
  }

  /**
   * Loads a glTF 2.0 model file ({@code .glb} or {@code .gltf}) and shows it, replacing what the model showed before.
   *
   * <p>The file is loaded through {@code Flixel.assets}, keyed by its path, so loading the same file in many models
   * reads and uploads it once. The asset manager's file resolver reads it (by default from the game's internal
   * assets), like {@link FlixelMaterial#loadTexture(FlixelFile)}. Buffers and images that a {@code .gltf} file points
   * to are found next to it, and image files are shared with sprites through {@code Flixel.assets}. To avoid a pause
   * in the middle of the game, queue the file in a loading state first (see {@link FlixelModelData}).
   *
   * <p>glTF uses the same coordinates as this extension (y-up, right-handed, meters), so nothing is flipped or scaled.
   * The model's own transform is kept; the nodes start with the transforms the file gives them.
   *
   * @param file The model file.
   * @return This model, for chaining.
   * @throws FlixelGltfException If the file cannot be read, is broken, or needs something that is not supported. The
   *     message names the file and the problem.
   */
  public @NotNull FlixelModel loadModel(@NotNull FlixelFile file) {
    Objects.requireNonNull(file, "The model file cannot be null.");
    FlixelModelData.registerLoader();
    FlixelAsset<?> handle = Flixel.assets.get(file.getPath());
    Object content;
    try {
      content = handle.get();
    } catch (IllegalStateException e) {
      // The asset manager wraps loading errors; the glTF error inside says what is wrong with the file.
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
   * Updates the model like any {@link FlixelObject3d} (arcade motion and the touching flags), then moves its animation
   * forward ({@link #animation}), which poses the nodes of a loaded file.
   *
   * @param elapsed Seconds elapsed since the last frame.
   */
  @Override
  public void update(float elapsed) {
    super.update(elapsed);
    animation.update(elapsed);
  }

  /**
   * Draws this model, when it is visible: the single mesh with its material, or every mesh of the loaded file with
   * the world matrix of the node that shows it. In the shadow pass it draws nothing when it does not cast shadows
   * ({@link #isCastShadows()}).
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  @Override
  public void draw3d(@NotNull FlixelRenderer3d renderer) {
    if (!visible || renderer.isShadowPass() && !isCastShadows()) {
      return;
    }
    FlixelModelData shown = data;
    // The model's own outline replaces those of its materials only while it is on.
    FlixelOutline line = outline.isEnabled() ? outline : null;
    if (shown == null) {
      if (mesh != null && material != null) {
        renderer.submit(mesh, material, getWorldMatrix(), isWorldMirrored(), FlixelRenderer3d.PLAIN_EXTRAS, line,
            isReceiveShadows());
      }
      return;
    }
    boolean receives = isReceiveShadows();
    FlixelModelNode[] all = nodes;
    for (int i = 0; i < all.length; i++) {
      int meshIndex = shown.getNodeMesh(i);
      if (meshIndex < 0 || !shown.isNodeInScene(i) || !isNodeShown(shown, i)) {
        continue;
      }
      FlixelModelNode node = all[i];
      if (morphMeshes[i] != null) {
        blendMorphs(shown, i);
      }
      FlixelMatrix world = node.getWorldMatrix();
      boolean mirrored = node.isWorldMirrored();
      long joints = -1L;
      FlixelBox3 bounds = null;
      if (palettes[i] != null) {
        joints = poseSkin(renderer, shown, i);
        if (joints < 0L) {
          // The uniform ring is full this frame, or the node is squashed flat; either way there is nothing to draw.
          continue;
        }
        bounds = skinBounds[i];
      }
      int first = shown.getMeshFirstPrimitive(meshIndex);
      int end = first + shown.getMeshPrimitiveCount(meshIndex);
      for (int p = first; p < end; p++) {
        FlixelMaterial part = partMaterials[p];
        if (part != null) {
          renderer.submit(partMesh(shown, i, p), part, world, mirrored, FlixelRenderer3d.PLAIN_EXTRAS, line, receives,
              joints, bounds);
        }
      }
    }
  }

  /**
   * Works out the joint matrices of a skinned node once per frame and uploads them: for each joint, the inverse of the
   * node's world matrix, times the joint's world matrix, times its inverse bind matrix. The box around the bent mesh
   * is the box around every joint's box (see {@link FlixelModelData#addJointBoxes(float[], short[], float[], float[],
   * float[])}), which is measured in the joint's bind space, moved by the inverse of the node's world matrix times the
   * joint's world matrix.
   *
   * @return The offset of the matrices in the renderer's ring, or -1 when they cannot be used this frame.
   */
  private long poseSkin(FlixelRenderer3d renderer, FlixelModelData shown, int node) {
    int frame = renderer.getFrameId();
    if (paletteFrames[node] == frame) {
      return paletteOffsets[node];
    }
    paletteFrames[node] = frame;
    paletteOffsets[node] = -1L;
    if (!FlixelMatrix3d.invert(nodes[node].getWorldMatrix(), SCRATCH_INVERSE)) {
      return -1L;
    }
    int skin = shown.getNodeSkin(node);
    float[] palette = palettes[node];
    float[] inverseBinds = shown.getSkinInverseBinds(skin);
    float[] boxes = jointBoxes[node];
    FlixelBox3 bounds = skinBounds[node].clear();
    FlixelMatrix joint = SCRATCH_JOINT;
    for (int j = 0, n = palette.length / 16; j < n; j++) {
      // The joint's world matrix seen from the node first; its bind space box moves with exactly that.
      FlixelMatrix3d.mul(SCRATCH_INVERSE, nodes[shown.getSkinJoint(skin, j)].getWorldMatrix(), joint);
      int b = j * 6;
      if (boxes != null && boxes[b] <= boxes[b + 3]) {
        SCRATCH_JOINT_BOX.set(boxes[b], boxes[b + 1], boxes[b + 2], boxes[b + 3], boxes[b + 4], boxes[b + 5])
            .transform(joint, SCRATCH_JOINT_BOX);
        bounds.extend(SCRATCH_JOINT_BOX.getMinX(), SCRATCH_JOINT_BOX.getMinY(), SCRATCH_JOINT_BOX.getMinZ())
            .extend(SCRATCH_JOINT_BOX.getMaxX(), SCRATCH_JOINT_BOX.getMaxY(), SCRATCH_JOINT_BOX.getMaxZ());
      }
      System.arraycopy(inverseBinds, j * 16, SCRATCH_BIND.val, 0, 16);
      FlixelMatrix3d.mul(joint, SCRATCH_BIND, joint);
      System.arraycopy(joint.val, 0, palette, j * 16, 16);
    }
    long offset = renderer.uploadJoints(palette, palette.length / 16);
    paletteOffsets[node] = offset;
    return offset;
  }

  /**
   * Blends the morph targets of a node's primitives into the node's own copies of their vertices, when its weights
   * changed since the last blend, and measures its joint boxes again for a skinned node.
   */
  private void blendMorphs(FlixelModelData shown, int node) {
    FlixelModelNode owner = nodes[node];
    int version = owner.getMorphVersion();
    if (morphVersions[node] == version) {
      return;
    }
    morphVersions[node] = version;
    FlixelMesh[] copies = morphMeshes[node];
    int first = shown.getMeshFirstPrimitive(shown.getNodeMesh(node));
    float[] weights = owner.getMorphWeights();
    for (int k = 0; k < copies.length; k++) {
      FlixelMesh copy = copies[k];
      FlixelMorphTargets targets = shown.getMorphTargets(first + k);
      if (copy == null || targets == null) {
        continue;
      }
      FlixelMesh base = shown.getPrimitive(first + k);
      targets.apply(base.getVertices(), base.getTangents(), weights, 0, copy.getVertices(), copy.getTangents(),
          PICKED);
      copy.verticesChanged();
    }
    float[] boxes = jointBoxes[node];
    if (boxes != null && boxes != shown.getNodeJointBoxes(node)) {
      float[] inverseBinds = shown.getSkinInverseBinds(shown.getNodeSkin(node));
      FlixelModelData.clearJointBoxes(boxes);
      for (int k = 0; k < copies.length; k++) {
        FlixelMesh part = copies[k] != null ? copies[k] : shown.getPrimitive(first + k);
        if (part.isSkinned()) {
          FlixelModelData.addJointBoxes(part.getVertices(), part.getJoints(), part.getWeights(), inverseBinds, boxes);
        }
      }
    }
  }

  // Returns the mesh a primitive of a node is drawn with: the node's blended copy, or the file's shared mesh.
  private FlixelMesh partMesh(FlixelModelData shown, int node, int primitive) {
    FlixelMesh[] copies = morphMeshes[node];
    if (copies != null) {
      FlixelMesh copy = copies[primitive - shown.getMeshFirstPrimitive(shown.getNodeMesh(node))];
      if (copy != null) {
        return copy;
      }
    }
    return shown.getPrimitive(primitive);
  }

  /**
   * Draws a solid outline around this model, with a thickness in meters, instead of the outlines of its materials.
   *
   * <p>Use it to outline one model, such as the character the player controls or the object under the mouse,
   * without outlining everything else that shares its materials. See {@link FlixelOutline} for how it is drawn and
   * its limits. Meshes whose material is in {@link FlixelMaterial.AlphaMode#BLEND} mode get no outline.
   *
   * <pre>{@code
   * hero.setOutline(FlixelColor.BLACK, 0.03f);
   * }</pre>
   *
   * @param color The outline color, as it appears on screen, copied into the model.
   * @param thickness How far the outline reaches out of the meshes, in meters. 0 turns the model's outline off.
   * @return This model, for chaining.
   * @throws IllegalArgumentException If {@code thickness} is negative, infinite or not a number.
   */
  public @NotNull FlixelModel setOutline(@NotNull FlixelColor color, float thickness) {
    outline.set(color, thickness);
    return this;
  }

  /**
   * Draws a solid outline around this model, with a width in pixels of the scene's color target, instead of the
   * outlines of its materials.
   *
   * @param color The outline color, as it appears on screen, copied into the model.
   * @param pixels How wide the outline is, in pixels. 0 turns the model's outline off.
   * @return This model, for chaining.
   * @throws IllegalArgumentException If {@code pixels} is negative, infinite or not a number.
   * @see #setOutline(FlixelColor, float)
   */
  public @NotNull FlixelModel setOutlinePixels(@NotNull FlixelColor color, float pixels) {
    outline.setPixels(color, pixels);
    return this;
  }

  /**
   * Turns the model's own outline off, so the outlines of its materials (if any) are drawn again.
   *
   * @return This model, for chaining.
   */
  public @NotNull FlixelModel clearOutline() {
    outline.clear();
    return this;
  }

  /**
   * Sizes the hitbox to the box around what the model shows, as it is turned and scaled right now.
   *
   * <p>The box around the mesh (or around every mesh of the loaded file's default scene, placed by its node) is
   * turned and scaled with the model, and the hitbox becomes the axis-aligned box around that, centered where the
   * meshes are. This runs by itself when a mesh is set or a file is loaded; call it again after turning or scaling
   * the model if the hitbox should follow. A model that shows nothing gets an empty hitbox.
   *
   * @return This model, for chaining.
   */
  public @NotNull FlixelModel updateHitbox() {
    FlixelBox3 box = SCRATCH_BOUNDS.clear();
    FlixelModelData shown = data;
    if (shown != null) {
      for (int i = 0; i < nodes.length; i++) {
        int meshIndex = shown.getNodeMesh(i);
        if (meshIndex < 0 || !shown.isNodeInScene(i)) {
          continue;
        }
        FlixelMatrix world = nodes[i].getWorldMatrix();
        int first = shown.getMeshFirstPrimitive(meshIndex);
        int end = first + shown.getMeshPrimitiveCount(meshIndex);
        for (int p = first; p < end; p++) {
          include(partMesh(shown, i, p).getBounds(), world, box);
        }
      }
    } else if (mesh != null) {
      include(mesh.getBounds(), getWorldMatrix(), box);
    }
    if (box.isEmpty()) {
      return setHitbox(0f, 0f, 0f);
    }
    float[] w = getWorldMatrix().val;
    return setHitbox(box.getWidth(), box.getHeight(), box.getDepth(), box.getCenterX() - w[FlixelMatrix.M03],
        box.getCenterY() - w[FlixelMatrix.M13], box.getCenterZ() - w[FlixelMatrix.M23]);
  }

  /**
   * Finds the nearest triangle the model draws that a ray hits, and fills {@code hit} with it when it is nearer than
   * {@code maxDistance}.
   *
   * <p>Only what is drawn counts: nothing when the model is hidden, and for a loaded file, the meshes of the visible
   * nodes of its default scene. Both sides of every triangle can be hit. Each mesh is tested in its own space: the
   * ray is moved there with the inverse of the mesh's world matrix, tested against the mesh's bounds first, then
   * against every triangle, so the cost grows with the number of triangles of the meshes the ray passes near. The
   * vertex data comes from {@link FlixelMesh#getVertices()} and {@link FlixelMesh#getIndices()}, which every mesh
   * keeps in memory anyway.
   *
   * <p>The hit's object is this model; its node (for a loaded file), mesh and triangle index say exactly what was
   * hit, and its normal is the triangle's, turned toward the ray's origin. When nothing is hit, {@code hit} is left
   * as it was, so this can refine a hit found earlier. Nothing is allocated.
   *
   * @param ray The ray, in world space.
   * @param maxDistance The farthest distance along the ray that counts, in meters.
   * @param hit Receives the hit, only when one is found.
   * @return {@code true} if a triangle was hit within {@code maxDistance}.
   */
  public boolean raycastTriangles(@NotNull FlixelRay ray, float maxDistance, @NotNull FlixelRaycastHit hit) {
    if (!visible) {
      return false;
    }
    FlixelModelData shown = data;
    if (shown == null) {
      return mesh != null && raycastMesh(ray, mesh, getWorldMatrix(), null, maxDistance, hit);
    }
    boolean found = false;
    float limit = maxDistance;
    for (int i = 0; i < nodes.length; i++) {
      int meshIndex = shown.getNodeMesh(i);
      if (meshIndex < 0 || !shown.isNodeInScene(i) || !isNodeShown(shown, i)) {
        continue;
      }
      FlixelModelNode node = nodes[i];
      int first = shown.getMeshFirstPrimitive(meshIndex);
      int end = first + shown.getMeshPrimitiveCount(meshIndex);
      if (morphMeshes[i] != null) {
        blendMorphs(shown, i);
      }
      for (int p = first; p < end; p++) {
        if (raycastMesh(ray, partMesh(shown, i, p), node.getWorldMatrix(), node, limit, hit)) {
          found = true;
          limit = hit.getDistance();
        }
      }
    }
    return found;
  }

  /**
   * Returns the first node of the loaded file with the given name.
   *
   * @param name The node's name in the file.
   * @return The node, or {@code null} when no file is loaded or no node has that name.
   */
  public @Nullable FlixelModelNode findNode(@NotNull String name) {
    Objects.requireNonNull(name, "The node name cannot be null.");
    for (FlixelModelNode node : nodes) {
      if (name.equals(node.getName())) {
        return node;
      }
    }
    return null;
  }

  /**
   * Sets the material of the single mesh, or, when a file is loaded, draws every mesh of the file with it.
   *
   * @param material The material, or {@code null}. For a single mesh, {@code null} draws nothing; for a loaded file,
   *     it goes back to the file's own materials.
   * @return This model, for chaining.
   */
  public @NotNull FlixelModel setMaterial(@Nullable FlixelMaterial material) {
    this.material = material;
    FlixelModelData shown = data;
    if (shown != null) {
      for (int p = 0; p < partMaterials.length; p++) {
        partMaterials[p] = material != null ? material : shown.getPrimitiveMaterial(p);
      }
    }
    return this;
  }

  /**
   * Draws one mesh of the loaded file with another material, in this model only.
   *
   * <p>Every node that shows the mesh uses the new material, for all of the mesh's primitives. Other models showing
   * the same file are not affected.
   *
   * @param meshName The mesh's name in the file.
   * @param material The material to use, or {@code null} to go back to the file's own materials.
   * @return This model, for chaining.
   * @throws IllegalArgumentException If no file is loaded or it has no mesh with that name.
   */
  public @NotNull FlixelModel setMaterial(@NotNull String meshName, @Nullable FlixelMaterial material) {
    Objects.requireNonNull(meshName, "The mesh name cannot be null.");
    FlixelModelData shown = data;
    int meshIndex = shown != null ? shown.findMesh(meshName) : -1;
    if (shown == null || meshIndex < 0) {
      throw new IllegalArgumentException("The model has no mesh named '" + meshName + "'.");
    }
    int first = shown.getMeshFirstPrimitive(meshIndex);
    int end = first + shown.getMeshPrimitiveCount(meshIndex);
    for (int p = first; p < end; p++) {
      partMaterials[p] = material != null ? material : shown.getPrimitiveMaterial(p);
    }
    return this;
  }

  /**
   * Shows a single mesh. A loaded model file is released first, so the model goes back to drawing one mesh with
   * {@link #getMaterial()}.
   *
   * @param mesh The shape to draw, or {@code null} to draw nothing until one is set.
   * @return This model, for chaining.
   */
  public @NotNull FlixelModel setMesh(@Nullable FlixelMesh mesh) {
    if (data != null) {
      releaseData();
    }
    this.mesh = mesh;
    return updateHitbox();
  }

  /**
   * Cleans up this model for good. The mesh and the material are let go, but not destroyed, because other models may
   * share them. A loaded file is released (it stays loaded in {@code Flixel.assets} until it is unloaded there).
   */
  @Override
  public void destroy() {
    super.destroy();
    releaseData();
    mesh = null;
    material = null;
  }

  @SuppressWarnings("jlint:hot-path-allocation")
  private void useData(FlixelModelData loaded, @Nullable FlixelAsset<?> handle, boolean owned) {
    releaseData();
    mesh = null;
    material = null;
    data = loaded;
    asset = handle;
    ownsData = owned;
    int count = loaded.getNodeCount();
    FlixelModelNode[] created = new FlixelModelNode[count];
    float[] trs = new float[10];
    FlixelQuaternion rotation = new FlixelQuaternion();
    float[] weights = loaded.getRestWeights();
    int[] starts = loaded.getMorphWeightStarts();
    for (int i = 0; i < count; i++) {
      int meshIndex = loaded.getNodeMesh(i);
      FlixelModelNode node = new FlixelModelNode(this, i, loaded.getNodeName(i), meshIndex);
      loaded.getNodeTransform(i, trs);
      node.setPosition(trs[0], trs[1], trs[2]);
      node.setRotation(rotation.set(trs[3], trs[4], trs[5], trs[6]));
      node.setScale(trs[7], trs[8], trs[9]);
      node.initMorphWeights(weights, starts[i], meshIndex >= 0 ? loaded.getMorphTargetCount(meshIndex) : 0);
      created[i] = node;
    }
    for (int i = 0; i < count; i++) {
      int parent = loaded.getNodeParent(i);
      (parent >= 0 ? created[parent] : this).addChild(created[i]);
    }
    nodes = created;
    FlixelMaterial[] parts = new FlixelMaterial[loaded.getPrimitiveCount()];
    for (int p = 0; p < parts.length; p++) {
      parts[p] = loaded.getPrimitiveMaterial(p);
    }
    partMaterials = parts;
    prepareMorphs(loaded);
    preparePalettes(loaded);
    animation.attach(loaded);
    updateHitbox();
  }

  // Gives every node whose mesh has morph targets its own copy of the primitives that have them, to blend into.
  @SuppressWarnings("jlint:hot-path-allocation")
  private void prepareMorphs(FlixelModelData loaded) {
    int count = loaded.getNodeCount();
    morphMeshes = new FlixelMesh[count][];
    morphVersions = new int[count];
    for (int i = 0; i < count; i++) {
      int meshIndex = loaded.getNodeMesh(i);
      if (meshIndex < 0 || loaded.getMorphTargetCount(meshIndex) == 0) {
        continue;
      }
      int first = loaded.getMeshFirstPrimitive(meshIndex);
      FlixelMesh[] copies = new FlixelMesh[loaded.getMeshPrimitiveCount(meshIndex)];
      for (int k = 0; k < copies.length; k++) {
        FlixelMesh base = loaded.getPrimitive(first + k);
        if (loaded.getMorphTargets(first + k) == null || base.getIndexCount() == 0) {
          continue;
        }
        float[] tangents = base.getTangents();
        // The indices, joints and weights never change, so the copy shares those arrays with the file's mesh.
        copies[k] = new FlixelMesh(base.getVertices().clone(), base.getIndices(),
            tangents != null ? tangents.clone() : null, base.getJoints(), base.getWeights());
      }
      morphMeshes[i] = copies;
      // An impossible version, so the first draw blends the weights the file gives.
      morphVersions[i] = nodes[i].getMorphVersion() - 1;
    }
  }

  // Makes room for the joint matrices of every node that shows a skinned mesh with a skin a draw can bend.
  @SuppressWarnings("jlint:hot-path-allocation")
  private void preparePalettes(FlixelModelData loaded) {
    int count = loaded.getNodeCount();
    palettes = new float[count][];
    paletteOffsets = new long[count];
    paletteFrames = new int[count];
    skinBounds = new FlixelBox3[count];
    jointBoxes = new float[count][];
    for (int i = 0; i < count; i++) {
      paletteFrames[i] = -1;
      int skin = loaded.getNodeSkin(i);
      int meshIndex = loaded.getNodeMesh(i);
      if (skin < 0 || meshIndex < 0 || !hasSkinnedPrimitive(loaded, meshIndex)) {
        continue;
      }
      int joints = loaded.getSkinJointCount(skin);
      if (joints > FlixelWgsl3d.MAX_JOINTS) {
        Flixel.warn("Node {} of '{}' is skinned with {} joints, more than the {} one draw can bend, so it is drawn in "
            + "the pose it was modeled in.", i, loaded.getPath(), joints, FlixelWgsl3d.MAX_JOINTS);
        continue;
      }
      palettes[i] = new float[joints * 16];
      skinBounds[i] = new FlixelBox3();
      float[] boxes = loaded.getNodeJointBoxes(i);
      // Morph targets move the vertices each joint pulls, so a morphed node measures its own joint boxes.
      jointBoxes[i] = morphMeshes[i] != null ? boxes.clone() : boxes;
    }
  }

  private static boolean hasSkinnedPrimitive(FlixelModelData loaded, int meshIndex) {
    int first = loaded.getMeshFirstPrimitive(meshIndex);
    for (int p = first; p < first + loaded.getMeshPrimitiveCount(meshIndex); p++) {
      if (loaded.getPrimitive(p).isSkinned()) {
        return true;
      }
    }
    return false;
  }

  private void releaseData() {
    animation.detach();
    for (FlixelMesh[] copies : morphMeshes) {
      if (copies == null) {
        continue;
      }
      for (FlixelMesh copy : copies) {
        if (copy != null) {
          copy.destroy();
        }
      }
    }
    morphMeshes = NO_MORPHS;
    morphVersions = NO_FRAMES;
    jointBoxes = NO_PALETTES;
    palettes = NO_PALETTES;
    paletteOffsets = NO_OFFSETS;
    paletteFrames = NO_FRAMES;
    skinBounds = NO_BOXES;
    for (FlixelModelNode node : nodes) {
      node.destroy();
    }
    nodes = NO_NODES;
    partMaterials = NO_MATERIALS;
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

  // Tests a ray against one mesh drawn with a world matrix and fills hit with the nearest triangle within reach.
  private boolean raycastMesh(FlixelRay ray, FlixelMesh shape, FlixelMatrix world, @Nullable FlixelModelNode node,
      float maxDistance, FlixelRaycastHit hit) {
    if (shape.getTriangleCount() == 0 || !FlixelMatrix3d.invert(world, SCRATCH_INVERSE)) {
      return false;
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
      return false;
    }
    FlixelRay local = LOCAL_RAY.set(originX, originY, originZ, v.x, v.y, v.z);
    float limit = maxDistance * stretch;
    float boundsDistance = local.intersectBox(shape.getBounds());
    if (boundsDistance == FlixelRay.MISS || boundsDistance > limit) {
      return false;
    }
    float[] vertices = shape.getVertices();
    int[] indices = shape.getIndices();
    int best = -1;
    float bestDistance = limit;
    for (int i = 0; i < indices.length; i += 3) {
      int a = indices[i] * FlixelMesh.FLOATS_PER_VERTEX;
      int b = indices[i + 1] * FlixelMesh.FLOATS_PER_VERTEX;
      int c = indices[i + 2] * FlixelMesh.FLOATS_PER_VERTEX;
      float distance = local.intersectTriangle(vertices[a], vertices[a + 1], vertices[a + 2], vertices[b],
          vertices[b + 1], vertices[b + 2], vertices[c], vertices[c + 1], vertices[c + 2]);
      if (distance != FlixelRay.MISS && distance <= bestDistance && (best < 0 || distance < bestDistance)) {
        best = i / 3;
        bestDistance = distance;
      }
    }
    if (best < 0) {
      return false;
    }
    int a = indices[best * 3] * FlixelMesh.FLOATS_PER_VERTEX;
    int b = indices[best * 3 + 1] * FlixelMesh.FLOATS_PER_VERTEX;
    int c = indices[best * 3 + 2] * FlixelMesh.FLOATS_PER_VERTEX;
    local.intersectTriangle(vertices[a], vertices[a + 1], vertices[a + 2], vertices[b], vertices[b + 1],
        vertices[b + 2], vertices[c], vertices[c + 1], vertices[c + 2], v);
    // Normals move with the inverse transpose of the world matrix, so they stay at right angles to the surface.
    float[] m = SCRATCH_INVERSE.val;
    float nx = m[FlixelMatrix.M00] * v.x + m[FlixelMatrix.M10] * v.y + m[FlixelMatrix.M20] * v.z;
    float ny = m[FlixelMatrix.M01] * v.x + m[FlixelMatrix.M11] * v.y + m[FlixelMatrix.M21] * v.z;
    float nz = m[FlixelMatrix.M02] * v.x + m[FlixelMatrix.M12] * v.y + m[FlixelMatrix.M22] * v.z;
    v.set(nx, ny, nz).normalize();
    if (v.dot(ray.getDirectionX(), ray.getDirectionY(), ray.getDirectionZ()) > 0f) {
      v.negate();
    }
    float distance = bestDistance / stretch;
    hit.set(this, distance, ray.getOriginX() + ray.getDirectionX() * distance,
        ray.getOriginY() + ray.getDirectionY() * distance, ray.getOriginZ() + ray.getDirectionZ() * distance, v.x, v.y,
        v.z).setTriangle(node, shape, best);
    return true;
  }

  // Grows the box by a local box moved into the world.
  private static void include(FlixelBox3 local, FlixelMatrix world, FlixelBox3 into) {
    if (local.isEmpty()) {
      return;
    }
    FlixelBox3 part = local.transform(world, SCRATCH_PART);
    into.extend(part.getMinX(), part.getMinY(), part.getMinZ()).extend(part.getMaxX(), part.getMaxY(), part.getMaxZ());
  }

  // A node is drawn only when it and every node above it are visible.
  private boolean isNodeShown(FlixelModelData shown, int node) {
    for (int i = node; i >= 0; i = shown.getNodeParent(i)) {
      if (!nodes[i].visible) {
        return false;
      }
    }
    return true;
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

  @Override
  public @NotNull FlixelModel setHitbox(float width, float height, float depth) {
    super.setHitbox(width, height, depth);
    return this;
  }

  @Override
  public @NotNull FlixelModel setHitbox(
      float width, float height, float depth, float offsetX, float offsetY, float offsetZ) {
    super.setHitbox(width, height, depth, offsetX, offsetY, offsetZ);
    return this;
  }

  @Override
  public @NotNull FlixelModel setImmovable(boolean immovable) {
    super.setImmovable(immovable);
    return this;
  }

  @Override
  public @NotNull FlixelModel setElasticity(float elasticity) {
    super.setElasticity(elasticity);
    return this;
  }

  @Override
  public @NotNull FlixelModel setMass(float mass) {
    super.setMass(mass);
    return this;
  }

  @Override
  public @NotNull FlixelModel setAllowCollisions(int allowCollisions) {
    super.setAllowCollisions(allowCollisions);
    return this;
  }

  @Override
  public @NotNull FlixelModel setSolid(boolean solid) {
    super.setSolid(solid);
    return this;
  }

  @Override
  public @NotNull FlixelModel setCastShadows(boolean castShadows) {
    super.setCastShadows(castShadows);
    return this;
  }

  @Override
  public @NotNull FlixelModel setReceiveShadows(boolean receiveShadows) {
    super.setReceiveShadows(receiveShadows);
    return this;
  }

  /**
   * Returns the number of meshes the model draws.
   *
   * @return The number of meshes in the loaded file, or 1 when the model shows a single mesh, or 0.
   */
  public int getMeshCount() {
    return data != null ? data.getMeshCount() : mesh != null ? 1 : 0;
  }

  /**
   * Returns the number of materials of the loaded file.
   *
   * @return The number of materials in the loaded file, or 1 when the model has a single material, or 0.
   */
  public int getMaterialCount() {
    return data != null ? data.getMaterialCount() : material != null ? 1 : 0;
  }

  /**
   * Returns the number of nodes of the loaded file.
   *
   * @return The node count, or 0 when no file is loaded.
   */
  public int getNodeCount() {
    return nodes.length;
  }

  /**
   * Returns a node of the loaded file by its index in the file.
   *
   * @param index The node index, from 0 to {@link #getNodeCount()} minus 1.
   * @return The node.
   */
  public @NotNull FlixelModelNode getNode(int index) {
    return nodes[index];
  }

  /**
   * Returns the joint matrices a skinned node was last drawn with, 16 floats per joint. Used by tests.
   *
   * @param node The node index.
   * @return The matrices, or {@code null} when the node is not drawn skinned.
   */
  float @Nullable [] getJointMatrices(int node) {
    return palettes[node];
  }

  /**
   * Returns the box around a skinned node's bent mesh, in the node's space, as it was last drawn. Used by tests.
   *
   * @param node The node index.
   * @return The box, or {@code null} when the node is not drawn skinned.
   */
  @Nullable
  FlixelBox3 getSkinBounds(int node) {
    return skinBounds[node];
  }

  /**
   * Returns the model's own outline, which replaces the outlines of its materials while it is on. It is the model's
   * own object: changing it changes the model.
   *
   * @return The live outline, off by default.
   */
  public @NotNull FlixelOutline getOutline() {
    return outline;
  }

  public @Nullable FlixelMesh getMesh() {
    return mesh;
  }

  /**
   * Returns the material set with {@link #setMaterial(FlixelMaterial)}.
   *
   * @return The material of the single mesh, or the material that replaces all of a loaded file's materials, or
   *     {@code null}.
   */
  public @Nullable FlixelMaterial getMaterial() {
    return material;
  }

  /**
   * Returns the shared data of the loaded model file.
   *
   * @return The data, or {@code null} when no file is loaded.
   */
  public @Nullable FlixelModelData getModelData() {
    return data;
  }
}
