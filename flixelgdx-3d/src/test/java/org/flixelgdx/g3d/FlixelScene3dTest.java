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
import org.flixelgdx.FlixelConfig;
import org.flixelgdx.graphics.FlixelNoopGraphicsManager;
import org.flixelgdx.manager.FlixelManager;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelScene3dTest {

  private static FlixelModel box() {
    return new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.unlit(FlixelColor.WHITE));
  }

  @Test
  void aNewSceneFillsTheGameAndHasACameraALightAndATransparentBackground() {
    FlixelConfig saved = Flixel.config;
    Flixel.config = new FlixelConfig.Builder("Scene test").size(320, 180).build();
    FlixelScene3d scene;
    try {
      scene = new FlixelScene3d();
    } finally {
      Flixel.config = saved;
    }
    assertEquals(320f, scene.getWidth());
    assertEquals(180f, scene.getHeight());
    assertEquals(5f, scene.getCamera().getZ());
    assertEquals(1, scene.getLights().getSize());
    assertEquals(0f, scene.getBackgroundColor().getAlpha());
    assertEquals(FlixelColor.WHITE.getRgba8888(), scene.getColor().getRgba8888());
    assertNull(scene.getTexture());
    assertEquals(0, scene.getTargetWidth());
    scene.destroy();
  }

  @Test
  void aSceneRegistersWithTheManagerUntilItIsDestroyed() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    assertNotNull(manager);
    assertTrue(Flixel.managers.contains(manager));
    assertTrue(manager.getScenes().contains(scene, true));
    assertTrue(scene.isRegistered());
    assertEquals(FlixelScene3dManager.ORDER, manager.getOrder());
    assertTrue(manager.getOrder() < FlixelManager.ORDER_RENDER);
    scene.destroy();
    assertFalse(manager.getScenes().contains(scene, true));
    assertFalse(scene.isRegistered());
  }

  @Test
  void updatingMovesTheSceneItsCameraAndItsChildren() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelModel model = box().setVelocity(1f, 0f, 0f);
    scene.add(model);
    scene.getCamera().setVelocity(0f, 2f, 0f);
    scene.update(0.5f);
    assertEquals(0.5f, model.getX(), 1e-6f);
    assertEquals(1f, scene.getCamera().getY(), 1e-6f);
    model.setActive(false);
    scene.update(0.5f);
    assertEquals(0.5f, model.getX(), 1e-6f, "an inactive child is not updated");
    scene.remove(model);
    assertEquals(0, scene.getMembers().getMembers().getSize());
    scene.destroy();
  }

  @Test
  void onlyChildrenThatExistAndAreVisibleAreDrawn() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelModel a = box();
    FlixelModel b = box();
    FlixelModel c = box();
    FlixelGroup3d<FlixelModel> group = new FlixelGroup3d<>(FlixelModel[]::new);
    group.add(c);
    group.add(box());
    scene.add(a);
    scene.add(b);
    scene.add(group);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.countScene(scene);
    assertEquals(4, renderer.getDrawCount());
    assertNull(renderer.getScene(), "the scene is only current while it draws");
    b.setVisible(false);
    c.kill();
    renderer.countScene(scene);
    assertEquals(2, renderer.getDrawCount());
    group.setVisible(false);
    renderer.countScene(scene);
    assertEquals(1, renderer.getDrawCount());
    assertEquals(0, renderer.getFrameDraws(), "nothing reaches a GPU without one");
    scene.destroy();
    assertFalse(a.isExists(), "destroying the scene destroys its children");
  }

  @Test
  void aSceneIsRenderedOnlyWhileItIsShownSomewhere() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    long now = manager.getFrame();
    assertTrue(scene.shouldRender(now), "a new scene renders right away");
    assertTrue(scene.shouldRender(now + FlixelScene3dManager.IDLE_FRAMES));
    assertFalse(scene.shouldRender(now + FlixelScene3dManager.IDLE_FRAMES + 1), "nobody drew it for a while");
    scene.setVisible(false);
    assertFalse(scene.shouldRender(now));
    scene.setVisible(true);
    scene.setSize(0f, 32f);
    assertFalse(scene.shouldRender(now), "a scene without a size has nothing to show");
    scene.setSize(64f, 32f);
    scene.kill();
    assertFalse(scene.shouldRender(now));
    scene.destroy();
  }

  @Test
  void withoutAWebGpuRendererNothingIsRenderedOrDrawn() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    scene.add(box());
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    manager.render(FlixelNoopGraphicsManager.INSTANCE);
    manager.draw(Flixel.graphics.getBatch());
    assertNull(scene.getColorTarget());
    assertNull(scene.getDepthTexture());
    assertFalse(scene.prepareTargets(manager.getRenderer()), "the noop backend has no GPU render target");
    scene.draw(Flixel.graphics.getBatch());
    assertNull(scene.getTexture());
    scene.destroy();
  }

  @Test
  void lightsAndColorsBelongToTheScene() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelLight extra = scene.addLight(FlixelLight.directional(1f, 0f, 0f));
    assertEquals(2, scene.getLights().getSize());
    assertTrue(scene.removeLight(extra));
    assertFalse(scene.removeLight(extra));
    scene.setAmbientColor(FlixelColor.RED);
    scene.setBackgroundColor(FlixelColor.BLUE);
    scene.setColor(FlixelColor.GREEN);
    assertEquals(FlixelColor.RED.getRgba8888(), scene.getAmbientColor().getRgba8888());
    assertEquals(FlixelColor.BLUE.getRgba8888(), scene.getBackgroundColor().getRgba8888());
    assertEquals(FlixelColor.GREEN.getRgba8888(), scene.getColor().getRgba8888());
    FlixelCamera3d camera = new FlixelCamera3d();
    scene.setCamera(camera);
    assertSame(camera, scene.getCamera());
    scene.setAntialiasing(true);
    assertTrue(scene.isAntialiasing());
    scene.destroy();
  }

  @Test
  void meshesOutOfTheCamerasViewAreCulledAndCounted() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    assertTrue(scene.isFrustumCulling());
    FlixelModel seen = box();
    scene.add(seen);
    scene.add(box().setPosition(0f, 0f, 20f));
    scene.add(box().setPosition(100f, 0f, -5f));
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.countScene(scene);
    assertEquals(3, renderer.getDrawCount(), "every request is counted");
    assertEquals(2, renderer.getCulledCount(), "the box behind the camera and the one far to the side");
    assertEquals(1, scene.getDrawnCount());
    assertEquals(2, scene.getCulledCount());

    seen.setPosition(0f, 0f, 4.95f).setScale(4f);
    renderer.countScene(scene);
    assertEquals(1, scene.getDrawnCount(), "a box around the camera crosses the near plane and is kept");

    scene.getCamera().setPosition(100f, 0f, 5f);
    renderer.countScene(scene);
    assertEquals(1, scene.getDrawnCount(), "moving the camera rebuilds its frustum");
    assertEquals(2, scene.getCulledCount());

    scene.setFrustumCulling(false);
    assertFalse(scene.isFrustumCulling());
    renderer.countScene(scene);
    assertEquals(3, scene.getDrawnCount());
    assertEquals(0, scene.getCulledCount());
    assertEquals(0, renderer.getCulledCount());
    scene.destroy();
  }

  @Test
  void aFixedResolutionCanBeSetAndCleared() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    assertFalse(scene.hasFixedResolution());
    assertEquals(0, scene.getResolutionWidth());
    assertSame(scene, scene.setResolution(320, 180));
    assertTrue(scene.hasFixedResolution());
    assertEquals(320, scene.getResolutionWidth());
    assertEquals(180, scene.getResolutionHeight());
    assertThrows(IllegalArgumentException.class, () -> scene.setResolution(0, 180));
    assertThrows(IllegalArgumentException.class, () -> scene.setResolution(320, -1));
    assertSame(scene, scene.clearResolution());
    assertFalse(scene.hasFixedResolution());
    assertEquals(0, scene.getResolutionHeight());
    scene.destroy();
  }

  @Test
  void fogIsOffByDefaultAndCanBeLinearOrExponential() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    assertSame(FlixelScene3d.FogMode.NONE, scene.getFogMode());
    assertEquals(0.5f, scene.getFogColor().getRed());
    assertSame(scene, scene.setLinearFog(2f, 10f));
    assertSame(FlixelScene3d.FogMode.LINEAR, scene.getFogMode());
    assertEquals(2f, scene.getFogStart());
    assertEquals(10f, scene.getFogEnd());
    assertSame(scene, scene.setExponentialFog(0.25f).setFogColor(FlixelColor.BLUE));
    assertSame(FlixelScene3d.FogMode.EXPONENTIAL, scene.getFogMode());
    assertEquals(0.25f, scene.getFogDensity());
    assertEquals(FlixelColor.BLUE.getRgba8888(), scene.getFogColor().getRgba8888());
    assertThrows(IllegalArgumentException.class, () -> scene.setLinearFog(-1f, 10f));
    assertThrows(IllegalArgumentException.class, () -> scene.setLinearFog(5f, 5f));
    assertThrows(IllegalArgumentException.class, () -> scene.setLinearFog(0f, Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> scene.setExponentialFog(-0.1f));
    assertThrows(IllegalArgumentException.class, () -> scene.setExponentialFog(Float.NaN));
    assertSame(FlixelScene3d.FogMode.EXPONENTIAL, scene.getFogMode(), "a rejected value changes nothing");
    assertSame(scene, scene.clearFog());
    assertSame(FlixelScene3d.FogMode.NONE, scene.getFogMode());
    scene.destroy();
  }

  @Test
  void snappingAndAffineMappingAreOffUntilTurnedOnAndSetTheirBits() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    assertFalse(scene.isVertexSnapping());
    assertFalse(scene.isAffineMapping());
    assertEquals(0, scene.getRetroFlags());
    assertSame(scene, scene.setVertexSnapping(true));
    assertTrue(scene.isVertexSnapping());
    assertEquals(FlixelWgsl3d.RETRO_SNAP, scene.getRetroFlags());
    assertSame(scene, scene.setAffineMapping(true));
    assertTrue(scene.isAffineMapping());
    assertEquals(FlixelWgsl3d.RETRO_SNAP | FlixelWgsl3d.RETRO_AFFINE, scene.getRetroFlags());
    scene.setVertexSnapping(false);
    assertEquals(FlixelWgsl3d.RETRO_AFFINE, scene.getRetroFlags());
    scene.setAffineMapping(false);
    assertEquals(0, scene.getRetroFlags());
    scene.destroy();
  }

  @Test
  void theColorDepthIsCheckedAndDitheringSetsItsBit() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    assertEquals(FlixelScene3d.FULL_COLOR_DEPTH, scene.getColorDepth());
    assertFalse(scene.isDithering());
    assertSame(scene, scene.setColorDepth(5).setDithering(true));
    assertEquals(5, scene.getColorDepth());
    assertTrue(scene.isDithering());
    assertEquals(FlixelWgsl3d.RETRO_DITHER, scene.getRetroFlags());
    scene.setColorDepth(1).setColorDepth(8).setDithering(false);
    assertEquals(8, scene.getColorDepth());
    assertEquals(0, scene.getRetroFlags());
    assertThrows(IllegalArgumentException.class, () -> scene.setColorDepth(0));
    assertThrows(IllegalArgumentException.class, () -> scene.setColorDepth(9));
    assertEquals(8, scene.getColorDepth());
    scene.destroy();
  }

  @Test
  void theRetroPresetSetsEveryOptionAndEachCanBeTurnedBackOff() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    assertFalse(scene.isNearestFiltering());
    assertSame(scene, scene.setRetro(true));
    assertTrue(scene.hasFixedResolution());
    assertEquals(480, scene.getResolutionWidth(), "the width keeps the scene's 2:1 shape");
    assertEquals(FlixelScene3d.RETRO_HEIGHT, scene.getResolutionHeight());
    assertTrue(scene.isVertexSnapping());
    assertTrue(scene.isAffineMapping());
    assertTrue(scene.isDithering());
    assertTrue(scene.isNearestFiltering());
    assertEquals(FlixelScene3d.RETRO_COLOR_DEPTH, scene.getColorDepth());
    assertEquals(FlixelWgsl3d.RETRO_SNAP | FlixelWgsl3d.RETRO_AFFINE | FlixelWgsl3d.RETRO_DITHER,
        scene.getRetroFlags());

    scene.setVertexSnapping(false);
    assertFalse(scene.isVertexSnapping());
    assertTrue(scene.isAffineMapping(), "turning one effect off leaves the others alone");
    scene.setAffineMapping(false).setDithering(false).setNearestFiltering(false).setColorDepth(8).clearResolution();
    assertEquals(0, scene.getRetroFlags());
    assertFalse(scene.isNearestFiltering());
    assertFalse(scene.hasFixedResolution());

    scene.setRetro(160, 120).setRetro(false);
    assertFalse(scene.hasFixedResolution());
    assertFalse(scene.isVertexSnapping());
    assertFalse(scene.isAffineMapping());
    assertFalse(scene.isDithering());
    assertFalse(scene.isNearestFiltering());
    assertEquals(FlixelScene3d.FULL_COLOR_DEPTH, scene.getColorDepth());
    scene.destroy();
  }

  @Test
  void theRetroPresetTakesAnExactResolutionAndFallsBackToFourByThree() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 0f);
    scene.setRetro(true);
    assertEquals(320, scene.getResolutionWidth());
    assertEquals(240, scene.getResolutionHeight());
    scene.setRetro(256, 224);
    assertEquals(256, scene.getResolutionWidth());
    assertEquals(224, scene.getResolutionHeight());
    assertThrows(IllegalArgumentException.class, () -> scene.setRetro(0, 240));
    scene.destroy();
  }
}
