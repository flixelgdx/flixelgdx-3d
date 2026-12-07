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
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelLightTest {

  private static final float EPSILON = 1e-6f;

  @Test
  void aNewLightIsAWhiteSunAtNoon() {
    FlixelLight light = new FlixelLight();
    assertSame(FlixelLight.Type.DIRECTIONAL, light.getType());
    assertEquals(-1f, light.getDirectionY());
    assertEquals(1f, light.getIntensity());
    assertTrue(light.isEnabled());
    assertEquals(FlixelColor.WHITE.getRgba8888(), light.getColor().getRgba8888());
  }

  @Test
  void theDirectionIsNormalized() {
    FlixelLight light = FlixelLight.directional(3f, 0f, -4f);
    assertEquals(0.6f, light.getDirectionX(), EPSILON);
    assertEquals(0f, light.getDirectionY(), EPSILON);
    assertEquals(-0.8f, light.getDirectionZ(), EPSILON);
    FlixelVector3 out = new FlixelVector3();
    assertSame(out, light.getDirection(out));
    assertEquals(1f, out.length(), EPSILON);
  }

  @Test
  void aZeroDirectionIsRejected() {
    FlixelLight light = new FlixelLight();
    assertThrows(IllegalArgumentException.class, () -> light.setDirection(0f, 0f, 0f));
    assertThrows(IllegalArgumentException.class, () -> light.setDirection(Float.NaN, 0f, 0f));
    assertEquals(-1f, light.getDirectionY(), "a rejected direction leaves the old one");
  }

  @Test
  void colorIntensityAndSwitchCanBeChanged() {
    FlixelLight light = new FlixelLight().setColor(1f, 0.5f, 0.25f).setIntensity(2f).setEnabled(false);
    assertEquals(0.5f, light.getColor().getGreen(), 0.01f);
    assertEquals(2f, light.getIntensity());
    assertFalse(light.isEnabled());
    light.setIntensity(-1f).setColor(FlixelColor.RED);
    assertEquals(0f, light.getIntensity());
    assertEquals(FlixelColor.RED.getRgba8888(), light.getColor().getRgba8888());
  }

  @Test
  void pointAndSpotLightsKeepTheirPositionRangeAndCone() {
    FlixelLight bulb = FlixelLight.point(1f, 2f, 3f).setRange(5f);
    assertSame(FlixelLight.Type.POINT, bulb.getType());
    assertEquals(1f, bulb.getX());
    assertEquals(2f, bulb.getY());
    assertEquals(3f, bulb.getZ());
    assertEquals(5f, bulb.getRange());
    FlixelVector3 out = new FlixelVector3();
    assertSame(out, bulb.getPosition(out));
    assertEquals(3f, out.z);

    FlixelLight torch = FlixelLight.spot(0f, 1f, 0f, 0f, -2f, 0f);
    assertSame(FlixelLight.Type.SPOT, torch.getType());
    assertEquals(-1f, torch.getDirectionY(), EPSILON);
    assertEquals(0f, torch.getInnerCone(), EPSILON);
    assertEquals(FlixelLight.DEFAULT_OUTER_CONE, torch.getOuterCone(), 1e-4f);
    assertEquals((float) (Math.PI / 4.0), torch.getOuterConeRad(), EPSILON);
    torch.setCone(10f, 20f);
    assertEquals(10f, torch.getInnerCone(), 1e-4f);
    assertEquals((float) Math.toRadians(20.0), torch.getOuterConeRad(), EPSILON);
    assertEquals((float) Math.cos(Math.toRadians(10.0)), torch.getCosInner(), EPSILON);
    assertEquals((float) Math.cos(Math.toRadians(20.0)), torch.getCosOuter(), EPSILON);

    FlixelLight degrees = FlixelLight.spot(0f, 0f, 0f, 1f, 0f, 0f, 30f, 60f);
    assertEquals(60f, degrees.getOuterCone(), 1e-4f);
    FlixelLight radians = FlixelLight.spotRad(0f, 0f, 0f, 1f, 0f, 0f, 0.25f, 0.5f);
    assertEquals(0.25f, radians.getInnerConeRad(), EPSILON);
    assertEquals(0.5f, radians.getOuterConeRad(), EPSILON);
  }

  @Test
  void badRangesAndConesAreRejected() {
    FlixelLight light = FlixelLight.spot(0f, 0f, 0f, 0f, -1f, 0f);
    assertThrows(IllegalArgumentException.class, () -> light.setRange(-1f));
    assertThrows(IllegalArgumentException.class, () -> light.setRange(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> light.setRange(Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> light.setCone(-1f, 20f));
    assertThrows(IllegalArgumentException.class, () -> light.setCone(20f, 20f));
    assertThrows(IllegalArgumentException.class, () -> light.setCone(30f, 20f));
    assertThrows(IllegalArgumentException.class, () -> light.setCone(10f, 91f));
    assertThrows(IllegalArgumentException.class, () -> light.setConeRad(Float.NaN, 1f));
    assertThrows(NullPointerException.class, () -> new FlixelLight(null));
    assertEquals(0f, light.getRange(), "a rejected range leaves the old one");
    assertEquals(FlixelLight.DEFAULT_OUTER_CONE, light.getOuterCone(), 1e-4f);
    light.setCone(0f, 90f);
    assertEquals(90f, light.getOuterCone(), 1e-4f);
  }

  @Test
  void theRangeFalloffIsTheInverseSquareInsideASmoothWindow() {
    assertEquals(1f, FlixelLight.rangeFalloff(1f, 0f), EPSILON, "1 meter without a range");
    assertEquals(0.25f, FlixelLight.rangeFalloff(4f, 0f), EPSILON, "2 meters is a quarter");
    assertEquals(1f / 9f, FlixelLight.rangeFalloff(9f, 0f), EPSILON);
    // At 2 meters of a 4 meter range: (1 - (2 / 4)^4) / 4 = (1 - 1 / 16) / 4.
    assertEquals(15f / 64f, FlixelLight.rangeFalloff(4f, 4f), EPSILON);
    assertEquals(0f, FlixelLight.rangeFalloff(16f, 4f), EPSILON, "nothing at the range");
    assertEquals(0f, FlixelLight.rangeFalloff(25f, 4f), EPSILON, "nothing past the range");
    assertEquals(10000f, FlixelLight.rangeFalloff(0f, 0f), 1f, "a point on the light is bright but finite");
  }

  @Test
  void theConeFalloffFadesFromTheInnerToTheOuterAngleWithASquaredCurve() {
    float inner = (float) Math.cos(Math.toRadians(10.0));
    float outer = (float) Math.cos(Math.toRadians(20.0));
    assertEquals(1f, FlixelLight.coneFalloff(1f, inner, outer), EPSILON, "the center is fully lit");
    assertEquals(1f, FlixelLight.coneFalloff(inner, inner, outer), 1e-5f);
    assertEquals(0f, FlixelLight.coneFalloff(outer, inner, outer), 1e-5f);
    assertEquals(0f, FlixelLight.coneFalloff(0f, inner, outer), EPSILON, "outside the cone");
    float half = (inner + outer) * 0.5f;
    assertEquals(0.25f, FlixelLight.coneFalloff(half, inner, outer), 1e-4f, "halfway is a quarter");
    assertEquals(1f, FlixelLight.coneFalloff(0.502f, 0.5f, 0.5f), EPSILON, "equal angles give a hard edge");
    assertEquals(0f, FlixelLight.coneFalloff(0.498f, 0.5f, 0.5f), EPSILON);
  }

  @Test
  void theAmountAtAPointFollowsTheKindOfLight() {
    assertEquals(2f, FlixelLight.directional(0f, -1f, 0f).setIntensity(2f).getAmountAt(100f, 5f, -3f), EPSILON);
    FlixelLight bulb = FlixelLight.point(0f, 2f, 0f).setIntensity(8f);
    assertEquals(2f, bulb.getAmountAt(0f, 0f, 0f), EPSILON, "8 / 2^2");
    bulb.setRange(4f);
    assertEquals(2f * 15f / 16f, bulb.getAmountAt(0f, 0f, 0f), 1e-5f);
    assertEquals(0f, bulb.getAmountAt(0f, -3f, 0f), EPSILON);
    bulb.setEnabled(false);
    assertEquals(0f, bulb.getAmountAt(0f, 0f, 0f));

    FlixelLight torch = FlixelLight.spot(0f, 0f, 0f, 0f, 0f, -1f, 10f, 20f);
    assertEquals(0.25f, torch.getAmountAt(0f, 0f, -2f), EPSILON, "straight ahead, 2 meters away");
    assertEquals(0f, torch.getAmountAt(0f, 0f, 2f), EPSILON, "behind the light");
    assertEquals(0f, torch.getAmountAt(2f, 0f, -2f), EPSILON, "45 degrees is outside the cone");
    assertEquals(10000f, torch.getAmountAt(0f, 0f, 0f), 1f, "a point on the light counts as inside the cone");
  }

  @Test
  void anAttachedLightFollowsTheObjectsPositionAndRotation() {
    FlixelObject3d car = new FlixelObject3d();
    FlixelLight headlight = FlixelLight.spot(0f, 0f, -2f, 0f, 0f, -1f).attachTo(car);
    assertSame(car, headlight.getParent());
    FlixelVector3 out = new FlixelVector3();
    headlight.getWorldPosition(out);
    assertEquals(-2f, out.z, EPSILON);
    car.setPosition(10f, 0f, 0f).setAngleY(90f);
    headlight.getWorldPosition(out);
    assertEquals(8f, out.x, 1e-4f, "turning left by 90 degrees points -z toward -x");
    assertEquals(0f, out.z, 1e-4f);
    headlight.getWorldDirection(out);
    assertEquals(-1f, out.x, 1e-4f);
    assertEquals(0f, out.z, 1e-4f);
    assertEquals(-1f, headlight.getDirection(out).z, EPSILON, "the local direction is unchanged");
    assertEquals(0.25f, headlight.getAmountAt(6f, 0f, 0f), 1e-4f, "2 meters in front of the headlight");

    car.setScale(0f, 0f, 0f);
    headlight.getWorldDirection(out);
    assertEquals(-1f, out.z, EPSILON, "an object scaled to nothing leaves the local direction");
    headlight.attachTo(null);
    assertEquals(-2f, headlight.getWorldPosition(out).z, EPSILON);
    assertEquals(-1f, headlight.getWorldDirection(out).z, EPSILON);
  }

  @Test
  void shadowsAreOffByDefaultWithTheDocumentedSettings() {
    FlixelLight light = new FlixelLight();
    assertFalse(light.isCastShadows());
    assertEquals(FlixelLight.DEFAULT_SHADOW_MAP_SIZE, light.getShadowMapSize());
    assertEquals(2048, light.getShadowMapSize());
    assertEquals(FlixelLight.DEFAULT_SHADOW_BIAS, light.getShadowBias());
    assertEquals(FlixelLight.DEFAULT_SHADOW_SLOPE_BIAS, light.getShadowSlopeBias());
    assertEquals(FlixelLight.DEFAULT_SHADOW_DISTANCE, light.getShadowDistance());
  }

  @Test
  void shadowSettingsChainAndAreKept() {
    FlixelLight light = FlixelLight.spot(0f, 2f, 0f, 0f, -1f, 0f).setCastShadows(true).setShadowMapSize(512)
        .setShadowBias(0f).setShadowSlopeBias(3.5f).setShadowDistance(12f);
    assertTrue(light.isCastShadows());
    assertEquals(512, light.getShadowMapSize());
    assertEquals(0f, light.getShadowBias());
    assertEquals(3.5f, light.getShadowSlopeBias());
    assertEquals(12f, light.getShadowDistance());
    light.setShadowMapSize(FlixelLight.MIN_SHADOW_MAP_SIZE).setShadowMapSize(FlixelLight.MAX_SHADOW_MAP_SIZE);
    assertEquals(8192, light.getShadowMapSize());
    assertFalse(light.setCastShadows(false).isCastShadows());
  }

  @Test
  void invalidShadowSettingsAreRejectedAndLeaveTheOldValues() {
    FlixelLight light = new FlixelLight();
    assertThrows(IllegalArgumentException.class, () -> light.setShadowMapSize(15));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowMapSize(8193));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowBias(-0.1f));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowBias(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowSlopeBias(Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowSlopeBias(-1f));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowDistance(0f));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowDistance(Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> light.setShadowDistance(Float.NaN));
    assertEquals(2048, light.getShadowMapSize());
    assertEquals(FlixelLight.DEFAULT_SHADOW_BIAS, light.getShadowBias());
    assertEquals(FlixelLight.DEFAULT_SHADOW_SLOPE_BIAS, light.getShadowSlopeBias());
    assertEquals(FlixelLight.DEFAULT_SHADOW_DISTANCE, light.getShadowDistance());
  }
}
