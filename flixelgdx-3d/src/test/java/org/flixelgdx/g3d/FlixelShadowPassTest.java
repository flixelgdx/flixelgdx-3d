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
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelNoopTexture;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelShadowPassTest {

  private FlixelScene3d scene;
  private FlixelRenderer3d renderer;
  private FlixelLight sun;

  @BeforeEach
  void setUp() {
    scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    scene.getCamera().setPosition(0f, 3f, 6f).lookAt(0f, 0f, 0f);
    sun = scene.getLights().get(0).setCastShadows(true);
    renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    renderer.shadowLog = new FlixelArray<>(FlixelMaterial[]::new);
  }

  @AfterEach
  void tearDown() {
    scene.destroy();
  }

  @Test
  void castersAreDrawnIntoTheShadowMapBeforeTheScene() {
    FlixelMaterial paint = FlixelMaterial.lit(FlixelColor.WHITE);
    scene.add(new FlixelModel(FlixelMesh.box(1f), paint));
    renderer.countScene(scene);
    assertEquals(1, renderer.shadowLog.getSize());
    assertSame(paint, renderer.shadowLog.get(0));
    assertEquals(1, renderer.drawLog.getSize());
    assertEquals(1, renderer.getShadowDrawCount());
    assertEquals(1, renderer.getDrawCount(), "the shadow pass does not count as a scene draw");
    assertFalse(renderer.isShadowPass());
  }

  @Test
  void withoutAShadowCastingLightThereIsNoShadowPass() {
    sun.setCastShadows(false);
    scene.add(new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE)));
    renderer.countScene(scene);
    assertEquals(0, renderer.shadowLog.getSize());
    assertEquals(1, renderer.drawLog.getSize());
  }

  @Test
  void aPointLightCastsNoShadowAndADisabledSunNeither() {
    sun.setEnabled(false);
    scene.addLight(FlixelLight.point(0f, 2f, 0f).setCastShadows(true));
    scene.add(new FlixelModel(FlixelMesh.box(1f), FlixelMaterial.lit(FlixelColor.WHITE)));
    renderer.countScene(scene);
    assertEquals(0, renderer.shadowLog.getSize());
  }

  @Test
  void theFirstShadowCastingDirectionalLightWins() {
    sun.setCastShadows(false);
    FlixelLight first = scene.addLight(FlixelLight.directional(0f, -1f, 0f).setCastShadows(true));
    scene.addLight(FlixelLight.directional(1f, -1f, 0f).setCastShadows(true));
    FlixelArray<FlixelLight> lights = scene.getLights();
    int count = renderer.pickLights(lights, 0f, 0f, 0f);
    int chosen = renderer.chooseShadowLight(lights, count);
    assertSame(first, lights.get(renderer.getPickedLight(chosen)));
    first.setEnabled(false);
    count = renderer.pickLights(lights, 0f, 0f, 0f);
    assertSame(lights.get(2), lights.get(renderer.getPickedLight(renderer.chooseShadowLight(lights, count))));
  }

  @Test
  void objectsThatDoNotCastShadowsStayOutOfTheShadowPassButAreStillDrawn() {
    FlixelMaterial caster = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelMaterial ghost = FlixelMaterial.lit(FlixelColor.RED);
    FlixelMaterial glass = FlixelMaterial.lit(FlixelColor.BLUE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
    FlixelMaterial leaves = FlixelMaterial.lit(FlixelColor.GREEN).setAlphaMode(FlixelMaterial.AlphaMode.MASK);
    scene.add(new FlixelModel(FlixelMesh.box(1f), caster));
    scene.add(new FlixelModel(FlixelMesh.box(1f), ghost).setCastShadows(false));
    scene.add(new FlixelModel(FlixelMesh.box(1f), glass));
    scene.add(new FlixelModel(FlixelMesh.box(1f), leaves));
    renderer.countScene(scene);
    assertEquals(2, renderer.shadowLog.getSize(), "blended meshes and non-casters cast nothing");
    assertSame(caster, renderer.shadowLog.get(0));
    assertSame(leaves, renderer.shadowLog.get(1));
    assertEquals(3, renderer.getShadowDrawCount(), "the non-caster never asked to draw");
    assertEquals(4, renderer.drawLog.getSize());
  }

  @Test
  void castersOutsideTheLightsMapAreSkipped() {
    FlixelMaterial near = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelMaterial far = FlixelMaterial.lit(FlixelColor.RED);
    scene.add(new FlixelModel(FlixelMesh.box(1f), near));
    scene.add(new FlixelModel(FlixelMesh.box(1f), far, 500f, 0f, 0f));
    renderer.countScene(scene);
    assertEquals(1, renderer.shadowLog.getSize());
    assertSame(near, renderer.shadowLog.get(0));
    assertEquals(1, renderer.getShadowCulledCount());
    scene.setFrustumCulling(false);
    renderer.countScene(scene);
    assertEquals(3, renderer.shadowLog.getSize(), "without culling every caster is kept");
    assertEquals(0, renderer.getShadowCulledCount());
  }

  @Test
  void theRendererSaysWhenItDrawsTheShadowMap() {
    boolean[] seen = new boolean[2];
    scene.add(new FlixelBasic3d() {
      @Override
      public void draw3d(@NotNull FlixelRenderer3d r) {
        seen[r.isShadowPass() ? 0 : 1] = true;
        assertSame(scene, r.getScene());
      }
    });
    renderer.countScene(scene);
    assertTrue(seen[0]);
    assertTrue(seen[1]);
  }

  @Test
  void spritesCastShadowsUnlessToldNot() {
    FlixelSprite3d sprite = new FlixelSprite3d()
        .loadGraphic(new FlixelGraphic(Flixel.assets, "test://shadow-sheet", new FlixelNoopTexture(4, 4)), 4, 4);
    scene.add(sprite);
    renderer.countScene(scene);
    int withSprite = renderer.getShadowDrawCount();
    sprite.setCastShadows(false);
    renderer.countScene(scene);
    assertEquals(1, withSprite);
    assertEquals(0, renderer.getShadowDrawCount());
  }

  @Test
  void aSpotLightCastsShadowsWhenNoDirectionalLightDoes() {
    sun.setCastShadows(false);
    FlixelLight torch = scene.addLight(FlixelLight.spot(0f, 4f, 0f, 0f, -1f, 0f).setCastShadows(true));
    FlixelArray<FlixelLight> lights = scene.getLights();
    int count = renderer.pickLights(lights, 0f, 0f, 0f);
    assertSame(torch, lights.get(renderer.getPickedLight(renderer.chooseShadowLight(lights, count))));
    sun.setCastShadows(true);
    count = renderer.pickLights(lights, 0f, 0f, 0f);
    assertSame(sun, lights.get(renderer.getPickedLight(renderer.chooseShadowLight(lights, count))),
        "a directional light wins over a spot light");
    sun.setCastShadows(false);
    FlixelMaterial lit = FlixelMaterial.lit(FlixelColor.WHITE);
    FlixelMaterial outside = FlixelMaterial.lit(FlixelColor.RED);
    scene.add(new FlixelModel(FlixelMesh.box(1f), lit));
    scene.add(new FlixelModel(FlixelMesh.box(1f), outside, 0f, 10f, 0f));
    renderer.countScene(scene);
    assertTrue(renderer.getShadow().perspective);
    assertEquals(1, renderer.shadowLog.getSize());
    assertSame(lit, renderer.shadowLog.get(0));
    assertEquals(1, renderer.getShadowCulledCount(), "the box above the light is outside its cone");
  }
}
