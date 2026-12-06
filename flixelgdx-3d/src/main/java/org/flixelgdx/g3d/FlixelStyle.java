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

/**
 * The math of the preamble's stylized helpers, written again in Java.
 *
 * <p>Every method here gives the same answer as the WGSL function of the same purpose in {@link FlixelWgsl3d#PREAMBLE},
 * so the rules can be checked on the CPU, in unit tests, without a GPU. Change both together.
 */
final class FlixelStyle {

  private FlixelStyle() {}

  /**
   * Splits an amount of light into flat bands, like {@code flixel3d_toon_band(amount, bands)}.
   *
   * <p>The amount is clamped to the range from 0 to 1 and cut into {@code bands} equal parts; the part it falls in
   * gives an evenly spaced brightness from 0 (the first part) to 1 (the last one). With 3 bands, amounts below 1/3
   * give 0, amounts below 2/3 give 0.5 and the rest give 1. Fewer than 2 bands give 1 everywhere.
   *
   * @param amount How much light reaches the surface, usually the cosine between its normal and the light.
   * @param bands How many bands there are. Only the whole part counts.
   * @return The brightness of the band, from 0 to 1.
   */
  static float toonBand(float amount, float bands) {
    float count = (float) Math.floor(bands);
    if (count < 2f) {
      return 1f;
    }
    float clamped = Math.min(Math.max(amount, 0f), 1f);
    float band = Math.min((float) Math.floor(clamped * count), count - 1f);
    return band / (count - 1f);
  }

  /**
   * Snaps one coordinate of a point on screen to the pixel grid of a color target, like {@code flixel3d_snap(clip)}.
   *
   * <p>The coordinate is in normalized device coordinates, from -1 at one edge of the target to 1 at the other. It is
   * turned into pixels, rounded to the nearest whole pixel (halves round up), and turned back.
   *
   * @param ndc The coordinate, usually the clip coordinate divided by the clip w.
   * @param size The width (for x) or height (for y) of the target, in pixels. Sizes below 1 count as 1.
   * @return The snapped coordinate.
   */
  static float snap(float ndc, float size) {
    float pixels = Math.max(size, 1f);
    float pixel = (float) Math.floor((ndc * 0.5f + 0.5f) * pixels + 0.5f);
    return pixel / pixels * 2f - 1f;
  }
}
