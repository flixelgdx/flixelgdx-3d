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
import org.flixelgdx.asset.FlixelAssetFileResolver;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.g3d.FlixelMaterial.AlphaMode;
import org.flixelgdx.g3d.FlixelMaterial.TextureFilter;
import org.flixelgdx.g3d.FlixelMaterial.TextureWrap;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.graphics.FlixelImage;
import org.flixelgdx.json.FlixelJson;
import org.flixelgdx.json.FlixelJsonValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Reads a glTF 2.0 file ({@code .gltf} or {@code .glb}) into plain arrays, without touching the GPU.
 *
 * <p>This is the first half of loading a model. It runs where the asset manager reads files (a worker thread on
 * platforms that have them), so it only parses JSON, copies vertex data into the extension's vertex layout and decodes
 * embedded images. {@link FlixelModelData} turns the result into meshes, materials and textures on the main thread.
 *
 * <p>What is read: buffers (the GLB binary chunk, external files and base64 {@code data:} URIs), buffer views with a
 * stride, accessors of every component type (normalized or not), mesh primitives (triangles, triangle strips and
 * triangle fans; points and lines are skipped with a warning), the {@code POSITION}, {@code NORMAL},
 * {@code TEXCOORD_n}, {@code TANGENT}, {@code JOINTS_0} and {@code WEIGHTS_0} attributes (weights are made to add up to
 * 1), indices, materials (base color, metallic, roughness, emissive
 * with {@code KHR_materials_emissive_strength}, alpha mode, double-sided, and the base color, metallic-roughness,
 * normal, occlusion and emissive textures with their scale and strength), textures with their samplers, images, nodes
 * skins (joints, inverse bind matrices and skeleton), the default scene, and animations (channels and samplers with {@code STEP}, {@code LINEAR} and {@code CUBICSPLINE}
 * interpolation, moving, turning and scaling nodes or setting morph target weights), which become
 * {@link FlixelModelClip}s. A primitive whose material has a normal map but no {@code TANGENT} attribute gets tangents
 * computed with {@link FlixelMesh#computeTangents(float[], int[])}, as the specification asks.
 *
 * <p>Meshes have one set of texture coordinates, so every texture of a material is read with the coordinates (and
 * {@code KHR_texture_transform}) of its first texture, in the order base color, metallic-roughness, normal, occlusion,
 * emissive. A texture that asks for other coordinates or another transform logs a warning. Only the first four joint
 * influences of a vertex ({@code JOINTS_0} and {@code WEIGHTS_0}) are read. Morph targets ({@code POSITION},
 * {@code NORMAL} and {@code TANGENT} deltas) and the default weights of meshes and nodes are read. Cameras are ignored
 * but do not stop the file from loading.
 */
@SuppressWarnings("jlint:hot-path-allocation")
final class FlixelGltf {

  static final int COMPONENT_BYTE = 5120;
  static final int COMPONENT_UNSIGNED_BYTE = 5121;
  static final int COMPONENT_SHORT = 5122;
  static final int COMPONENT_UNSIGNED_SHORT = 5123;
  static final int COMPONENT_UNSIGNED_INT = 5125;
  static final int COMPONENT_FLOAT = 5126;

  static final int MODE_POINTS = 0;
  static final int MODE_TRIANGLES = 4;
  static final int MODE_TRIANGLE_STRIP = 5;
  static final int MODE_TRIANGLE_FAN = 6;

  private static final int GLB_MAGIC = 0x46546C67;
  private static final int GLB_JSON = 0x4E4F534A;
  private static final int GLB_BIN = 0x004E4942;
  private static final int GLB_HEADER = 12;

  private static final int FILTER_NEAREST = 9728;
  private static final int FILTER_LINEAR = 9729;
  private static final int FILTER_NEAREST_MIPMAP_NEAREST = 9984;
  private static final int FILTER_NEAREST_MIPMAP_LINEAR = 9986;
  private static final int WRAP_CLAMP = 33071;
  private static final int WRAP_MIRROR = 33648;

  private static final String[] SUPPORTED_EXTENSIONS = {
      "KHR_materials_emissive_strength", "KHR_materials_unlit", "KHR_mesh_quantization", "KHR_texture_transform",
  };

  final String path;
  final FlixelGltf.Mesh[] meshes;
  final FlixelGltf.Primitive[] primitives;
  final FlixelGltf.Material[] materials;
  final FlixelGltf.Texture[] textures;
  final FlixelGltf.Image[] images;
  final FlixelGltf.Node[] nodes;
  final FlixelGltf.Skin[] skins;
  final FlixelModelClip[] clips;
  final int[] roots;

  private final String folder;
  private final FlixelAssetFileResolver resolver;
  private final FlixelJsonValue root;
  private final FlixelGltf.Buffer[] buffers;
  private final FlixelGltf.Accessor[] accessors;
  @Nullable
  private final byte[] binChunk;
  private final int binOffset;
  private final int binLength;

  private FlixelGltf(@NotNull String path, byte @NotNull [] data, @NotNull FlixelAssetFileResolver resolver) {
    this.path = path;
    this.resolver = resolver;
    int slash = path.lastIndexOf('/');
    this.folder = slash < 0 ? "" : path.substring(0, slash + 1);

    String json;
    if (data.length >= 4 && readInt(data, 0) == GLB_MAGIC) {
      if (data.length < GLB_HEADER + 8) {
        throw fail("the GLB file is too short to hold its header.");
      }
      int version = readInt(data, 4);
      if (version != 2) {
        throw fail("the GLB container is version " + version + ", but only version 2 is supported.");
      }
      long total = readInt(data, 8) & 0xFFFFFFFFL;
      if (total > data.length) {
        throw fail("the GLB header says the file has " + total + " bytes, but it only has " + data.length + ".");
      }
      int jsonLength = readInt(data, GLB_HEADER);
      if (readInt(data, GLB_HEADER + 4) != GLB_JSON) {
        throw fail("the first chunk of a GLB file must be the JSON chunk.");
      }
      int jsonStart = GLB_HEADER + 8;
      if (jsonLength < 0 || (long) jsonStart + jsonLength > total) {
        throw fail("the JSON chunk goes past the end of the file.");
      }
      json = new String(data, jsonStart, jsonLength, StandardCharsets.UTF_8);
      int next = jsonStart + jsonLength;
      byte[] bin = null;
      int binStart = 0;
      int binSize = 0;
      if ((long) next + 8 <= total) {
        int length = readInt(data, next);
        if (readInt(data, next + 4) == GLB_BIN) {
          if (length < 0 || (long) next + 8 + length > total) {
            throw fail("the binary chunk goes past the end of the file.");
          }
          bin = data;
          binStart = next + 8;
          binSize = length;
        }
      }
      binChunk = bin;
      binOffset = binStart;
      binLength = binSize;
    } else {
      int start = data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB
          && (data[2] & 0xFF) == 0xBF ? 3 : 0;
      json = new String(data, start, data.length - start, StandardCharsets.UTF_8);
      binChunk = null;
      binOffset = 0;
      binLength = 0;
    }

    FlixelJsonValue parsed;
    try {
      parsed = FlixelJson.parse(json);
    } catch (IllegalArgumentException e) {
      throw fail("the JSON is not valid (" + e.getMessage() + ").");
    }
    if (!parsed.isObject()) {
      throw fail("the JSON must be an object.");
    }
    root = parsed;
    checkVersion();
    checkRequiredExtensions();

    buffers = new FlixelGltf.Buffer[count("buffers")];
    accessors = new FlixelGltf.Accessor[count("accessors")];
    images = readImages();
    textures = readTextures();
    materials = readMaterials();
    MeshList meshData = readMeshes();
    meshes = meshData.meshes;
    primitives = meshData.primitives;
    skins = readSkins();
    nodes = readNodes();
    clips = readAnimations();
    roots = readScene();
  }

  /**
   * Parses a glTF file.
   *
   * @param path The file's path, used in messages and to find files it points to.
   * @param data The bytes of the file, either a {@code .glb} container or {@code .gltf} JSON text.
   * @param resolver Turns the path of a file next to the model (an external buffer) into a readable file.
   * @return The parsed model.
   * @throws FlixelGltfException If the file is broken or needs something that is not supported.
   */
  static @NotNull FlixelGltf parse(
      @NotNull String path, byte @NotNull [] data, @NotNull FlixelAssetFileResolver resolver) {
    return new FlixelGltf(path, data, resolver);
  }

  /**
   * Resolves a relative URI from a glTF file against the folder of that file, the way a web browser would.
   *
   * @param folder The folder of the glTF file, ending with a slash, or an empty string.
   * @param uri The URI, already percent-decoded.
   * @return The path of the file the URI points to.
   */
  static @NotNull String resolvePath(@NotNull String folder, @NotNull String uri) {
    String joined = uri.startsWith("/") ? uri.substring(1) : folder + uri;
    String[] parts = joined.split("/");
    String[] kept = new String[parts.length];
    int n = 0;
    for (String part : parts) {
      if (part.isEmpty() || part.equals(".")) {
        continue;
      }
      if (part.equals("..") && n > 0 && !kept[n - 1].equals("..")) {
        n--;
      } else {
        kept[n++] = part;
      }
    }
    StringBuilder out = new StringBuilder(joined.length());
    for (int i = 0; i < n; i++) {
      if (i > 0) {
        out.append('/');
      }
      out.append(kept[i]);
    }
    return out.toString();
  }

  /**
   * Decodes {@code %XX} escapes in a URI as UTF-8.
   *
   * @param uri The URI as written in the file.
   * @return The decoded URI.
   */
  static @NotNull String decodePercent(@NotNull String uri) {
    if (uri.indexOf('%') < 0) {
      return uri;
    }
    byte[] bytes = new byte[uri.length() * 3];
    int n = 0;
    for (int i = 0; i < uri.length(); i++) {
      char c = uri.charAt(i);
      if (c == '%' && i + 2 < uri.length() && hex(uri.charAt(i + 1)) >= 0 && hex(uri.charAt(i + 2)) >= 0) {
        bytes[n++] = (byte) (hex(uri.charAt(i + 1)) * 16 + hex(uri.charAt(i + 2)));
        i += 2;
      } else {
        byte[] encoded = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
        for (byte b : encoded) {
          bytes[n++] = b;
        }
      }
    }
    return new String(bytes, 0, n, StandardCharsets.UTF_8);
  }

  /**
   * Decodes standard base64 text (with or without padding). Whitespace is skipped.
   *
   * @param text The base64 text.
   * @param start The index of the first character to decode.
   * @return The decoded bytes, or {@code null} when the text is not valid base64.
   */
  static byte @Nullable [] decodeBase64(@NotNull String text, int start) {
    int end = text.length();
    int chars = 0;
    for (int i = start; i < end; i++) {
      char c = text.charAt(i);
      if (c == '=') {
        break;
      }
      if (base64(c) >= 0) {
        chars++;
      } else if (!Character.isWhitespace(c)) {
        return null;
      }
    }
    if (chars % 4 == 1) {
      return null;
    }
    byte[] out = new byte[chars * 3 / 4];
    int bits = 0;
    int value = 0;
    int n = 0;
    for (int i = start; i < end && n < out.length; i++) {
      int digit = base64(text.charAt(i));
      if (digit < 0) {
        continue;
      }
      value = (value << 6) | digit;
      bits += 6;
      if (bits >= 8) {
        bits -= 8;
        out[n++] = (byte) (value >> bits);
      }
    }
    return out;
  }

  /**
   * Converts one color channel from linear light, as glTF stores factors, to the on-screen (sRGB) value the extension
   * stores colors as.
   *
   * @param linear The linear value.
   * @return The sRGB value, from 0 to 1.
   */
  static float linearToSrgb(float linear) {
    if (!(linear > 0f)) {
      return 0f;
    }
    if (linear >= 1f) {
      return 1f;
    }
    if (linear <= 0.0031308f) {
      return linear * 12.92f;
    }
    return (float) (1.055 * Math.pow(linear, 1.0 / 2.4) - 0.055);
  }

  private void checkVersion() {
    FlixelJsonValue asset = root.get("asset");
    if (asset == null || !asset.isObject()) {
      throw fail("the required 'asset' object is missing.");
    }
    String version = asset.getString("version", "");
    String min = asset.getString("minVersion", null);
    if (!version.startsWith("2.") || min != null && !min.startsWith("2.")) {
      throw fail("it is glTF version '" + version + "', but only glTF 2.0 is supported.");
    }
  }

  private void checkRequiredExtensions() {
    FlixelJsonValue required = root.get("extensionsRequired");
    if (required == null) {
      return;
    }
    for (int i = 0; i < required.getSize(); i++) {
      String name = required.get(i).asString();
      if (!isSupported(name)) {
        throw fail("it requires the extension '" + name + "', which is not supported.");
      }
    }
  }

  private static boolean isSupported(@Nullable String extension) {
    for (String supported : SUPPORTED_EXTENSIONS) {
      if (supported.equals(extension)) {
        return true;
      }
    }
    return false;
  }

  private FlixelGltf.Image[] readImages() {
    int count = count("images");
    FlixelGltf.Image[] out = new FlixelGltf.Image[count];
    FlixelJsonValue list = root.get("images");
    for (int i = 0; i < count; i++) {
      FlixelJsonValue image = object(list.get(i), "image " + i);
      String name = image.getString("name", null);
      String uri = image.getString("uri", null);
      String mime = image.getString("mimeType", null);
      byte[] bytes = null;
      int offset = 0;
      int length = 0;
      String file = null;
      if (uri != null) {
        if (uri.startsWith("data:")) {
          bytes = decodeDataUri(uri, "image " + i);
          length = bytes.length;
          int semicolon = uri.indexOf(';');
          if (mime == null && semicolon > 5) {
            mime = uri.substring(5, semicolon);
          }
        } else {
          file = externalPath(uri, "image " + i);
        }
      } else {
        int view = index(image, "bufferView", count("bufferViews"), "image " + i);
        if (view < 0) {
          throw fail("image " + i + " has neither a 'uri' nor a 'bufferView'.");
        }
        FlixelGltf.Buffer buffer = bufferView(view);
        bytes = buffer.data;
        offset = buffer.offset;
        length = buffer.length;
      }
      FlixelImage decoded = null;
      if (bytes != null) {
        if (mime != null && !mime.equals("image/png") && !mime.equals("image/jpeg")) {
          warn("image " + i + " is " + mime + ", which is not supported; only PNG and JPEG are.");
        } else {
          ByteBuffer encoded = ByteBuffer.wrap(bytes, offset, length).slice();
          decoded = Flixel.graphics.decodeImage(encoded);
          if (decoded == null) {
            warn("image " + i + " could not be decoded on this platform, so it is not drawn. Embedded images need a "
                + "platform that decodes images right away; on the web, put the image in its own file instead.");
          }
        }
      }
      out[i] = new FlixelGltf.Image(name, decoded, file);
    }
    return out;
  }

  private FlixelGltf.Texture[] readTextures() {
    int count = count("textures");
    FlixelGltf.Texture[] out = new FlixelGltf.Texture[count];
    FlixelJsonValue list = root.get("textures");
    int samplerCount = count("samplers");
    for (int i = 0; i < count; i++) {
      FlixelJsonValue texture = object(list.get(i), "texture " + i);
      int image = index(texture, "source", images.length, "texture " + i);
      if (image < 0) {
        warn("texture " + i + " has no PNG or JPEG source (it may need an extension), so it is not drawn.");
      }
      int sampler = index(texture, "sampler", samplerCount, "texture " + i);
      TextureFilter filter = TextureFilter.LINEAR;
      TextureWrap wrapU = TextureWrap.REPEAT;
      TextureWrap wrapV = TextureWrap.REPEAT;
      if (sampler >= 0) {
        FlixelJsonValue s = object(root.get("samplers").get(sampler), "sampler " + sampler);
        int mag = s.getInt("magFilter", -1);
        int min = s.getInt("minFilter", -1);
        if (mag == FILTER_NEAREST
            || mag < 0 && (min == FILTER_NEAREST || min == FILTER_NEAREST_MIPMAP_NEAREST
                || min == FILTER_NEAREST_MIPMAP_LINEAR)) {
          filter = TextureFilter.NEAREST;
        } else if (mag >= 0 && mag != FILTER_LINEAR) {
          throw fail("sampler " + sampler + " has an unknown magFilter " + mag + ".");
        }
        wrapU = wrap(s.getInt("wrapS", 10497), sampler);
        wrapV = wrap(s.getInt("wrapT", 10497), sampler);
      }
      out[i] = new FlixelGltf.Texture(image, filter, wrapU, wrapV);
    }
    return out;
  }

  private TextureWrap wrap(int mode, int sampler) {
    return switch (mode) {
      case WRAP_CLAMP -> TextureWrap.CLAMP;
      case WRAP_MIRROR -> TextureWrap.MIRROR;
      case 10497 -> TextureWrap.REPEAT;
      default -> throw fail("sampler " + sampler + " has an unknown wrap mode " + mode + ".");
    };
  }

  private FlixelGltf.Material[] readMaterials() {
    int count = count("materials");
    FlixelGltf.Material[] out = new FlixelGltf.Material[count];
    FlixelJsonValue list = root.get("materials");
    for (int i = 0; i < count; i++) {
      String what = "material " + i;
      FlixelJsonValue material = object(list.get(i), what);
      float[] color = { 1f, 1f, 1f, 1f };
      float metallic = 1f;
      float roughness = 1f;
      // The textures in the order of FlixelMaterial.TextureSlot.
      FlixelGltf.TextureInfo[] slots = new FlixelGltf.TextureInfo[FlixelMaterial.SLOT_COUNT];
      FlixelJsonValue pbr = material.get("pbrMetallicRoughness");
      if (pbr != null) {
        object(pbr, what + " pbrMetallicRoughness");
        floats(pbr, "baseColorFactor", color, what);
        metallic = pbr.getFloat("metallicFactor", 1f);
        roughness = pbr.getFloat("roughnessFactor", 1f);
        slots[0] = readTextureInfo(pbr, "baseColorTexture", null, 1f, what);
        slots[1] = readTextureInfo(pbr, "metallicRoughnessTexture", null, 1f, what);
      }
      slots[2] = readTextureInfo(material, "normalTexture", "scale", 1f, what);
      slots[3] = readTextureInfo(material, "occlusionTexture", "strength", 1f, what);
      slots[4] = readTextureInfo(material, "emissiveTexture", null, 1f, what);
      FlixelGltf.TextureInfo first = null;
      for (FlixelGltf.TextureInfo slot : slots) {
        if (slot == null) {
          continue;
        }
        if (first == null) {
          first = slot;
        } else if (slot.texCoord() != first.texCoord() || !Arrays.equals(slot.uvTransform(), first.uvTransform())) {
          warn(what + " " + slot.name() + " uses other texture coordinates or another transform than its "
              + first.name() + ", so it is drawn with those of the " + first.name() + ".");
        }
      }
      float[] emissive = { 0f, 0f, 0f };
      floats(material, "emissiveFactor", emissive, what);
      String mode = material.getString("alphaMode", "OPAQUE");
      AlphaMode alphaMode = switch (mode) {
        case "OPAQUE" -> AlphaMode.OPAQUE;
        case "MASK" -> AlphaMode.MASK;
        case "BLEND" -> AlphaMode.BLEND;
        default -> throw fail(what + " has an unknown alphaMode '" + mode + "'.");
      };
      FlixelJsonValue extensions = material.get("extensions");
      boolean unlit = extensions != null && extensions.has("KHR_materials_unlit");
      float emissiveStrength = 1f;
      FlixelJsonValue strength = extensions != null ? extensions.get("KHR_materials_emissive_strength") : null;
      if (strength != null) {
        emissiveStrength = object(strength, what + " KHR_materials_emissive_strength").getFloat("emissiveStrength", 1f);
        if (!(emissiveStrength >= 0f) || Float.isInfinite(emissiveStrength)) {
          throw fail(what + " has an emissiveStrength of " + emissiveStrength + ", which must be 0 or more.");
        }
      }
      int[] textureIndices = new int[FlixelMaterial.SLOT_COUNT];
      for (int s = 0; s < textureIndices.length; s++) {
        textureIndices[s] = slots[s] != null ? slots[s].index() : -1;
      }
      out[i] = new FlixelGltf.Material(material.getString("name", null), color, textureIndices,
          first != null ? first.texCoord() : 0, first != null ? first.uvTransform() : null, metallic, roughness,
          emissive, emissiveStrength, slots[2] != null ? slots[2].value() : 1f,
          slots[3] != null ? slots[3].value() : 1f, alphaMode, material.getFloat("alphaCutoff", 0.5f),
          material.getBool("doubleSided", false), unlit);
    }
    return out;
  }

  // Reads one textureInfo object of a material (its index, texCoord, transform and scale or strength), or null.
  private FlixelGltf.@Nullable TextureInfo readTextureInfo(FlixelJsonValue parent, String name,
      @Nullable String valueName, float defaultValue, String material) {
    FlixelJsonValue info = parent.get(name);
    if (info == null) {
      return null;
    }
    String what = material + " " + name;
    object(info, what);
    int index = index(info, "index", textures.length, what);
    if (index < 0) {
      throw fail(what + " has no texture index.");
    }
    int texCoord = info.getInt("texCoord", 0);
    if (texCoord < 0) {
      throw fail(what + " has a negative texCoord " + texCoord + ".");
    }
    float value = valueName != null ? info.getFloat(valueName, defaultValue) : defaultValue;
    if (Float.isNaN(value) || Float.isInfinite(value)) {
      throw fail(what + " has a " + valueName + " that is not a finite number.");
    }
    return new FlixelGltf.TextureInfo(name, index, texCoord, readUvTransform(info, material), value);
  }

  // Reads KHR_texture_transform into a 2x3 matrix (u' = m0 u + m2 v + m4, v' = m1 u + m3 v + m5), or null.
  private float @Nullable [] readUvTransform(FlixelJsonValue info, String what) {
    FlixelJsonValue extensions = info.get("extensions");
    FlixelJsonValue transform = extensions != null ? extensions.get("KHR_texture_transform") : null;
    if (transform == null) {
      return null;
    }
    float[] offset = { 0f, 0f };
    float[] scale = { 1f, 1f };
    floats(transform, "offset", offset, what + " texture transform");
    floats(transform, "scale", scale, what + " texture transform");
    double rotation = transform.getFloat("rotation", 0f);
    float cos = (float) Math.cos(rotation);
    float sin = (float) Math.sin(rotation);
    return new float[] { cos * scale[0], sin * scale[0], -sin * scale[1], cos * scale[1], offset[0], offset[1] };
  }

  private MeshList readMeshes() {
    int count = count("meshes");
    FlixelGltf.Mesh[] meshOut = new FlixelGltf.Mesh[count];
    FlixelJsonValue list = root.get("meshes");
    int total = 0;
    for (int i = 0; i < count; i++) {
      FlixelJsonValue mesh = object(list.get(i), "mesh " + i);
      FlixelJsonValue prims = mesh.get("primitives");
      if (prims == null || !prims.isArray() || prims.getSize() == 0) {
        throw fail("mesh " + i + " has no primitives.");
      }
      total += prims.getSize();
    }
    FlixelGltf.Primitive[] primOut = new FlixelGltf.Primitive[total];
    int at = 0;
    for (int i = 0; i < count; i++) {
      FlixelJsonValue mesh = list.get(i);
      FlixelJsonValue prims = mesh.get("primitives");
      int first = at;
      for (int p = 0; p < prims.getSize(); p++) {
        primOut[at++] = readPrimitive(object(prims.get(p), "mesh " + i + " primitive " + p), "mesh " + i
            + " primitive " + p);
      }
      // The default weights of the morph targets, 0 unless the mesh gives them.
      float[] weights = new float[targetCount(prims, "mesh " + i)];
      floats(mesh, "weights", weights, "mesh " + i);
      meshOut[i] = new FlixelGltf.Mesh(mesh.getString("name", null), first, prims.getSize(), weights);
    }
    return new MeshList(meshOut, primOut);
  }

  private FlixelGltf.Primitive readPrimitive(FlixelJsonValue primitive, String what) {
    int material = index(primitive, "material", materials.length, what);
    int mode = primitive.getInt("mode", MODE_TRIANGLES);
    FlixelJsonValue attributes = primitive.get("attributes");
    if (attributes == null || !attributes.isObject()) {
      throw fail(what + " has no 'attributes' object.");
    }
    if (mode < MODE_TRIANGLES) {
      warn(what + " draws " + (mode == MODE_POINTS ? "points" : "lines") + ", which are not supported, so it is "
          + "skipped.");
      return new FlixelGltf.Primitive(new float[0], new int[0], null, material);
    }
    if (mode > MODE_TRIANGLE_FAN) {
      throw fail(what + " has an unknown mode " + mode + ".");
    }
    int positions = index(attributes, "POSITION", accessors.length, what);
    if (positions < 0) {
      warn(what + " has no POSITION attribute, so it is skipped.");
      return new FlixelGltf.Primitive(new float[0], new int[0], null, material);
    }
    FlixelGltf.Accessor position = accessor(positions);
    expect(position, 3, what + " POSITION");
    int vertexCount = position.count;
    int stride = FlixelMesh.FLOATS_PER_VERTEX;
    float[] vertices = new float[vertexCount * stride];
    read(position, vertices, 0);

    int normals = index(attributes, "NORMAL", accessors.length, what);
    if (normals >= 0) {
      FlixelGltf.Accessor normal = accessor(normals);
      expect(normal, 3, what + " NORMAL");
      sameCount(normal, vertexCount, what + " NORMAL");
      read(normal, vertices, 3);
    }

    int texCoord = material >= 0 ? materials[material].texCoord : 0;
    String uvName = "TEXCOORD_" + texCoord;
    int uvs = index(attributes, uvName, accessors.length, what);
    if (uvs >= 0) {
      FlixelGltf.Accessor uv = accessor(uvs);
      expect(uv, 2, what + " " + uvName);
      sameCount(uv, vertexCount, what + " " + uvName);
      read(uv, vertices, 6);
      float[] m = material >= 0 ? materials[material].uvTransform : null;
      if (m != null) {
        for (int v = 0; v < vertexCount; v++) {
          int at = v * stride + 6;
          float u = vertices[at];
          float t = vertices[at + 1];
          vertices[at] = m[0] * u + m[2] * t + m[4];
          vertices[at + 1] = m[1] * u + m[3] * t + m[5];
        }
      }
    } else if (material >= 0 && materials[material].hasTextures()) {
      warn(what + " has no " + uvName + " attribute for its texture, so every vertex uses the top-left pixel.");
    }

    short[] joints = null;
    float[] weights = null;
    int jointAccessor = index(attributes, "JOINTS_0", accessors.length, what);
    int weightAccessor = index(attributes, "WEIGHTS_0", accessors.length, what);
    if (jointAccessor >= 0 && weightAccessor >= 0) {
      joints = readJoints(accessor(jointAccessor), vertexCount, what + " JOINTS_0");
      weights = readWeights(accessor(weightAccessor), vertexCount, what + " WEIGHTS_0");
    } else if (jointAccessor >= 0 || weightAccessor >= 0) {
      warn(what + " has only one of JOINTS_0 and WEIGHTS_0, so it is not skinned.");
    }
    if (joints != null && (attributes.has("JOINTS_1") || attributes.has("WEIGHTS_1"))) {
      warn(what + " has more than four joint influences per vertex; only the first four (JOINTS_0 and WEIGHTS_0) "
          + "are used.");
    }

    FlixelMorphTargets targets = readTargets(primitive, vertexCount, normals >= 0, what);

    int[] indices;
    int indexAccessor = index(primitive, "indices", accessors.length, what);
    if (indexAccessor >= 0) {
      indices = readIndices(accessor(indexAccessor), vertexCount, what);
    } else {
      indices = new int[vertexCount];
      for (int v = 0; v < vertexCount; v++) {
        indices[v] = v;
      }
    }
    indices = toTriangles(indices, mode, what);
    boolean normalMap = material >= 0 && materials[material].textures()[2] >= 0;
    if (normals < 0) {
      // The specification asks for flat normals here, and for the file's tangents to be ignored.
      FlixelGltf.Primitive flat = flatNormals(vertices, indices, material);
      return new FlixelGltf.Primitive(flat.vertices(), flat.indices(),
          normalMap ? FlixelMesh.computeTangents(flat.vertices(), flat.indices()) : null, material,
          joints != null ? expand(joints, indices) : null, weights != null ? expand(weights, 4, indices) : null,
          targets != null ? targets.expand(indices) : null);
    }
    float[] tangents = null;
    int tangentAccessor = index(attributes, "TANGENT", accessors.length, what);
    if (tangentAccessor >= 0) {
      FlixelGltf.Accessor tangent = accessor(tangentAccessor);
      expect(tangent, 4, what + " TANGENT");
      sameCount(tangent, vertexCount, what + " TANGENT");
      tangents = new float[vertexCount * FlixelMesh.FLOATS_PER_TANGENT];
      readInto(tangent, tangents, FlixelMesh.FLOATS_PER_TANGENT);
    } else if (normalMap) {
      tangents = FlixelMesh.computeTangents(vertices, indices);
    }
    return new FlixelGltf.Primitive(vertices, indices, tangents, material, joints, weights, targets);
  }

  // Reads the morph targets of a primitive: the POSITION, NORMAL and TANGENT deltas of each, or null for none.
  private @Nullable FlixelMorphTargets readTargets(FlixelJsonValue primitive, int vertexCount, boolean hasNormals,
      String what) {
    FlixelJsonValue list = primitive.get("targets");
    if (list == null || !list.isArray() || list.getSize() == 0) {
      return null;
    }
    int count = list.getSize();
    float[][] positions = new float[count][];
    float[][] normals = new float[count][];
    float[][] tangents = new float[count][];
    for (int t = 0; t < count; t++) {
      String targetWhat = what + " target " + t;
      FlixelJsonValue target = object(list.get(t), targetWhat);
      positions[t] = readDeltas(target, "POSITION", vertexCount, targetWhat);
      // Without normals the primitive gets flat normals, which the specification says morph targets do not move.
      normals[t] = hasNormals ? readDeltas(target, "NORMAL", vertexCount, targetWhat) : null;
      tangents[t] = hasNormals ? readDeltas(target, "TANGENT", vertexCount, targetWhat) : null;
    }
    return new FlixelMorphTargets(positions, normals, tangents);
  }

  private float @Nullable [] readDeltas(FlixelJsonValue target, String name, int vertexCount, String what) {
    int index = index(target, name, accessors.length, what);
    if (index < 0) {
      return null;
    }
    FlixelGltf.Accessor deltas = accessor(index);
    expect(deltas, 3, what + " " + name);
    sameCount(deltas, vertexCount, what + " " + name);
    float[] out = new float[vertexCount * 3];
    readInto(deltas, out, 3);
    return out;
  }

  // Reads JOINTS_0: four unsigned 8-bit or 16-bit joint indices per vertex, kept as 16-bit values.
  private short[] readJoints(FlixelGltf.Accessor accessor, int vertexCount, String what) {
    expect(accessor, 4, what);
    sameCount(accessor, vertexCount, what);
    if (accessor.normalized
        || accessor.type != COMPONENT_UNSIGNED_BYTE && accessor.type != COMPONENT_UNSIGNED_SHORT) {
      throw fail(what + " must hold unsigned 8-bit or 16-bit integers.");
    }
    short[] out = new short[vertexCount * 4];
    int size = componentSize(accessor.type);
    for (int v = 0; v < vertexCount; v++) {
      int at = accessor.offset + v * accessor.stride;
      for (int c = 0; c < 4; c++) {
        out[v * 4 + c] = (short) component(accessor.data, at + c * size, accessor.type, false);
      }
    }
    return out;
  }

  // Reads WEIGHTS_0 (floats, or normalized unsigned 8-bit or 16-bit integers) and makes each vertex's weights add up
  // to 1, as the specification asks of the file.
  private float[] readWeights(FlixelGltf.Accessor accessor, int vertexCount, String what) {
    expect(accessor, 4, what);
    sameCount(accessor, vertexCount, what);
    if (accessor.type != COMPONENT_FLOAT && !(accessor.normalized && (accessor.type == COMPONENT_UNSIGNED_BYTE
        || accessor.type == COMPONENT_UNSIGNED_SHORT))) {
      throw fail(what + " must hold floats or normalized unsigned 8-bit or 16-bit integers.");
    }
    float[] out = new float[vertexCount * 4];
    readInto(accessor, out, 4);
    FlixelMesh.normalizeWeights(out);
    return out;
  }

  // Copies four 16-bit values per vertex into one entry per index, the way flatNormals(...) copies the vertices.
  private static short[] expand(short[] values, int[] indices) {
    short[] out = new short[indices.length * 4];
    for (int i = 0; i < indices.length; i++) {
      System.arraycopy(values, indices[i] * 4, out, i * 4, 4);
    }
    return out;
  }

  // Copies the given number of floats per vertex into one entry per index, the way flatNormals(...) copies vertices.
  private static float[] expand(float[] values, int per, int[] indices) {
    float[] out = new float[indices.length * per];
    for (int i = 0; i < indices.length; i++) {
      System.arraycopy(values, indices[i] * per, out, i * per, per);
    }
    return out;
  }

  private int[] toTriangles(int[] indices, int mode, String what) {
    int n = indices.length;
    if (mode == MODE_TRIANGLES) {
      if (n % 3 != 0) {
        throw fail(what + " has " + n + " indices, which is not a whole number of triangles.");
      }
      return indices;
    }
    int triangles = Math.max(n - 2, 0);
    int[] out = new int[triangles * 3];
    for (int i = 0; i < triangles; i++) {
      if (mode == MODE_TRIANGLE_STRIP) {
        // Every other triangle of a strip is flipped so all of them keep the same winding.
        out[i * 3] = indices[i];
        out[i * 3 + 1] = indices[i + 1 + (i & 1)];
        out[i * 3 + 2] = indices[i + 2 - (i & 1)];
      } else {
        out[i * 3] = indices[i + 1];
        out[i * 3 + 1] = indices[i + 2];
        out[i * 3 + 2] = indices[0];
      }
    }
    return out;
  }

  // The glTF specification asks for flat normals when a primitive has none, so every triangle gets its own three
  // vertices with the triangle's normal.
  private static FlixelGltf.Primitive flatNormals(float[] vertices, int[] indices, int material) {
    int stride = FlixelMesh.FLOATS_PER_VERTEX;
    float[] out = new float[indices.length * stride];
    int[] outIndices = new int[indices.length];
    for (int t = 0; t < indices.length; t += 3) {
      int a = indices[t] * stride;
      int b = indices[t + 1] * stride;
      int c = indices[t + 2] * stride;
      float e1x = vertices[b] - vertices[a];
      float e1y = vertices[b + 1] - vertices[a + 1];
      float e1z = vertices[b + 2] - vertices[a + 2];
      float e2x = vertices[c] - vertices[a];
      float e2y = vertices[c + 1] - vertices[a + 1];
      float e2z = vertices[c + 2] - vertices[a + 2];
      float nx = e1y * e2z - e1z * e2y;
      float ny = e1z * e2x - e1x * e2z;
      float nz = e1x * e2y - e1y * e2x;
      float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (length > 0f) {
        nx /= length;
        ny /= length;
        nz /= length;
      } else {
        nx = 0f;
        ny = 1f;
        nz = 0f;
      }
      for (int corner = 0; corner < 3; corner++) {
        int source = indices[t + corner] * stride;
        int target = (t + corner) * stride;
        System.arraycopy(vertices, source, out, target, stride);
        out[target + 3] = nx;
        out[target + 4] = ny;
        out[target + 5] = nz;
        outIndices[t + corner] = t + corner;
      }
    }
    return new FlixelGltf.Primitive(out, outIndices, null, material);
  }

  private FlixelGltf.Skin[] readSkins() {
    int count = count("skins");
    int nodeCount = count("nodes");
    FlixelGltf.Skin[] out = new FlixelGltf.Skin[count];
    FlixelJsonValue list = root.get("skins");
    for (int i = 0; i < count; i++) {
      String what = "skin " + i;
      FlixelJsonValue skin = object(list.get(i), what);
      FlixelJsonValue jointList = skin.get("joints");
      if (jointList == null || !jointList.isArray() || jointList.getSize() == 0) {
        throw fail(what + " has no joints.");
      }
      int[] joints = new int[jointList.getSize()];
      for (int j = 0; j < joints.length; j++) {
        joints[j] = indexValue(jointList.get(j), nodeCount, what + " joints");
      }
      float[] inverseBinds = new float[joints.length * 16];
      int matrices = index(skin, "inverseBindMatrices", accessors.length, what);
      if (matrices >= 0) {
        FlixelGltf.Accessor accessor = accessor(matrices);
        expect(accessor, 16, what + " inverseBindMatrices");
        if (accessor.count < joints.length || accessor.type != COMPONENT_FLOAT) {
          throw fail(what + " needs " + joints.length + " float inverse bind matrices, one per joint.");
        }
        float[] all = new float[accessor.count * 16];
        readInto(accessor, all, 16);
        System.arraycopy(all, 0, inverseBinds, 0, inverseBinds.length);
      } else {
        // Without inverse bind matrices, every joint's is the identity.
        for (int j = 0; j < joints.length; j++) {
          inverseBinds[j * 16] = 1f;
          inverseBinds[j * 16 + 5] = 1f;
          inverseBinds[j * 16 + 10] = 1f;
          inverseBinds[j * 16 + 15] = 1f;
        }
      }
      out[i] = new FlixelGltf.Skin(skin.getString("name", null), joints, inverseBinds,
          index(skin, "skeleton", nodeCount, what));
    }
    return out;
  }

  private FlixelGltf.Node[] readNodes() {
    int count = count("nodes");
    FlixelGltf.Node[] out = new FlixelGltf.Node[count];
    int[] parents = new int[count];
    for (int i = 0; i < count; i++) {
      parents[i] = -1;
    }
    FlixelJsonValue list = root.get("nodes");
    for (int i = 0; i < count; i++) {
      FlixelJsonValue node = object(list.get(i), "node " + i);
      FlixelJsonValue children = node.get("children");
      if (children != null) {
        for (int c = 0; c < children.getSize(); c++) {
          int child = indexValue(children.get(c), count, "node " + i + " children");
          if (parents[child] >= 0 || child == i) {
            throw fail("node " + child + " has more than one parent, which glTF does not allow.");
          }
          parents[child] = i;
        }
      }
    }
    for (int i = 0; i < count; i++) {
      // Walking up from every node must reach a root within count steps; otherwise the parents form a loop.
      int steps = 0;
      for (int p = parents[i]; p >= 0; p = parents[p]) {
        if (++steps > count) {
          throw fail("the node hierarchy has a loop through node " + i + ".");
        }
      }
    }
    FlixelQuaternion rotation = new FlixelQuaternion();
    for (int i = 0; i < count; i++) {
      String what = "node " + i;
      FlixelJsonValue node = list.get(i);
      float[] trs = { 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f };
      float[] matrix = new float[16];
      if (node.has("matrix")) {
        floats(node, "matrix", matrix, what);
        decompose(matrix, trs, rotation);
      } else {
        float[] t = { 0f, 0f, 0f };
        float[] r = { 0f, 0f, 0f, 1f };
        float[] s = { 1f, 1f, 1f };
        floats(node, "translation", t, what);
        floats(node, "rotation", r, what);
        floats(node, "scale", s, what);
        rotation.set(r[0], r[1], r[2], r[3]);
        if (rotation.lengthSquared() > 0f) {
          rotation.normalize();
        } else {
          rotation.idt();
        }
        trs[0] = t[0];
        trs[1] = t[1];
        trs[2] = t[2];
        trs[3] = rotation.x;
        trs[4] = rotation.y;
        trs[5] = rotation.z;
        trs[6] = rotation.w;
        trs[7] = s[0];
        trs[8] = s[1];
        trs[9] = s[2];
      }
      int mesh = index(node, "mesh", meshes.length, what);
      float[] weights = null;
      if (node.has("weights")) {
        if (mesh < 0) {
          throw fail(what + " has morph target weights but no mesh.");
        }
        weights = new float[meshes[mesh].targets()];
        floats(node, "weights", weights, what);
      }
      int skin = index(node, "skin", skins.length, what);
      if (skin >= 0 && mesh >= 0) {
        checkJoints(meshes[mesh], skins[skin].joints().length, what);
      }
      out[i] = new FlixelGltf.Node(node.getString("name", null), mesh, parents[i], skin, trs, weights);
    }
    return out;
  }

  // Fails when a vertex of the mesh points to a joint the node's skin does not have.
  private void checkJoints(FlixelGltf.Mesh mesh, int jointCount, String what) {
    for (int p = mesh.first(); p < mesh.first() + mesh.count(); p++) {
      short[] joints = primitives[p].joints();
      if (joints == null) {
        continue;
      }
      for (short joint : joints) {
        if ((joint & 0xFFFF) >= jointCount) {
          throw fail(what + " is skinned with " + jointCount + " joints, but its mesh uses joint " + (joint & 0xFFFF)
              + ".");
        }
      }
    }
  }

  // Splits a matrix that has no shear (glTF requires that) into translation, rotation and scale.
  private static void decompose(float[] m, float[] trs, FlixelQuaternion rotation) {
    trs[0] = m[12];
    trs[1] = m[13];
    trs[2] = m[14];
    float sx = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
    float sy = (float) Math.sqrt(m[4] * m[4] + m[5] * m[5] + m[6] * m[6]);
    float sz = (float) Math.sqrt(m[8] * m[8] + m[9] * m[9] + m[10] * m[10]);
    float det = m[0] * (m[5] * m[10] - m[6] * m[9]) - m[4] * (m[1] * m[10] - m[2] * m[9])
        + m[8] * (m[1] * m[6] - m[2] * m[5]);
    if (det < 0f) {
      // A mirrored matrix: one negative scale explains it, and the x axis is as good as any.
      sx = -sx;
    }
    if (sx != 0f && sy != 0f && sz != 0f) {
      rotation.setFromAxes(m[0] / sx, m[1] / sx, m[2] / sx, m[4] / sy, m[5] / sy, m[6] / sy, m[8] / sz, m[9] / sz,
          m[10] / sz).normalize();
    } else {
      rotation.idt();
    }
    trs[3] = rotation.x;
    trs[4] = rotation.y;
    trs[5] = rotation.z;
    trs[6] = rotation.w;
    trs[7] = sx;
    trs[8] = sy;
    trs[9] = sz;
  }

  // Returns the number of morph targets of a mesh's primitives, which must be the same for all of them.
  private int targetCount(FlixelJsonValue prims, String what) {
    int count = -1;
    for (int p = 0; p < prims.getSize(); p++) {
      FlixelJsonValue targets = prims.get(p).get("targets");
      int n = targets != null && targets.isArray() ? targets.getSize() : 0;
      if (count >= 0 && n != count) {
        throw fail(what + " has primitives with different numbers of morph targets, which glTF does not allow.");
      }
      count = n;
    }
    return Math.max(count, 0);
  }

  private FlixelModelClip[] readAnimations() {
    int count = count("animations");
    FlixelModelClip[] out = new FlixelModelClip[count];
    FlixelJsonValue list = root.get("animations");
    for (int i = 0; i < count; i++) {
      String what = "animation " + i;
      FlixelJsonValue animation = object(list.get(i), what);
      FlixelJsonValue samplers = animation.get("samplers");
      FlixelJsonValue channels = animation.get("channels");
      int samplerCount = samplers != null && samplers.isArray() ? samplers.getSize() : 0;
      int channelCount = channels != null && channels.isArray() ? channels.getSize() : 0;
      int[] nodeOf = new int[channelCount];
      int[] pathOf = new int[channelCount];
      int[] interpolationOf = new int[channelCount];
      int[] componentsOf = new int[channelCount];
      float[][] inputOf = new float[channelCount][];
      float[][] outputOf = new float[channelCount][];
      // Samplers may be shared by channels, so each one is read once.
      float[][] inputs = new float[samplerCount][];
      float[][] outputs = new float[samplerCount][];
      int kept = 0;
      for (int c = 0; c < channelCount; c++) {
        String channelWhat = what + " channel " + c;
        FlixelJsonValue channel = object(channels.get(c), channelWhat);
        int sampler = index(channel, "sampler", samplerCount, channelWhat);
        if (sampler < 0) {
          throw fail(channelWhat + " has no sampler.");
        }
        FlixelJsonValue target = object(channel.get("target"), channelWhat + " target");
        int node = index(target, "node", nodes.length, channelWhat + " target");
        String pathName = target.getString("path", "");
        int path = switch (pathName) {
          case "translation" -> FlixelModelClip.PATH_TRANSLATION;
          case "rotation" -> FlixelModelClip.PATH_ROTATION;
          case "scale" -> FlixelModelClip.PATH_SCALE;
          case "weights" -> FlixelModelClip.PATH_WEIGHTS;
          default -> -1;
        };
        if (node < 0) {
          // The specification allows channels without a node; extensions may aim them somewhere else.
          continue;
        }
        if (path < 0) {
          warn(channelWhat + " animates '" + pathName + "', which is not supported, so it is skipped.");
          continue;
        }
        String samplerWhat = what + " sampler " + sampler;
        FlixelJsonValue samplerValue = object(samplers.get(sampler), samplerWhat);
        String interpolationName = samplerValue.getString("interpolation", "LINEAR");
        int interpolation = switch (interpolationName) {
          case "STEP" -> FlixelModelClip.STEP;
          case "LINEAR" -> FlixelModelClip.LINEAR;
          case "CUBICSPLINE" -> FlixelModelClip.CUBIC_SPLINE;
          default -> throw fail(samplerWhat + " has an unknown interpolation '" + interpolationName + "'.");
        };
        if (inputs[sampler] == null) {
          inputs[sampler] = readKeyTimes(samplerValue, samplerWhat);
          int outputAccessor = index(samplerValue, "output", accessors.length, samplerWhat);
          if (outputAccessor < 0) {
            throw fail(samplerWhat + " has no output.");
          }
          FlixelGltf.Accessor output = accessor(outputAccessor);
          float[] values = new float[output.count * output.components];
          readInto(output, values, output.components);
          outputs[sampler] = values;
        }
        int components = switch (path) {
          case FlixelModelClip.PATH_ROTATION -> 4;
          case FlixelModelClip.PATH_WEIGHTS -> nodes[node].mesh() >= 0 ? meshes[nodes[node].mesh()].targets() : 0;
          default -> 3;
        };
        if (components == 0) {
          warn(channelWhat + " animates morph target weights, but node " + node + " has no morph targets, so it is "
              + "skipped.");
          continue;
        }
        int keys = inputs[sampler].length;
        int expected = keys * components * (interpolation == FlixelModelClip.CUBIC_SPLINE ? 3 : 1);
        if (outputs[sampler].length != expected) {
          throw fail(samplerWhat + " has " + outputs[sampler].length + " output values, but " + keys + " keys of "
              + pathName + " need " + expected + ".");
        }
        nodeOf[kept] = node;
        pathOf[kept] = path;
        interpolationOf[kept] = interpolation;
        componentsOf[kept] = components;
        inputOf[kept] = inputs[sampler];
        outputOf[kept] = outputs[sampler];
        kept++;
      }
      out[i] = new FlixelModelClip(animation.getString("name", null), i, Arrays.copyOf(nodeOf, kept),
          Arrays.copyOf(pathOf, kept), Arrays.copyOf(interpolationOf, kept), Arrays.copyOf(componentsOf, kept),
          Arrays.copyOf(inputOf, kept), Arrays.copyOf(outputOf, kept));
    }
    return out;
  }

  // Reads the key times of an animation sampler: one float per key, never decreasing.
  private float[] readKeyTimes(FlixelJsonValue sampler, String what) {
    int inputAccessor = index(sampler, "input", accessors.length, what);
    if (inputAccessor < 0) {
      throw fail(what + " has no input.");
    }
    FlixelGltf.Accessor input = accessor(inputAccessor);
    expect(input, 1, what + " input");
    float[] times = new float[input.count];
    readInto(input, times, 1);
    for (int k = 0; k < times.length; k++) {
      if (Float.isNaN(times[k]) || Float.isInfinite(times[k]) || k > 0 && times[k] < times[k - 1]) {
        throw fail(what + " has key times that are not finite and increasing.");
      }
    }
    return times;
  }

  private int[] readScene() {
    int sceneCount = count("scenes");
    int scene = index(root, "scene", sceneCount, "the file");
    if (scene < 0 && sceneCount > 0) {
      scene = 0;
    }
    if (scene < 0) {
      // Without a scene, show every node that has no parent.
      int roots = 0;
      for (FlixelGltf.Node node : nodes) {
        if (node.parent < 0) {
          roots++;
        }
      }
      int[] out = new int[roots];
      int at = 0;
      for (int i = 0; i < nodes.length; i++) {
        if (nodes[i].parent < 0) {
          out[at++] = i;
        }
      }
      return out;
    }
    FlixelJsonValue sceneValue = object(root.get("scenes").get(scene), "scene " + scene);
    FlixelJsonValue list = sceneValue.get("nodes");
    int n = list != null ? list.getSize() : 0;
    int[] out = new int[n];
    for (int i = 0; i < n; i++) {
      out[i] = indexValue(list.get(i), nodes.length, "scene " + scene + " nodes");
      if (nodes[out[i]].parent >= 0) {
        throw fail("scene " + scene + " lists node " + out[i] + ", which is not a root node.");
      }
    }
    return out;
  }

  private FlixelGltf.Buffer buffer(int i) {
    FlixelGltf.Buffer cached = buffers[i];
    if (cached != null) {
      return cached;
    }
    String what = "buffer " + i;
    FlixelJsonValue buffer = object(root.get("buffers").get(i), what);
    long byteLength = (long) buffer.getFloat("byteLength", -1f);
    if (!buffer.has("byteLength") || byteLength < 0) {
      throw fail(what + " has no valid byteLength.");
    }
    String uri = buffer.getString("uri", null);
    FlixelGltf.Buffer result;
    if (uri == null) {
      if (binChunk == null || i != 0) {
        throw fail(what + " has no 'uri' and there is no GLB binary chunk for it.");
      }
      result = new FlixelGltf.Buffer(binChunk, binOffset, binLength);
    } else if (uri.startsWith("data:")) {
      byte[] bytes = decodeDataUri(uri, what);
      result = new FlixelGltf.Buffer(bytes, 0, bytes.length);
    } else {
      String file = externalPath(uri, what);
      FlixelFile handle = resolver.resolve(file);
      byte[] bytes = handle.exists() ? handle.readBytes() : null;
      if (bytes == null || bytes.length == 0 && byteLength > 0) {
        throw fail(what + " points to '" + file + "', which could not be read.");
      }
      result = new FlixelGltf.Buffer(bytes, 0, bytes.length);
    }
    if (result.length < byteLength) {
      throw fail(what + " should have " + byteLength + " bytes, but it only has " + result.length + ".");
    }
    buffers[i] = result;
    return result;
  }

  // Returns the bytes of a buffer view as a slice of its buffer (the stride is not applied here).
  private FlixelGltf.Buffer bufferView(int i) {
    String what = "bufferView " + i;
    FlixelJsonValue view = object(root.get("bufferViews").get(i), what);
    int bufferIndex = index(view, "buffer", buffers.length, what);
    if (bufferIndex < 0) {
      throw fail(what + " has no 'buffer'.");
    }
    long offset = (long) view.getFloat("byteOffset", 0f);
    long length = (long) view.getFloat("byteLength", -1f);
    if (length < 0 || offset < 0) {
      throw fail(what + " has no valid byteLength or byteOffset.");
    }
    FlixelGltf.Buffer buffer = buffer(bufferIndex);
    if (offset + length > buffer.length) {
      throw fail(what + " goes past the end of buffer " + bufferIndex + ".");
    }
    return new FlixelGltf.Buffer(buffer.data, buffer.offset + (int) offset, (int) length);
  }

  private FlixelGltf.Accessor accessor(int i) {
    FlixelGltf.Accessor cached = accessors[i];
    if (cached != null) {
      return cached;
    }
    String what = "accessor " + i;
    FlixelJsonValue accessor = object(root.get("accessors").get(i), what);
    if (accessor.has("sparse")) {
      throw fail(what + " uses sparse storage, which is not supported yet.");
    }
    int type = accessor.getInt("componentType", -1);
    int size = componentSize(type);
    if (size == 0) {
      throw fail(what + " has an unknown componentType " + type + ".");
    }
    int components = switch (accessor.getString("type", "")) {
      case "SCALAR" -> 1;
      case "VEC2" -> 2;
      case "VEC3" -> 3;
      case "VEC4", "MAT2" -> 4;
      case "MAT3" -> 9;
      case "MAT4" -> 16;
      default -> throw fail(what + " has an unknown type '" + accessor.getString("type", "") + "'.");
    };
    int count = accessor.getInt("count", -1);
    if (count < 0) {
      throw fail(what + " has no valid count.");
    }
    boolean normalized = accessor.getBool("normalized", false);
    if (normalized && (type == COMPONENT_FLOAT || type == COMPONENT_UNSIGNED_INT)) {
      throw fail(what + " is normalized, but its components are not 8-bit or 16-bit integers.");
    }
    int elementSize = size * components;
    int view = index(accessor, "bufferView", count("bufferViews"), what);
    FlixelGltf.Accessor result;
    if (view < 0) {
      // An accessor without a buffer view holds only zeros.
      result = new FlixelGltf.Accessor(new byte[elementSize], 0, 0, type, components, normalized, count);
    } else {
      FlixelGltf.Buffer bytes = bufferView(view);
      FlixelJsonValue viewValue = root.get("bufferViews").get(view);
      int stride = viewValue.getInt("byteStride", 0);
      if (stride != 0 && (stride < 4 || stride > 252 || stride % 4 != 0)) {
        throw fail("bufferView " + view + " has an invalid byteStride " + stride + ".");
      }
      if (stride == 0) {
        stride = elementSize;
      }
      long offset = (long) accessor.getFloat("byteOffset", 0f);
      long end = count == 0 ? offset : offset + (long) stride * (count - 1) + elementSize;
      if (offset < 0 || end > bytes.length) {
        throw fail(what + " reads past the end of bufferView " + view + ".");
      }
      result = new FlixelGltf.Accessor(bytes.data, bytes.offset + (int) offset, stride, type, components, normalized,
          count);
    }
    accessors[i] = result;
    return result;
  }

  private void expect(FlixelGltf.Accessor accessor, int components, String what) {
    if (accessor.components != components) {
      throw fail(what + " should have " + components + " components, but it has " + accessor.components + ".");
    }
  }

  private void sameCount(FlixelGltf.Accessor accessor, int count, String what) {
    if (accessor.count != count) {
      throw fail(what + " has " + accessor.count + " values, but POSITION has " + count + ".");
    }
  }

  // Copies an accessor's values into the interleaved vertex array, starting at the given float of each vertex.
  private static void read(FlixelGltf.Accessor accessor, float[] vertices, int first) {
    readInto(accessor, vertices, first, FlixelMesh.FLOATS_PER_VERTEX);
  }

  // Copies an accessor into an array with the given number of floats per element, at the start of each element.
  private static void readInto(FlixelGltf.Accessor accessor, float[] out, int stride) {
    readInto(accessor, out, 0, stride);
  }

  private static void readInto(FlixelGltf.Accessor accessor, float[] vertices, int first, int stride) {
    int size = componentSize(accessor.type);
    for (int v = 0; v < accessor.count; v++) {
      int at = accessor.offset + v * accessor.stride;
      for (int c = 0; c < accessor.components; c++) {
        vertices[v * stride + first + c] = component(accessor.data, at + c * size, accessor.type,
            accessor.normalized);
      }
    }
  }

  private int[] readIndices(FlixelGltf.Accessor accessor, int vertexCount, String what) {
    if (accessor.components != 1 || accessor.normalized || (accessor.type != COMPONENT_UNSIGNED_BYTE
        && accessor.type != COMPONENT_UNSIGNED_SHORT && accessor.type != COMPONENT_UNSIGNED_INT)) {
      throw fail(what + " has indices that are not unsigned 8, 16 or 32-bit integers.");
    }
    int[] out = new int[accessor.count];
    for (int i = 0; i < accessor.count; i++) {
      int at = accessor.offset + i * accessor.stride;
      long value = switch (accessor.type) {
        case COMPONENT_UNSIGNED_BYTE -> accessor.data[at] & 0xFF;
        case COMPONENT_UNSIGNED_SHORT -> readShort(accessor.data, at) & 0xFFFF;
        default -> readInt(accessor.data, at) & 0xFFFFFFFFL;
      };
      if (value >= vertexCount) {
        throw fail(what + " has the index " + value + ", but there are only " + vertexCount + " vertices.");
      }
      out[i] = (int) value;
    }
    return out;
  }

  static float component(byte[] data, int at, int type, boolean normalized) {
    return switch (type) {
      case COMPONENT_BYTE -> normalized ? Math.max(data[at] / 127f, -1f) : data[at];
      case COMPONENT_UNSIGNED_BYTE -> normalized ? (data[at] & 0xFF) / 255f : data[at] & 0xFF;
      case COMPONENT_SHORT -> normalized ? Math.max(readShort(data, at) / 32767f, -1f) : readShort(data, at);
      case COMPONENT_UNSIGNED_SHORT -> normalized ? (readShort(data, at) & 0xFFFF) / 65535f
          : readShort(data, at) & 0xFFFF;
      case COMPONENT_UNSIGNED_INT -> readInt(data, at) & 0xFFFFFFFFL;
      default -> Float.intBitsToFloat(readInt(data, at));
    };
  }

  static int componentSize(int type) {
    return switch (type) {
      case COMPONENT_BYTE, COMPONENT_UNSIGNED_BYTE -> 1;
      case COMPONENT_SHORT, COMPONENT_UNSIGNED_SHORT -> 2;
      case COMPONENT_UNSIGNED_INT, COMPONENT_FLOAT -> 4;
      default -> 0;
    };
  }

  private byte[] decodeDataUri(String uri, String what) {
    int comma = uri.indexOf(',');
    if (comma < 0 || !uri.substring(0, comma).endsWith(";base64")) {
      throw fail(what + " has a data URI that is not base64.");
    }
    byte[] bytes = decodeBase64(uri, comma + 1);
    if (bytes == null) {
      throw fail(what + " has a data URI with invalid base64.");
    }
    return bytes;
  }

  private String externalPath(String uri, String what) {
    int colon = uri.indexOf(':');
    int slash = uri.indexOf('/');
    if (colon > 0 && (slash < 0 || colon < slash)) {
      throw fail(what + " points to '" + uri + "', but only files next to the model and data URIs are supported.");
    }
    return resolvePath(folder, decodePercent(uri));
  }

  private int count(String name) {
    FlixelJsonValue list = root.get(name);
    if (list == null) {
      return 0;
    }
    if (!list.isArray()) {
      throw fail("'" + name + "' must be an array.");
    }
    return list.getSize();
  }

  private FlixelJsonValue object(@Nullable FlixelJsonValue value, String what) {
    if (value == null || !value.isObject()) {
      throw fail(what + " is not a JSON object.");
    }
    return value;
  }

  // Reads an optional index property: -1 when it is missing, and a clear error when it is out of range.
  private int index(FlixelJsonValue parent, String name, int count, String what) {
    FlixelJsonValue value = parent.get(name);
    if (value == null || value.isNull()) {
      return -1;
    }
    return indexValue(value, count, what + " " + name);
  }

  private int indexValue(@Nullable FlixelJsonValue value, int count, String what) {
    double number = value != null && value.getKind() == FlixelJsonValue.Kind.NUMBER ? value.asDouble() : -1.0;
    if (number < 0.0 || number >= count || number != Math.floor(number)) {
      throw fail(
          what + " points to " + (value != null ? value.asString() : "nothing") + ", which does not exist (there "
              + (count == 1 ? "is 1" : "are " + count) + ").");
    }
    return (int) number;
  }

  // Reads an optional array of numbers into out, which holds the defaults. The array must have out.length numbers.
  private void floats(FlixelJsonValue parent, String name, float[] out, String what) {
    FlixelJsonValue array = parent.get(name);
    if (array == null) {
      return;
    }
    if (!array.isArray() || array.getSize() != out.length) {
      throw fail(what + " " + name + " must be an array of " + out.length + " numbers.");
    }
    for (int i = 0; i < out.length; i++) {
      out[i] = array.get(i).asFloat();
    }
  }

  private FlixelGltfException fail(String message) {
    return new FlixelGltfException("Could not load the glTF file '" + path + "': " + message);
  }

  private void warn(String message) {
    Flixel.warn("glTF file '{}': {}", path, message);
  }

  private static int hex(char c) {
    if (c >= '0' && c <= '9') {
      return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
      return c - 'a' + 10;
    }
    if (c >= 'A' && c <= 'F') {
      return c - 'A' + 10;
    }
    return -1;
  }

  private static int base64(char c) {
    if (c >= 'A' && c <= 'Z') {
      return c - 'A';
    }
    if (c >= 'a' && c <= 'z') {
      return c - 'a' + 26;
    }
    if (c >= '0' && c <= '9') {
      return c - '0' + 52;
    }
    if (c == '+' || c == '-') {
      return 62;
    }
    if (c == '/' || c == '_') {
      return 63;
    }
    return -1;
  }

  private static int readInt(byte[] data, int at) {
    return (data[at] & 0xFF) | (data[at + 1] & 0xFF) << 8 | (data[at + 2] & 0xFF) << 16 | (data[at + 3] & 0xFF) << 24;
  }

  private static short readShort(byte[] data, int at) {
    return (short) ((data[at] & 0xFF) | (data[at + 1] & 0xFF) << 8);
  }

  /** The bytes of a buffer, or of a slice of one. */
  record Buffer(byte[] data, int offset, int length) {
  }

  /** Where an accessor's values live and how to read them. */
  record Accessor(byte[] data, int offset, int stride, int type, int components, boolean normalized, int count) {
  }

  /**
   * A glTF mesh: a name, the range of its primitives in {@link FlixelGltf#primitives}, and the default weight of each of
   * its morph targets (every primitive has the same number of them).
   */
  record Mesh(@Nullable String name, int first, int count, float[] weights) {

    /** Returns the number of morph targets of each primitive. */
    int targets() {
      return weights.length;
    }
  }

  /**
   * One primitive, already in the extension's vertex layout, with its tangents or null, its material or -1, its four
   * joints and weights per vertex or null, and its morph targets or null.
   */
  record Primitive(float[] vertices, int[] indices, float @Nullable [] tangents, int material,
      short @Nullable [] joints, float @Nullable [] weights, @Nullable FlixelMorphTargets targets) {

    /** Creates a primitive that is neither skinned nor morphed. */
    Primitive(float[] vertices, int[] indices, float @Nullable [] tangents, int material) {
      this(vertices, indices, tangents, material, null, null, null);
    }
  }

  /**
   * A skin: its name, the nodes that are its joints, one inverse bind matrix per joint (16 floats each, column by
   * column), and the node at the root of its skeleton or -1.
   */
  record Skin(@Nullable String name, int[] joints, float[] inverseBinds, int skeleton) {
  }

  /**
   * A material as the file describes it. Colors are still in linear light. The texture indices follow
   * {@link FlixelMaterial.TextureSlot} (-1 for none), and texCoord and uvTransform are those of the first texture.
   */
  record Material(
      @Nullable String name,
      float[] color,
      int[] textures,
      int texCoord,
      float @Nullable [] uvTransform,
      float metallic,
      float roughness,
      float[] emissive,
      float emissiveStrength,
      float normalScale,
      float occlusionStrength,
      AlphaMode alphaMode,
      float alphaCutoff,
      boolean doubleSided,
      boolean unlit) {

    /** Returns the base color texture index, or -1. */
    int texture() {
      return textures[0];
    }

    /** Returns whether the material has any texture. */
    boolean hasTextures() {
      for (int texture : textures) {
        if (texture >= 0) {
          return true;
        }
      }
      return false;
    }
  }

  /** One texture of a material: its slot name, texture index, texture coordinate set, transform, and scale or strength. */
  record TextureInfo(String name, int index, int texCoord, float @Nullable [] uvTransform, float value) {
  }

  /** A texture: which image it shows and how it is sampled. */
  record Texture(int image, TextureFilter filter, TextureWrap wrapU, TextureWrap wrapV) {
  }

  /** An image, either decoded from the file itself or the path of an image file next to it. */
  record Image(@Nullable String name, @Nullable FlixelImage decoded, @Nullable String path) {
  }

  /**
   * A node: its name, mesh, parent, skin, transform as translation, rotation (x, y, z, w) and scale, and the morph
   * target weights that replace its mesh's default ones, or null.
   */
  record Node(@Nullable String name, int mesh, int parent, int skin, float[] trs, float @Nullable [] weights) {
  }

  /** The meshes and primitives, read together. */
  private record MeshList(FlixelGltf.Mesh[] meshes, FlixelGltf.Primitive[] primitives) {
  }
}
