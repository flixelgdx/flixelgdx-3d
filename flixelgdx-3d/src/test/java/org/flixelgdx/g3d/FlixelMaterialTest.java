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

import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.graphics.FlixelNoopTexture;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.math.FlixelVector;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelMaterialTest {

  private static float floatAt(FlixelMaterial material, int offset) {
    return ByteBuffer.wrap(material.getUniforms().getData()).order(ByteOrder.LITTLE_ENDIAN).getFloat(offset);
  }

  @Test
  void theFactoriesPickTheBuiltInShadersAndCopyTheColor() {
    FlixelColor color = new FlixelColor(FlixelColor.RED);
    FlixelMaterial unlit = FlixelMaterial.unlit(color);
    FlixelMaterial lit = FlixelMaterial.lit(color);
    assertSame(FlixelShader3d.unlit(), unlit.getShader());
    assertSame(FlixelShader3d.lit(), lit.getShader());
    color.set(FlixelColor.BLUE);
    assertEquals(FlixelColor.RED.getRgba8888(), unlit.getColor().getRgba8888(), "the color was copied");
    assertSame(FlixelShader3d.unlit(), new FlixelMaterial().getShader());
    assertEquals(FlixelColor.WHITE.getRgba8888(), new FlixelMaterial().getColor().getRgba8888());
  }

  @Test
  void builtInMaterialsHaveNoUniformsAndIgnoreThem() {
    FlixelMaterial material = new FlixelMaterial();
    assertNull(material.getUniforms());
    assertFalse(material.hasUniform("amount"));
    assertSame(material, material.setUniform("amount", 1f).setUniform("count", 2)
        .setUniform("tint", FlixelColor.RED).setUniform("m", new FlixelMatrix())
        .setUniform("v", 1f, 2f).setUniform("v", 1f, 2f, 3f).setUniform("v", 1f, 2f, 3f, 4f));
  }

  @Test
  void customUniformsAreWrittenByName() {
    FlixelMaterial material = new FlixelMaterial(new FlixelShader3d(TestShaders.TINT));
    assertNotNull(material.getUniforms());
    assertTrue(material.hasUniform("amount"));
    assertTrue(material.hasUniform("tint"));
    assertFalse(material.hasUniform("missing"));
    material.setUniform("amount", 0.5f).setUniform("tint", 0.1f, 0.2f, 0.3f, 0.4f);
    assertEquals(0.5f, floatAt(material, 0));
    assertEquals(0.1f, floatAt(material, 16));
    assertEquals(0.4f, floatAt(material, 28));
    material.setUniform("tint", FlixelColor.WHITE).setUniform("amount", 3);
    assertEquals(1f, floatAt(material, 16));
    assertEquals(3f, floatAt(material, 0));
    material.setUniform("tint", new FlixelVector(5f, 6f)).setUniform("tint", new FlixelVector3(7f, 8f, 9f));
    assertEquals(7f, floatAt(material, 16));
    assertEquals(9f, floatAt(material, 24));
    material.setUniform("tint", 1f, 2f).setUniform("tint", 1f, 2f, 3f);
    assertEquals(3f, floatAt(material, 24));
    material.setUniform("missing", 1f).setUniform("tint", new FlixelMatrix());
  }

  @Test
  void colorTextureAndSidesCanBeChanged() {
    FlixelNoopTexture texture = new FlixelNoopTexture(4, 4);
    FlixelMaterial material = new FlixelMaterial().setColor(0.5f, 0.25f, 1f, 1f).setTexture(texture)
        .setDoubleSided(true);
    assertEquals(0.25f, material.getColor().getGreen(), 0.01f);
    assertSame(texture, material.getTexture());
    assertTrue(material.isDoubleSided());
    material.setTexture(null).setColor(FlixelColor.GREEN);
    assertNull(material.getTexture());
    assertEquals(FlixelColor.GREEN.getRgba8888(), material.getColor().getRgba8888());
  }

  @Test
  void aLoadedTextureIsHeldUntilTheMaterialLetsGoOfIt() {
    FlixelMaterial material = new FlixelMaterial().loadTexture(TestShaders.file("crate.png", ""));
    assertNotNull(material.getTexture());
    material.loadTexture(TestShaders.file("other.png", ""));
    assertNotNull(material.getTexture());
    material.destroy();
    assertTrue(material.isDestroyed());
    assertNull(material.getTexture());
    material.destroy();
  }

  @Test
  void loadingAShaderFileGivesAMaterialWithItsUniforms() {
    FlixelMaterial material = FlixelMaterial.load(TestShaders.file("shaders/3d/tint.wgsl", TestShaders.TINT));
    assertTrue(material.getShader().isValid());
    assertTrue(material.hasUniform("tint"));
  }

  @Test
  void samplingAlphaAndSurfaceValuesHaveDefaultsAndCanBeChanged() {
    FlixelMaterial material = new FlixelMaterial();
    assertEquals(FlixelMaterial.TextureFilter.DEFAULT, material.getFilter());
    assertEquals(FlixelMaterial.TextureWrap.REPEAT, material.getWrapU());
    assertEquals(FlixelMaterial.TextureWrap.REPEAT, material.getWrapV());
    assertEquals(FlixelMaterial.AlphaMode.OPAQUE, material.getAlphaMode());
    assertEquals(0.5f, material.getAlphaCutoff());
    assertEquals(0f, material.getMetallic());
    assertEquals(1f, material.getRoughness());
    assertEquals(FlixelColor.BLACK.getRgba8888(), material.getEmissive().getRgba8888());
    assertSame(material, material.setFilter(FlixelMaterial.TextureFilter.NEAREST)
        .setWrap(FlixelMaterial.TextureWrap.CLAMP, FlixelMaterial.TextureWrap.MIRROR)
        .setAlphaMode(FlixelMaterial.AlphaMode.BLEND).setAlphaCutoff(0.1f).setMetallic(1f).setRoughness(0.2f));
    material.getEmissive().set(FlixelColor.RED);
    assertEquals(FlixelMaterial.TextureFilter.NEAREST, material.getFilter());
    assertEquals(FlixelMaterial.TextureWrap.CLAMP, material.getWrapU());
    assertEquals(FlixelMaterial.TextureWrap.MIRROR, material.getWrapV());
    assertEquals(FlixelMaterial.AlphaMode.BLEND, material.getAlphaMode());
    assertEquals(0.1f, material.getAlphaCutoff());
    assertEquals(1f, material.getMetallic());
    assertEquals(0.2f, material.getRoughness());
    assertEquals(FlixelColor.RED.getRgba8888(), material.getEmissive().getRgba8888());
    assertThrows(NullPointerException.class, () -> material.setFilter(null));
    assertThrows(NullPointerException.class, () -> material.setWrap(null, FlixelMaterial.TextureWrap.REPEAT));
    assertThrows(NullPointerException.class, () -> material.setWrap(FlixelMaterial.TextureWrap.REPEAT, null));
    assertThrows(NullPointerException.class, () -> material.setAlphaMode(null));
  }

  @Test
  void aToonMaterialUsesTheToonShaderWithThreeBandsAndNoRim() {
    FlixelMaterial material = FlixelMaterial.toon(FlixelColor.ORANGE);
    assertSame(FlixelShader3d.toon(), material.getShader());
    assertTrue(FlixelShader3d.toon().isValid());
    assertNull(material.getUniforms(), "the toon settings live in the material uniform, not in a struct of its own");
    assertEquals(FlixelColor.ORANGE.getRgba8888(), material.getColor().getRgba8888());
    assertEquals(FlixelMaterial.DEFAULT_BANDS, material.getBands());
    assertEquals(3, material.getBands());
    assertEquals(0f, material.getRimStrength());
    assertEquals(FlixelMaterial.DEFAULT_RIM_WIDTH, material.getRimWidth());
    assertEquals(FlixelColor.WHITE.getRgba8888(), material.getRimColor().getRgba8888());
  }

  @Test
  void toonSettingsCanBeChangedOnAnyMaterialAndAreChecked() {
    FlixelColor rim = new FlixelColor(FlixelColor.CYAN);
    FlixelMaterial material = FlixelMaterial.lit(FlixelColor.WHITE);
    assertSame(material, material.setBands(5).setRimLight(rim, 0.75f).setRimWidth(0.5f));
    rim.set(FlixelColor.RED);
    assertEquals(5, material.getBands());
    assertEquals(0.75f, material.getRimStrength());
    assertEquals(0.5f, material.getRimWidth());
    assertEquals(FlixelColor.CYAN.getRgba8888(), material.getRimColor().getRgba8888(), "the rim color was copied");
    material.setBands(1).setRimLight(FlixelColor.BLACK, 0f);
    assertEquals(1, material.getBands());
    assertEquals(0f, material.getRimStrength());
    assertThrows(IllegalArgumentException.class, () -> material.setBands(0));
    assertThrows(IllegalArgumentException.class, () -> material.setRimLight(FlixelColor.WHITE, -0.1f));
    assertThrows(IllegalArgumentException.class, () -> material.setRimLight(FlixelColor.WHITE, Float.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> material.setRimLight(FlixelColor.WHITE, Float.POSITIVE_INFINITY));
    assertEquals(1, material.getBands(), "a rejected value changes nothing");
  }

  @Test
  void destroyingTheToonShaderOnlyFreesItsGpuObjects() {
    FlixelShader3d.toon().destroy();
    assertFalse(FlixelShader3d.toon().isDestroyed());
    assertTrue(FlixelShader3d.toon().isValid());
  }

  @Test
  void aPhysicallyBasedMaterialUsesThePbrShaderWithGltfDefaults() {
    FlixelMaterial material = FlixelMaterial.pbr(FlixelColor.RED);
    assertSame(FlixelShader3d.pbr(), material.getShader());
    assertSame(FlixelShader3d.pbr(), FlixelShader3d.pbr());
    assertTrue(FlixelShader3d.pbr().isValid());
    assertEquals(FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY, FlixelShader3d.pbr().getFragmentEntry(), "every alpha mode works");
    assertEquals(FlixelColor.RED.getRgba8888(), material.getColor().getRgba8888());
    assertEquals(0f, material.getMetallic());
    assertEquals(1f, material.getRoughness());
    assertEquals(1f, material.getNormalScale());
    assertEquals(1f, material.getOcclusionStrength());
    assertEquals(1f, material.getEmissiveStrength());
    assertEquals(FlixelColor.BLACK.getRgba8888(), material.getEmissive().getRgba8888());
    FlixelShader3d.pbr().destroy();
    assertTrue(FlixelShader3d.pbr().isValid(), "the shared shader only frees its GPU objects");
  }

  @Test
  void physicallyBasedValuesCanBeChangedAndAreChecked() {
    FlixelMaterial material = FlixelMaterial.pbr(FlixelColor.WHITE).setMetallic(1f).setRoughness(0.25f)
        .setEmissive(1f, 0.5f, 0f).setEmissiveStrength(4f).setNormalScale(-2f).setOcclusionStrength(0.5f);
    assertEquals(1f, material.getMetallic());
    assertEquals(0.25f, material.getRoughness());
    assertEquals(0.5f, material.getEmissive().getGreen(), 0.01f);
    assertEquals(1f, material.getEmissive().getAlpha());
    assertEquals(4f, material.getEmissiveStrength());
    assertEquals(-2f, material.getNormalScale(), "a negative scale flips the bumps");
    assertEquals(0.5f, material.getOcclusionStrength());
    material.setEmissive(new FlixelColor(0f, 0f, 1f, 0.2f));
    assertEquals(1f, material.getEmissive().getBlue(), 0.01f);
    assertEquals(1f, material.getEmissive().getAlpha(), 0.01f, "the alpha is ignored");
    assertThrows(IllegalArgumentException.class, () -> material.setEmissiveStrength(-1f));
    assertThrows(IllegalArgumentException.class, () -> material.setEmissiveStrength(Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> material.setOcclusionStrength(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> material.setNormalScale(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> material.setNormalScale(Float.NEGATIVE_INFINITY));
    assertEquals(4f, material.getEmissiveStrength(), "rejected values leave the old ones");
  }

  @Test
  void everyTextureSlotHoldsItsOwnTexture() {
    FlixelMaterial material = FlixelMaterial.pbr(FlixelColor.WHITE);
    FlixelMaterial.TextureSlot[] slots = FlixelMaterial.TextureSlot.values();
    assertEquals(FlixelMaterial.SLOT_COUNT, slots.length);
    FlixelNoopTexture[] textures = new FlixelNoopTexture[slots.length];
    for (int i = 0; i < slots.length; i++) {
      textures[i] = new FlixelNoopTexture(i + 1, 1);
      assertNull(material.getTexture(slots[i]));
      assertSame(material, material.setTexture(slots[i], textures[i]));
    }
    for (int i = 0; i < slots.length; i++) {
      assertSame(textures[i], material.getTexture(slots[i]));
      assertSame(textures[i], material.getTextureAt(i));
    }
    assertSame(textures[0], material.getTexture(), "the base color is the first slot");
    material.setTexture(FlixelMaterial.TextureSlot.NORMAL, null);
    assertNull(material.getTexture(FlixelMaterial.TextureSlot.NORMAL));
    assertSame(textures[0], material.getTexture());
  }

  @Test
  void aTextureLoadedIntoASlotIsHeldUntilTheMaterialLetsGoOfIt() {
    FlixelMaterial material = FlixelMaterial.pbr(FlixelColor.WHITE)
        .loadTexture(FlixelMaterial.TextureSlot.EMISSIVE, TestShaders.file("glow.png", ""));
    assertNotNull(material.getTexture(FlixelMaterial.TextureSlot.EMISSIVE));
    assertNull(material.getTexture());
    material.loadTexture(FlixelMaterial.TextureSlot.EMISSIVE, TestShaders.file("glow2.png", ""));
    material.setTexture(FlixelMaterial.TextureSlot.EMISSIVE, null);
    assertNull(material.getTexture(FlixelMaterial.TextureSlot.EMISSIVE));
    material.loadTexture(FlixelMaterial.TextureSlot.OCCLUSION, TestShaders.file("ao.png", ""));
    material.destroy();
    assertNull(material.getTexture(FlixelMaterial.TextureSlot.OCCLUSION));
  }
}
