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
import org.flixelgdx.asset.FlixelAssetLoader;
import org.flixelgdx.asset.FlixelAssetManager;
import org.flixelgdx.asset.FlixelDefaultAsset;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.functional.FlixelDestroyable;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelImage;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * The shared contents of one glTF model file: its meshes, materials, textures and node tree.
 *
 * <p>A model file is loaded once and shared by every {@link FlixelModel} that shows it, the same way one
 * {@link FlixelGraphic} is shared by every sprite that shows the same picture. Ten ducks on screen use one copy of the
 * duck's vertices on the GPU, uploaded once, and one copy of its texture. Each model only keeps what differs between
 * the ducks: where it is, where each of its nodes is, and which materials it draws with.
 *
 * <pre>{@code
 * // Usually you never touch this class: loadModel(...) loads the file through Flixel.assets and shares it.
 * FlixelModel duck = new FlixelModel().loadModel(Flixel.files.internal("models/duck.glb"));
 *
 * // To load models in a loading state instead of mid-game, register the loader once and queue the files.
 * FlixelModelData.registerLoader();
 * Flixel.assets.load("models/duck.glb");
 * }</pre>
 *
 * <h2>Lifetime</h2>
 *
 * <p>Like every asset, the data stays in memory after the last model that used it is destroyed, until
 * {@code Flixel.assets.unload(path)} is called. Unloading destroys it: its meshes and materials are destroyed, the
 * textures of images stored inside the file are destroyed, and image files it loaded through {@code Flixel.assets} are
 * released. Models still using it draw nothing after that.
 *
 * <h2>Indices</h2>
 *
 * <p>Meshes, materials, nodes and animation clips keep the order and indices they have in the file, so tools can find
 * them, and clips (which refer to nodes by index) move the right nodes. Each glTF mesh is made of one or more
 * <em>primitives</em>, which are the pieces drawn with one material each; every primitive becomes one
 * {@link FlixelMesh}.
 */
@SuppressWarnings("jlint:hot-path-allocation")
public final class FlixelModelData implements FlixelDestroyable {

  private static final String[] EXTENSIONS = { ".glb", ".gltf" };

  @Nullable
  private static FlixelAssetManager registeredWith;

  private final String path;
  private final FlixelMesh[] primitives;
  private final FlixelMorphTargets[] primitiveTargets;
  private final int[] primitiveMaterials;
  private final String[] meshNames;
  private final int[] meshFirst;
  private final int[] meshCounts;
  private final int[] meshTargets;
  private final FlixelMaterial[] materials;
  private final String[] materialNames;
  @Nullable
  private final FlixelMaterial defaultMaterial;
  private final String[] nodeNames;
  private final int[] nodeMeshes;
  private final int[] nodeParents;
  private final int[] nodeSkins;
  private final float[] nodeTransforms;
  private final float[] nodeWeights;
  private final int[] nodeWeightStarts;
  private final int[] roots;
  private final int[][] skinJoints;
  private final float[][] skinInverseBinds;
  private final String[] skinNames;
  // The box around the vertices each joint pulls, in that joint's bind space, for every skinned node (else null).
  private final float[][] nodeJointBoxes;
  private final FlixelModelClip[] clips;
  private final String[] clipNames;
  private final FlixelTexture[] ownedTextures;
  private final FlixelGraphic[] graphics;
  private final boolean[] nodeInScene;
  private final int textureCount;

  private boolean destroyed;

  /**
   * Turns parsed glTF data into meshes, materials and textures. Runs on the main thread, because it creates textures.
   *
   * @param gltf The parsed file.
   * @param assets The asset manager to load image files through.
   */
  FlixelModelData(@NotNull FlixelGltf gltf, @NotNull FlixelAssetManager assets) {
    path = gltf.path;

    int imageCount = gltf.images.length;
    FlixelTexture[] imageTextures = new FlixelTexture[imageCount];
    FlixelTexture[] owned = new FlixelTexture[imageCount];
    FlixelGraphic[] held = new FlixelGraphic[imageCount];
    int ownedCount = 0;
    int heldCount = 0;
    for (int i = 0; i < imageCount; i++) {
      FlixelGltf.Image image = gltf.images[i];
      FlixelImage decoded = image.decoded();
      if (decoded != null) {
        FlixelTexture texture = Flixel.graphics.createTexture(decoded);
        imageTextures[i] = texture;
        owned[ownedCount++] = texture;
      } else if (image.path() != null) {
        FlixelGraphic graphic = loadGraphic(assets, image.path(), i);
        if (graphic != null) {
          imageTextures[i] = graphic.getTexture();
          held[heldCount++] = graphic;
        }
      }
    }
    ownedTextures = trim(owned, ownedCount);
    graphics = copy(held, heldCount);
    textureCount = ownedCount + heldCount;

    int materialCount = gltf.materials.length;
    materials = new FlixelMaterial[materialCount];
    String[] names = new String[materialCount];
    for (int i = 0; i < materialCount; i++) {
      FlixelGltf.Material source = gltf.materials[i];
      names[i] = source.name();
      materials[i] = createMaterial(source, gltf, imageTextures);
    }
    materialNames = names;

    int primitiveCount = gltf.primitives.length;
    primitives = new FlixelMesh[primitiveCount];
    primitiveTargets = new FlixelMorphTargets[primitiveCount];
    primitiveMaterials = new int[primitiveCount];
    boolean needsDefault = false;
    for (int i = 0; i < primitiveCount; i++) {
      FlixelGltf.Primitive primitive = gltf.primitives[i];
      primitives[i] = new FlixelMesh(primitive.vertices(), primitive.indices(), primitive.tangents(),
          primitive.joints(), primitive.weights());
      primitiveTargets[i] = primitive.targets();
      primitiveMaterials[i] = primitive.material();
      needsDefault |= primitive.material() < 0;
    }
    // glTF draws a primitive without a material as plain white.
    defaultMaterial = needsDefault ? FlixelMaterial.pbr(FlixelColor.WHITE).setMetallic(1f) : null;

    int meshCount = gltf.meshes.length;
    meshNames = new String[meshCount];
    meshFirst = new int[meshCount];
    meshCounts = new int[meshCount];
    meshTargets = new int[meshCount];
    for (int i = 0; i < meshCount; i++) {
      meshNames[i] = gltf.meshes[i].name();
      meshFirst[i] = gltf.meshes[i].first();
      meshCounts[i] = gltf.meshes[i].count();
      meshTargets[i] = gltf.meshes[i].targets();
    }
    clips = gltf.clips;
    clipNames = new String[clips.length];
    for (int i = 0; i < clips.length; i++) {
      clipNames[i] = clips[i].getName();
    }

    int nodeCount = gltf.nodes.length;
    nodeNames = new String[nodeCount];
    nodeMeshes = new int[nodeCount];
    nodeParents = new int[nodeCount];
    nodeSkins = new int[nodeCount];
    nodeTransforms = new float[nodeCount * 10];
    for (int i = 0; i < nodeCount; i++) {
      FlixelGltf.Node node = gltf.nodes[i];
      nodeNames[i] = node.name();
      nodeMeshes[i] = node.mesh();
      nodeParents[i] = node.parent();
      nodeSkins[i] = node.skin();
      System.arraycopy(node.trs(), 0, nodeTransforms, i * 10, 10);
    }
    // The morph target weights of every node with a mesh, one after another: its own, or else its mesh's defaults.
    nodeWeightStarts = new int[nodeCount];
    int weightCount = 0;
    for (int i = 0; i < nodeCount; i++) {
      nodeWeightStarts[i] = weightCount;
      weightCount += nodeMeshes[i] >= 0 ? meshTargets[nodeMeshes[i]] : 0;
    }
    nodeWeights = new float[weightCount];
    for (int i = 0; i < nodeCount; i++) {
      int mesh = nodeMeshes[i];
      if (mesh >= 0) {
        float[] own = gltf.nodes[i].weights();
        float[] source = own != null ? own : gltf.meshes[mesh].weights();
        System.arraycopy(source, 0, nodeWeights, nodeWeightStarts[i], source.length);
      }
    }
    int skinCount = gltf.skins.length;
    skinJoints = new int[skinCount][];
    skinInverseBinds = new float[skinCount][];
    skinNames = new String[skinCount];
    for (int i = 0; i < skinCount; i++) {
      skinJoints[i] = gltf.skins[i].joints();
      skinInverseBinds[i] = gltf.skins[i].inverseBinds();
      skinNames[i] = gltf.skins[i].name();
    }
    nodeJointBoxes = new float[nodeCount][];
    for (int i = 0; i < nodeCount; i++) {
      int skin = nodeSkins[i];
      int mesh = nodeMeshes[i];
      if (skin < 0 || mesh < 0) {
        continue;
      }
      float[] boxes = clearJointBoxes(new float[skinJoints[skin].length * 6]);
      for (int p = meshFirst[mesh]; p < meshFirst[mesh] + meshCounts[mesh]; p++) {
        FlixelMesh primitive = primitives[p];
        if (primitive.isSkinned()) {
          addJointBoxes(primitive.getVertices(), primitive.getJoints(), primitive.getWeights(), skinInverseBinds[skin],
              boxes);
        }
      }
      nodeJointBoxes[i] = boxes;
    }
    roots = gltf.roots;
    nodeInScene = new boolean[nodeCount];
    for (int i = 0; i < nodeCount; i++) {
      int top = i;
      while (nodeParents[top] >= 0) {
        top = nodeParents[top];
      }
      for (int root : roots) {
        if (root == top) {
          nodeInScene[i] = true;
          break;
        }
      }
    }
  }

  /**
   * Loads a model file right away, without sharing it through {@code Flixel.assets}.
   *
   * <p>The result belongs to the caller, who destroys it when it is no longer needed. Files the model points to (an
   * external {@code .bin} buffer and images) are found next to it and read through {@code Flixel.assets}. Most games
   * use {@link FlixelModel#loadModel(FlixelFile)} instead, which shares one copy between models.
   *
   * @param file The {@code .glb} or {@code .gltf} file.
   * @return The loaded data.
   * @throws FlixelGltfException If the file cannot be read, is broken, or needs something that is not supported.
   */
  public static @NotNull FlixelModelData load(@NotNull FlixelFile file) {
    Objects.requireNonNull(file, "The model file cannot be null.");
    return new FlixelModelData(parse(Flixel.assets, file.getPath(), file), Flixel.assets);
  }

  /**
   * Registers the {@code .glb} and {@code .gltf} loader with {@code Flixel.assets}, so model files can be queued with
   * {@code Flixel.assets.load(path)} in a loading state.
   *
   * <p>{@link FlixelModel#loadModel(FlixelFile)} calls this itself, so it is only needed before queuing model files.
   * Calling it again does nothing, unless {@code Flixel.assets} was replaced since the last call.
   */
  public static void registerLoader() {
    FlixelAssetManager assets = Flixel.assets;
    if (registeredWith == assets) {
      return;
    }
    FlixelModelData.Loader loader = new FlixelModelData.Loader();
    for (String extension : EXTENSIONS) {
      assets.registerLoader(extension, loader);
    }
    registeredWith = assets;
  }

  /**
   * Returns the index of the first mesh with the given name.
   *
   * @param name The name of the mesh in the file.
   * @return The mesh index, or -1 when no mesh has that name.
   */
  public int findMesh(@NotNull String name) {
    return find(meshNames, name);
  }

  /**
   * Returns the index of the first material with the given name.
   *
   * @param name The name of the material in the file.
   * @return The material index, or -1 when no material has that name.
   */
  public int findMaterial(@NotNull String name) {
    return find(materialNames, name);
  }

  /**
   * Returns the index of the first node with the given name.
   *
   * @param name The name of the node in the file.
   * @return The node index, or -1 when no node has that name.
   */
  public int findNode(@NotNull String name) {
    return find(nodeNames, name);
  }

  /**
   * Returns the index of the first skin with the given name.
   *
   * @param name The name of the skin in the file.
   * @return The skin index, or -1 when no skin has that name.
   */
  public int findSkin(@NotNull String name) {
    return find(skinNames, name);
  }

  /**
   * Returns the index of the first animation clip with the given name.
   *
   * @param name The name of the animation in the file.
   * @return The clip index, or -1 when no clip has that name.
   */
  public int findClip(@NotNull String name) {
    return find(clipNames, name);
  }

  /**
   * Destroys the meshes, the materials and the textures of images stored in the file, and releases image files loaded
   * through {@code Flixel.assets}. Calling it again does nothing.
   *
   * <p>{@code Flixel.assets.unload(path)} calls this for shared data. Models that still use the data draw nothing
   * afterward.
   */
  @Override
  public void destroy() {
    if (destroyed) {
      return;
    }
    destroyed = true;
    for (FlixelMesh mesh : primitives) {
      mesh.destroy();
    }
    for (FlixelMaterial material : materials) {
      material.destroy();
    }
    if (defaultMaterial != null) {
      defaultMaterial.destroy();
    }
    for (FlixelTexture texture : ownedTextures) {
      texture.destroy();
    }
    for (FlixelGraphic graphic : graphics) {
      graphic.release();
    }
  }

  /**
   * Reads and parses a model file. Safe to call on a worker thread: it touches no GPU object.
   *
   * @param assets The asset manager whose file resolver finds the files next to the model.
   * @param path The model's path.
   * @param file The file to read.
   * @return The parsed file.
   */
  static @NotNull FlixelGltf parse(@NotNull FlixelAssetManager assets, @NotNull String path, @NotNull FlixelFile file) {
    byte[] bytes = file.exists() ? file.readBytes() : null;
    if (bytes == null || bytes.length == 0) {
      throw new FlixelGltfException("Could not load the glTF file '" + path + "': it does not exist or is empty.");
    }
    return FlixelGltf.parse(path, bytes, assets::resolveFile);
  }

  /**
   * Returns the transform of a node as the file gives it: translation (3 floats), rotation as a quaternion (x, y, z,
   * w) and scale (3 floats).
   *
   * @param node The node index.
   * @param out An array of at least 10 floats to fill.
   * @return {@code out}, for chaining.
   */
  public float @NotNull [] getNodeTransform(int node, float @NotNull [] out) {
    System.arraycopy(nodeTransforms, node * 10, out, 0, 10);
    return out;
  }

  /**
   * Makes every joint box of an array empty, ready for {@link #addJointBoxes(float[], short[], float[], float[],
   * float[])}.
   *
   * @param boxes Six floats per joint (the smallest x, y and z, then the largest).
   * @return {@code boxes}, for chaining.
   */
  static float[] clearJointBoxes(float[] boxes) {
    for (int at = 0; at < boxes.length; at += 6) {
      boxes[at] = Float.POSITIVE_INFINITY;
      boxes[at + 1] = Float.POSITIVE_INFINITY;
      boxes[at + 2] = Float.POSITIVE_INFINITY;
      boxes[at + 3] = Float.NEGATIVE_INFINITY;
      boxes[at + 4] = Float.NEGATIVE_INFINITY;
      boxes[at + 5] = Float.NEGATIVE_INFINITY;
    }
    return boxes;
  }

  /**
   * Grows the box of every joint around the vertices it pulls, measured in the joint's bind space (each position
   * times the joint's inverse bind matrix).
   *
   * <p>A skinned vertex lands on a weighted average of where each of its joints would put it, so it always lies inside
   * the box around its joints' boxes once each is moved by its joint matrix. That makes the moved boxes a safe frustum
   * culling box for the bent mesh, without walking its vertices every frame.
   *
   * @param vertices The mesh's vertices, {@value FlixelMesh#FLOATS_PER_VERTEX} floats each.
   * @param joints Four joints per vertex.
   * @param weights Four weights per vertex; joints with a weight of 0 are skipped.
   * @param inverseBinds One inverse bind matrix per joint, 16 floats each.
   * @param boxes Six floats per joint, grown in place.
   */
  static void addJointBoxes(float[] vertices, short[] joints, float[] weights, float[] inverseBinds, float[] boxes) {
    int jointCount = boxes.length / 6;
    for (int v = 0, n = vertices.length / FlixelMesh.FLOATS_PER_VERTEX; v < n; v++) {
      int at = v * FlixelMesh.FLOATS_PER_VERTEX;
      float x = vertices[at];
      float y = vertices[at + 1];
      float z = vertices[at + 2];
      for (int k = 0; k < FlixelMesh.INFLUENCES; k++) {
        int joint = joints[v * FlixelMesh.INFLUENCES + k] & 0xFFFF;
        if (!(weights[v * FlixelMesh.INFLUENCES + k] > 0f) || joint >= jointCount) {
          continue;
        }
        float[] m = inverseBinds;
        int o = joint * 16;
        float bx = m[o + FlixelMatrix.M00] * x + m[o + FlixelMatrix.M01] * y + m[o + FlixelMatrix.M02] * z
            + m[o + FlixelMatrix.M03];
        float by = m[o + FlixelMatrix.M10] * x + m[o + FlixelMatrix.M11] * y + m[o + FlixelMatrix.M12] * z
            + m[o + FlixelMatrix.M13];
        float bz = m[o + FlixelMatrix.M20] * x + m[o + FlixelMatrix.M21] * y + m[o + FlixelMatrix.M22] * z
            + m[o + FlixelMatrix.M23];
        int b = joint * 6;
        boxes[b] = Math.min(boxes[b], bx);
        boxes[b + 1] = Math.min(boxes[b + 1], by);
        boxes[b + 2] = Math.min(boxes[b + 2], bz);
        boxes[b + 3] = Math.max(boxes[b + 3], bx);
        boxes[b + 4] = Math.max(boxes[b + 4], by);
        boxes[b + 5] = Math.max(boxes[b + 5], bz);
      }
    }
  }

  private static @Nullable FlixelGraphic loadGraphic(FlixelAssetManager assets, String imagePath, int index) {
    try {
      FlixelAsset<?> asset = assets.get(imagePath);
      if (asset.get() instanceof FlixelGraphic graphic) {
        graphic.retain();
        try {
          graphic.getTexture();
          return graphic;
        } catch (RuntimeException e) {
          graphic.release();
          throw e;
        }
      }
      Flixel.warn("glTF image {} at '{}' is not an image the asset manager can load, so it is not drawn.", index,
          imagePath);
    } catch (RuntimeException e) {
      Flixel.warn("glTF image {} at '{}' could not be loaded, so it is not drawn: {}", index, imagePath,
          e.getMessage());
    }
    return null;
  }

  private static FlixelMaterial createMaterial(
      FlixelGltf.Material source, FlixelGltf gltf, FlixelTexture[] imageTextures) {
    FlixelMaterial material = new FlixelMaterial(source.unlit() ? FlixelShader3d.unlit() : FlixelShader3d.pbr());
    float[] c = source.color();
    material.setColor(FlixelGltf.linearToSrgb(c[0]), FlixelGltf.linearToSrgb(c[1]), FlixelGltf.linearToSrgb(c[2]),
        Math.max(0f, Math.min(1f, c[3])));
    float[] e = source.emissive();
    material.setEmissive(FlixelGltf.linearToSrgb(e[0]), FlixelGltf.linearToSrgb(e[1]), FlixelGltf.linearToSrgb(e[2]));
    material.setMetallic(source.metallic()).setRoughness(source.roughness()).setAlphaMode(source.alphaMode())
        .setAlphaCutoff(source.alphaCutoff()).setDoubleSided(source.doubleSided())
        .setEmissiveStrength(source.emissiveStrength()).setNormalScale(source.normalScale())
        .setOcclusionStrength(Math.max(0f, Math.min(1f, source.occlusionStrength())));
    // Every texture of a material shares one sampler, so the first texture's sampler is used for all of them.
    boolean sampled = false;
    FlixelMaterial.TextureSlot[] slots = FlixelMaterial.TextureSlot.values();
    int[] indices = source.textures();
    for (int slot = 0; slot < indices.length; slot++) {
      if (indices[slot] < 0) {
        continue;
      }
      FlixelGltf.Texture texture = gltf.textures[indices[slot]];
      if (texture.image() >= 0 && imageTextures[texture.image()] != null) {
        material.setTexture(slots[slot], imageTextures[texture.image()]);
      }
      if (!sampled) {
        material.setFilter(texture.filter()).setWrap(texture.wrapU(), texture.wrapV());
        sampled = true;
      }
    }
    return material;
  }

  private static int find(String[] names, String name) {
    Objects.requireNonNull(name, "The name cannot be null.");
    for (int i = 0; i < names.length; i++) {
      if (name.equals(names[i])) {
        return i;
      }
    }
    return -1;
  }

  private static FlixelTexture[] trim(FlixelTexture[] array, int count) {
    FlixelTexture[] out = new FlixelTexture[count];
    System.arraycopy(array, 0, out, 0, count);
    return out;
  }

  private static FlixelGraphic[] copy(FlixelGraphic[] array, int count) {
    FlixelGraphic[] out = new FlixelGraphic[count];
    System.arraycopy(array, 0, out, 0, count);
    return out;
  }

  /**
   * Returns the number of glTF meshes. Each mesh has one or more primitives.
   *
   * @return The mesh count.
   */
  public int getMeshCount() {
    return meshNames.length;
  }

  /**
   * Returns the name of a mesh.
   *
   * @param mesh The mesh index.
   * @return The name in the file, or {@code null} when it has none.
   */
  public @Nullable String getMeshName(int mesh) {
    return meshNames[mesh];
  }

  /**
   * Returns the index of the first primitive of a mesh. Its primitives follow each other.
   *
   * @param mesh The mesh index.
   * @return The index of its first primitive.
   */
  public int getMeshFirstPrimitive(int mesh) {
    return meshFirst[mesh];
  }

  /**
   * Returns the number of primitives of a mesh.
   *
   * @param mesh The mesh index.
   * @return The primitive count, at least 1.
   */
  public int getMeshPrimitiveCount(int mesh) {
    return meshCounts[mesh];
  }

  /**
   * Returns the number of primitives in all meshes together, which is the number of {@link FlixelMesh}es.
   *
   * @return The primitive count.
   */
  public int getPrimitiveCount() {
    return primitives.length;
  }

  /**
   * Returns the shape of a primitive. It is shared by every model showing this file: read it, but do not destroy it.
   *
   * @param primitive The primitive index.
   * @return The mesh.
   */
  public @NotNull FlixelMesh getPrimitive(int primitive) {
    return primitives[primitive];
  }

  /**
   * Returns the material a primitive is drawn with unless a model replaces it. Primitives without a material in the
   * file get a shared plain white one, as glTF asks.
   *
   * @param primitive The primitive index.
   * @return The material.
   */
  public @NotNull FlixelMaterial getPrimitiveMaterial(int primitive) {
    int index = primitiveMaterials[primitive];
    return index >= 0 ? materials[index] : Objects.requireNonNull(defaultMaterial);
  }

  /**
   * Returns the number of materials in the file.
   *
   * @return The material count, not counting the plain white material of primitives without one.
   */
  public int getMaterialCount() {
    return materials.length;
  }

  /**
   * Returns a material of the file. It is shared by every model showing this file, so changing it (for example its
   * color) changes all of them.
   *
   * @param material The material index.
   * @return The material.
   */
  public @NotNull FlixelMaterial getMaterial(int material) {
    return materials[material];
  }

  /**
   * Returns the name of a material.
   *
   * @param material The material index.
   * @return The name in the file, or {@code null} when it has none.
   */
  public @Nullable String getMaterialName(int material) {
    return materialNames[material];
  }

  /**
   * Returns the number of nodes in the file, in every scene.
   *
   * @return The node count.
   */
  public int getNodeCount() {
    return nodeNames.length;
  }

  /**
   * Returns the name of a node.
   *
   * @param node The node index.
   * @return The name in the file, or {@code null} when it has none.
   */
  public @Nullable String getNodeName(int node) {
    return nodeNames[node];
  }

  /**
   * Returns the mesh a node shows.
   *
   * @param node The node index.
   * @return The mesh index, or -1 when the node has no mesh.
   */
  public int getNodeMesh(int node) {
    return nodeMeshes[node];
  }

  /**
   * Returns the parent of a node.
   *
   * @param node The node index.
   * @return The parent's index, or -1 for a root node.
   */
  public int getNodeParent(int node) {
    return nodeParents[node];
  }

  /**
   * Returns the skin of a node: the skeleton that bends the node's mesh.
   *
   * @param node The node index.
   * @return The skin index, or -1 when the node has none.
   */
  public int getNodeSkin(int node) {
    return nodeSkins[node];
  }

  /**
   * Returns the number of morph targets of a mesh: the other shapes its vertices can lean toward, such as a smile on a
   * face. Every primitive of the mesh has the same number.
   *
   * @param mesh The mesh index.
   * @return The morph target count, 0 when the mesh has none.
   */
  public int getMorphTargetCount(int mesh) {
    return meshTargets[mesh];
  }

  /**
   * Returns the number of skins in the file.
   *
   * @return The skin count.
   */
  public int getSkinCount() {
    return skinJoints.length;
  }

  /**
   * Returns the number of joints of a skin, the bones of its skeleton.
   *
   * @param skin The skin index.
   * @return The joint count, at least 1.
   */
  public int getSkinJointCount(int skin) {
    return skinJoints[skin].length;
  }

  /**
   * Returns the node that is one joint of a skin.
   *
   * @param skin The skin index.
   * @param joint The joint index inside the skin, the number the mesh's vertices use.
   * @return The node index.
   */
  public int getSkinJoint(int skin, int joint) {
    return skinJoints[skin][joint];
  }

  /**
   * Copies the inverse bind matrix of a joint: the matrix that brings the mesh from where it was modeled into the
   * joint's own space, so the joint's current world matrix can carry it from there.
   *
   * @param skin The skin index.
   * @param joint The joint index inside the skin.
   * @param out The matrix to fill.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelMatrix getSkinInverseBind(int skin, int joint, @NotNull FlixelMatrix out) {
    System.arraycopy(skinInverseBinds[skin], joint * 16, out.val, 0, 16);
    return out;
  }

  /**
   * Returns the number of animation clips in the file.
   *
   * @return The clip count.
   */
  public int getClipCount() {
    return clips.length;
  }

  /**
   * Returns an animation clip of the file. Clips are shared by every model showing this file and never change; each
   * model plays them at its own time with {@link FlixelModel#animation}.
   *
   * @param clip The clip index, from 0 to {@link #getClipCount()} minus 1.
   * @return The clip.
   */
  public @NotNull FlixelModelClip getClip(int clip) {
    return clips[clip];
  }

  /**
   * Returns whether a node belongs to the scene the file shows by default. Only those nodes are drawn.
   *
   * @param node The node index.
   * @return {@code true} when the node or one of its ancestors is a root of the default scene.
   */
  public boolean isNodeInScene(int node) {
    return nodeInScene[node];
  }

  /**
   * Returns the inverse bind matrices of a skin, 16 floats per joint. The array belongs to the data: read it, but do
   * not change it.
   *
   * @param skin The skin index.
   * @return The matrices.
   */
  float[] getSkinInverseBinds(int skin) {
    return skinInverseBinds[skin];
  }

  /**
   * Returns the joint boxes of a skinned node (see {@link #addJointBoxes(float[], short[], float[], float[], float[])}).
   * The array belongs to the data: read it, but do not change it.
   *
   * @param node The node index.
   * @return Six floats per joint of the node's skin, or {@code null} when the node has no skin or no mesh.
   */
  float @Nullable [] getNodeJointBoxes(int node) {
    return nodeJointBoxes[node];
  }

  /**
   * Returns the morph targets of a primitive.
   *
   * @param primitive The primitive index.
   * @return The targets, or {@code null} when the primitive has none.
   */
  @Nullable
  FlixelMorphTargets getMorphTargets(int primitive) {
    return primitiveTargets[primitive];
  }

  /**
   * Returns the root nodes of the default scene. The array belongs to the data: read it, but do not change it.
   *
   * @return The indices of the root nodes.
   */
  public int @NotNull [] getRootNodes() {
    return roots;
  }

  /**
   * Returns the path the data was loaded from, which is also its key in {@code Flixel.assets}.
   *
   * @return The model file's path.
   */
  public @NotNull String getPath() {
    return path;
  }

  /**
   * Returns the number of textures the data holds: images stored in the file plus image files it loaded.
   *
   * @return The number of images that loaded.
   */
  public int getTextureCount() {
    return textureCount;
  }

  /**
   * Returns the transforms of every node as the file gives them, {@value FlixelModelClip#POSE_FLOATS} floats per node
   * in the order of {@link #getNodeTransform(int, float[])}. The array belongs to the data: read it, but do not change
   * it.
   *
   * @return The rest pose.
   */
  float[] getRestPose() {
    return nodeTransforms;
  }

  /**
   * Returns the morph target weights of every node as the file gives them, starting at
   * {@link #getMorphWeightStarts()} for each node. The array belongs to the data: read it, but do not change it.
   *
   * @return The rest weights.
   */
  float[] getRestWeights() {
    return nodeWeights;
  }

  /**
   * Returns where the morph target weights of each node start in {@link #getRestWeights()}. A node has as many weights
   * as its mesh has morph targets.
   *
   * @return The start of each node's weights.
   */
  int[] getMorphWeightStarts() {
    return nodeWeightStarts;
  }

  public boolean isDestroyed() {
    return destroyed;
  }

  /** Loads {@code .glb} and {@code .gltf} files for {@code Flixel.assets}. */
  private static final class Loader implements FlixelAssetLoader<FlixelModelData> {

    @Override
    public @NotNull Object loadRaw(
        @NotNull FlixelAssetManager assets, @NotNull String path, @NotNull FlixelFile file) {
      return parse(assets, path, file);
    }

    @Override
    public @NotNull Object finishRaw(@NotNull FlixelAssetManager assets, @NotNull String path, @NotNull Object raw) {
      return raw instanceof FlixelGltf gltf ? new FlixelModelData(gltf, assets) : raw;
    }

    @Override
    public @NotNull FlixelAsset<FlixelModelData> createHandle(
        @NotNull FlixelAssetManager assets, @NotNull String path) {
      return new FlixelDefaultAsset<>(assets, path);
    }
  }
}
