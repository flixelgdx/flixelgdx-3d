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
}
