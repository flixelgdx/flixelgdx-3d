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
import org.flixelgdx.backend.gpu.FlixelGpuBatch;
import org.flixelgdx.backend.gpu.FlixelGpuBootstrap;
import org.flixelgdx.backend.gpu.FlixelGpuGraphics;
import org.flixelgdx.g3d.physics.FlixelRaycastHit;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.graphics.FlixelImage;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.logging.FlixelDefaultLogger;
import org.flixelgdx.logging.FlixelLogMode;
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.stringdotjar.jwebgpu.GpuBackendType;
import io.github.stringdotjar.jwebgpu.GpuCallbackMode;
import io.github.stringdotjar.jwebgpu.GpuErrorFilter;
import io.github.stringdotjar.jwebgpu.GpuErrorType;
import io.github.stringdotjar.jwebgpu.GpuInstance;
import io.github.stringdotjar.jwebgpu.GpuTexture;
import io.github.stringdotjar.jwebgpu.JWebGpu;
import io.github.stringdotjar.jwebgpu.ffm.JWebGpuFfm;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Renders scenes on Dawn's null backend, a fake GPU that validates every command like a real one but draws nothing.
 * The tests are skipped on a machine jwebgpu has no Dawn library for.
 */
class FlixelScene3dGpuTest {

  private static GpuInstance instance;
  private static FlixelGpuGraphics gpu;
  private static FlixelGraphicsManager savedGraphics;

  private FlixelLogger savedLog;
  private FlixelScene3d scene;

  @BeforeAll
  static void setUp() {
    try {
      JWebGpuFfm.install();
      instance = JWebGpu.createInstance();
    } catch (Throwable t) {
      assumeTrue(false, "WebGPU natives are not available: " + t);
    }
    FlixelGpuBootstrap boot = new FlixelGpuBootstrap(instance, null);
    boot.setBackendType(GpuBackendType.NULL);
    boot.start();
    long deadline = System.nanoTime() + 15_000_000_000L;
    while (!boot.isDone() && System.nanoTime() < deadline) {
      instance.processEvents();
    }
    assumeTrue(boot.getDevice() != null, "No null-backend device: " + boot.getError());
    gpu = new FlixelGpuGraphics();
    gpu.setEventPump(instance::processEvents);
    gpu.initialize(boot.getAdapter(), boot.getDevice(), null, 320, 240, false, null);
    savedGraphics = Flixel.graphics;
    Flixel.graphics = gpu;
  }

  @AfterAll
  static void tearDown() {
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    if (manager != null) {
      manager.getRenderer().dispose();
    }
    if (savedGraphics != null) {
      Flixel.graphics = savedGraphics;
    }
    if (gpu != null) {
      gpu.dispose();
    }
    if (instance != null) {
      instance.release();
    }
  }

  @BeforeEach
  void createScene() {
    savedLog = Flixel.log;
    FlixelDefaultLogger logger = new FlixelDefaultLogger(FlixelLogMode.SIMPLE);
    logger.setConsoleSink(null);
    Flixel.log = logger;
    gpu.setRenderScale(1f);
    scene = new FlixelScene3d(0f, 0f, 160f, 120f);
    scene.getCamera().setPosition(0f, 2f, 5f).lookAt(0f, 0f, 0f);
  }

  @AfterEach
  void destroyScene() {
    scene.destroy();
    Flixel.log = savedLog;
  }

  private static FlixelScene3dManager manager() {
    return FlixelScene3dManager.get();
  }

  private static FlixelRenderer3d renderer() {
    return manager().getRenderer();
  }

  private static void renderFrame() {
    gpu.beginFrame();
    manager().render(gpu);
    assertFalse(gpu.isExternalPassActive(), "the external pass was given back");
    gpu.endFrame();
  }

  private static String popValidationError() {
    String[] error = new String[1];
    boolean[] done = new boolean[1];
    gpu.getDevice().popErrorScope(GpuCallbackMode.ALLOW_PROCESS_EVENTS, (status, type, message) -> {
      if (type != null && type != GpuErrorType.NO_ERROR) {
        error[0] = type + ": " + message;
      }
      done[0] = true;
    });
    long deadline = System.nanoTime() + 5_000_000_000L;
    while (!done[0] && System.nanoTime() < deadline) {
      instance.processEvents();
    }
    assertTrue(done[0], "the error scope never reported back");
    return error[0];
  }

  private static void assertFrameIsValid() {
    gpu.getDevice().pushErrorScope(GpuErrorFilter.VALIDATION);
    renderFrame();
    assertNull(popValidationError());
  }

  @Test
  void aSceneWithABoxRecordsAPassWithoutValidationErrors() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = FlixelMaterial.lit(FlixelColor.ORANGE);
    scene.add(new FlixelModel(mesh, material));
    assertFrameIsValid();
    assertEquals(1, renderer().getFrameDraws());
    assertTrue(mesh.isUploaded());
    assertEquals(160, scene.getTargetWidth());
    assertEquals(120, scene.getTargetHeight());
    assertNotNull(scene.getTexture());
    assertNotNull(scene.getDepthTexture());
    mesh.destroy();
    material.destroy();
  }

  @Test
  void spritesDrawMaskedBlendedLitAndUnlitWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(8, 4);
    image.fill(0xFFFFFF80);
    FlixelGraphic sheet = new FlixelGraphic(Flixel.assets, "test://gpu-sheet", gpu.createTexture(image));
    FlixelSprite3d masked = new FlixelSprite3d().loadGraphic(sheet.retain(), 4, 4).setPixelsPerUnit(4f);
    FlixelSprite3d blended = new FlixelSprite3d(0.5f, 0f, 0f).loadGraphic(sheet.retain(), 4, 4)
        .setAlphaMode(FlixelMaterial.AlphaMode.BLEND).flip(true, false).setAlpha(0.5f);
    FlixelSprite3d lit = new FlixelSprite3d(-0.5f, 0f, 0f).loadGraphic(sheet.retain(), 4, 4).setLit(true)
        .setBillboard(FlixelSprite3d.Billboard.SPHERICAL);
    FlixelSprite3d sign = new FlixelSprite3d(0f, 0f, -1f).loadGraphic(sheet.retain(), 4, 4)
        .setBillboard(FlixelSprite3d.Billboard.NONE).setAngleY(30f);
    scene.add(masked);
    scene.add(blended);
    scene.add(lit);
    scene.add(sign);
    assertFrameIsValid();
    assertEquals(4, renderer().getFrameDraws());
    masked.animation.add("blink", new int[] { 0, 1 }, 10, true);
    masked.animation.play("blink");
    masked.update(0.15f);
    assertEquals(4, masked.getCurrentFrame().getRegionX());
    assertFrameIsValid();
    assertEquals(4, renderer().getFrameDraws());
  }

  @Test
  void everyBuiltInShapeMaterialAndTextureDrawsWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(4, 4);
    image.fill(0xFF8040FF);
    FlixelTexture texture = gpu.createTexture(image);
    texture.setSmooth(true);
    FlixelShader3d tint = new FlixelShader3d(TestShaders.TINT, "tint");
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    FlixelMesh[] meshes = { FlixelMesh.box(1f), FlixelMesh.plane(4f, 4f, 3, 3), FlixelMesh.sphere(0.5f, 8, 4) };
    FlixelMaterial[] materials = {
        FlixelMaterial.unlit(FlixelColor.RED),
        FlixelMaterial.lit(FlixelColor.WHITE).setTexture(texture),
        FlixelMaterial.lit(FlixelColor.GREEN).setDoubleSided(true),
        new FlixelMaterial(tint).setUniform("amount", 0.5f).setUniform("tint", FlixelColor.BLUE),
        new FlixelMaterial(wave),
    };
    for (FlixelMesh mesh : meshes) {
      for (FlixelMaterial material : materials) {
        scene.add(new FlixelModel(mesh, material));
      }
    }
    scene.addLight(FlixelLight.directional(1f, 0f, 0f).setColor(FlixelColor.RED));
    scene.addLight(FlixelLight.directional(0f, 1f, 0f).setEnabled(false));
    scene.setBackgroundColor(FlixelColor.NAVY);
    assertFrameIsValid();
    assertEquals(meshes.length * materials.length, renderer().getFrameDraws());
    assertTrue(tint.isValid());
    assertTrue(wave.isValid());

    materials[3].setUniform("amount", 1f);
    materials[0].setColor(FlixelColor.YELLOW);
    texture.setSmooth(false);
    assertFrameIsValid();
    assertEquals(meshes.length * materials.length, renderer().getFrameDraws());

    for (FlixelMaterial material : materials) {
      material.destroy();
    }
    for (FlixelMesh mesh : meshes) {
      mesh.destroy();
    }
    tint.destroy();
    wave.destroy();
    texture.destroy();
  }

  @Test
  void aLoadedModelWithTexturesAndSamplersDrawsWithoutValidationErrors() {
    byte[] png = TestGltf.png(4, 4, 0xFFCC8844);
    String image = TestGltf.base64(png).replace("application/octet-stream", "image/png");
    String json = TestGltf.hierarchy().replace("\"attributes\":{\"POSITION\":0}}",
        "\"attributes\":{\"POSITION\":0},\"material\":0},{\"attributes\":{\"POSITION\":0},\"material\":1},"
            + "{\"attributes\":{\"POSITION\":0}}")
        .replace("\"accessors\"", "\"materials\":[{\"pbrMetallicRoughness\":{\"baseColorTexture\":{\"index\":0}}},"
            + "{\"doubleSided\":true,\"pbrMetallicRoughness\":{\"baseColorTexture\":{\"index\":1}}}],"
            + "\"textures\":[{\"source\":0,\"sampler\":0},{\"source\":0}],"
            + "\"samplers\":[{\"magFilter\":9728,\"wrapS\":33071,\"wrapT\":33648}],"
            + "\"images\":[{\"uri\":\"" + image + "\"}],\"accessors\"");
    gpu.setImageDecoder(TestGltf::decode);
    try {
      FlixelModel model = new FlixelModel().loadModel(TestGltf.file("models/door.gltf", TestGltf.utf8(json)));
      FlixelModelData data = model.getModelData();
      assertNotNull(data);
      assertEquals(1, data.getTextureCount());
      scene.add(model);
      scene.add(new FlixelModel().loadModel(TestGltf.file("models/door.gltf", TestGltf.utf8(json)))
          .setPosition(1f, 0f, 0f));
      assertFrameIsValid();
      assertEquals(6, renderer().getFrameDraws(), "two models, three primitives each");
      assertTrue(data.getPrimitive(0).isUploaded());
      model.findNode("door").rotate(0f, 1f, 0f, 45f);
      assertFrameIsValid();
    } finally {
      gpu.setImageDecoder(null);
      // Start the next test with an empty pipeline cache, as if this one never ran.
      renderer().dispose();
    }
  }

  @Test
  void pointAndSpotLightsLightLitAndToonMaterialsWithoutValidationErrors() {
    FlixelMesh mesh = FlixelMesh.sphere(0.5f, 8, 4);
    FlixelMaterial lit = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelMaterial toon = FlixelMaterial.toon(FlixelColor.ORANGE);
    FlixelModel carrier = new FlixelModel(mesh, lit, -1f, 0f, 0f);
    scene.add(carrier);
    scene.add(new FlixelModel(mesh, toon, 1f, 0f, 0f));
    scene.addLight(FlixelLight.point(0f, 1f, 1f).setIntensity(4f).setRange(6f));
    scene.addLight(FlixelLight.spot(0f, 3f, 0f, 0f, -1f, 0f, 15f, 30f).setIntensity(10f));
    scene.addLight(FlixelLight.point(0f, 0.5f, 0f).attachTo(carrier));
    for (int i = 0; i < 10; i++) {
      scene.addLight(FlixelLight.point(i, 0f, -3f).setColor(FlixelColor.BLUE));
    }
    assertFrameIsValid();
    assertEquals(2, renderer().getFrameDraws());
    carrier.setPosition(-2f, 0f, 0f);
    assertFrameIsValid();
    mesh.destroy();
    lit.destroy();
    toon.destroy();
  }

  @Test
  void meshesWithTangentsDrawWithEveryKindOfShaderAndAnOutlineWithoutValidationErrors() {
    FlixelMesh plain = FlixelMesh.box(1f);
    FlixelMesh tangents = FlixelMesh.box(1f).generateTangents();
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    FlixelMaterial[] materials = {
        FlixelMaterial.unlit(FlixelColor.RED),
        FlixelMaterial.lit(FlixelColor.WHITE).setOutline(FlixelColor.BLACK, 0.05f),
        FlixelMaterial.toon(FlixelColor.GREEN),
        new FlixelMaterial(wave),
    };
    for (FlixelMaterial material : materials) {
      scene.add(new FlixelModel(plain, material));
      scene.add(new FlixelModel(tangents, material).setScale(-1f, 1f, 1f));
    }
    assertFrameIsValid();
    assertTrue(tangents.isUploaded());
    assertNotNull(tangents.getTangentBuffer());
    assertNull(plain.getTangentBuffer());
    assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(FlixelShader3d.unlit(),
        FlixelRenderer3d.LAYOUT_TANGENT, FlixelRenderer3d.CULL_BACK, true, FlixelMaterial.AlphaMode.OPAQUE)));
    assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(FlixelShader3d.unlit(),
        FlixelRenderer3d.LAYOUT_PLAIN, FlixelRenderer3d.CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE)));

    FlixelMesh late = FlixelMesh.sphere(0.5f, 8, 4);
    scene.add(new FlixelModel(late, materials[1]));
    assertFrameIsValid();
    late.generateTangents();
    assertFrameIsValid();
    assertNotNull(late.getTangentBuffer(), "tangents added after the first upload are uploaded too");
    for (FlixelMaterial material : materials) {
      material.destroy();
    }
    plain.destroy();
    tangents.destroy();
    late.destroy();
    wave.destroy();
  }

  @Test
  void physicallyBasedMaterialsWithEveryTextureDrawWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(4, 4);
    image.fill(0xFF8040FF);
    FlixelTexture color = gpu.createTexture(image);
    color.setSmooth(true);
    image.fill(0x8080FFFF);
    FlixelTexture normal = gpu.createTexture(image);
    image.fill(0xFFC080FF);
    FlixelTexture data = gpu.createTexture(image);
    FlixelMesh plain = FlixelMesh.sphere(0.5f, 8, 4);
    FlixelMesh tangents = FlixelMesh.sphere(0.5f, 8, 4).generateTangents();
    FlixelMaterial full = FlixelMaterial.pbr(FlixelColor.WHITE).setMetallic(1f).setRoughness(0.3f)
        .setTexture(color).setTexture(FlixelMaterial.TextureSlot.METALLIC_ROUGHNESS, data)
        .setTexture(FlixelMaterial.TextureSlot.NORMAL, normal).setNormalScale(0.8f)
        .setTexture(FlixelMaterial.TextureSlot.OCCLUSION, data).setOcclusionStrength(0.5f)
        .setTexture(FlixelMaterial.TextureSlot.EMISSIVE, color).setEmissive(1f, 1f, 1f).setEmissiveStrength(2f);
    FlixelMaterial[] materials = {
        full,
        FlixelMaterial.pbr(FlixelColor.RED),
        FlixelMaterial.pbr(FlixelColor.GREEN).setTexture(FlixelMaterial.TextureSlot.NORMAL, normal)
            .setDoubleSided(true).setAlphaMode(FlixelMaterial.AlphaMode.MASK),
        FlixelMaterial.pbr(FlixelColor.BLUE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND)
            .setOutline(FlixelColor.BLACK, 0.02f),
    };
    for (int i = 0; i < materials.length; i++) {
      scene.add(new FlixelModel(plain, materials[i], i - 2f, 0f, 0f));
      scene.add(new FlixelModel(tangents, materials[i], i - 2f, 1f, 0f));
    }
    scene.addLight(FlixelLight.point(0f, 1f, 2f).setIntensity(5f).setRange(8f));
    scene.addLight(FlixelLight.spot(0f, 3f, 1f, 0f, -1f, -0.3f, 10f, 30f).setIntensity(9f));
    assertFrameIsValid();
    assertEquals(8, renderer().getFrameDraws());
    assertTrue(FlixelShader3d.pbr().isValid());
    Object group = full.frameworkGroups[1];
    assertNotNull(group, "the smooth base color texture picks linear filtering");
    assertFrameIsValid();
    assertSame(group, full.frameworkGroups[1], "nothing is rebuilt while nothing changes");
    full.setTexture(FlixelMaterial.TextureSlot.OCCLUSION, null);
    assertFrameIsValid();
    assertNotSame(group, full.frameworkGroups[1], "a new texture rebuilds the bind group");

    scene.setLinearFog(1f, 10f);
    scene.setRetro(true);
    assertFrameIsValid();
    scene.setRetro(false);
    for (FlixelMaterial material : materials) {
      material.destroy();
    }
    plain.destroy();
    tangents.destroy();
    color.destroy();
    normal.destroy();
    data.destroy();
  }

  @Test
  void pipelinesAreBuiltOnceAndReusedEveryFrame() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial lit = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelMaterial unlit = FlixelMaterial.unlit(FlixelColor.WHITE);
    for (int i = 0; i < 10; i++) {
      scene.add(new FlixelModel(mesh, i % 2 == 0 ? lit : unlit, i, 0f, 0f));
    }
    renderFrame();
    int pipelines = renderer().getPipelineCount();
    assertTrue(pipelines >= 2);
    renderFrame();
    renderFrame();
    assertEquals(pipelines, renderer().getPipelineCount(), "no pipeline was built again");
    lit.setDoubleSided(true);
    renderFrame();
    assertEquals(pipelines + 1, renderer().getPipelineCount(), "culling is part of the pipeline key");
    mesh.destroy();
    lit.destroy();
    unlit.destroy();
  }

  @Test
  void resizingTheSceneOrTheRenderScaleRecreatesTheTargets() {
    scene.add(new FlixelModel(FlixelMesh.box(1f), new FlixelMaterial()));
    renderFrame();
    GpuTexture depth = scene.getDepthTexture();
    FlixelTexture color = scene.getTexture();
    renderFrame();
    assertSame(depth, scene.getDepthTexture(), "an unchanged size keeps the targets");
    assertSame(color, scene.getTexture());

    scene.setSize(200f, 100f);
    assertFrameIsValid();
    assertNotSame(depth, scene.getDepthTexture(), "the depth target follows the new size");
    assertNotSame(color, scene.getTexture());
    assertEquals(200, scene.getTargetWidth());
    assertEquals(100, scene.getTargetHeight());
    assertEquals(2f, scene.getCamera().getAspect(), 1e-6f);

    gpu.setRenderScale(0.5f);
    assertFrameIsValid();
    assertEquals(100, scene.getTargetWidth());
    assertEquals(50, scene.getTargetHeight());
  }

  @Test
  void aFixedResolutionSizesTheTargetsAndPickingStillHitsTheCenter() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = FlixelMaterial.unlit(FlixelColor.RED);
    FlixelModel box = new FlixelModel(mesh, material);
    scene.add(box);
    scene.setResolution(40, 30);
    gpu.setRenderScale(2f);
    assertFrameIsValid();
    assertEquals(40, scene.getTargetWidth());
    assertEquals(30, scene.getTargetHeight());
    GpuTexture depth = scene.getDepthTexture();
    FlixelTexture color = scene.getTexture();
    assertEquals(40, color.getWidth());
    assertFrameIsValid();
    assertSame(depth, scene.getDepthTexture(), "the targets are kept while the resolution stays the same");
    assertSame(color, scene.getTexture());
    assertEquals(160f / 120f, scene.getCamera().getAspect(), 1e-6f, "the aspect ratio comes from the scene's size");

    FlixelRaycastHit hit = new FlixelRaycastHit();
    assertTrue(scene.raycastScreen(80f, 60f, null, true, hit));
    assertSame(box, hit.getObject());
    assertFalse(scene.raycastScreen(2f, 2f, null, true, hit));

    scene.setAntialiasing(true);
    gpu.getDevice().pushErrorScope(GpuErrorFilter.VALIDATION);
    gpu.beginFrame();
    manager().render(gpu);
    FlixelGpuBatch batch = (FlixelGpuBatch) gpu.getBatch();
    batch.setProjection(new FlixelMatrix().setToOrtho2DYDown(0, 0, 320, 240, true));
    batch.begin();
    scene.draw(batch);
    batch.end();
    gpu.endFrame();
    assertNull(popValidationError());
    assertFalse(color.isSmooth(), "a fixed resolution is scaled up with sharp pixels, even with antialiasing on");

    scene.clearResolution();
    assertFrameIsValid();
    assertEquals(320, scene.getTargetWidth());
    assertEquals(240, scene.getTargetHeight());
    mesh.destroy();
    material.destroy();
  }

  @Test
  void foggedBuiltInAndCustomShadersDrawWithoutValidationErrors() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelShader3d foggy = new FlixelShader3d(TestShaders.FOGGY, "foggy");
    FlixelMaterial custom = new FlixelMaterial(foggy);
    FlixelMaterial lit = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelMaterial unlit = FlixelMaterial.unlit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    scene.add(new FlixelModel(mesh, custom, -1.5f, 0f, 0f));
    scene.add(new FlixelModel(mesh, lit));
    scene.add(new FlixelModel(mesh, unlit, 1.5f, 0f, 0f));
    scene.setLinearFog(1f, 8f).setFogColor(FlixelColor.GRAY);
    assertFrameIsValid();
    assertTrue(foggy.isValid());
    assertEquals(3, renderer().getFrameDraws());
    scene.setExponentialFog(0.3f);
    assertFrameIsValid();
    scene.clearFog();
    assertFrameIsValid();
    assertEquals(3, renderer().getFrameDraws());
    foggy.destroy();
    mesh.destroy();
    custom.destroy();
    lit.destroy();
    unlit.destroy();
  }

  @Test
  void theExternalPassIsGivenBackEvenWhenAChildThrows() {
    scene.add(new FlixelBasic3d() {
      @Override
      public void draw3d(@NotNull FlixelRenderer3d renderer) {
        throw new IllegalStateException("boom");
      }
    });
    gpu.beginFrame();
    assertThrows(IllegalStateException.class, () -> manager().render(gpu));
    assertFalse(gpu.isExternalPassActive());
    gpu.endFrame();
    scene.getMembers().clear();
    assertFrameIsValid();
  }

  @Test
  void theFinishedImageIsDrawnThroughTheBatch() {
    scene.add(new FlixelModel(FlixelMesh.sphere(1f), FlixelMaterial.lit(FlixelColor.WHITE)));
    scene.setAntialiasing(true);
    scene.getColor().setAlpha(0.5f);
    gpu.getDevice().pushErrorScope(GpuErrorFilter.VALIDATION);
    gpu.beginFrame();
    manager().render(gpu);
    FlixelGpuBatch batch = (FlixelGpuBatch) gpu.getBatch();
    batch.setProjection(new FlixelMatrix().setToOrtho2DYDown(0, 0, 320, 240, true));
    batch.begin();
    scene.draw(batch);
    batch.end();
    gpu.endFrame();
    assertNull(popValidationError());
    assertTrue(gpu.getStats().draws >= 1, "the scene's quad reached the 2D renderer");
    assertTrue(scene.getTexture().isSmooth());
  }

  @Test
  void aFrameWithTooManyObjectsGrowsTheUniformRingForTheNextFrame() {
    FlixelMesh mesh = FlixelMesh.box(0.1f);
    FlixelMaterial material = new FlixelMaterial();
    scene.setFrustumCulling(false);
    int count = 1500;
    for (int i = 0; i < count; i++) {
      scene.add(new FlixelModel(mesh, material, i * 0.01f, 0f, 0f));
    }
    long before = renderer().getRingBytes();
    renderFrame();
    assertTrue(renderer().getFrameDraws() < count, "the first frame ran out of room");
    assertFrameIsValid();
    assertTrue(renderer().getRingBytes() > before);
    assertEquals(count, renderer().getFrameDraws(), "the grown ring fits every object");
    mesh.destroy();
    material.destroy();
  }

  @Test
  void aShaderTheGpuRejectsStopsDrawing() {
    FlixelShader3d broken = new FlixelShader3d(TestShaders.BROKEN, "broken");
    assertTrue(broken.isValid(), "the text itself follows the contract");
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = new FlixelMaterial(broken);
    scene.add(new FlixelModel(mesh, material));
    gpu.getDevice().pushErrorScope(GpuErrorFilter.VALIDATION);
    renderFrame();
    popValidationError();
    long deadline = System.nanoTime() + 5_000_000_000L;
    while (broken.isValid() && System.nanoTime() < deadline) {
      instance.processEvents();
    }
    assertFalse(broken.isValid());
    assertFrameIsValid();
    assertEquals(0, renderer().getFrameDraws());
    material.destroy();
    mesh.destroy();
  }

  @Test
  void aHiddenOrIdleSceneIsNotRenderedUntilACameraDrawsItAgain() {
    scene.add(new FlixelModel(FlixelMesh.box(1f), new FlixelMaterial()));
    scene.setVisible(false);
    FlixelGpuBatch batch = (FlixelGpuBatch) gpu.getBatch();
    for (int i = 0; i <= FlixelScene3dManager.IDLE_FRAMES; i++) {
      gpu.beginFrame();
      manager().draw(batch);
      gpu.endFrame();
    }
    assertNull(scene.getTexture(), "a hidden scene is not rendered");
    scene.setVisible(true);
    gpu.beginFrame();
    manager().draw(batch);
    gpu.endFrame();
    assertNull(scene.getTexture(), "no camera drew the scene for a while, so it is idle");

    scene.draw(batch);
    gpu.beginFrame();
    manager().draw(batch);
    gpu.endFrame();
    assertNotNull(scene.getTexture(), "being drawn again wakes the scene up");
  }

  @Test
  void aDeviceChangeRebuildsTheRendererObjects() {
    scene.add(new FlixelModel(FlixelMesh.box(1f), new FlixelMaterial()));
    renderFrame();
    int generation = renderer().getGeneration();
    renderer().dispose();
    assertFrameIsValid();
    assertEquals(generation + 1, renderer().getGeneration());
    assertEquals(1, renderer().getFrameDraws());
  }

  @Test
  void culledMeshesAreNotRecorded() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = FlixelMaterial.lit(FlixelColor.WHITE);
    scene.add(new FlixelModel(mesh, material));
    scene.add(new FlixelModel(mesh, material, 0f, 0f, 30f));
    scene.add(new FlixelModel(mesh, material, -500f, 0f, 0f));
    assertFrameIsValid();
    assertEquals(1, renderer().getFrameDraws());
    assertEquals(1, scene.getDrawnCount());
    assertEquals(2, scene.getCulledCount());
    scene.setFrustumCulling(false);
    assertFrameIsValid();
    assertEquals(3, renderer().getFrameDraws());
    assertEquals(0, scene.getCulledCount());
    mesh.destroy();
    material.destroy();
  }

  @Test
  void everyAlphaModeDrawsWithBuiltInAndCustomShaders() {
    FlixelShader3d[] shaders = {
        FlixelShader3d.unlit(),
        FlixelShader3d.lit(),
        new FlixelShader3d(TestShaders.TINT, "tint"),
        new FlixelShader3d(TestShaders.WAVE, "wave"),
        new FlixelShader3d(TestShaders.STRUCT_OUTPUT, "struct output"),
    };
    FlixelMesh mesh = FlixelMesh.box(1f);
    int count = 0;
    for (FlixelShader3d shader : shaders) {
      for (FlixelMaterial.AlphaMode mode : FlixelMaterial.AlphaMode.values()) {
        FlixelMaterial material = new FlixelMaterial(shader).setAlphaMode(mode).setAlphaCutoff(0.3f)
            .setDoubleSided(count % 2 == 0);
        material.getColor().setAlpha(0.5f);
        scene.add(new FlixelModel(mesh, material, (count % 5) * 0.2f - 0.5f, 0f, -count * 0.1f));
        count++;
      }
    }
    assertFrameIsValid();
    assertEquals(count, renderer().getFrameDraws());
    for (FlixelShader3d shader : shaders) {
      assertTrue(shader.isValid(), shader.getLabel());
    }
    for (int i = 2; i < shaders.length; i++) {
      shaders[i].destroy();
    }
    mesh.destroy();
  }

  @Test
  void toonMaterialsDrawWithEveryAlphaModeTexturesAndFogWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(2, 2);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelMesh mesh = FlixelMesh.sphere(0.5f);
    int count = 0;
    for (FlixelMaterial.AlphaMode mode : FlixelMaterial.AlphaMode.values()) {
      FlixelMaterial plain = FlixelMaterial.toon(FlixelColor.ORANGE).setAlphaMode(mode);
      FlixelMaterial textured = FlixelMaterial.toon(FlixelColor.WHITE).setTexture(texture).setAlphaMode(mode)
          .setBands(4).setRimLight(FlixelColor.CYAN, 0.8f).setRimWidth(0.4f);
      scene.add(new FlixelModel(mesh, plain, count * 0.3f - 1f, 0f, 0f));
      scene.add(new FlixelModel(mesh, textured, count * 0.3f - 1f, 1f, 0f));
      count += 2;
    }
    scene.setLinearFog(1f, 8f);
    assertFrameIsValid();
    assertEquals(count, renderer().getFrameDraws());
    assertTrue(FlixelShader3d.toon().isValid());
    scene.setExponentialFog(0.2f);
    FlixelMaterial first = FlixelMaterial.toon(FlixelColor.RED).setBands(1);
    scene.add(new FlixelModel(mesh, first, 0f, -1f, 0f));
    assertFrameIsValid();
    first.setBands(6).getRimColor().set(FlixelColor.YELLOW);
    assertFrameIsValid();
    assertEquals(count + 1, renderer().getFrameDraws());
    texture.destroy();
    mesh.destroy();
  }

  @Test
  void outlinedMeshesDrawASecondTimeWithFrontFacesCulledWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(2, 2);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelMesh sphere = FlixelMesh.sphere(0.5f);
    FlixelMaterial meters = FlixelMaterial.toon(FlixelColor.ORANGE).setOutline(FlixelColor.BLACK, 0.05f);
    FlixelMaterial pixels = FlixelMaterial.lit(FlixelColor.WHITE).setTexture(texture)
        .setAlphaMode(FlixelMaterial.AlphaMode.MASK).setOutlinePixels(FlixelColor.BLUE, 2f);
    FlixelMaterial glass = FlixelMaterial.lit(FlixelColor.CYAN).setAlphaMode(FlixelMaterial.AlphaMode.BLEND)
        .setOutline(FlixelColor.BLACK, 0.05f);
    FlixelMaterial custom = new FlixelMaterial(new FlixelShader3d(TestShaders.TINT, "tint")).setUniform("amount", 0.5f)
        .setOutline(FlixelColor.RED, 0.02f);
    scene.add(new FlixelModel(sphere, meters, -1f, 0f, 0f));
    scene.add(new FlixelModel(sphere, pixels, 0f, 0f, 0f).setScale(-1f, 1f, 1f));
    scene.add(new FlixelModel(sphere, glass, 1f, 0f, 0f));
    scene.add(new FlixelModel(sphere, custom, 0f, 1f, 0f));
    scene.setLinearFog(1f, 8f);
    assertFrameIsValid();
    assertEquals(4 + 3, renderer().getFrameDraws(), "every mesh but the blended one is drawn twice");
    assertEquals(3, renderer().getOutlineCount());
    FlixelShader3d hull = FlixelShader3d.outline();
    assertTrue(hull.isValid());
    assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_FRONT, false,
        FlixelMaterial.AlphaMode.OPAQUE)));
    assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_FRONT, true,
        FlixelMaterial.AlphaMode.MASK)), "the mirrored model's outline swaps its front faces");
    assertFalse(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_FRONT, false,
        FlixelMaterial.AlphaMode.BLEND)), "blended meshes never get an outline");
    int built = renderer().getPipelineCount();
    scene.setResolution(64, 48);
    assertFrameIsValid();
    assertEquals(built, renderer().getPipelineCount(), "outline pipelines are reused every frame");
    custom.getShader().destroy();
    texture.destroy();
    sphere.destroy();
  }

  @Test
  void snappingAndAffineMappingDrawBuiltInSpriteAndCustomShadersWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(4, 4);
    image.fill(0xFFFFFFFF);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelMesh box = FlixelMesh.box(1f);
    FlixelShader3d retro = new FlixelShader3d(TestShaders.RETRO, "retro");
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    scene.add(new FlixelModel(box, FlixelMaterial.lit(FlixelColor.WHITE).setTexture(texture), -1f, 0f, 0f));
    scene.add(new FlixelModel(box, FlixelMaterial.toon(FlixelColor.WHITE).setOutline(FlixelColor.BLACK, 0.05f)));
    scene.add(new FlixelModel(box, new FlixelMaterial(retro).setTexture(texture), 1f, 0f, 0f));
    scene.add(new FlixelModel(box, new FlixelMaterial(wave), 0f, 1f, 0f));
    FlixelGraphic sheet = new FlixelGraphic(Flixel.assets, "test://retro-sheet", gpu.createTexture(image));
    scene.add(new FlixelSprite3d(0f, -1f, 0f).loadGraphic(sheet.retain(), 2, 2));
    scene.setResolution(80, 60).setVertexSnapping(true).setAffineMapping(true);
    assertFrameIsValid();
    assertTrue(retro.isValid());
    assertTrue(wave.isValid(), "a vs_main that leaves affineUv at zero still compiles");
    scene.setVertexSnapping(false);
    assertFrameIsValid();
    scene.setAffineMapping(false).setVertexSnapping(true);
    assertFrameIsValid();
    retro.destroy();
    wave.destroy();
    texture.destroy();
    box.destroy();
  }

  @Test
  void ditheringAndALowColorDepthDrawEveryKindOfShaderWithoutValidationErrors() {
    FlixelShader3d[] shaders = {
        FlixelShader3d.unlit(),
        FlixelShader3d.lit(),
        FlixelShader3d.toon(),
        new FlixelShader3d(TestShaders.TINT, "tint"),
        new FlixelShader3d(TestShaders.UV_ONLY, "uv only"),
        new FlixelShader3d(TestShaders.DITHERED_STRUCT, "dithered struct"),
        new FlixelShader3d(TestShaders.RETRO, "retro"),
    };
    FlixelMesh mesh = FlixelMesh.sphere(0.4f);
    int count = 0;
    for (FlixelShader3d shader : shaders) {
      for (FlixelMaterial.AlphaMode mode : FlixelMaterial.AlphaMode.values()) {
        FlixelMaterial material = new FlixelMaterial(shader).setAlphaMode(mode).setOutline(FlixelColor.BLACK, 0.02f);
        scene.add(new FlixelModel(mesh, material, (count % 7) * 0.3f - 1f, count / 7 * 0.3f - 0.5f, 0f));
        count++;
      }
    }
    scene.setColorDepth(5).setDithering(true).setLinearFog(1f, 6f);
    assertFrameIsValid();
    for (FlixelShader3d shader : shaders) {
      assertTrue(shader.isValid(), shader.getLabel());
    }
    assertFalse(shaders[5].handlesAlpha(), "a struct output calls flixel3d_dither(...) itself");
    scene.setDithering(false);
    assertFrameIsValid();
    scene.setColorDepth(FlixelScene3d.FULL_COLOR_DEPTH).setDithering(true);
    assertFrameIsValid();
    for (int i = 3; i < shaders.length; i++) {
      shaders[i].destroy();
    }
    mesh.destroy();
  }

  @Test
  void theRetroPresetDrawsAndNearestFilteringKeepsABindGroupPerFilter() {
    FlixelImage image = new FlixelImage(4, 4);
    image.fill(0xFFFFFFFF);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelMesh box = FlixelMesh.box(1f);
    FlixelMaterial smooth = FlixelMaterial.toon(FlixelColor.WHITE).setTexture(texture)
        .setFilter(FlixelMaterial.TextureFilter.LINEAR).setOutline(FlixelColor.BLACK, 0.05f);
    scene.add(new FlixelModel(box, smooth));
    FlixelScene3d plain = new FlixelScene3d(0f, 0f, 64f, 48f);
    plain.add(new FlixelModel(box, smooth));
    try {
      scene.setRetro(true);
      assertFrameIsValid();
      assertEquals(320, scene.getTargetWidth(), "a 4:3 scene gets 320 x 240 pixels");
      assertEquals(FlixelScene3d.RETRO_HEIGHT, scene.getTargetHeight());
      assertNotNull(smooth.frameworkGroups[0], "the retro scene samples with nearest filtering");
      assertNotNull(smooth.frameworkGroups[1], "the plain scene keeps its linear filtering");
      Object nearest = smooth.frameworkGroups[0];
      Object linear = smooth.frameworkGroups[1];
      assertFrameIsValid();
      assertSame(nearest, smooth.frameworkGroups[0], "nothing is rebuilt the next frame");
      assertSame(linear, smooth.frameworkGroups[1]);
      scene.setRetro(false);
      assertFrameIsValid();
      assertSame(linear, smooth.frameworkGroups[1]);
    } finally {
      plain.destroy();
      texture.destroy();
      box.destroy();
    }
  }

  @Test
  void changingAMaterialsAlphaModeChangesItsPipeline() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    // A shader of its own, so pipelines that other tests built for the built-in ones do not count.
    FlixelShader3d shader = new FlixelShader3d(TestShaders.FOGGY, "alpha modes");
    FlixelMaterial material = new FlixelMaterial(shader);
    scene.add(new FlixelModel(mesh, material));
    renderFrame();
    int pipelines = renderer().getPipelineCount();
    material.setAlphaMode(FlixelMaterial.AlphaMode.MASK);
    assertFrameIsValid();
    assertEquals(pipelines + 1, renderer().getPipelineCount(), "masking is part of the pipeline key");
    material.setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    assertFrameIsValid();
    assertEquals(pipelines + 2, renderer().getPipelineCount(), "blending is part of the pipeline key");
    material.setAlphaMode(FlixelMaterial.AlphaMode.OPAQUE).setAlphaCutoff(0.9f);
    assertFrameIsValid();
    assertEquals(pipelines + 2, renderer().getPipelineCount(), "going back reuses the first pipeline");
    mesh.destroy();
    material.destroy();
    shader.destroy();
  }

  @Test
  void aMirroredModelDrawsWithItsOwnPipeline() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelModel model = new FlixelModel(mesh, material);
    scene.add(model);
    renderFrame();
    int pipelines = renderer().getPipelineCount();
    model.setScale(-1f, 1f, 1f);
    assertFrameIsValid();
    assertEquals(1, renderer().getFrameDraws());
    assertEquals(pipelines + 1, renderer().getPipelineCount(), "a mirrored mesh winds the other way around");
    material.setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    assertFrameIsValid();
    assertEquals(pipelines + 2, renderer().getPipelineCount());
    model.setScale(1f);
    material.setAlphaMode(FlixelMaterial.AlphaMode.OPAQUE);
    assertFrameIsValid();
    assertEquals(pipelines + 2, renderer().getPipelineCount(), "unmirrored again, the first pipeline is reused");
    mesh.destroy();
    material.destroy();
  }

  @Test
  void theAlphaBlendModeAndSponzaSampleModelsRecordWithoutValidationErrors() {
    Path models = Paths.get("..", "test-models");
    String[] paths = { "AlphaBlendModeTest/glTF/AlphaBlendModeTest.gltf", "Sponza/glTF/Sponza.gltf" };
    assumeTrue(Files.isRegularFile(models.resolve(paths[0])) && Files.isRegularFile(models.resolve(paths[1])),
        "The sample models are not downloaded into test-models/.");
    FlixelAssetManager savedAssets = Flixel.assets;
    Flixel.assets = TestGltf.assets(models);
    gpu.setImageDecoder(TestGltf::decode);
    try {
      FlixelModel alpha = new FlixelModel().loadModel(TestGltf.file(models, paths[0]));
      FlixelModelData data = alpha.getModelData();
      assertNotNull(data);
      int blended = 0;
      int masked = 0;
      for (int i = 0; i < data.getMaterialCount(); i++) {
        FlixelMaterial.AlphaMode mode = data.getMaterial(i).getAlphaMode();
        blended += mode == FlixelMaterial.AlphaMode.BLEND ? 1 : 0;
        masked += mode == FlixelMaterial.AlphaMode.MASK ? 1 : 0;
      }
      assertTrue(blended > 0 && masked > 0, "the file uses every alpha mode");
      scene.add(alpha);
      scene.getCamera().setPosition(0f, 1f, 6f).lookAt(0f, 1f, 0f);
      assertFrameIsValid();
      assertTrue(renderer().getFrameDraws() > 0);

      alpha.kill();
      FlixelModel sponza = new FlixelModel().loadModel(TestGltf.file(models, paths[1]));
      scene.add(sponza);
      scene.getCamera().setPosition(-8f, 2f, 0f).lookAt(8f, 3f, 0f);
      assertFrameIsValid();
      assertTrue(renderer().getFrameDraws() > 0);
      assertTrue(scene.getCulledCount() > 0, "the part of the palace behind the camera is culled");
    } finally {
      gpu.setImageDecoder(null);
      Flixel.assets = savedAssets;
      renderer().dispose();
    }
  }

  @Test
  void theDamagedHelmetAndMetalRoughSpheresRecordWithoutValidationErrors() {
    Path models = Paths.get("..", "test-models");
    String[] paths = { "DamagedHelmet/glTF-Binary/DamagedHelmet.glb", "MetalRoughSpheres/glTF/MetalRoughSpheres.gltf" };
    assumeTrue(Files.isRegularFile(models.resolve(paths[0])) && Files.isRegularFile(models.resolve(paths[1])),
        "The sample models are not downloaded into test-models/.");
    FlixelAssetManager savedAssets = Flixel.assets;
    Flixel.assets = TestGltf.assets(models);
    gpu.setImageDecoder(TestGltf::decode);
    try {
      FlixelModel helmet = new FlixelModel().loadModel(TestGltf.file(models, paths[0]));
      FlixelModelData data = helmet.getModelData();
      assertNotNull(data);
      assertTrue(data.getPrimitive(0).hasTangents());
      scene.add(helmet);
      scene.addLight(FlixelLight.point(1f, 1f, 2f).setIntensity(6f));
      scene.addLight(FlixelLight.spot(0f, 2f, 2f, 0f, -1f, -1f, 10f, 35f).setIntensity(12f));
      scene.getCamera().setPosition(0f, 0f, 3f).lookAt(0f, 0f, 0f);
      assertFrameIsValid();
      assertEquals(1, renderer().getFrameDraws());
      assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(FlixelShader3d.pbr(),
          FlixelRenderer3d.LAYOUT_TANGENT, FlixelRenderer3d.CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE)));

      helmet.kill();
      FlixelModel spheres = new FlixelModel().loadModel(TestGltf.file(models, paths[1]));
      scene.add(spheres);
      scene.getCamera().setPosition(0f, 0f, 20f).lookAt(0f, 0f, 0f);
      assertFrameIsValid();
      assertTrue(renderer().getFrameDraws() > 0);
    } finally {
      gpu.setImageDecoder(null);
      Flixel.assets = savedAssets;
      renderer().dispose();
    }
  }

  @Test
  void shadowsDrawEveryKindOfMaterialAndAlphaModeWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(4, 4);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelGraphic sheet = new FlixelGraphic(Flixel.assets, "test://shadow-sheet", gpu.createTexture(image));
    FlixelShader3d tint = new FlixelShader3d(TestShaders.TINT, "tint");
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    FlixelShader3d struct = new FlixelShader3d(TestShaders.STRUCT_OUTPUT, "struct output");
    FlixelMesh plain = FlixelMesh.box(1f);
    FlixelMesh tangents = FlixelMesh.sphere(0.5f, 8, 4).generateTangents();
    FlixelShader3d[] shaders = { FlixelShader3d.unlit(), FlixelShader3d.lit(), FlixelShader3d.toon(),
        FlixelShader3d.pbr(), tint, wave, struct };
    int casters = 0;
    int count = 0;
    for (FlixelShader3d shader : shaders) {
      for (FlixelMaterial.AlphaMode mode : FlixelMaterial.AlphaMode.values()) {
        FlixelMaterial material = new FlixelMaterial(shader).setAlphaMode(mode).setDoubleSided(count % 2 == 0)
            .setTexture(texture);
        FlixelModel model = new FlixelModel(count % 3 == 0 ? tangents : plain, material, (count % 5) - 2f, 0f,
            -count * 0.2f);
        if (count % 4 == 1) {
          model.setScale(-1f, 1f, 1f);
        }
        if (count % 6 == 5) {
          model.setReceiveShadows(false);
        }
        scene.add(model);
        if (mode != FlixelMaterial.AlphaMode.BLEND) {
          casters++;
        }
        count++;
      }
    }
    scene.add(new FlixelModel(FlixelMesh.plane(20f, 20f), FlixelMaterial.lit(FlixelColor.WHITE), 0f, -1f, 0f));
    casters++;
    count++;
    scene.add(new FlixelSprite3d(0f, 0f, 1f).loadGraphic(sheet.retain(), 2, 2).setLit(true));
    casters++;
    count++;
    scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
    assertFrameIsValid();
    assertEquals(count, renderer().getFrameDraws());
    assertEquals(casters, renderer().getShadowFrameDraws());
    assertTrue(renderer().hasShadowPipeline(false, FlixelRenderer3d.CULL_BACK, false));
    assertTrue(renderer().hasShadowPipeline(false, FlixelRenderer3d.CULL_BACK, true));
    assertTrue(renderer().hasShadowPipeline(true, FlixelRenderer3d.CULL_NONE, false), "the sprite cuts out");
    for (FlixelShader3d shader : shaders) {
      assertTrue(shader.isValid(), shader.getLabel());
    }

    scene.setRetro(true).setLinearFog(2f, 10f);
    assertFrameIsValid();
    assertEquals(casters, renderer().getShadowFrameDraws());
    scene.getLights().get(0).setCastShadows(false);
    assertFrameIsValid();
    assertEquals(0, renderer().getShadowFrameDraws());
    assertEquals(count, renderer().getFrameDraws());
    tint.destroy();
    wave.destroy();
    struct.destroy();
    plain.destroy();
    tangents.destroy();
    texture.destroy();
  }

  @Test
  void theShadowMapIsOnlyRecreatedWhenItsSizeChanges() {
    scene.add(new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE)));
    FlixelLight sun = scene.getLights().get(0).setCastShadows(true).setShadowMapSize(512);
    assertFrameIsValid();
    GpuTexture first = renderer().getShadowTexture();
    assertEquals(512, renderer().getShadowTextureSize());
    assertFrameIsValid();
    assertSame(first, renderer().getShadowTexture(), "the same size keeps the same texture");
    sun.setShadowMapSize(256);
    assertFrameIsValid();
    assertSame(first, renderer().getShadowTexture(), "a smaller map uses a corner of the texture for a frame");
    assertFrameIsValid();
    assertEquals(256, renderer().getShadowTextureSize(), "then the texture shrinks");
    assertNotSame(first, renderer().getShadowTexture());
    GpuTexture second = renderer().getShadowTexture();
    sun.setShadowMapSize(1024);
    assertFrameIsValid();
    assertEquals(1024, renderer().getShadowTextureSize(), "a larger map grows the texture right away");
    assertNotSame(second, renderer().getShadowTexture());
    sun.setCastShadows(false);
    assertFrameIsValid();
    assertFrameIsValid();
    assertEquals(1, renderer().getShadowTextureSize(), "without shadows only a placeholder pixel is kept");
  }

  @Test
  void twoScenesWithDifferentShadowMapSizesShareOneTexture() {
    FlixelScene3d other = new FlixelScene3d(0f, 0f, 80f, 60f);
    try {
      other.getCamera().setPosition(0f, 4f, 4f).lookAt(0f, 0f, 0f);
      FlixelMaterial paint = FlixelMaterial.toon(FlixelColor.ORANGE);
      scene.add(new FlixelModel(FlixelMesh.box(1f), paint));
      other.add(new FlixelModel(FlixelMesh.sphere(0.5f), paint));
      other.add(new FlixelModel(FlixelMesh.plane(8f, 8f), FlixelMaterial.pbr(FlixelColor.GRAY), 0f, -0.5f, 0f));
      scene.getLights().get(0).setCastShadows(true).setShadowMapSize(128);
      other.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
      assertFrameIsValid();
      assertFrameIsValid();
      assertEquals(256, renderer().getShadowTextureSize());
      assertEquals(3, renderer().getShadowFrameDraws());
      scene.getLights().get(0).setCastShadows(false);
      other.getLights().get(0).setCastShadows(false);
      assertFrameIsValid();
      assertFrameIsValid();
      assertEquals(1, renderer().getShadowTextureSize());
    } finally {
      other.destroy();
    }
  }

  @Test
  void theFrameNamesTheShadowCastingLightAndEachDrawSaysWhetherItReceivesShadows() {
    FlixelModel model = new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE));
    scene.add(model);
    FlixelLight sun = scene.getLights().get(0);
    scene.addLight(FlixelLight.directional(0f, -1f, 0f).setCastShadows(true).setShadowBias(0.05f)
        .setShadowSlopeBias(3f).setShadowMapSize(64));
    assertFrameIsValid();
    int at = FlixelWgsl3d.SHADOW_OFFSET;
    assertEquals(1, renderer().getFrameWord(at + 64), "the second light casts the shadows");
    assertEquals(0, renderer().getFrameWord(at + 68), "a directional map is orthographic");
    assertEquals(1f / 64f, Float.intBitsToFloat(renderer().getFrameWord(at + 72)), 1e-7f);
    assertEquals(1f, Float.intBitsToFloat(renderer().getFrameWord(at + 76)), 1e-7f);
    assertEquals(0.05f, Float.intBitsToFloat(renderer().getFrameWord(at + 84)), 1e-7f);
    assertEquals(3f, Float.intBitsToFloat(renderer().getFrameWord(at + 88)), 1e-7f);
    assertEquals(1, renderer().getObjectWord(FlixelWgsl3d.RECEIVE_SHADOWS_OFFSET));
    model.setReceiveShadows(false);
    assertFrameIsValid();
    assertEquals(0, renderer().getObjectWord(FlixelWgsl3d.RECEIVE_SHADOWS_OFFSET));
    sun.setCastShadows(true);
    assertFrameIsValid();
    assertEquals(0, renderer().getFrameWord(at + 64), "the first shadow-casting directional light wins");
    sun.setCastShadows(false);
    scene.getLights().get(1).setCastShadows(false);
    assertFrameIsValid();
    assertEquals(-1, renderer().getFrameWord(at + 64), "no light casts shadows");
  }

  @Test
  void aSpotLightCastsShadowsOnEveryKindOfMaterialWithoutValidationErrors() {
    scene.getLights().get(0).setCastShadows(false);
    scene.addLight(FlixelLight.spot(0f, 3f, 0f, 0f, -1f, 0f, 20f, 35f).setIntensity(10f).setRange(10f)
        .setCastShadows(true).setShadowMapSize(128));
    FlixelMesh box = FlixelMesh.box(0.5f);
    scene.add(new FlixelModel(box, FlixelMaterial.lit(FlixelColor.WHITE), 0f, 1f, 0f));
    scene.add(new FlixelModel(box, FlixelMaterial.toon(FlixelColor.RED), 1f, 0f, 0f));
    scene.add(new FlixelModel(box, FlixelMaterial.pbr(FlixelColor.GREEN).setAlphaMode(FlixelMaterial.AlphaMode.MASK),
        -1f, 0f, 0f));
    scene.add(new FlixelModel(FlixelMesh.plane(6f, 6f), FlixelMaterial.lit(FlixelColor.GRAY), 0f, -0.5f, 0f));
    assertFrameIsValid();
    assertEquals(4, renderer().getShadowFrameDraws());
    assertEquals(1, renderer().getFrameWord(FlixelWgsl3d.SHADOW_OFFSET + 64), "the spot light is the second light");
    assertEquals(1, renderer().getFrameWord(FlixelWgsl3d.SHADOW_OFFSET + 68), "its map is a perspective one");
    scene.getLights().get(1).setCastShadows(false);
    assertFrameIsValid();
    box.destroy();
  }
}
