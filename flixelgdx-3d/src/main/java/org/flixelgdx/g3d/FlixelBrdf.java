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
 * The terms of the physically based shader's reflection model on the CPU, the same math as the
 * {@code flixel3d_brdf_...} helpers of the 3D preamble.
 *
 * <p>The shader cannot be run in a unit test, so this class holds a copy of its math that can: the tests check each
 * term against values worked out by hand, which catches a sign or an exponent that went wrong in either copy. Keep the
 * two in step. See {@link FlixelShader3d#pbr()} for what the terms mean.
 */
final class FlixelBrdf {

  private FlixelBrdf() {}

  /**
   * Returns the GGX (Trowbridge-Reitz) normal distribution: how many of the tiny facets of a surface face along the
   * half vector between the light and the eye.
   *
   * @param nDotH The cosine of the angle between the normal and the half vector.
   * @param alpha The roughness squared.
   * @return {@code alpha^2 / (pi * (nDotH^2 * (alpha^2 - 1) + 1)^2)}.
   */
  static float distribution(float nDotH, float alpha) {
    float a2 = alpha * alpha;
    float d = nDotH * nDotH * (a2 - 1f) + 1f;
    return a2 / ((float) Math.PI * d * d);
  }

  /**
   * Returns the height-correlated Smith-GGX visibility term, which includes the {@code 1 / (4 * nDotL * nDotV)} of the
   * Cook-Torrance specular formula.
   *
   * @param nDotV The cosine of the angle between the normal and the direction toward the eye.
   * @param nDotL The cosine of the angle between the normal and the direction toward the light.
   * @param alpha The roughness squared.
   * @return {@code 0.5 / (nDotL * sqrt(nDotV^2 * (1 - alpha^2) + alpha^2) + nDotV * sqrt(nDotL^2 * (1 - alpha^2) +
   *     alpha^2))}.
   */
  static float visibility(float nDotV, float nDotL, float alpha) {
    float a2 = alpha * alpha;
    float v = nDotL * (float) Math.sqrt(nDotV * nDotV * (1f - a2) + a2);
    float l = nDotV * (float) Math.sqrt(nDotL * nDotL * (1f - a2) + a2);
    return 0.5f / Math.max(v + l, 0.00001f);
  }

  /**
   * Returns Schlick's approximation of the Fresnel term for one color channel.
   *
   * @param f0 The reflectance seen head-on: 0.04 for most non-metals, the base color for metals.
   * @param vDotH The cosine of the angle between the direction toward the eye and the half vector.
   * @return {@code f0 + (1 - f0) * (1 - vDotH)^5}.
   */
  static float fresnel(float f0, float vDotH) {
    float f = (float) Math.pow(1f - Math.max(0f, Math.min(1f, vDotH)), 5.0);
    return f0 + (1f - f0) * f;
  }
}
