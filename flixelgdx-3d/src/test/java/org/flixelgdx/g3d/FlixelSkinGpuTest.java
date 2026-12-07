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
import org.flixelgdx.backend.gpu.FlixelGpuBootstrap;
import org.flixelgdx.backend.gpu.FlixelGpuGraphics;
import org.flixelgdx.graphics.FlixelGraphicsManager;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Draws skinned and morphed models on Dawn's null backend, a fake GPU that validates every command like a real one but
 * draws nothing. The tests are skipped on a machine jwebgpu has no Dawn library for, and the sample model tests when the
 * models are not downloaded.
 */
class FlixelSkinGpuTest {

  private static final Path MODELS = Paths.get("..", "test-models");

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

  private static FlixelModel strip(boolean tangents, FlixelMaterial material) {
    FlixelModel model = new FlixelModel().loadModel(TestGltf.file("models/strip" + tangents + ".gltf",
        TestGltf.utf8(TestGltf.skinnedStrip(tangents, ""))));
    return model.setMaterial(material);
  }

  @Test
  void skinnedMeshesDrawWithEveryKindOfShaderWithoutValidationErrors() {
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    FlixelShader3d skinned = new FlixelShader3d(TestShaders.SKINNED, "skinned");
    FlixelMaterial[] materials = {
        FlixelMaterial.lit(FlixelColor.WHITE),
        FlixelMaterial.pbr(FlixelColor.WHITE),
        FlixelMaterial.toon(FlixelColor.WHITE).setOutline(FlixelColor.BLACK, 0.02f),
        FlixelMaterial.unlit(FlixelColor.RED).setAlphaMode(FlixelMaterial.AlphaMode.BLEND),
        FlixelMaterial.unlit(FlixelColor.GREEN).setAlphaMode(FlixelMaterial.AlphaMode.MASK),
        new FlixelMaterial(wave),
        new FlixelMaterial(skinned),
    };
    int count = 0;
    for (FlixelMaterial material : materials) {
      for (boolean tangents : new boolean[] { false, true }) {
        FlixelModel model = strip(tangents, material).setPosition(count * 0.3f - 2f, 0f, -count * 0.1f);
        model.animation.play("Bend");
        scene.add(model);
        count++;
      }
    }
    FlixelModel outlined = strip(true, FlixelMaterial.lit(FlixelColor.WHITE)).setOutlinePixels(FlixelColor.BLUE, 2f);
    scene.add(outlined);
    count++;
    assertFrameIsValid();
    assertEquals(count + 3, renderer().getFrameDraws(), "every strip, and three outlines");
    for (int layout = FlixelRenderer3d.LAYOUT_SKINNED; layout <= FlixelRenderer3d.LAYOUT_SKINNED_TANGENT; layout++) {
      assertTrue(renderer().hasPipeline(FlixelRenderer3d.pipelineKey(FlixelShader3d.lit(), layout,
          FlixelRenderer3d.CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE)), "layout " + layout);
    }
    assertTrue(wave.isValid());
    assertTrue(skinned.isValid());
    float[] palette = outlined.getJointMatrices(1);
    scene.update(0.5f);
    assertFrameIsValid();
    assertSame(palette, outlined.getJointMatrices(1));
    wave.destroy();
    skinned.destroy();
  }

  @Test
  void aBentStripThatLeftTheViewIsCulledByItsJointBoxes() {
    FlixelModel model = strip(false, FlixelMaterial.lit(FlixelColor.WHITE));
    scene.add(model);
    scene.getCamera().setPosition(0f, 1f, 5f).lookAt(0f, 1f, 0f);
    assertFrameIsValid();
    assertEquals(1, renderer().getFrameDraws());
    // Swing the whole strip far below the camera's view.
    model.findNode("upper").setPosition(0f, -50f, 0f);
    assertFrameIsValid();
    assertEquals(0, renderer().getFrameDraws());
    assertEquals(1, scene.getCulledCount());
  }

  @Test
  void theSkinnedSampleModelsPlayEveryClipWithoutValidationErrors() {
    String[] paths = { "CesiumMan/glTF-Binary/CesiumMan.glb", "Fox/glTF-Binary/Fox.glb" };
    assumeTrue(Files.isRegularFile(MODELS.resolve(paths[0])) && Files.isRegularFile(MODELS.resolve(paths[1])),
        "The sample models are not downloaded into test-models/.");
    FlixelAssetManager savedAssets = Flixel.assets;
    Flixel.assets = TestGltf.assets(MODELS);
    gpu.setImageDecoder(TestGltf::decode);
    try {
      FlixelModel man = new FlixelModel().loadModel(TestGltf.file(MODELS, paths[0]));
      FlixelModel fox = new FlixelModel().loadModel(TestGltf.file(MODELS, paths[1])).setScale(0.02f)
          .setPosition(1.5f, 0f, 0f);
      scene.add(man);
      scene.add(fox);
      FlixelModelData foxData = fox.getModelData();
      assertNotNull(foxData);
      assertEquals(3, foxData.getClipCount());
      assertTrue(man.animation.play(0));
      for (int clip = 0; clip < foxData.getClipCount(); clip++) {
        assertTrue(fox.animation.play(clip, true, 0.2f));
        for (int frame = 0; frame < 10; frame++) {
          scene.update(0.3f);
          assertFrameIsValid();
          assertTrue(renderer().getFrameDraws() >= 2, "both models are drawn");
        }
      }
    } finally {
      gpu.setImageDecoder(null);
      Flixel.assets = savedAssets;
    }
  }
}
