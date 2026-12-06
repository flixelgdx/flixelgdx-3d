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

  /**
   * The 4x4 ordered dithering (Bayer) pattern of {@code flixel3d_dither_threshold(fragCoord)}, row by row: the value at
   * column {@code x} and row {@code y} of the screen (both modulo 4) is {@code BAYER[y * 4 + x]}.
   */
  static final int[] BAYER = { 0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5 };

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

  /**
   * Returns the dithering threshold of a pixel, like {@code flixel3d_dither_threshold(fragCoord)}.
   *
   * @param x The column of the pixel. Only its remainder by 4 counts.
   * @param y The row of the pixel. Only its remainder by 4 counts.
   * @return {@code (BAYER[y % 4 * 4 + x % 4] + 0.5) / 16}, from 1/32 to 31/32.
   */
  static float ditherThreshold(int x, int y) {
    return (BAYER[(y & 3) * 4 + (x & 3)] + 0.5f) / 16f;
  }

  /**
   * Lowers one color channel to a number of steps, like {@code flixel3d_dither(color, fragCoord)} does to each one.
   *
   * @param value The channel, from 0 to 1. Values outside are clamped.
   * @param levels How many steps above 0 the channel keeps, such as 31 for 5 bits.
   * @param threshold How far into a step the value must reach to move up to the next one: 0.5 rounds to the nearest
   *     step, and {@link #ditherThreshold(int, int)} dithers.
   * @return The lowered channel, a whole number of steps divided by {@code levels}.
   */
  static float quantize(float value, float levels, float threshold) {
    float clamped = Math.min(Math.max(value, 0f), 1f);
    float steps = (float) Math.floor(clamped * levels + threshold);
    return Math.min(steps / levels, 1f);
  }

  /**
   * Returns how many steps above 0 a color channel with a number of bits keeps.
   *
   * @param bits The bits per channel, from 1 to 8.
   * @return {@code 2^bits - 1}, such as 31 for 5 bits and 255 for 8.
   */
  static int levels(int bits) {
    return (1 << bits) - 1;
  }
}
