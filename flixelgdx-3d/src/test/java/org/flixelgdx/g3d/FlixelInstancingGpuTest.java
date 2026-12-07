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
import org.flixelgdx.backend.gpu.FlixelGpuBootstrap;
import org.flixelgdx.backend.gpu.FlixelGpuGraphics;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.graphics.FlixelImage;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.logging.FlixelDefaultLogger;
import org.flixelgdx.logging.FlixelLogMode;
import org.flixelgdx.logging.FlixelLogger;
import org.flixelgdx.util.FlixelColor;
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
import io.github.stringdotjar.jwebgpu.JWebGpu;
import io.github.stringdotjar.jwebgpu.ffm.JWebGpuFfm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Draws instanced models and sprite batches on Dawn's null backend, a fake GPU that validates every command like a real
 * one but draws nothing. The tests are skipped on a machine jwebgpu has no Dawn library for.
 */
class FlixelInstancingGpuTest {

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
    scene.getCamera().setPosition(0f, 1f, 5f).lookAt(0f, 1f, 0f);
  }

  @AfterEach
  void destroyScene() {
    scene.destroy();
    Flixel.log = savedLog;
    // Start the next test with an empty pipeline cache, as if this one never ran.
    renderer().dispose();
  }

  private static FlixelRenderer3d renderer() {
    return FlixelScene3dManager.get().getRenderer();
  }

  private static void renderFrame() {
    gpu.beginFrame();
    FlixelScene3dManager.get().render(gpu);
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

  private static FlixelInstancedModel forest(FlixelMesh mesh, FlixelMaterial material, int count, float z) {
    FlixelInstancedModel model = new FlixelInstancedModel(mesh, material);
    for (int i = 0; i < count; i++) {
      model.addInstance((i % 10) * 0.4f - 2f, 0f, z - (i / 10) * 0.4f, i * 17f, 0.3f);
      model.setInstanceColor(i, 1f, i % 2, 1f, 0.5f + (i % 3) * 0.25f);
    }
    return model;
  }

  @Test
  void manyInstancesAreOneDrawCommandWithEveryKindOfMaterialWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(2, 2);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelShader3d own = new FlixelShader3d(TestShaders.INSTANCED, "instanced");
    FlixelMaterial[] materials = {
        FlixelMaterial.unlit(FlixelColor.WHITE),
        FlixelMaterial.lit(FlixelColor.WHITE),
        FlixelMaterial.toon(FlixelColor.WHITE).setOutline(FlixelColor.BLACK, 0.02f),
        FlixelMaterial.pbr(FlixelColor.WHITE).setDoubleSided(true),
        FlixelMaterial.lit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.MASK).setTexture(texture),
        FlixelMaterial.unlit(FlixelColor.RED).setAlphaMode(FlixelMaterial.AlphaMode.BLEND),
        new FlixelMaterial(own),
    };
    int draws = 0;
    for (int m = 0; m < materials.length; m++) {
      for (boolean tangents : new boolean[] { false, true }) {
        FlixelMesh mesh = tangents ? FlixelMesh.sphere(0.5f).generateTangents() : FlixelMesh.box(1f);
        scene.add(forest(mesh, materials[m], 50, -draws * 0.5f));
        draws++;
      }
    }
    FlixelInstancedModel mirrored = forest(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE), 20, 0f);
    mirrored.setScale(-1f, 1f, 1f);
    scene.add(mirrored);
    draws++;
    scene.setLinearFog(1f, 30f);
    assertFrameIsValid();
    assertEquals(draws, renderer().getFrameDraws(), "one draw per instanced model, and no outline");
    for (int layout = FlixelRenderer3d.LAYOUT_INSTANCED; layout <= FlixelRenderer3d.LAYOUT_INSTANCED_TANGENT;
        layout++) {
      assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(FlixelShader3d.lit(), layout,
          FlixelRenderer3d.CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE)), "layout " + layout);
    }
    assertTrue(own.isValid());
    scene.setRetro(true);
    assertFrameIsValid();
    scene.setRetro(false);
    scene.clearFog();
    assertFrameIsValid();
    own.destroy();
    texture.destroy();
  }

  @Test
  void onlyTheRowsThatChangedAreCopiedToTheGpu() {
    FlixelInstancedModel model = forest(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE), 100, 0f);
    scene.add(model);
    FlixelInstanceBuffer buffer = model.getInstances();
    assertFrameIsValid();
    long row = FlixelWgsl3d.INSTANCE_STRIDE;
    long first = buffer.getUploadedBytes();
    assertEquals(100 * row, first, "the first frame sends every row");
    int gpuCapacity = buffer.getGpuCapacity();
    assertFrameIsValid();
    assertEquals(first, buffer.getUploadedBytes(), "a frame without changes sends nothing");
    model.setInstancePosition(10, 0f, 1f, 0f);
    model.setInstanceColor(12, FlixelColor.RED);
    assertFrameIsValid();
    assertEquals(first + 3 * row, buffer.getUploadedBytes(), "rows 10 to 12 only");
    scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
    model.setInstancePosition(50, 0f, 2f, 0f);
    assertFrameIsValid();
    assertEquals(first + 4 * row, buffer.getUploadedBytes(), "the shadow pass and the scene share one upload");
    while (model.getInstanceCount() <= gpuCapacity) {
      model.addInstance(0f, 0f, -1f);
    }
    long beforeGrowth = buffer.getUploadedBytes();
    assertFrameIsValid();
    assertTrue(buffer.getGpuCapacity() > gpuCapacity, "the GPU buffer grows with the array");
    assertEquals(beforeGrowth + model.getInstanceCount() * row, buffer.getUploadedBytes(),
        "a new buffer gets every row");
    assertEquals(1, renderer().getFrameDraws());
  }

  @Test
  void aShaderWithOnlyAVsMainDrawsInstancesAtOnePlaceAndWarnsOnce() {
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    scene.add(forest(FlixelMesh.box(1f), new FlixelMaterial(wave), 10, 0f));
    assertFrameIsValid();
    assertFrameIsValid();
    assertEquals(1, renderer().getFrameDraws());
    wave.destroy();
  }

  @Test
  void instancesCastShadowsInOneDepthDrawPerModelWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(2, 2);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelInstancedModel solid = forest(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE), 40, 0f);
    FlixelInstancedModel leaves = forest(FlixelMesh.plane(1f, 1f).generateTangents(),
        FlixelMaterial.pbr(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.MASK).setTexture(texture)
            .setDoubleSided(true),
        40, -2f);
    FlixelInstancedModel glass = forest(FlixelMesh.box(1f),
        FlixelMaterial.lit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND), 10, -4f);
    FlixelInstancedModel hidden = forest(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE), 10, -1f);
    hidden.setCastShadows(false);
    scene.add(solid);
    scene.add(leaves);
    scene.add(glass);
    scene.add(hidden);
    scene.add(new FlixelModel(FlixelMesh.plane(20f, 20f), FlixelMaterial.lit(FlixelColor.WHITE)));
    scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
    assertFrameIsValid();
    assertEquals(3, renderer().getShadowFrameDraws(), "two instanced models and the floor; glass casts none");
    assertEquals(5, renderer().getFrameDraws());
    assertTrue(renderer().hasShadowPipeline(FlixelRenderer3d.SHADOW_INSTANCED, false, FlixelRenderer3d.CULL_BACK,
        false));
    assertTrue(renderer().hasShadowPipeline(FlixelRenderer3d.SHADOW_INSTANCED, true, FlixelRenderer3d.CULL_NONE,
        false), "the cut-out leaves");
    scene.addLight(FlixelLight.spot(0f, 4f, 2f, 0f, -1f, -0.5f).setCastShadows(true));
    scene.getLights().get(0).setCastShadows(false);
    assertFrameIsValid();
    assertEquals(3, renderer().getShadowFrameDraws());
    texture.destroy();
  }

  @Test
  void spriteBatchesDrawAndCastShadowsInOneCommandEachWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(64, 32);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelShader3d own = new FlixelShader3d(TestShaders.INSTANCED, "instanced");
    FlixelSpriteBatch3d[] batches = new FlixelSpriteBatch3d[5];
    for (int b = 0; b < batches.length; b++) {
      FlixelSpriteBatch3d batch = new FlixelSpriteBatch3d()
          .loadGraphic(new FlixelGraphic(Flixel.assets, "test://sheet" + b, texture), 32, 32)
          .setBillboard(FlixelSprite3d.Billboard.values()[b % 3]);
      for (int i = 0; i < 200; i++) {
        batch.addSprite((i % 20) * 0.2f - 2f, 0f, -b - (i / 20) * 0.2f, i % 2);
        batch.setSpriteFlip(i, i % 3 == 0, false).setSpriteColor(i, 1f, 1f, 1f, 0.5f + (i % 2) * 0.5f);
      }
      batches[b] = batch;
      scene.add(batch);
    }
    batches[1].setLit(true);
    batches[2].setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    batches[3].setMaterial(new FlixelMaterial(own).setDoubleSided(true));
    batches[4].setScale(-1f, 1f, 1f);
    scene.add(new FlixelModel(FlixelMesh.plane(20f, 20f), FlixelMaterial.lit(FlixelColor.WHITE)));
    scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
    scene.setExponentialFog(0.05f);
    assertFrameIsValid();
    assertEquals(6, renderer().getFrameDraws(), "one draw per batch, and the floor");
    assertEquals(5, renderer().getShadowFrameDraws(), "every batch but the blended one, and the floor");
    assertTrue(renderer().hasShadowPipeline(FlixelRenderer3d.SHADOW_SPRITES, true, FlixelRenderer3d.CULL_NONE,
        false), "cut-out sprites cast cut-out shadows");
    assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(FlixelShader3d.unlit(),
        FlixelRenderer3d.LAYOUT_SPRITES, FlixelRenderer3d.CULL_NONE, false, FlixelMaterial.AlphaMode.MASK)));
    long sent = batches[0].getInstances().getUploadedBytes();
    assertEquals(200L * FlixelWgsl3d.SPRITE_INSTANCE_STRIDE, sent);
    batches[0].setSpriteFrame(7, 0);
    scene.setRetro(true);
    assertFrameIsValid();
    assertEquals(sent + FlixelWgsl3d.SPRITE_INSTANCE_STRIDE, batches[0].getInstances().getUploadedBytes(),
        "one animated sprite sends one row");
    assertTrue(own.isValid());
    for (FlixelSpriteBatch3d batch : batches) {
      batch.destroy();
    }
    own.destroy();
    texture.destroy();
  }
}
