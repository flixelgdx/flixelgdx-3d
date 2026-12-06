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

class FlixelBrdfTest {

  private static final float EPSILON = 1e-5f;

  @Test
  void theDistributionPeaksAlongTheNormalAndSpreadsWithRoughness() {
    assertEquals((float) (1.0 / (Math.PI * 0.25)), FlixelBrdf.distribution(1f, 0.5f), EPSILON,
        "head-on it is 1 / (pi * alpha^2)");
    assertEquals((float) (1.0 / Math.PI), FlixelBrdf.distribution(0.3f, 1f), EPSILON,
        "a fully rough surface spreads evenly");
    // At 60 degrees with alpha 0.5: 0.25 / (pi * (0.25 * -0.75 + 1)^2) = 0.25 / (pi * 0.66015625).
    assertEquals((float) (0.25 / (Math.PI * 0.66015625)), FlixelBrdf.distribution(0.5f, 0.5f), EPSILON);
    assertTrue(FlixelBrdf.distribution(1f, 0.1f) > FlixelBrdf.distribution(1f, 0.5f), "smooth is sharper");
  }

  @Test
  void theVisibilityIsAQuarterHeadOnAndFallsAtGrazingAngles() {
    assertEquals(0.25f, FlixelBrdf.visibility(1f, 1f, 0.5f), EPSILON, "0.5 / (1 + 1)");
    assertEquals(0.25f, FlixelBrdf.visibility(1f, 1f, 1f), EPSILON);
    // With alpha 1: 0.5 / (nDotL + nDotV) = 0.5 / 1.5.
    assertEquals(1f / 3f, FlixelBrdf.visibility(0.5f, 1f, 1f), EPSILON);
    // With alpha 0 (a mirror) it is 1 / (4 * nDotL * nDotV): 0.5 / (2 * 0.5 * 0.5).
    assertEquals(1f, FlixelBrdf.visibility(0.5f, 0.5f, 0f), EPSILON);
    assertEquals(0.5f / 0.00001f, FlixelBrdf.visibility(0f, 0f, 0f), 1f, "never a division by zero");
  }

  @Test
  void theFresnelTermGoesFromF0HeadOnToWhiteAtGrazingAngles() {
    assertEquals(0.04f, FlixelBrdf.fresnel(0.04f, 1f), EPSILON);
    assertEquals(1f, FlixelBrdf.fresnel(0.04f, 0f), EPSILON);
    assertEquals(0.04f + 0.96f / 32f, FlixelBrdf.fresnel(0.04f, 0.5f), EPSILON, "(1 - 0.5)^5 is 1 / 32");
    assertEquals(0.9f, FlixelBrdf.fresnel(0.9f, 2f), EPSILON, "the cosine is clamped");
  }
}
