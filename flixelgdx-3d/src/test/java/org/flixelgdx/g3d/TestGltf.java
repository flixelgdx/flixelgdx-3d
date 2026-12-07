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
import org.flixelgdx.asset.FlixelBaseAssetManager;
import org.flixelgdx.collections.FlixelList;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.graphics.FlixelDisplayMode;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.graphics.FlixelImage;
import org.flixelgdx.graphics.FlixelNoopGraphicsManager;
import org.flixelgdx.logging.FlixelDefaultLogger;
import org.flixelgdx.logging.FlixelLogMode;
import org.flixelgdx.logging.FlixelLogger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import javax.imageio.ImageIO;

/** Builds small glTF files for the tests, and the files, image decoder and asset manager to load them with. */
final class TestGltf {

  /** Four vertices of a unit quad facing +z, as positions. */
  static final float[] QUAD_POSITIONS = { -1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f };

  private TestGltf() {}

  static byte[] floats(float... values) {
    ByteBuffer buffer = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
    for (float value : values) {
      buffer.putFloat(value);
    }
    return buffer.array();
  }

  static byte[] shorts(int... values) {
    ByteBuffer buffer = ByteBuffer.allocate(values.length * 2).order(ByteOrder.LITTLE_ENDIAN);
    for (int value : values) {
      buffer.putShort((short) value);
    }
    return buffer.array();
  }

  static byte[] ints(int... values) {
    ByteBuffer buffer = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
    for (int value : values) {
      buffer.putInt(value);
    }
    return buffer.array();
  }

  static byte[] bytes(int... values) {
    byte[] out = new byte[values.length];
    for (int i = 0; i < values.length; i++) {
      out[i] = (byte) values[i];
    }
    return out;
  }

  static byte[] concat(byte[]... parts) {
    int length = 0;
    for (byte[] part : parts) {
      length += part.length;
    }
    byte[] out = new byte[length];
    int at = 0;
    for (byte[] part : parts) {
      System.arraycopy(part, 0, out, at, part.length);
      at += part.length;
    }
    return out;
  }

  static String base64(byte[] data) {
    return "data:application/octet-stream;base64," + Base64.getEncoder().encodeToString(data);
  }

  static byte[] utf8(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /** Wraps JSON text and an optional binary chunk into a GLB container, padding both chunks to 4 bytes. */
  static byte[] glb(String json, byte @Nullable [] bin) {
    byte[] jsonBytes = pad(utf8(json), (byte) ' ');
    byte[] binBytes = bin != null ? pad(bin, (byte) 0) : new byte[0];
    int length = 12 + 8 + jsonBytes.length + (bin != null ? 8 + binBytes.length : 0);
    ByteBuffer out = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
    out.putInt(0x46546C67).putInt(2).putInt(length);
    out.putInt(jsonBytes.length).putInt(0x4E4F534A).put(jsonBytes);
    if (bin != null) {
      out.putInt(binBytes.length).putInt(0x004E4942).put(binBytes);
    }
    return out.array();
  }

  static byte[] pad(byte[] data, byte filler) {
    byte[] out = new byte[(data.length + 3) / 4 * 4];
    System.arraycopy(data, 0, out, 0, data.length);
    for (int i = data.length; i < out.length; i++) {
      out[i] = filler;
    }
    return out;
  }

  /**
   * Builds the JSON of a file with one mesh of one primitive, with all of its data in buffer 0.
   *
   * @param bufferUri The uri of buffer 0, or null for the GLB binary chunk.
   * @param bufferLength The length of buffer 0.
   * @param bufferViews The bufferViews array content.
   * @param accessors The accessors array content.
   * @param primitive The primitive object.
   * @param extra Extra top-level members, starting with a comma, or an empty string.
   * @return The JSON text.
   */
  static String json(@Nullable String bufferUri, int bufferLength, String bufferViews, String accessors,
      String primitive, String extra) {
    return """
        {"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"mesh":0,"name":"root"}],
         "meshes":[{"name":"shape","primitives":[%s]}],
         "buffers":[{%s"byteLength":%d}],"bufferViews":[%s],"accessors":[%s]%s}
        """.formatted(primitive, bufferUri != null ? "\"uri\":\"" + bufferUri + "\"," : "", bufferLength, bufferViews,
        accessors, extra);
  }

  /** A file with one triangle (positions only, no indices) in a base64 buffer. */
  static String triangle() {
    byte[] data = floats(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    return json(base64(data), data.length, "{\"buffer\":0,\"byteLength\":36}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"}",
        "{\"attributes\":{\"POSITION\":0}}", "");
  }

  /**
   * A file whose scene has a body node (moved by 1 on x, scaled by 2) holding a door node (moved by 1 on y) that
   * shows the triangle, and a third root node outside the scene that shows it too.
   */
  static String hierarchy() {
    return triangle().replace("\"nodes\":[{\"mesh\":0,\"name\":\"root\"}]",
        "\"nodes\":[{\"name\":\"body\",\"children\":[1],\"translation\":[1,0,0],\"scale\":[2,2,2]},"
            + "{\"name\":\"door\",\"mesh\":0,\"translation\":[0,1,0]},{\"name\":\"spare\",\"mesh\":0}]");
  }

  static FlixelGltf parse(String path, byte[] data) {
    return FlixelGltf.parse(path, data, p -> missing(p));
  }

  static FlixelGltf parse(String json) {
    return parse("models/test.gltf", utf8(json));
  }

  /** A file that does not exist. */
  static FlixelFile missing(String path) {
    return file(path, null);
  }

  /** An in-memory file. */
  static FlixelFile file(@NotNull String path, byte @Nullable [] data) {
    return new FlixelFile() {
      @Override
      public String getPath() {
        return path;
      }

      @Override
      public boolean exists() {
        return data != null;
      }

      @Override
      public byte[] readBytes() {
        return data != null ? data : new byte[0];
      }
    };
  }

  /** A file in a folder on disk, under the given asset path. */
  static FlixelFile file(@NotNull Path folder, @NotNull String path) {
    Path real = folder.resolve(path);
    return new FlixelFile() {
      @Override
      public String getPath() {
        return path;
      }

      @Override
      public boolean exists() {
        return Files.isRegularFile(real);
      }

      @Override
      public byte[] readBytes() {
        try {
          return Files.readAllBytes(real);
        } catch (IOException e) {
          return new byte[0];
        }
      }
    };
  }

  static void write(Path folder, String path, byte[] data) {
    try {
      Path real = folder.resolve(path);
      Files.createDirectories(real.getParent());
      Files.write(real, data);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** A real asset manager that reads asset paths from a folder on disk. */
  static FlixelBaseAssetManager assets(Path folder) {
    FlixelBaseAssetManager assets = new FlixelBaseAssetManager();
    assets.setFileResolver(path -> file(folder, path));
    return assets;
  }

  /** Encodes a solid-color PNG. */
  static byte[] png(int width, int height, int argb) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        image.setRGB(x, y, argb);
      }
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try {
      ImageIO.write(image, "png", out);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toByteArray();
  }

  /** Decodes PNG and JPEG with the JDK, the way a platform decoder would. */
  static @Nullable FlixelImage decode(ByteBuffer encoded) {
    byte[] bytes = new byte[encoded.remaining()];
    encoded.duplicate().get(bytes);
    BufferedImage image;
    try {
      image = ImageIO.read(new ByteArrayInputStream(bytes));
    } catch (IOException e) {
      return null;
    }
    if (image == null) {
      return null;
    }
    int width = image.getWidth();
    int height = image.getHeight();
    ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder());
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int argb = image.getRGB(x, y);
        pixels.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
      }
    }
    pixels.flip();
    return new FlixelImage(width, height, pixels);
  }

  /** A graphics manager that decodes images with the JDK and hands out size-only textures. */
  static FlixelGraphicsManager decodingGraphics() {
    return new FlixelGraphicsManager() {
      @Override
      public FlixelList<FlixelDisplayMode> getDisplayModes() {
        return FlixelNoopGraphicsManager.INSTANCE.getDisplayModes();
      }

      @Override
      public FlixelImage decodeImage(@NotNull ByteBuffer encoded) {
        return decode(encoded);
      }
    };
  }

  /** Replaces the logger with one that prints nothing and returns the old one. */
  static FlixelLogger quiet() {
    FlixelLogger saved = Flixel.log;
    FlixelDefaultLogger logger = new FlixelDefaultLogger(FlixelLogMode.SIMPLE);
    logger.setConsoleSink(null);
    Flixel.log = logger;
    return saved;
  }

  /**
   * A skinned strip two meters tall made of two quads, bent by two joints: the bottom row follows the upper joint (at
   * the origin), the middle row both, and the top row the lower joint (one meter up). The body node shows it and the
   * root holds the body and the joints. The clip Bend turns the lower joint a quarter around +z in one second.
   *
   * @param tangents Whether the strip carries a TANGENT attribute.
   * @param material The material object of the strip, or an empty string for none.
   * @return The JSON text.
   */
  static String skinnedStrip(boolean tangents, String material) {
    Data data = new Data();
    int positions = data.floats("VEC3", -0.5f, 0f, 0f, 0.5f, 0f, 0f, -0.5f, 1f, 0f, 0.5f, 1f, 0f, -0.5f, 2f, 0f, 0.5f,
        2f, 0f);
    int normals = data.floats("VEC3", 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f);
    int uvs = data.floats("VEC2", 0f, 1f, 1f, 1f, 0f, 0.5f, 1f, 0.5f, 0f, 0f, 1f, 0f);
    int tangentAccessor = data.floats("VEC4", 1f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 1f, 0f,
        0f, 1f, 1f, 0f, 0f, 1f);
    int joints = data.add(bytes(0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0), 5121, 6,
        "VEC4", false);
    int weights = data.floats("VEC4", 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0.5f, 0.5f, 0f, 0f, 0.5f, 0.5f, 0f, 0f, 1f, 0f,
        0f, 0f, 1f, 0f, 0f, 0f);
    int indices = data.add(shorts(0, 1, 3, 0, 3, 2, 2, 3, 5, 2, 5, 4), 5123, 12, "SCALAR", false);
    int inverseBinds = data.floats("MAT4", 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f,
        1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, -1f, 0f, 1f);
    int times = data.floats("SCALAR", 0f, 1f);
    float s = (float) Math.sin(Math.PI / 4);
    int turns = data.floats("VEC4", 0f, 0f, 0f, 1f, 0f, 0f, s, s);
    String mesh = "{\"primitives\":[{\"attributes\":{\"POSITION\":" + positions + ",\"NORMAL\":" + normals
        + ",\"TEXCOORD_0\":" + uvs + (tangents ? ",\"TANGENT\":" + tangentAccessor : "") + ",\"JOINTS_0\":"
        + joints + ",\"WEIGHTS_0\":" + weights + "},\"indices\":" + indices
        + (material.isEmpty() ? "" : ",\"material\":0") + "}]}";
    return data.json("{\"name\":\"root\",\"children\":[1,2]},{\"name\":\"body\",\"mesh\":0,\"skin\":0},"
        + "{\"name\":\"upper\",\"children\":[3]},{\"name\":\"lower\",\"translation\":[0,1,0]}", mesh,
        ",\"skins\":[{\"joints\":[2,3],\"inverseBindMatrices\":" + inverseBinds + "}]"
            + (material.isEmpty() ? "" : ",\"materials\":[" + material + "]")
            + ",\"animations\":[{\"name\":\"Bend\",\"samplers\":[{\"input\":" + times + ",\"output\":" + turns
            + "}],\"channels\":[{\"sampler\":0,\"target\":{\"node\":3,\"path\":\"rotation\"}}]}]");
  }

  /**
   * Collects the binary data of a test file: every part becomes its own buffer view and accessor, in the order it is
   * added, and the whole buffer is written as a base64 URI.
   */
  static final class Data {

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final StringBuilder views = new StringBuilder();
    private final StringBuilder accessors = new StringBuilder();
    private int count;

    /** Adds float values as an accessor and returns its index. */
    int floats(String type, float... values) {
      return add(TestGltf.floats(values), 5126, values.length / components(type), type, false);
    }

    /** Adds raw component data as an accessor and returns its index. */
    int add(byte[] data, int componentType, int elements, String type, boolean normalized) {
      int offset = bytes.size();
      bytes.writeBytes(pad(data, (byte) 0));
      if (count > 0) {
        views.append(',');
        accessors.append(',');
      }
      views.append("{\"buffer\":0,\"byteOffset\":").append(offset).append(",\"byteLength\":").append(data.length)
          .append('}');
      accessors.append("{\"bufferView\":").append(count).append(",\"componentType\":").append(componentType)
          .append(",\"count\":").append(elements).append(",\"type\":\"").append(type).append('"')
          .append(normalized ? ",\"normalized\":true" : "").append('}');
      return count++;
    }

    /**
     * Builds the whole file.
     *
     * @param nodes The content of the nodes array; the scene shows node 0.
     * @param meshes The content of the meshes array.
     * @param extra Extra top-level members, starting with a comma, or an empty string.
     * @return The JSON text.
     */
    String json(String nodes, String meshes, String extra) {
      byte[] data = bytes.toByteArray();
      return """
          {"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[%s],"meshes":[%s],
           "buffers":[{"uri":"%s","byteLength":%d}],"bufferViews":[%s],"accessors":[%s]%s}
          """.formatted(nodes, meshes, base64(data), data.length, views, accessors, extra);
    }

    private static int components(String type) {
      return switch (type) {
        case "SCALAR" -> 1;
        case "VEC2" -> 2;
        case "VEC3" -> 3;
        case "VEC4" -> 4;
        default -> 16;
      };
    }
  }
}
