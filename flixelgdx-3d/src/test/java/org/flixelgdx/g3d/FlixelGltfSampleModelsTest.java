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
import org.flixelgdx.asset.FlixelAssetManager;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Loads the Khronos glTF sample models from a local test-models folder (see COMPILING.md). The tests skip themselves
 * when the folder is missing, as it is on CI.
 */
class FlixelGltfSampleModelsTest {

  private static final Path MODELS = Paths.get("..", "test-models");

  private FlixelAssetManager savedAssets;
  private FlixelGraphicsManager savedGraphics;
  private FlixelLogger savedLog;

  @BeforeEach
  void install() {
    assumeTrue(Files.isDirectory(MODELS), "The sample models are not downloaded into test-models/.");
    savedAssets = Flixel.assets;
    savedGraphics = Flixel.graphics;
    savedLog = TestGltf.quiet();
    Flixel.assets = TestGltf.assets(MODELS);
  }

  @AfterEach
  void restore() {
    if (savedLog != null) {
      Flixel.assets = savedAssets;
      Flixel.graphics = savedGraphics;
      Flixel.log = savedLog;
    }
  }

  private static FlixelModelData load(String path) {
    assumeTrue(Files.isRegularFile(MODELS.resolve(path)), path + " is not downloaded.");
    return FlixelModelData.load(TestGltf.file(MODELS, path));
  }

  @Test
  void theBoxHas24VerticesAnd36IndicesInEveryVariant() {
    for (String path : new String[] { "Box/glTF/Box.gltf", "Box/glTF-Binary/Box.glb", "Box/glTF-Embedded/Box.gltf" }) {
      FlixelModelData box = load(path);
      assertEquals(1, box.getPrimitiveCount(), path);
      assertEquals(24, box.getPrimitive(0).getVertexCount(), path);
      assertEquals(36, box.getPrimitive(0).getIndexCount(), path);
      assertEquals(0.906f, box.getMaterial(0).getColor().getRed(), 0.01f, "linear 0.8 red is 0.906 on screen");
      float[] trs = box.getNodeTransform(0, new float[10]);
      assertEquals(0.7071068f, Math.abs(trs[3]), 1e-4f, "the root turns the y-up box a quarter around x");
      assertEquals(1f, trs[7], 1e-5f);
      box.destroy();
    }
  }

  @Test
  void theDuckKeepsItsNodeTransforms() {
    FlixelModelData duck = load("Duck/glTF/Duck.gltf");
    assertEquals(3, duck.getNodeCount());
    float[] trs = duck.getNodeTransform(0, new float[10]);
    assertEquals(0.01f, trs[7], 1e-6f);
    assertEquals(0.01f, trs[8], 1e-6f);
    assertEquals(0.01f, trs[9], 1e-6f);
    assertEquals(0, duck.getNodeParent(2));
    assertEquals(0, duck.getNodeMesh(2));
    duck.getNodeTransform(1, trs);
    assertEquals(400.113f, trs[0], 1e-3f, "the camera node keeps its place");
    assertEquals(463.264f, trs[1], 1e-3f);
    assertEquals(-431.078f, trs[2], 1e-3f);
    assertEquals(2399, duck.getPrimitive(0).getVertexCount());
    assertEquals(12636, duck.getPrimitive(0).getIndexCount());
    assertEquals("LOD3spShape", duck.getMeshName(0));
    duck.destroy();
    FlixelModelData quantized = load("Duck/glTF-Quantized/Duck.gltf");
    assertEquals(2399, quantized.getPrimitive(0).getVertexCount());
    quantized.destroy();
  }

  @Test
  void theTexturedBoxLoadsItsTextureInEveryVariant() {
    Flixel.graphics = TestGltf.decodingGraphics();
    for (String path : new String[] {
        "BoxTextured/glTF/BoxTextured.gltf",
        "BoxTextured/glTF-Binary/BoxTextured.glb",
        "BoxTextured/glTF-Embedded/BoxTextured.gltf",
    }) {
      FlixelModelData box = load(path);
      assertEquals(1, box.getTextureCount(), path);
      assertNotNull(box.getMaterial(0).getTexture(), path);
      assertTrue(box.getMaterial(0).getTexture().getWidth() > 0, path);
      box.destroy();
    }
    FlixelModelData man = load("CesiumMan/glTF-Binary/CesiumMan.glb");
    assertEquals(1, man.getTextureCount(), "the JPEG inside the GLB file is decoded");
    man.destroy();
  }

  @Test
  void theDamagedHelmetAndMetalRoughSpheresLoadEveryTextureOfTheirMaterials() {
    Flixel.graphics = TestGltf.decodingGraphics();
    for (String path : new String[] {
        "DamagedHelmet/glTF/DamagedHelmet.gltf",
        "DamagedHelmet/glTF-Binary/DamagedHelmet.glb",
    }) {
      FlixelModelData helmet = load(path);
      FlixelMaterial material = helmet.getMaterial(0);
      assertSame(FlixelShader3d.pbr(), material.getShader(), path);
      for (FlixelMaterial.TextureSlot slot : FlixelMaterial.TextureSlot.values()) {
        assertNotNull(material.getTexture(slot), path + " " + slot);
      }
      assertEquals(5, helmet.getTextureCount(), path);
      assertTrue(helmet.getPrimitive(0).hasTangents(), "the helmet has a normal map but no TANGENT attribute");
      assertEquals(1f, material.getEmissive().getRed(), 1e-4f);
      helmet.destroy();
    }
    FlixelModelData spheres = load("MetalRoughSpheres/glTF/MetalRoughSpheres.gltf");
    FlixelMaterial material = spheres.getMaterial(0);
    assertNotNull(material.getTexture(FlixelMaterial.TextureSlot.BASE_COLOR));
    assertNotNull(material.getTexture(FlixelMaterial.TextureSlot.METALLIC_ROUGHNESS));
    assertNull(material.getTexture(FlixelMaterial.TextureSlot.NORMAL));
    assertEquals(FlixelMaterial.TextureWrap.CLAMP, material.getWrapU());
    for (int i = 0; i < spheres.getPrimitiveCount(); i++) {
      assertFalse(spheres.getPrimitive(i).hasTangents(), "no normal map, so no tangents are computed");
    }
    spheres.destroy();
  }

  @Test
  void everySampleModelLoadsOrFailsWithAClearMessage() throws IOException {
    int loaded = 0;
    int refused = 0;
    StringBuilder report = new StringBuilder();
    try (Stream<Path> files = Files.walk(MODELS)) {
      for (Path file : (Iterable<Path>) files.sorted()::iterator) {
        String name = file.getFileName().toString();
        if (!name.endsWith(".gltf") && !name.endsWith(".glb")) {
          continue;
        }
        String path = MODELS.relativize(file).toString().replace('\\', '/');
        try {
          FlixelModelData data = FlixelModelData.load(TestGltf.file(MODELS, path));
          report.append("loaded ").append(path).append(": ").append(data.getPrimitiveCount()).append(" primitives, ")
              .append(data.getNodeCount()).append(" nodes\n");
          data.destroy();
          loaded++;
        } catch (FlixelGltfException e) {
          if (!e.getMessage().contains("KHR_draco_mesh_compression")) {
            fail("Unexpected error for " + path + ": " + e.getMessage());
          }
          report.append("refused ").append(path).append(": ").append(e.getMessage()).append('\n');
          refused++;
        }
      }
    }
    System.out.print(report);
    assertTrue(loaded > 0, "no sample model was found");
    assertTrue(refused >= 0);
  }
}
