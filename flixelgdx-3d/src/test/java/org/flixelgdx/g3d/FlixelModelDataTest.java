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
import org.flixelgdx.asset.FlixelAssetManager;
import org.flixelgdx.g3d.FlixelMaterial.AlphaMode;
import org.flixelgdx.g3d.FlixelMaterial.TextureFilter;
import org.flixelgdx.g3d.FlixelMaterial.TextureWrap;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.flixelgdx.g3d.TestGltf.base64;
import static org.flixelgdx.g3d.TestGltf.concat;
import static org.flixelgdx.g3d.TestGltf.floats;
import static org.flixelgdx.g3d.TestGltf.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelModelDataTest {

  @TempDir
  Path folder;

  private FlixelAssetManager savedAssets;
  private FlixelGraphicsManager savedGraphics;
  private FlixelLogger savedLog;

  @BeforeEach
  void install() {
    savedAssets = Flixel.assets;
    savedGraphics = Flixel.graphics;
    savedLog = TestGltf.quiet();
    Flixel.assets = TestGltf.assets(folder);
    Flixel.graphics = TestGltf.decodingGraphics();
  }

  @AfterEach
  void restore() {
    Flixel.assets = savedAssets;
    Flixel.graphics = savedGraphics;
    Flixel.log = savedLog;
  }

  private FlixelModelData write(String path, String json) {
    TestGltf.write(folder, path, TestGltf.utf8(json));
    return FlixelModelData.load(TestGltf.file(folder, path));
  }

  @Test
  void modelsShareOneCopyOfAFileUntilItIsUnloaded() {
    TestGltf.write(folder, "models/tri.gltf", TestGltf.utf8(TestGltf.triangle()));
    FlixelModel first = new FlixelModel().loadModel(TestGltf.file(folder, "models/tri.gltf"));
    FlixelModel second = new FlixelModel().loadModel(TestGltf.file(folder, "models/tri.gltf"));
    FlixelModelData data = first.getModelData();
    assertNotNull(data);
    assertSame(data, second.getModelData(), "the file was loaded once");
    FlixelAsset<?> handle = Flixel.assets.peek("models/tri.gltf");
    assertNotNull(handle);
    assertEquals(2, handle.getRefCount());
    first.destroy();
    assertEquals(1, handle.getRefCount());
    assertFalse(data.isDestroyed(), "a released file stays loaded");
    Flixel.assets.unload("models/tri.gltf");
    assertTrue(data.isDestroyed());
    assertTrue(data.getPrimitive(0).isDestroyed());
    assertEquals(0, data.getMaterialCount());
    assertTrue(data.getPrimitiveMaterial(0).isDestroyed());
    data.destroy();
  }

  @Test
  void aFileCanBeQueuedInALoadingState() {
    TestGltf.write(folder, "models/queued.glb", TestGltf.glb(TestGltf.triangle(), null));
    FlixelModelData.registerLoader();
    FlixelModelData.registerLoader();
    Flixel.assets.load("models/queued.glb");
    Flixel.assets.finishLoading();
    assertTrue(Flixel.assets.isLoaded("models/queued.glb"));
    FlixelModel model = new FlixelModel().loadModel(TestGltf.file(folder, "models/queued.glb"));
    assertSame(Flixel.assets.getRaw("models/queued.glb"), model.getModelData());
  }

  @Test
  void materialsAreConvertedToOnScreenColorsAndKeepTheirSettings() {
    String json = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}}",
        "\"attributes\":{\"POSITION\":0},\"material\":0},{\"attributes\":{\"POSITION\":0},\"material\":1},"
            + "{\"attributes\":{\"POSITION\":0}}")
        .replace("\"accessors\"", """
            "materials":[{"name":"paint","pbrMetallicRoughness":{"baseColorFactor":[0.21404,0,1,0.5],
             "metallicFactor":0.25,"roughnessFactor":0.5},"emissiveFactor":[1,0.21404,0],"alphaMode":"MASK",
             "alphaCutoff":0.3,"doubleSided":true},{"name":"glow","extensions":{"KHR_materials_unlit":{}}}],
            "accessors\"""");
    FlixelModelData data = write("models/paint.gltf", json);
    assertEquals(2, data.getMaterialCount());
    assertEquals(3, data.getPrimitiveCount());
    FlixelMaterial paint = data.getMaterial(0);
    assertSame(paint, data.getPrimitiveMaterial(0));
    assertSame(FlixelShader3d.pbr(), paint.getShader());
    assertEquals(0.5f, paint.getColor().getRed(), 0.01f, "linear 0.214 is 0.5 on screen");
    assertEquals(1f, paint.getColor().getBlue(), 0.01f);
    assertEquals(0.5f, paint.getColor().getAlpha(), 0.01f, "alpha is not converted");
    assertEquals(1f, paint.getEmissive().getRed(), 0.01f);
    assertEquals(0.5f, paint.getEmissive().getGreen(), 0.01f);
    assertEquals(0.25f, paint.getMetallic());
    assertEquals(0.5f, paint.getRoughness());
    assertEquals(AlphaMode.MASK, paint.getAlphaMode());
    assertEquals(0.3f, paint.getAlphaCutoff());
    assertTrue(paint.isDoubleSided());
    assertNull(paint.getTexture());
    assertSame(FlixelShader3d.unlit(), data.getMaterial(1).getShader());
    FlixelMaterial plain = data.getPrimitiveMaterial(2);
    assertSame(FlixelShader3d.pbr(), plain.getShader(), "a primitive without a material is plain white and metallic");
    assertEquals(1f, plain.getColor().getGreen());
    assertEquals(1f, plain.getMetallic());
    assertEquals("paint", data.getMaterialName(0));
    assertEquals(0, data.findMaterial("paint"));
    assertEquals(-1, data.findMaterial("nothing"));
    data.destroy();
    assertTrue(paint.isDestroyed());
    assertTrue(plain.isDestroyed());
    data.destroy();
  }

  @Test
  void aGltfMaterialFillsEveryTextureSlotOfAPhysicallyBasedMaterial() {
    String image = base64(TestGltf.png(2, 2, 0xFF808080)).replace("application/octet-stream", "image/png");
    String json = TestGltf.triangle().replace("\"attributes\":{\"POSITION\":0}",
        "\"attributes\":{\"POSITION\":0},\"material\":0")
        .replace("\"accessors\"", "\"materials\":[{\"pbrMetallicRoughness\":{\"metallicRoughnessTexture\":"
            + "{\"index\":1}},\"normalTexture\":{\"index\":2,\"scale\":0.5},\"occlusionTexture\":{\"index\":3,"
            + "\"strength\":2},\"emissiveTexture\":{\"index\":4},\"extensions\":{\"KHR_materials_emissive_strength\":"
            + "{\"emissiveStrength\":3}}}],\"textures\":[{\"source\":0},{\"source\":0,\"sampler\":0},"
            + "{\"source\":0},{\"source\":0},{\"source\":0}],\"samplers\":[{\"magFilter\":9728,\"wrapS\":33071}],"
            + "\"images\":[{\"uri\":\"" + image + "\"}],\"accessors\"");
    FlixelModelData data = write("models/helmet.gltf", json);
    FlixelMaterial material = data.getMaterial(0);
    assertSame(FlixelShader3d.pbr(), material.getShader());
    assertNull(material.getTexture(), "the file gives no base color texture");
    for (FlixelMaterial.TextureSlot slot : FlixelMaterial.TextureSlot.values()) {
      if (slot != FlixelMaterial.TextureSlot.BASE_COLOR) {
        assertNotNull(material.getTexture(slot), slot.name());
      }
    }
    assertEquals(FlixelMaterial.TextureFilter.NEAREST, material.getFilter(), "the first texture's sampler is used");
    assertEquals(FlixelMaterial.TextureWrap.CLAMP, material.getWrapU());
    assertEquals(0.5f, material.getNormalScale());
    assertEquals(1f, material.getOcclusionStrength(), "the strength is kept between 0 and 1");
    assertEquals(3f, material.getEmissiveStrength());
    assertTrue(data.getPrimitive(0).hasTangents(), "a normal map without tangents gets computed ones");
    data.destroy();
  }

  @Test
  void imagesInTheFileAndNextToItBecomeTextures() {
    byte[] png = TestGltf.png(2, 2, 0xFF336699);
    TestGltf.write(folder, "models/textures/wood.png", png);
    byte[] positions = floats(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f);
    byte[] bin = concat(positions, png);
    String json = json(null, bin.length,
        "{\"buffer\":0,\"byteLength\":36},{\"buffer\":0,\"byteOffset\":36,\"byteLength\":" + png.length + "}",
        "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"}",
        "{\"attributes\":{\"POSITION\":0},\"material\":0},{\"attributes\":{\"POSITION\":0},\"material\":1},"
            + "{\"attributes\":{\"POSITION\":0},\"material\":2},{\"attributes\":{\"POSITION\":0},\"material\":3}",
        ",\"materials\":[" + texturedMaterial(0) + "," + texturedMaterial(1) + "," + texturedMaterial(2) + ","
            + texturedMaterial(3) + "],"
            + "\"textures\":[{\"source\":0,\"sampler\":0},{\"source\":1},{\"source\":2},{\"source\":3}],"
            + "\"samplers\":[{\"magFilter\":9728,\"wrapS\":33071,\"wrapT\":33648}],"
            + "\"images\":[{\"bufferView\":1,\"mimeType\":\"image/png\"},{\"uri\":\"" + base64(png).replace(
                "application/octet-stream", "image/png")
            + "\"},{\"uri\":\"textures/wood.png\"},"
            + "{\"uri\":\"textures/missing.png\"}]");
    TestGltf.write(folder, "models/crate.glb", TestGltf.glb(json, bin));
    FlixelModelData data = FlixelModelData.load(TestGltf.file(folder, "models/crate.glb"));
    assertEquals(3, data.getTextureCount(), "the missing image file is skipped");
    FlixelMaterial embedded = data.getMaterial(0);
    assertNotNull(embedded.getTexture());
    assertEquals(2, embedded.getTexture().getWidth());
    assertEquals(TextureFilter.NEAREST, embedded.getFilter());
    assertEquals(TextureWrap.CLAMP, embedded.getWrapU());
    assertEquals(TextureWrap.MIRROR, embedded.getWrapV());
    assertNotNull(data.getMaterial(1).getTexture());
    assertEquals(TextureFilter.LINEAR, data.getMaterial(1).getFilter());
    assertNotNull(data.getMaterial(2).getTexture());
    assertNull(data.getMaterial(3).getTexture());
    FlixelAsset<?> wood = Flixel.assets.peek("models/textures/wood.png");
    assertNotNull(wood);
    assertEquals(1, wood.getRefCount(), "the image file is shared through the asset manager");
    data.destroy();
    assertEquals(0, wood.getRefCount());
  }

  private static String texturedMaterial(int texture) {
    return "{\"pbrMetallicRoughness\":{\"baseColorTexture\":{\"index\":" + texture + "}}}";
  }

  @Test
  void meshesNodesAndTheSceneKeepTheirIndicesAndNames() {
    FlixelModelData data = write("models/tree.gltf", TestGltf.hierarchy().replace("\"name\":\"door\",",
        "\"name\":\"door\",\"skin\":0,").replace("\"scene\":0,", "\"skins\":[{\"joints\":[0]}],\"scene\":0,"));
    assertEquals("models/tree.gltf", data.getPath());
    assertEquals(1, data.getMeshCount());
    assertEquals("shape", data.getMeshName(0));
    assertEquals(0, data.findMesh("shape"));
    assertEquals(-1, data.findMesh("other"));
    assertEquals(0, data.getMeshFirstPrimitive(0));
    assertEquals(1, data.getMeshPrimitiveCount(0));
    assertEquals(3, data.getNodeCount());
    assertEquals(1, data.findNode("door"));
    assertEquals("spare", data.getNodeName(2));
    assertEquals(-1, data.getNodeMesh(0));
    assertEquals(0, data.getNodeMesh(1));
    assertEquals(0, data.getNodeParent(1));
    assertEquals(0, data.getNodeSkin(1));
    assertEquals(-1, data.getNodeSkin(0));
    assertTrue(data.isNodeInScene(1), "a child of a scene root is in the scene");
    assertFalse(data.isNodeInScene(2));
    assertArrayEquals(new int[] { 0 }, data.getRootNodes());
    float[] trs = data.getNodeTransform(0, new float[10]);
    assertArrayEquals(new float[] { 1f, 0f, 0f, 0f, 0f, 0f, 1f, 2f, 2f, 2f }, trs);
    assertEquals(0, data.getTextureCount());
  }

  @Test
  void aMissingOrEmptyFileFailsWithItsName() {
    FlixelGltfException missing = assertThrows(FlixelGltfException.class,
        () -> FlixelModelData.load(TestGltf.missing("models/none.glb")));
    assertTrue(missing.getMessage().contains("'models/none.glb'"));
    assertThrows(FlixelGltfException.class, () -> FlixelModelData.load(TestGltf.file("models/empty.glb",
        new byte[0])));
  }
}
