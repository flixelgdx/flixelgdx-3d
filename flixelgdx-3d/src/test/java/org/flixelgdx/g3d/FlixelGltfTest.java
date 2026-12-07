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
import org.flixelgdx.g3d.FlixelMaterial.AlphaMode;
import org.flixelgdx.g3d.FlixelMaterial.TextureFilter;
import org.flixelgdx.g3d.FlixelMaterial.TextureWrap;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.flixelgdx.g3d.TestGltf.base64;
import static org.flixelgdx.g3d.TestGltf.bytes;
import static org.flixelgdx.g3d.TestGltf.concat;
import static org.flixelgdx.g3d.TestGltf.floats;
import static org.flixelgdx.g3d.TestGltf.ints;
import static org.flixelgdx.g3d.TestGltf.json;
import static org.flixelgdx.g3d.TestGltf.shorts;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelGltfTest {

  private static final float EPSILON = 1e-5f;

  private FlixelLogger savedLog;

  @BeforeEach
  void silence() {
    savedLog = TestGltf.quiet();
  }

  @AfterEach
  void restore() {
    Flixel.log = savedLog;
  }

  private static void assertFails(String json, String reason) {
    assertFails(TestGltf.utf8(json), reason);
  }

  private static void assertFails(byte[] data, String reason) {
    FlixelGltfException e = assertThrows(FlixelGltfException.class, () -> TestGltf.parse("models/bad.gltf", data));
    assertTrue(e.getMessage().startsWith("Could not load the glTF file 'models/bad.gltf': "), e.getMessage());
    assertTrue(e.getMessage().contains(reason), e.getMessage());
  }

  // A primitive with positions (VEC3 floats) at offset 0 and optional extra accessors after it.
  private static String quad(String indexAccessor, int indexType, int indexCount, byte[] indexData) {
    byte[] positions = floats(TestGltf.QUAD_POSITIONS);
    byte[] data = concat(positions, indexData);
    return json(base64(data), data.length,
        "{\"buffer\":0,\"byteLength\":48},{\"buffer\":0,\"byteOffset\":48,\"byteLength\":" + indexData.length + "}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":4,\"type\":\"VEC3\"},"
            + "{\"bufferView\":1,\"componentType\":" + indexType + ",\"count\":" + indexCount
            + ",\"type\":\"SCALAR\"}",
        "{\"attributes\":{\"POSITION\":0}" + indexAccessor + "}", "");
  }

  @Test
  void aTriangleWithoutNormalsOrIndicesGetsFlatNormalsAndGeneratedIndices() {
    FlixelGltf gltf = TestGltf.parse(TestGltf.triangle());
    assertEquals(1, gltf.meshes.length);
    assertEquals("shape", gltf.meshes[0].name());
    FlixelGltf.Primitive primitive = gltf.primitives[0];
    assertArrayEquals(new int[] { 0, 1, 2 }, primitive.indices());
    float[] v = primitive.vertices();
    assertEquals(24, v.length);
    assertArrayEquals(new float[] { 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f }, slice(v, 8, 8));
    assertEquals(-1, primitive.material());
    assertArrayEquals(new int[] { 0 }, gltf.roots);
    assertEquals("root", gltf.nodes[0].name());
  }

  @Test
  void flatNormalsGiveEveryTriangleItsOwnVertices() {
    byte[] indices = shorts(0, 1, 2, 0, 2, 3);
    FlixelGltf gltf = TestGltf.parse(quad(",\"indices\":1", 5123, 6, indices));
    FlixelGltf.Primitive primitive = gltf.primitives[0];
    assertEquals(6 * 8, primitive.vertices().length, "two triangles, three vertices each");
    assertArrayEquals(new int[] { 0, 1, 2, 3, 4, 5 }, primitive.indices());
    for (int i = 0; i < 6; i++) {
      assertEquals(1f, primitive.vertices()[i * 8 + 5], "every normal faces +z");
    }
    assertEquals(-1f, primitive.vertices()[3 * 8], "the second triangle starts at the first corner again");
  }

  @Test
  void eightSixteenAndThirtyTwoBitIndicesReadTheSame() {
    int[] expected = { 0, 1, 2, 0, 2, 3 };
    int[][] results = {
        TestGltf.parse(quad(",\"indices\":1", 5121, 6, bytes(0, 1, 2, 0, 2, 3))).primitives[0].indices(),
        TestGltf.parse(quad(",\"indices\":1", 5123, 6, shorts(0, 1, 2, 0, 2, 3))).primitives[0].indices(),
        TestGltf.parse(quad(",\"indices\":1", 5125, 6, ints(0, 1, 2, 0, 2, 3))).primitives[0].indices(),
    };
    for (int[] result : results) {
      assertEquals(expected.length, result.length);
    }
    assertArrayEquals(TestGltf.parse(quad(",\"indices\":1", 5125, 6, ints(0, 1, 2, 0, 2, 3))).primitives[0]
        .vertices(),
        TestGltf.parse(quad(",\"indices\":1", 5121, 6, bytes(0, 1, 2, 0, 2, 3))).primitives[0]
            .vertices());
  }

  @Test
  void anIndexedBoxKeepsItsVerticesNormalsAndTextureCoordinates() {
    FlixelMesh box = FlixelMesh.box(1f);
    float[] source = box.getVertices();
    int count = box.getVertexCount();
    float[] positions = new float[count * 3];
    float[] normals = new float[count * 3];
    float[] uvs = new float[count * 2];
    for (int i = 0; i < count; i++) {
      System.arraycopy(source, i * 8, positions, i * 3, 3);
      System.arraycopy(source, i * 8 + 3, normals, i * 3, 3);
      System.arraycopy(source, i * 8 + 6, uvs, i * 2, 2);
    }
    int[] boxIndices = box.getIndices();
    byte[] data = concat(floats(positions), floats(normals), floats(uvs), shorts(boxIndices));
    int p = positions.length * 4;
    int n = normals.length * 4;
    int u = uvs.length * 4;
    String json = json(base64(data), data.length,
        "{\"buffer\":0,\"byteLength\":" + p + "},{\"buffer\":0,\"byteOffset\":" + p + ",\"byteLength\":" + n + "},"
            + "{\"buffer\":0,\"byteOffset\":" + (p + n) + ",\"byteLength\":" + u + "},"
            + "{\"buffer\":0,\"byteOffset\":" + (p + n + u) + ",\"byteLength\":" + boxIndices.length * 2 + "}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":24,\"type\":\"VEC3\"},"
            + "{\"bufferView\":1,\"componentType\":5126,\"count\":24,\"type\":\"VEC3\"},"
            + "{\"bufferView\":2,\"componentType\":5126,\"count\":24,\"type\":\"VEC2\"},"
            + "{\"bufferView\":3,\"componentType\":5123,\"count\":36,\"type\":\"SCALAR\"}",
        "{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2},\"indices\":3}", "");
    FlixelGltf.Primitive primitive = TestGltf.parse(json).primitives[0];
    assertArrayEquals(source, primitive.vertices());
    assertArrayEquals(boxIndices, primitive.indices());
  }

  @Test
  void interleavedBufferViewsAreReadWithTheirStride() {
    // Each vertex: position (12 bytes), normal (12 bytes), uv (8 bytes) and 4 bytes of padding = 36 bytes.
    float[] interleaved = {
        0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 99f,
        1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 99f,
        0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f, 99f,
    };
    byte[] data = floats(interleaved);
    String json = json(base64(data), data.length, "{\"buffer\":0,\"byteLength\":108,\"byteStride\":36}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
            + "{\"bufferView\":0,\"byteOffset\":12,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
            + "{\"bufferView\":0,\"byteOffset\":24,\"componentType\":5126,\"count\":3,\"type\":\"VEC2\"}",
        "{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2}}", "");
    float[] v = TestGltf.parse(json).primitives[0].vertices();
    assertArrayEquals(new float[] { 1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f }, slice(v, 8, 8));
    assertArrayEquals(new float[] { 0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f }, slice(v, 16, 8));
  }

  @Test
  void normalizedIntegersAreScaledIntoTheUnitRange() {
    byte[] positions = shorts(0, 0, 0, 0, 32767, 0, 0, 0, 0, -32768, 0, 0);
    byte[] uvs = bytes(0, 0, 255, 0, 0, 255, 0, 0);
    byte[] data = concat(positions, uvs);
    String json = json(base64(data), data.length,
        "{\"buffer\":0,\"byteLength\":24,\"byteStride\":8},{\"buffer\":0,\"byteOffset\":24,\"byteLength\":6}",
        "{\"bufferView\":0,\"componentType\":5122,\"normalized\":true,\"count\":3,\"type\":\"VEC3\"},"
            + "{\"bufferView\":1,\"componentType\":5121,\"normalized\":true,\"count\":3,\"type\":\"VEC2\"}",
        "{\"attributes\":{\"POSITION\":0,\"TEXCOORD_0\":1}}",
        ",\"extensionsRequired\":[\"KHR_mesh_quantization\"]");
    float[] v = TestGltf.parse(json).primitives[0].vertices();
    assertEquals(0f, v[0]);
    assertEquals(1f, v[8], EPSILON);
    assertEquals(-1f, v[16 + 1], EPSILON, "-32768 is clamped to -1");
    assertEquals(1f, v[8 + 6], EPSILON);
    assertEquals(1f, v[16 + 7], EPSILON);
  }

  @Test
  void stripsAndFansBecomeTrianglesWithTheSameWinding() {
    byte[] positions = floats(-1f, -1f, 0f, 1f, -1f, 0f, -1f, 1f, 0f, 1f, 1f, 0f);
    String strip = json(base64(positions), 48, "{\"buffer\":0,\"byteLength\":48}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":4,\"type\":\"VEC3\"}",
        "{\"attributes\":{\"POSITION\":0},\"mode\":5}", "");
    // A strip over 0, 1, 2, 3 makes (0, 1, 2) and (1, 3, 2); without normals every corner gets its own vertex.
    FlixelGltf.Primitive stripped = TestGltf.parse(strip).primitives[0];
    assertEquals(6, stripped.indices().length);
    assertEquals(1f, stripped.vertices()[3 * 8], "the second triangle starts at vertex 1");
    assertEquals(1f, stripped.vertices()[5 * 8 + 5], "both triangles face +z");
    String fan = json(base64(floats(TestGltf.QUAD_POSITIONS)), 48, "{\"buffer\":0,\"byteLength\":48}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":4,\"type\":\"VEC3\"}",
        "{\"attributes\":{\"POSITION\":0},\"mode\":6}", "");
    FlixelGltf.Primitive fanned = TestGltf.parse(fan).primitives[0];
    assertEquals(6, fanned.indices().length);
    assertEquals(1f, fanned.vertices()[5], "the fan's first triangle faces +z");
    assertEquals(1f, fanned.vertices()[5 * 8 + 5]);
  }

  @Test
  void pointsLinesAndPrimitivesWithoutPositionsAreSkipped() {
    String points = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}",
        "\"attributes\":{\"POSITION\":0},\"mode\":0");
    assertEquals(0, TestGltf.parse(points).primitives[0].indices().length);
    String lines = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}",
        "\"attributes\":{\"POSITION\":0},\"mode\":1");
    assertEquals(0, TestGltf.parse(lines).primitives[0].indices().length);
    String empty = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}", "\"attributes\":{}");
    assertEquals(0, TestGltf.parse(empty).primitives[0].vertices().length);
  }

  @Test
  void aMissingTextureCoordinateSetLeavesTheCoordinatesAtZero() {
    String json = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}",
        "\"attributes\":{\"POSITION\":0},\"material\":0")
        .replace("\"accessors\"", "\"materials\":[{\"pbrMetallicRoughness\":{\"baseColorTexture\":{\"index\":0,"
            + "\"texCoord\":1}}}],\"textures\":[{}],\"accessors\"");
    FlixelGltf gltf = TestGltf.parse(json);
    assertEquals(1, gltf.materials[0].texCoord());
    assertEquals(-1, gltf.textures[0].image(), "a texture without a source shows no image");
    float[] v = gltf.primitives[0].vertices();
    for (int i = 0; i < 3; i++) {
      assertEquals(0f, v[i * 8 + 6]);
      assertEquals(0f, v[i * 8 + 7]);
    }
  }

  @Test
  void theTextureCoordinateSetAndTransformOfTheMaterialAreApplied() {
    byte[] data = concat(floats(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f), floats(0f, 0f, 1f, 0f, 0f, 1f),
        floats(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f));
    String json = json(base64(data), data.length,
        "{\"buffer\":0,\"byteLength\":36},{\"buffer\":0,\"byteOffset\":36,\"byteLength\":24},"
            + "{\"buffer\":0,\"byteOffset\":60,\"byteLength\":24}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
            + "{\"bufferView\":1,\"componentType\":5126,\"count\":3,\"type\":\"VEC2\"},"
            + "{\"bufferView\":2,\"componentType\":5126,\"count\":3,\"type\":\"VEC2\"}",
        "{\"attributes\":{\"POSITION\":0,\"TEXCOORD_0\":2,\"TEXCOORD_1\":1},\"material\":0}",
        ",\"materials\":[{\"pbrMetallicRoughness\":{\"baseColorTexture\":{\"index\":0,\"texCoord\":1,"
            + "\"extensions\":{\"KHR_texture_transform\":{\"offset\":[0.5,0.25],\"scale\":[2,4]}}}}}],"
            + "\"textures\":[{}],\"extensionsRequired\":[\"KHR_texture_transform\"]");
    float[] v = TestGltf.parse(json).primitives[0].vertices();
    assertEquals(0.5f, v[6], EPSILON, "u = 0 * 2 + 0.5");
    assertEquals(0.25f, v[7], EPSILON);
    assertEquals(2.5f, v[8 + 6], EPSILON, "TEXCOORD_1 was read, not TEXCOORD_0");
    assertEquals(4.25f, v[16 + 7], EPSILON);
  }

  @Test
  void aRotatedTextureTransformTurnsTheCoordinates() {
    String json = TestGltf.triangle().replace("\"accessors\"", "\"materials\":[{\"pbrMetallicRoughness\":{"
        + "\"baseColorTexture\":{\"index\":0,\"extensions\":{\"KHR_texture_transform\":{\"rotation\":1.5707964}}}}}],"
        + "\"textures\":[{}],\"accessors\"");
    float[] m = TestGltf.parse(json).materials[0].uvTransform();
    assertNotNull(m);
    // u' = cos * u - sin * v and v' = sin * u + cos * v, as the extension defines it.
    assertEquals(0f, m[0], EPSILON);
    assertEquals(1f, m[1], EPSILON);
    assertEquals(-1f, m[2], EPSILON);
  }

  @Test
  void materialsKeepEveryValueOfTheFile() {
    String json = TestGltf.triangle().replace("\"accessors\"", """
        "materials":[{"name":"paint","pbrMetallicRoughness":{"baseColorFactor":[0.5,0.2,0,0.75],
         "metallicFactor":0.25,"roughnessFactor":0.5,"baseColorTexture":{"index":0}},
         "emissiveFactor":[1,0,0],"alphaMode":"MASK","alphaCutoff":0.3,"doubleSided":true},
         {"alphaMode":"BLEND","extensions":{"KHR_materials_unlit":{}}}],
        "textures":[{"sampler":0}],
        "samplers":[{"magFilter":9728,"wrapS":33071,"wrapT":33648}],
        "accessors\"""");
    FlixelGltf gltf = TestGltf.parse(json);
    FlixelGltf.Material paint = gltf.materials[0];
    assertEquals("paint", paint.name());
    assertArrayEquals(new float[] { 0.5f, 0.2f, 0f, 0.75f }, paint.color());
    assertEquals(0.25f, paint.metallic());
    assertEquals(0.5f, paint.roughness());
    assertArrayEquals(new float[] { 1f, 0f, 0f }, paint.emissive());
    assertEquals(AlphaMode.MASK, paint.alphaMode());
    assertEquals(0.3f, paint.alphaCutoff());
    assertTrue(paint.doubleSided());
    assertEquals(0, paint.texture());
    FlixelGltf.Material plain = gltf.materials[1];
    assertEquals(AlphaMode.BLEND, plain.alphaMode());
    assertTrue(plain.unlit());
    assertEquals(1f, plain.metallic(), "glTF's default metallic factor is 1");
    assertEquals(0.5f, plain.alphaCutoff());
    FlixelGltf.Texture texture = gltf.textures[0];
    assertEquals(TextureFilter.NEAREST, texture.filter());
    assertEquals(TextureWrap.CLAMP, texture.wrapU());
    assertEquals(TextureWrap.MIRROR, texture.wrapV());
  }

  @Test
  void everyTextureSlotAndItsScaleStrengthAndExtensionsAreRead() {
    String json = TestGltf.triangle().replace("\"accessors\"", """
        "materials":[{"pbrMetallicRoughness":{"baseColorTexture":{"index":0},
          "metallicRoughnessTexture":{"index":1}},
         "normalTexture":{"index":2,"scale":0.5},"occlusionTexture":{"index":3,"strength":0.25},
         "emissiveTexture":{"index":4},"emissiveFactor":[1,1,1],
         "extensions":{"KHR_materials_emissive_strength":{"emissiveStrength":5}}},
         {"normalTexture":{"index":2,"texCoord":1}},
         {"occlusionTexture":{"index":3,"texCoord":1},"emissiveTexture":{"index":4}}],
        "textures":[{},{},{},{},{}],
        "extensionsRequired":["KHR_materials_emissive_strength"],
        "accessors\"""");
    FlixelGltf gltf = TestGltf.parse(json);
    FlixelGltf.Material full = gltf.materials[0];
    assertArrayEquals(new int[] { 0, 1, 2, 3, 4 }, full.textures());
    assertEquals(0, full.texture());
    assertEquals(0.5f, full.normalScale());
    assertEquals(0.25f, full.occlusionStrength());
    assertEquals(5f, full.emissiveStrength());
    assertTrue(full.hasTextures());
    FlixelGltf.Material normalOnly = gltf.materials[1];
    assertArrayEquals(new int[] { -1, -1, 2, -1, -1 }, normalOnly.textures());
    assertEquals(1, normalOnly.texCoord(), "a material without a base color uses its first texture's coordinates");
    assertEquals(1f, normalOnly.normalScale());
    assertEquals(1f, normalOnly.occlusionStrength());
    assertEquals(1f, normalOnly.emissiveStrength());
    assertEquals(1, gltf.materials[2].texCoord(), "the first texture decides, the second only warns");
  }

  @Test
  void badTextureInfosAndEmissiveStrengthsAreRefused() {
    String noIndex = TestGltf.triangle().replace("\"accessors\"",
        "\"materials\":[{\"normalTexture\":{\"scale\":2}}],\"textures\":[{}],\"accessors\"");
    assertFails(noIndex, "normalTexture has no texture index");
    String negative = TestGltf.triangle().replace("\"accessors\"",
        "\"materials\":[{\"emissiveTexture\":{\"index\":0,\"texCoord\":-1}}],\"textures\":[{}],\"accessors\"");
    assertFails(negative, "negative texCoord");
    String strength = TestGltf.triangle().replace("\"accessors\"", "\"materials\":[{\"extensions\":"
        + "{\"KHR_materials_emissive_strength\":{\"emissiveStrength\":-1}}}],\"accessors\"");
    assertFails(strength, "emissiveStrength");
  }

  @Test
  void tangentsAreReadFromTheFileOrComputedForNormalMaps() {
    byte[] data = concat(floats(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f), floats(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
        floats(0f, 1f, 1f, 1f, 0f, 0f), floats(0f, 1f, 0f, -1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, -1f));
    String views = "{\"buffer\":0,\"byteLength\":36},{\"buffer\":0,\"byteOffset\":36,\"byteLength\":36},"
        + "{\"buffer\":0,\"byteOffset\":72,\"byteLength\":24},{\"buffer\":0,\"byteOffset\":96,\"byteLength\":48}";
    String accessors = "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
        + "{\"bufferView\":1,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
        + "{\"bufferView\":2,\"componentType\":5126,\"count\":3,\"type\":\"VEC2\"},"
        + "{\"bufferView\":3,\"componentType\":5126,\"count\":3,\"type\":\"VEC4\"}";
    String materials = ",\"materials\":[{\"normalTexture\":{\"index\":0}},{}],\"textures\":[{}]";
    String withTangents = json(base64(data), data.length, views, accessors,
        "{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2,\"TANGENT\":3},\"material\":1}", materials);
    float[] read = TestGltf.parse(withTangents).primitives[0].tangents();
    assertNotNull(read, "the file's tangents are kept even without a normal map");
    assertArrayEquals(new float[] { 0f, 1f, 0f, -1f }, slice(read, 0, 4));

    String computed = json(base64(data), data.length, views, accessors,
        "{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2},\"material\":0}", materials);
    float[] tangents = TestGltf.parse(computed).primitives[0].tangents();
    assertNotNull(tangents);
    assertArrayEquals(new float[] { 1f, 0f, 0f, 1f }, slice(tangents, 0, 4), "u grows along x, the image is upright");

    String plain = json(base64(data), data.length, views, accessors,
        "{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2},\"material\":1}", materials);
    assertNull(TestGltf.parse(plain).primitives[0].tangents(), "no normal map, no tangents");

    String flat = json(base64(data), data.length, views, accessors,
        "{\"attributes\":{\"POSITION\":0,\"TEXCOORD_0\":2,\"TANGENT\":3},\"material\":0}", materials);
    float[] recomputed = TestGltf.parse(flat).primitives[0].tangents();
    assertNotNull(recomputed);
    assertEquals(1f, recomputed[0], EPSILON, "flat normals ignore the file's tangents and compute new ones");

    String wrong = json(base64(data), data.length, views, accessors.replace("\"VEC4\"", "\"VEC3\""),
        "{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TANGENT\":3}}", "");
    assertFails(wrong, "TANGENT");
  }

  @Test
  void samplersWithoutAMagnificationFilterFollowTheMinificationFilter() {
    String json = TestGltf.triangle().replace("\"accessors\"",
        "\"textures\":[{\"sampler\":0},{\"sampler\":1},{}],\"samplers\":[{\"minFilter\":9986},{\"magFilter\":9729}],"
            + "\"accessors\"");
    FlixelGltf gltf = TestGltf.parse(json);
    assertEquals(TextureFilter.NEAREST, gltf.textures[0].filter());
    assertEquals(TextureFilter.LINEAR, gltf.textures[1].filter());
    assertEquals(TextureFilter.LINEAR, gltf.textures[2].filter(), "no sampler means smooth and repeating");
    assertEquals(TextureWrap.REPEAT, gltf.textures[2].wrapU());
  }

  @Test
  void nodesFormATreeWithTheirTransforms() {
    String json = TestGltf.triangle().replace("\"nodes\":[{\"mesh\":0,\"name\":\"root\"}]", """
        "nodes":[{"name":"body","children":[1],"translation":[1,2,3],"scale":[2,2,2]},
         {"name":"door","mesh":0,"rotation":[0,0.7071068,0,0.7071068]},
         {"name":"mirror","matrix":[-2,0,0,0, 0,3,0,0, 0,0,4,0, 5,6,7,1]},
         {"name":"lamp","camera":0,"skin":0}]""").replace("\"scene\":0,", "\"skins\":[{\"joints\":[3]}],\"scene\":0,");
    FlixelGltf gltf = TestGltf.parse(json);
    assertEquals(4, gltf.nodes.length);
    FlixelGltf.Node body = gltf.nodes[0];
    assertEquals(-1, body.parent());
    assertArrayEquals(new float[] { 1f, 2f, 3f, 0f, 0f, 0f, 1f, 2f, 2f, 2f }, body.trs());
    FlixelGltf.Node door = gltf.nodes[1];
    assertEquals(0, door.parent());
    assertEquals(0, door.mesh());
    assertEquals(0.7071068f, door.trs()[4], EPSILON);
    float[] mirror = gltf.nodes[2].trs();
    assertEquals(5f, mirror[0]);
    assertEquals(7f, mirror[2]);
    assertEquals(-2f, mirror[7], EPSILON, "the mirrored axis gets the negative scale");
    assertEquals(3f, mirror[8], EPSILON);
    assertEquals(4f, mirror[9], EPSILON);
    assertEquals(1f, Math.abs(mirror[6]), EPSILON, "no rotation is left");
    assertEquals(0, gltf.nodes[3].skin());
    assertEquals(-1, gltf.nodes[3].mesh());
    assertArrayEquals(new int[] { 0 }, gltf.roots, "the default scene only lists the body");
  }

  @Test
  void aMatrixWithARotationIsSplitBackIntoTheSameRotation() {
    String json = TestGltf.triangle().replace("{\"mesh\":0,\"name\":\"root\"}",
        "{\"mesh\":0,\"matrix\":[0,0,-2, 0, 0,2,0, 0, 2,0,0, 0, 0,0,0, 1]}");
    float[] trs = TestGltf.parse(json).nodes[0].trs();
    // A quarter turn around +y sends +x to -z and +z to +x.
    assertEquals(0.7071068f, Math.abs(trs[4]), EPSILON);
    assertEquals(0.7071068f, Math.abs(trs[6]), EPSILON);
    assertEquals(2f, trs[7], EPSILON);
  }

  @Test
  void withoutScenesEveryRootNodeIsShown() {
    String json = TestGltf.triangle().replace("\"scene\":0,\"scenes\":[{\"nodes\":[0]}],", "")
        .replace("\"nodes\":[{\"mesh\":0,\"name\":\"root\"}]", "\"nodes\":[{\"mesh\":0},{\"children\":[2]},{}]");
    assertArrayEquals(new int[] { 0, 1 }, TestGltf.parse(json).roots);
    String noDefault = TestGltf.triangle().replace("\"scene\":0,", "");
    assertArrayEquals(new int[] { 0 }, TestGltf.parse(noDefault).roots, "the first scene is the default");
  }

  @Test
  void skinsAnimationsCamerasAndMorphTargetsAreIgnored() {
    String json = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}",
        "\"attributes\":{\"POSITION\":0,\"JOINTS_0\":0},\"targets\":[{\"POSITION\":0}]")
        .replace("\"accessors\"", "\"skins\":[{\"joints\":[0]}],\"animations\":[{\"channels\":[],\"samplers\":[]}],"
            + "\"cameras\":[{\"type\":\"perspective\",\"perspective\":{\"yfov\":1,\"znear\":0.1}}],"
            + "\"extensionsUsed\":[\"EXT_unknown\"],\"accessors\"");
    assertEquals(24, TestGltf.parse(json).primitives[0].vertices().length);
  }

  @Test
  void aGlbFileReadsItsJsonAndBinaryChunks() {
    byte[] bin = floats(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    String json = json(null, 36, "{\"buffer\":0,\"byteLength\":36}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"}",
        "{\"attributes\":{\"POSITION\":0}}", "");
    FlixelGltf gltf = TestGltf.parse("models/test.glb", TestGltf.glb(json, bin));
    assertEquals(1f, gltf.primitives[0].vertices()[8]);
  }

  @Test
  void externalBuffersAreFoundNextToTheFile() {
    byte[] bin = floats(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    String json = json("../data/my%20mesh.bin", 36, "{\"buffer\":0,\"byteLength\":36}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"}",
        "{\"attributes\":{\"POSITION\":0}}", "");
    String[] asked = new String[1];
    FlixelGltf gltf = FlixelGltf.parse("models/car/car.gltf", TestGltf.utf8(json), path -> {
      asked[0] = path;
      return TestGltf.file(path, bin);
    });
    assertEquals("models/data/my mesh.bin", asked[0]);
    assertEquals(1f, gltf.primitives[0].vertices()[8]);
  }

  @Test
  void embeddedImagesAreDecodedAndImageFilesAreOnlyNamed() {
    String json = TestGltf.triangle().replace("\"accessors\"",
        "\"images\":[{\"uri\":\"textures/wood.png\"},{\"uri\":\"data:image/png;base64,AAAA\"},"
            + "{\"bufferView\":0,\"mimeType\":\"image/webp\"}],\"accessors\"");
    FlixelGltf gltf = TestGltf.parse(json);
    assertEquals("models/textures/wood.png", gltf.images[0].path());
    assertNull(gltf.images[0].decoded());
    assertNull(gltf.images[1].path());
    assertNull(gltf.images[1].decoded(), "the noop graphics manager decodes nothing");
    assertNull(gltf.images[2].decoded(), "WebP is not supported");
  }

  @Test
  void helpersResolvePathsDecodeUrisAndConvertColors() {
    assertEquals("a/b/c.bin", FlixelGltf.resolvePath("a/b/", "c.bin"));
    assertEquals("a/c.bin", FlixelGltf.resolvePath("a/b/", "../c.bin"));
    assertEquals("../c.bin", FlixelGltf.resolvePath("", "./../c.bin"));
    assertEquals("c.bin", FlixelGltf.resolvePath("a/b/", "/c.bin"));
    assertEquals("a bé.png", FlixelGltf.decodePercent("a%20b%C3%A9.png"));
    assertEquals("100%.png", FlixelGltf.decodePercent("100%.png"));
    assertArrayEquals(new byte[] { 'M', 'a', 'n' }, FlixelGltf.decodeBase64("TWFu", 0));
    assertArrayEquals(new byte[] { 'M', 'a' }, FlixelGltf.decodeBase64("x,TWE=", 2));
    assertArrayEquals(new byte[] { -5, -1 }, FlixelGltf.decodeBase64("-_8", 0), "URL-safe base64 is accepted");
    assertNull(FlixelGltf.decodeBase64("TW*u", 0));
    assertNull(FlixelGltf.decodeBase64("T", 0));
    assertEquals(0f, FlixelGltf.linearToSrgb(-1f));
    assertEquals(1f, FlixelGltf.linearToSrgb(2f));
    assertEquals(0.5f, FlixelGltf.linearToSrgb(0.21404f), 0.001f);
    assertEquals(0.0129f, FlixelGltf.linearToSrgb(0.001f), 0.0001f);
  }

  @Test
  void brokenContainersAreRejectedWithTheFileName() {
    assertFails(bytes(0x67, 0x6C, 0x54, 0x46, 2, 0, 0, 0), "too short");
    byte[] glb = TestGltf.glb(TestGltf.triangle(), null);
    byte[] version1 = glb.clone();
    version1[4] = 1;
    assertFails(version1, "version 1");
    byte[] longer = glb.clone();
    longer[8] = (byte) 0xFF;
    longer[9] = (byte) 0xFF;
    assertFails(longer, "only has");
    byte[] wrongChunk = glb.clone();
    wrongChunk[16] = 'X';
    assertFails(wrongChunk, "first chunk");
    byte[] hugeJson = glb.clone();
    hugeJson[14] = 0x7F;
    assertFails(hugeJson, "JSON chunk goes past");
    byte[] withBin = TestGltf.glb(TestGltf.triangle(), floats(1f, 2f));
    withBin[withBin.length - 16 + 1] = 0x7F;
    assertFails(withBin, "binary chunk goes past");
    assertFails("not json", "not valid");
    assertFails("[1,2]", "must be an object");
    assertFails("{}", "'asset'");
    assertFails("{\"asset\":{\"version\":\"1.0\"}}", "only glTF 2.0");
    assertFails("{\"asset\":{\"version\":\"2.0\",\"minVersion\":\"3.0\"}}", "only glTF 2.0");
    assertFails("{\"asset\":{\"version\":\"2.0\"},\"extensionsRequired\":[\"KHR_draco_mesh_compression\"]}",
        "requires the extension 'KHR_draco_mesh_compression'");
    assertFails("{\"asset\":{\"version\":\"2.0\"},\"meshes\":{}}", "'meshes' must be an array");
  }

  @Test
  void brokenReferencesAreRejected() {
    String triangle = TestGltf.triangle();
    assertFails(triangle.replace("\"POSITION\":0", "\"POSITION\":5"), "points to 5");
    assertFails(triangle.replace("\"POSITION\":0", "\"POSITION\":0.5"), "does not exist");
    assertFails(triangle.replace("\"count\":3", "\"count\":4"), "reads past the end");
    assertFails(triangle.replace("\"count\":3", "\"count\":3,\"sparse\":{}"), "sparse");
    assertFails(triangle.replace("\"type\":\"VEC3\"", "\"type\":\"VEC2\""), "should have 3 components");
    assertFails(triangle.replace("\"type\":\"VEC3\"", "\"type\":\"VEC9\""), "unknown type");
    assertFails(triangle.replace("5126", "1234"), "unknown componentType");
    assertFails(triangle.replace("\"count\":3", "\"count\":-1"), "no valid count");
    assertFails(triangle.replace("5126", "5126,\"normalized\":true"), "is normalized");
    assertFails(triangle.replace("\"byteLength\":36}]", "\"byteLength\":36,\"byteStride\":3}]"), "byteStride");
    assertFails(triangle.replace("\"byteLength\":36}],\"accessors\"", "\"byteLength\":40}],\"accessors\""),
        "goes past the end of buffer");
    assertFails(triangle.replace("\"byteLength\":36}],\"bufferViews\"", "\"byteLength\":99}],\"bufferViews\""),
        "should have 99 bytes");
    assertFails(triangle.replace("\"buffer\":0,", ""), "has no 'buffer'");
    assertFails(triangle.replace("\"attributes\":{\"POSITION\":0}", "\"attributes\":{\"POSITION\":0},\"mode\":9"),
        "unknown mode");
    assertFails(triangle.replace("\"attributes\":{\"POSITION\":0}", "\"attributes\":[]"), "no 'attributes'");
    assertFails(triangle.replace("\"primitives\":[{\"attributes\":{\"POSITION\":0}}]", "\"primitives\":[]"),
        "no primitives");
    assertFails(triangle.replace("\"mesh\":0", "\"mesh\":0,\"children\":[0]"), "more than one parent");
    assertFails(triangle.replace("{\"mesh\":0,\"name\":\"root\"}",
        "{\"mesh\":0,\"children\":[1]},{\"children\":[0]}"), "loop");
    assertFails(triangle.replace("\"scenes\":[{\"nodes\":[0]}]", "\"scenes\":[{\"nodes\":[1]}]"), "points to 1");
    assertFails(triangle.replace("{\"mesh\":0,\"name\":\"root\"}", "{\"mesh\":0,\"children\":[1]},{}")
        .replace("\"scenes\":[{\"nodes\":[0]}]", "\"scenes\":[{\"nodes\":[1]}]"), "not a root node");
    assertFails(triangle.replace("\"name\":\"root\"", "\"name\":\"root\",\"translation\":[1,2]"),
        "array of 3 numbers");
    assertFails(triangle.replace("\"meshes\":[{", "\"meshes\":[1,{"), "mesh 0 is not a JSON object");
  }

  @Test
  void brokenDataIsRejected() {
    String triangle = TestGltf.triangle();
    String uri = triangle.substring(triangle.indexOf("data:"), triangle.indexOf("\",\"byteLength"));
    assertFails(triangle.replace(uri, "data:application/octet-stream,abc"), "not base64");
    assertFails(triangle.replace(uri, "data:application/octet-stream;base64,*"), "invalid base64");
    assertFails(triangle.replace(uri, "https://example.com/a.bin"), "only files next to the model");
    assertFails(triangle.replace(uri, "mesh.bin"), "could not be read");
    assertFails(triangle.replace("\"uri\":\"" + uri + "\",", ""), "no GLB binary chunk");
    assertFails(triangle.replace("\"byteLength\":36}],\"bufferViews\"", "\"byteLength\":-1}],\"bufferViews\""),
        "no valid byteLength");
    assertFails(quad(",\"indices\":1", 5123, 5, shorts(0, 1, 2, 0, 2)), "not a whole number of triangles");
    assertFails(quad(",\"indices\":1", 5123, 3, shorts(0, 1, 9)), "the index 9");
    assertFails(quad(",\"indices\":1", 5126, 3, floats(0, 1, 2)), "not unsigned");
    assertFails(triangle.replace("\"accessors\"", "\"materials\":[{\"alphaMode\":\"GLASS\"}],\"accessors\""),
        "unknown alphaMode");
    assertFails(triangle.replace("\"accessors\"", "\"textures\":[{\"sampler\":0}],\"samplers\":[{\"magFilter\":1}],"
        + "\"accessors\""), "unknown magFilter");
    assertFails(triangle.replace("\"accessors\"", "\"textures\":[{\"sampler\":0}],\"samplers\":[{\"wrapS\":1}],"
        + "\"accessors\""), "unknown wrap mode");
    assertFails(triangle.replace("\"accessors\"", "\"images\":[{}],\"accessors\""), "neither a 'uri'");
  }

  @Test
  void anAccessorWithoutABufferViewHoldsZeros() {
    String json = TestGltf.triangle().replace("\"bufferView\":0,", "");
    float[] v = TestGltf.parse(json).primitives[0].vertices();
    for (float value : slice(v, 0, 3)) {
      assertEquals(0f, value);
    }
    assertEquals(1f, v[4], "a degenerate triangle gets an upward normal");
  }

  private static float[] slice(float[] array, int from, int count) {
    float[] out = new float[count];
    System.arraycopy(array, from, out, 0, count);
    return out;
  }
}
