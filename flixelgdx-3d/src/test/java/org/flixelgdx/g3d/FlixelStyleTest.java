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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelStyleTest {

  @Test
  void threeBandsGiveShadowHalfLightAndFullLight() {
    assertEquals(0f, FlixelStyle.toonBand(0f, 3f));
    assertEquals(0f, FlixelStyle.toonBand(0.33f, 3f));
    assertEquals(0.5f, FlixelStyle.toonBand(0.34f, 3f));
    assertEquals(0.5f, FlixelStyle.toonBand(0.66f, 3f));
    assertEquals(1f, FlixelStyle.toonBand(0.67f, 3f));
    assertEquals(1f, FlixelStyle.toonBand(1f, 3f), "a surface facing the light head-on is in the last band");
  }

  @Test
  void bandsAreEvenlySpacedFromDarkToFullyLit() {
    for (int bands = 2; bands <= 8; bands++) {
      float previous = -1f;
      int distinct = 0;
      for (int i = 0; i <= 1000; i++) {
        float value = FlixelStyle.toonBand(i / 1000f, bands);
        assertTrue(value >= previous, "the brightness never goes down as the light goes up");
        if (value != previous) {
          assertEquals(distinct / (bands - 1f), value, 1e-6f);
          distinct++;
        }
        previous = value;
      }
      assertEquals(bands, distinct, bands + " bands give " + bands + " brightness levels");
    }
  }

  @Test
  void amountsOutsideTheRangeAreClampedAndFewerThanTwoBandsLightEverything() {
    assertEquals(0f, FlixelStyle.toonBand(-2f, 4f));
    assertEquals(1f, FlixelStyle.toonBand(3f, 4f));
    assertEquals(1f, FlixelStyle.toonBand(0f, 1f));
    assertEquals(1f, FlixelStyle.toonBand(0.5f, 0f));
    assertEquals(FlixelStyle.toonBand(0.5f, 3f), FlixelStyle.toonBand(0.5f, 3.9f), "only the whole part counts");
  }

  @Test
  void aSnappedPointLandsOnTheNearestPixelOfTheGrid() {
    int[] sizes = { 320, 240, 64, 7 };
    for (int size : sizes) {
      for (int i = -50; i <= 50; i++) {
        float ndc = i / 50f * 0.987f;
        float snapped = FlixelStyle.snap(ndc, size);
        float pixel = (snapped * 0.5f + 0.5f) * size;
        assertEquals(Math.round(pixel), pixel, 1e-3f, "lands on a whole pixel of " + size);
        float original = (ndc * 0.5f + 0.5f) * size;
        assertTrue(Math.abs(pixel - original) <= 0.5f + 1e-3f, "moves by half a pixel at most");
        assertEquals(snapped, FlixelStyle.snap(snapped, size), 1e-6f, "a snapped point stays put");
      }
    }
  }

  @Test
  void snappingFollowsTheResolutionAndTreatsTinySizesAsOnePixel() {
    assertEquals(0f, FlixelStyle.snap(0.002f, 320f), 1e-6f, "the center is a grid line of an even size");
    assertEquals(1f / 160f, FlixelStyle.snap(0.005f, 320f), 1e-6f, "1.6 pixels right of the center rounds to 2");
    assertEquals(0.5f, FlixelStyle.snap(0.25f, 4f), "halves round up");
    assertEquals(-1f, FlixelStyle.snap(-0.9f, 1f));
    assertEquals(FlixelStyle.snap(0.3f, 1f), FlixelStyle.snap(0.3f, 0f));
    assertEquals(0.5f, FlixelStyle.snap(0.45f, 4f), 1e-6f, "a 4 pixel grid only has lines at -1, -0.5, 0, 0.5 and 1");
  }
}
