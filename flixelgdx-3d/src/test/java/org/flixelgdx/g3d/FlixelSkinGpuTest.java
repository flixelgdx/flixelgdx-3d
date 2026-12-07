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
  void skinnedMeshesCastShadowsThatFollowTheirPoseWithoutValidationErrors() {
    FlixelImage image = new FlixelImage(2, 2);
    image.fill(0xFFFFFF80);
    FlixelTexture texture = gpu.createTexture(image);
    FlixelMaterial[] materials = {
        FlixelMaterial.lit(FlixelColor.WHITE),
        FlixelMaterial.pbr(FlixelColor.WHITE).setDoubleSided(true),
        FlixelMaterial.lit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.MASK).setTexture(texture),
        FlixelMaterial.lit(FlixelColor.WHITE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND),
    };
    int count = 0;
    for (FlixelMaterial material : materials) {
      for (boolean tangents : new boolean[] { false, true }) {
        FlixelModel model = strip(tangents, material).setPosition(count * 0.4f - 1.5f, 0f, 0f);
        if (count % 3 == 2) {
          model.setScale(-1f, 1f, 1f);
        }
        model.animation.play("Bend");
        scene.add(model);
        count++;
      }
    }
    scene.add(new FlixelModel(FlixelMesh.plane(10f, 10f), FlixelMaterial.lit(FlixelColor.WHITE)));
    scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
    assertFrameIsValid();
    assertEquals(count - 2 + 1, renderer().getShadowFrameDraws(), "every strip but the blended ones, and the floor");
    assertTrue(renderer().hasShadowPipeline(true, false, FlixelRenderer3d.CULL_BACK, false));
    assertTrue(renderer().hasShadowPipeline(true, false, FlixelRenderer3d.CULL_NONE, false));
    assertTrue(renderer().hasShadowPipeline(true, true, FlixelRenderer3d.CULL_BACK, false), "the cut-out strip");
    assertTrue(renderer().hasShadowPipeline(true, true, FlixelRenderer3d.CULL_BACK, true),
        "the mirrored cut-out strip");
    assertFalse(renderer().hasShadowPipeline(false, false, FlixelRenderer3d.CULL_NONE, false),
        "no plain mesh is double-sided");
    for (int frame = 0; frame < 3; frame++) {
      scene.update(0.3f);
      assertFrameIsValid();
    }
    scene.addLight(FlixelLight.spot(0f, 4f, 2f, 0f, -1f, -0.5f).setCastShadows(true));
    scene.getLights().get(0).setCastShadows(false);
    assertFrameIsValid();
    assertTrue(renderer().getShadowFrameDraws() > 0, "a spot light's map sees the strips too");
    texture.destroy();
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
  void morphedMeshesDrawAndCastShadowsWithoutValidationErrors() {
    FlixelModel face = new FlixelModel().loadModel(TestGltf.file("models/face.gltf",
        TestGltf.utf8(FlixelMorphTargetsTest.morphedTriangle(true, ""))));
    face.setMaterial(FlixelMaterial.lit(FlixelColor.WHITE).setDoubleSided(true));
    String json = TestGltf.skinnedStrip(true, "").replace("\"indices\":", "\"targets\":[{\"POSITION\":0,"
        + "\"NORMAL\":1,\"TANGENT\":1}],\"indices\":");
    FlixelModel both = new FlixelModel().loadModel(TestGltf.file("models/both.gltf", TestGltf.utf8(json)))
        .setPosition(1f, 0f, 0f);
    both.animation.play("Bend");
    scene.add(face);
    scene.add(both);
    scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
    face.animation.play("Blink");
    for (int frame = 0; frame < 4; frame++) {
      both.findNode("body").setMorphWeight(0, frame * 0.25f);
      scene.update(0.2f);
      assertFrameIsValid();
      assertEquals(2, renderer().getFrameDraws());
      assertEquals(2, renderer().getShadowFrameDraws());
    }
    assertTrue(renderer().hasShadowPipeline(true, false, FlixelRenderer3d.CULL_BACK, false), "the morphed skin");
  }

  @Test
  void theAnimatedMorphCubePlaysWithoutValidationErrors() {
    String path = "AnimatedMorphCube/glTF/AnimatedMorphCube.gltf";
    assumeTrue(Files.isRegularFile(MODELS.resolve(path)), "The sample models are not downloaded into test-models/.");
    FlixelAssetManager savedAssets = Flixel.assets;
    Flixel.assets = TestGltf.assets(MODELS);
    try {
      FlixelModel cube = new FlixelModel().loadModel(TestGltf.file(MODELS, path)).setScale(0.01f);
      FlixelModelData data = cube.getModelData();
      assertNotNull(data);
      assertEquals(2, data.getMorphTargetCount(0));
      scene.add(cube);
      scene.getLights().get(0).setCastShadows(true).setShadowMapSize(256);
      assertTrue(cube.animation.play(0));
      float lastWeight = -1f;
      boolean changed = false;
      for (int frame = 0; frame < 12; frame++) {
        scene.update(0.25f);
        assertFrameIsValid();
        assertEquals(1, renderer().getFrameDraws());
        float weight = cube.getNode(0).getMorphWeight(0);
        changed |= lastWeight >= 0f && weight != lastWeight;
        lastWeight = weight;
      }
      assertTrue(changed, "the clip moves the weights");
    } finally {
      Flixel.assets = savedAssets;
    }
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
      scene.getLights().get(0).setCastShadows(true).setShadowMapSize(512);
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
          assertTrue(renderer().getShadowFrameDraws() >= 2, "both models cast shadows");
        }
      }
    } finally {
      gpu.setImageDecoder(null);
      Flixel.assets = savedAssets;
    }
  }
}
