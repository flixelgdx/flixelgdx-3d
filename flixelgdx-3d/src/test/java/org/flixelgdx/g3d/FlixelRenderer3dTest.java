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

import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import io.github.stringdotjar.jwebgpu.GpuCullMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelRenderer3dTest {

  @Test
  void theAlphaModeIsPartOfThePipelineKey() {
    FlixelShader3d shader = FlixelShader3d.unlit();
    long opaque = FlixelRenderer3d.pipelineKey(shader, false, false, FlixelMaterial.AlphaMode.OPAQUE);
    long mask = FlixelRenderer3d.pipelineKey(shader, false, false, FlixelMaterial.AlphaMode.MASK);
    long blend = FlixelRenderer3d.pipelineKey(shader, false, false, FlixelMaterial.AlphaMode.BLEND);
    long doubleSided = FlixelRenderer3d.pipelineKey(shader, true, false, FlixelMaterial.AlphaMode.OPAQUE);
    assertNotEquals(opaque, mask);
    assertNotEquals(opaque, blend);
    assertNotEquals(mask, blend);
    assertNotEquals(opaque, doubleSided);
    assertNotEquals(blend, doubleSided);
    assertEquals(opaque, FlixelRenderer3d.pipelineKey(shader, false, false, FlixelMaterial.AlphaMode.OPAQUE));
    assertNotEquals(opaque, FlixelRenderer3d.pipelineKey(FlixelShader3d.lit(), false, false,
        FlixelMaterial.AlphaMode.OPAQUE), "every shader has its own pipelines");
  }

  @Test
  void mirroredMeshesHaveTheirOwnPipelines() {
    FlixelShader3d shader = FlixelShader3d.unlit();
    for (FlixelMaterial.AlphaMode mode : FlixelMaterial.AlphaMode.values()) {
      for (int flags = 0; flags < 2; flags++) {
        boolean doubleSided = flags == 1;
        assertNotEquals(FlixelRenderer3d.pipelineKey(shader, doubleSided, false, mode),
            FlixelRenderer3d.pipelineKey(shader, doubleSided, true, mode), mode + ", double sided " + doubleSided);
      }
    }
    assertNotEquals(FlixelRenderer3d.pipelineKey(shader, true, false, FlixelMaterial.AlphaMode.OPAQUE),
        FlixelRenderer3d.pipelineKey(shader, false, true, FlixelMaterial.AlphaMode.OPAQUE));
  }

  @Test
  void aMatrixWithANegativeDeterminantIsMirrored() {
    FlixelMatrix matrix = new FlixelMatrix();
    assertFalse(FlixelRenderer3d.isMirrored(matrix));
    FlixelMatrix3d.compose(5f, -2f, 3f, new FlixelQuaternion().setFromEuler(30f, 45f, 10f), -1f, 2f, 1f, matrix);
    assertTrue(FlixelRenderer3d.isMirrored(matrix));
    FlixelMatrix3d.compose(5f, -2f, 3f, new FlixelQuaternion().setFromEuler(30f, 45f, 10f), -1f, -2f, 1f, matrix);
    assertFalse(FlixelRenderer3d.isMirrored(matrix), "two flips turn it back");
    FlixelMatrix3d.compose(0f, 0f, 0f, new FlixelQuaternion(), -1f, -1f, -1f, matrix);
    assertTrue(FlixelRenderer3d.isMirrored(matrix));
  }

  @Test
  void onlyBlendedPipelinesLeaveTheDepthAlone() {
    assertTrue(FlixelRenderer3d.writesDepth(FlixelMaterial.AlphaMode.OPAQUE));
    assertTrue(FlixelRenderer3d.writesDepth(FlixelMaterial.AlphaMode.MASK));
    assertFalse(FlixelRenderer3d.writesDepth(FlixelMaterial.AlphaMode.BLEND));
  }

  @Test
  void theBuiltInShadersApplyTheAlphaModeAndAStructOutputCannot() {
    assertTrue(FlixelShader3d.unlit().handlesAlpha());
    assertEquals(FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY, FlixelShader3d.lit().getFragmentEntry());
    FlixelShader3d struct = new FlixelShader3d(TestShaders.STRUCT_OUTPUT, "struct output");
    assertTrue(struct.isValid());
    assertFalse(struct.handlesAlpha());
    assertEquals(FlixelWgsl3d.FRAGMENT_ENTRY, struct.getFragmentEntry());
  }

  private static FlixelMaterial material(FlixelMaterial.AlphaMode mode) {
    return FlixelMaterial.unlit(FlixelColor.WHITE).setAlphaMode(mode);
  }

  private static FlixelRenderer3d logging() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    return renderer;
  }

  @Test
  void blendedMeshesAreDrawnAfterSolidOnesFromTheFarthestToTheNearest() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial near = material(FlixelMaterial.AlphaMode.BLEND);
    FlixelMaterial solid = material(FlixelMaterial.AlphaMode.OPAQUE);
    FlixelMaterial far = material(FlixelMaterial.AlphaMode.BLEND);
    FlixelMaterial mask = material(FlixelMaterial.AlphaMode.MASK);
    FlixelMaterial middle = material(FlixelMaterial.AlphaMode.BLEND);
    scene.add(new FlixelModel(mesh, near, 0f, 0f, 2f));
    scene.add(new FlixelModel(mesh, solid, 0f, 0f, -20f));
    scene.add(new FlixelModel(mesh, far, 0f, 0f, -10f));
    scene.add(new FlixelModel(mesh, mask, 0f, 0f, 1f));
    scene.add(new FlixelModel(mesh, middle, 1f, 0f, -3f));
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    FlixelMaterial[] expected = { solid, mask, far, middle, near };
    assertEquals(expected.length, renderer.drawLog.getSize());
    for (int i = 0; i < expected.length; i++) {
      assertSame(expected[i], renderer.drawLog.get(i), "draw " + i);
    }
    assertEquals(5, scene.getDrawnCount());

    renderer.drawLog.clear();
    scene.getCamera().setPosition(0f, 0f, -30f).lookAt(0f, 0f, 0f);
    renderer.countScene(scene);
    assertSame(near, renderer.drawLog.get(2), "seen from the other side, the nearest glass is now the farthest");
    assertSame(far, renderer.drawLog.get(4));
    scene.destroy();
  }

  @Test
  void blendedMeshesAtTheSameDistanceKeepTheirOrderAndManyOfThemStillSort() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    scene.setFrustumCulling(false);
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial left = material(FlixelMaterial.AlphaMode.BLEND);
    FlixelMaterial right = material(FlixelMaterial.AlphaMode.BLEND);
    scene.add(new FlixelModel(mesh, left, -2f, 0f, 0f));
    scene.add(new FlixelModel(mesh, right, 2f, 0f, 0f));
    int many = 40;
    FlixelArray<FlixelMaterial> panes = new FlixelArray<>(FlixelMaterial[]::new);
    for (int i = 0; i < many; i++) {
      FlixelMaterial pane = material(FlixelMaterial.AlphaMode.BLEND);
      panes.add(pane);
      scene.add(new FlixelModel(mesh, pane, 0f, 0f, (i * 7) % many - 50f));
    }
    FlixelRenderer3d renderer = logging();
    for (int frame = 0; frame < 2; frame++) {
      renderer.drawLog.clear();
      renderer.countScene(scene);
      assertEquals(many + 2, renderer.drawLog.getSize());
      for (int k = 1; k < many; k++) {
        int before = panes.indexOf(renderer.drawLog.get(k - 1), true);
        int after = panes.indexOf(renderer.drawLog.get(k), true);
        assertTrue((before * 7) % many < (after * 7) % many, "pane " + k + " is nearer than the one before it");
      }
      assertSame(left, renderer.drawLog.get(many), "equal distances keep the order they were drawn in");
      assertSame(right, renderer.drawLog.get(many + 1));
    }
    scene.destroy();
  }

  @Test
  void blendedMeshesOutOfViewAreCulledAndAThrowingChildDropsTheRest() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial glass = material(FlixelMaterial.AlphaMode.BLEND);
    scene.add(new FlixelModel(mesh, glass));
    scene.add(new FlixelModel(mesh, glass, 0f, 0f, 30f));
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    assertEquals(1, renderer.drawLog.getSize());
    assertEquals(1, renderer.getCulledCount(), "the glass behind the camera");

    scene.add(new FlixelBasic3d() {
      @Override
      public void draw3d(@NotNull FlixelRenderer3d r) {
        throw new IllegalStateException("broken child");
      }
    });
    renderer.drawLog.clear();
    assertThrows(IllegalStateException.class, () -> renderer.countScene(scene));
    assertEquals(0, renderer.drawLog.getSize(), "the glass kept before the throw is never drawn");
    assertNull(renderer.getScene());
    scene.destroy();
  }

  @Test
  void outlinePipelinesCullFrontFacesAndHaveTheirOwnKeys() {
    FlixelShader3d hull = FlixelShader3d.outline();
    assertTrue(hull.isValid());
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, hull.getVertexEntry(), "the outline pushes vertices out in vs_main");
    assertTrue(hull.handlesAlpha(), "outlines are cut out like the mesh in MASK mode");
    assertEquals(GpuCullMode.FRONT, FlixelRenderer3d.cullMode(FlixelRenderer3d.CULL_FRONT));
    assertEquals(GpuCullMode.BACK, FlixelRenderer3d.cullMode(FlixelRenderer3d.CULL_BACK));
    assertEquals(GpuCullMode.NONE, FlixelRenderer3d.cullMode(FlixelRenderer3d.CULL_NONE));
    for (FlixelMaterial.AlphaMode mode : FlixelMaterial.AlphaMode.values()) {
      long front = FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_FRONT, false, mode);
      assertNotEquals(front, FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_BACK, false, mode));
      assertNotEquals(front, FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_NONE, false, mode));
      assertNotEquals(front, FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_FRONT, true, mode),
          "a mirrored outline swaps its front faces too");
    }
    assertEquals(FlixelRenderer3d.pipelineKey(hull, true, false, FlixelMaterial.AlphaMode.OPAQUE),
        FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_NONE, false, FlixelMaterial.AlphaMode.OPAQUE));
    assertEquals(FlixelRenderer3d.pipelineKey(hull, false, true, FlixelMaterial.AlphaMode.MASK),
        FlixelRenderer3d.pipelineKey(hull, FlixelRenderer3d.CULL_BACK, true, FlixelMaterial.AlphaMode.MASK));
  }

  @Test
  void outlinesFollowTheModelOrTheMaterialAndSkipBlendedMeshes() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial opaque = material(FlixelMaterial.AlphaMode.OPAQUE).setOutline(FlixelColor.BLACK, 0.05f);
    FlixelMaterial mask = material(FlixelMaterial.AlphaMode.MASK).setOutlinePixels(FlixelColor.BLACK, 2f);
    FlixelMaterial blend = material(FlixelMaterial.AlphaMode.BLEND).setOutline(FlixelColor.BLACK, 0.05f);
    FlixelMaterial plain = material(FlixelMaterial.AlphaMode.OPAQUE);
    scene.add(new FlixelModel(mesh, opaque));
    scene.add(new FlixelModel(mesh, mask, 1f, 0f, 0f));
    scene.add(new FlixelModel(mesh, blend, -1f, 0f, 0f));
    FlixelModel plainModel = new FlixelModel(mesh, plain, 0f, 1f, 0f);
    scene.add(plainModel);
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    assertEquals(2, renderer.getOutlineCount(), "the blended mesh and the plain one have none");
    assertEquals(4, renderer.drawLog.getSize(), "outlines are not ordinary draws");

    plainModel.setOutline(FlixelColor.RED, 0.1f);
    FlixelModel blendModel = new FlixelModel(mesh, blend, -2f, 0f, 0f).setOutline(FlixelColor.RED, 0.1f);
    scene.add(blendModel);
    renderer.countScene(scene);
    assertEquals(3, renderer.getOutlineCount(), "a model's outline is drawn, except over a blended material");

    FlixelModel quiet = new FlixelModel(mesh, opaque, 2f, 0f, 0f);
    scene.add(quiet);
    renderer.countScene(scene);
    assertEquals(4, renderer.getOutlineCount(), "a model whose outline is off draws its material's");
    opaque.clearOutline();
    renderer.countScene(scene);
    assertEquals(2, renderer.getOutlineCount());
    scene.destroy();
  }

  @Test
  void spritesNeverDrawAnOutlineAndCulledMeshesDrawNone() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelSprite3d sprite = new FlixelSprite3d();
    sprite.getMaterial().setOutline(FlixelColor.BLACK, 1f);
    scene.add(sprite);
    FlixelMesh mesh = FlixelMesh.box(1f);
    scene.add(new FlixelModel(mesh, material(FlixelMaterial.AlphaMode.OPAQUE).setOutline(FlixelColor.BLACK, 0.1f),
        0f, 0f, 100f));
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    assertEquals(0, renderer.getOutlineCount());
    assertEquals(1, scene.getCulledCount(), "the mesh behind the camera is culled with its outline");
    scene.destroy();
  }

  @Test
  void anOutlineInMetersWidensTheBoxThatIsCulled() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    scene.getCamera().setPosition(0f, 0f, 5f).lookAt(0f, 0f, 0f);
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelRenderer3d renderer = logging();
    renderer.countScene(scene);
    FlixelModel model = new FlixelModel(mesh, material(FlixelMaterial.AlphaMode.OPAQUE), 0f, 0f, 5.7f);
    scene.add(model);
    renderer.countScene(scene);
    assertEquals(1, scene.getCulledCount(), "the box starts 0.3 meters behind the camera's near plane");
    model.setOutline(FlixelColor.BLACK, 0.5f);
    renderer.countScene(scene);
    assertEquals(0, scene.getCulledCount(), "the outline reaches past the near plane, so the mesh is kept");
    assertEquals(1, renderer.getOutlineCount());
    scene.destroy();
  }

  @Test
  void theVertexLayoutIsPartOfThePipelineKey() {
    FlixelShader3d shader = FlixelShader3d.lit();
    long plain = FlixelRenderer3d.pipelineKey(shader, FlixelRenderer3d.LAYOUT_PLAIN, FlixelRenderer3d.CULL_BACK,
        false, FlixelMaterial.AlphaMode.OPAQUE);
    assertEquals(FlixelRenderer3d.pipelineKey(shader, FlixelRenderer3d.CULL_BACK, false,
        FlixelMaterial.AlphaMode.OPAQUE), plain);
    assertNotEquals(plain, FlixelRenderer3d.pipelineKey(shader, FlixelRenderer3d.LAYOUT_TANGENT,
        FlixelRenderer3d.CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE));
  }

  @Test
  void instancedDrawsPickTheirOwnLayoutsEntriesAndPipelineKeys() {
    FlixelShader3d lit = FlixelShader3d.lit();
    FlixelInstanceBuffer rows = new FlixelInstanceBuffer(16, FlixelInstanceBuffer.KIND_MODEL);
    FlixelInstanceBuffer sprites = new FlixelInstanceBuffer(17, FlixelInstanceBuffer.KIND_SPRITE);
    FlixelMesh plain = FlixelMesh.box(1f);
    FlixelMesh tangents = FlixelMesh.box(1f).generateTangents();
    assertEquals(FlixelRenderer3d.LAYOUT_INSTANCED, FlixelRenderer3d.layoutOf(plain, -1L, rows));
    assertEquals(FlixelRenderer3d.LAYOUT_INSTANCED_TANGENT, FlixelRenderer3d.layoutOf(tangents, 0L, rows));
    assertEquals(FlixelRenderer3d.LAYOUT_SPRITES, FlixelRenderer3d.layoutOf(tangents, -1L, sprites));
    assertEquals(FlixelRenderer3d.LAYOUT_TANGENT, FlixelRenderer3d.layoutOf(tangents, -1L, null));
    assertEquals(FlixelWgsl3d.DEFAULT_INSTANCED_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_INSTANCED));
    assertEquals(FlixelWgsl3d.INSTANCED_TANGENT_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_INSTANCED_TANGENT));
    assertEquals(FlixelWgsl3d.DEFAULT_SPRITE_BATCH_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(lit, FlixelRenderer3d.LAYOUT_SPRITES));
    FlixelShader3d own = new FlixelShader3d(TestShaders.INSTANCED, "instanced");
    assertEquals(FlixelWgsl3d.INSTANCED_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(own, FlixelRenderer3d.LAYOUT_INSTANCED_TANGENT), "a file's own entry is kept");
    assertEquals(FlixelWgsl3d.SPRITE_BATCH_VERTEX_ENTRY,
        FlixelRenderer3d.vertexEntryFor(own, FlixelRenderer3d.LAYOUT_SPRITES));
    FlixelShader3d wave = new FlixelShader3d(TestShaders.WAVE, "wave");
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelRenderer3d.vertexEntryFor(wave, FlixelRenderer3d.LAYOUT_INSTANCED));
    long first = FlixelRenderer3d.pipelineKey(lit, FlixelRenderer3d.LAYOUT_INSTANCED, FlixelRenderer3d.CULL_BACK,
        false, FlixelMaterial.AlphaMode.OPAQUE);
    for (int layout = FlixelRenderer3d.LAYOUT_PLAIN; layout <= FlixelRenderer3d.LAYOUT_SPRITES; layout++) {
      if (layout != FlixelRenderer3d.LAYOUT_INSTANCED) {
        assertNotEquals(first, FlixelRenderer3d.pipelineKey(lit, layout, FlixelRenderer3d.CULL_BACK, false,
            FlixelMaterial.AlphaMode.OPAQUE), "layout " + layout);
      }
    }
    own.destroy();
    wave.destroy();
  }

  @Test
  void upToEightLightsAreSentInTheOrderTheyWereAdded() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    FlixelArray<FlixelLight> lights = new FlixelArray<>(FlixelLight[]::new);
    lights.add(FlixelLight.point(0f, 0f, 0f));
    lights.add(FlixelLight.directional(0f, -1f, 0f).setEnabled(false));
    lights.add(null);
    lights.add(FlixelLight.spot(0f, 0f, -1f, 0f, 0f, -1f));
    assertEquals(2, renderer.pickLights(lights, 0f, 0f, 0f));
    assertEquals(0, renderer.getPickedLight(0));
    assertEquals(3, renderer.getPickedLight(1));
  }

  @Test
  void withMoreThanEightLightsDirectionalLightsComeFirstThenTheNearestReach() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    FlixelArray<FlixelLight> lights = new FlixelArray<>(FlixelLight[]::new);
    for (int i = 0; i < 10; i++) {
      lights.add(FlixelLight.point(100f - i * 10f, 0f, 0f));
    }
    lights.add(FlixelLight.directional(0f, -1f, 0f));
    lights.add(FlixelLight.point(1000f, 0f, 0f).setRange(985f));
    lights.add(FlixelLight.directional(1f, -1f, 0f));
    assertEquals(FlixelWgsl3d.MAX_LIGHTS, renderer.pickLights(lights, 0f, 0f, 0f));
    assertEquals(10, renderer.getPickedLight(0), "directional lights first, in their order");
    assertEquals(12, renderer.getPickedLight(1));
    assertEquals(9, renderer.getPickedLight(2), "the point light at 10 meters");
    assertEquals(11, renderer.getPickedLight(3), "a far light whose range nearly reaches the camera counts as near");
    assertEquals(8, renderer.getPickedLight(4));
    assertEquals(7, renderer.getPickedLight(5));
    assertEquals(6, renderer.getPickedLight(6));
    assertEquals(5, renderer.getPickedLight(7), "the farther point lights are left out");

    FlixelArray<FlixelLight> suns = new FlixelArray<>(FlixelLight[]::new);
    for (int i = 0; i < 12; i++) {
      suns.add(FlixelLight.directional(0f, -1f, 0f));
    }
    suns.add(FlixelLight.point(0f, 0f, 0f));
    assertEquals(FlixelWgsl3d.MAX_LIGHTS, renderer.pickLights(suns, 0f, 0f, 0f));
    for (int i = 0; i < FlixelWgsl3d.MAX_LIGHTS; i++) {
      assertEquals(i, renderer.getPickedLight(i), "the first eight suns, in order");
    }
  }
}
