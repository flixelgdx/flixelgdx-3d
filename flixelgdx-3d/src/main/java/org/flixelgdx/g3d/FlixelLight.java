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
import org.jetbrains.annotations.NotNull;

/**
 * A light that shines on the lit materials of a {@link FlixelScene3d}.
 *
 * <p>Today every light is {@link Type#DIRECTIONAL directional}: it shines the same way everywhere, from infinitely
 * far away, like the sun. Only its direction matters, not its position. A surface facing straight against the light
 * gets its full color and intensity, a surface at an angle gets less, and a surface facing away gets none (that side
 * only shows the scene's ambient color).
 *
 * <pre>{@code
 * // A warm evening sun shining down at an angle from the front left.
 * scene.addLight(FlixelLight.directional(1f, -1f, -0.5f).setColor(1f, 0.85f, 0.6f).setIntensity(1.2f));
 * }</pre>
 *
 * <p>Other kinds of lights (such as point lights, which shine in every direction from a position, and spot lights,
 * which shine in a cone) are planned. They will be new {@link Type} values with their own settings, so code written
 * against this class today keeps working when they arrive. Unlit materials ignore lights entirely.
 */
public class FlixelLight {

  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
  private final Type type;
  private float directionX;
  private float directionY = -1f;
  private float directionZ;
  private float intensity = 1f;

  private boolean enabled = true;

  /** Creates a white directional light of full intensity that shines straight down, like the sun at noon. */
  public FlixelLight() {
    this.type = Type.DIRECTIONAL;
  }

  /**
   * Creates a white directional light of full intensity that shines in the given direction.
   *
   * @param directionX The x component of the direction the light travels in.
   * @param directionY The y component of the direction the light travels in.
   * @param directionZ The z component of the direction the light travels in.
   * @return The new light.
   * @throws IllegalArgumentException If the direction is zero.
   */
  public static @NotNull FlixelLight directional(float directionX, float directionY, float directionZ) {
    return new FlixelLight().setDirection(directionX, directionY, directionZ);
  }

  /**
   * Sets the direction the light travels in, which is the opposite of where it comes from.
   *
   * <p>The direction is normalized, so only where it points matters, not its length. For example,
   * {@code setDirection(0f, -1f, 0f)} shines straight down.
   *
   * @param x The x component of the direction.
   * @param y The y component of the direction.
   * @param z The z component of the direction.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If the direction is zero, which points nowhere.
   */
  public @NotNull FlixelLight setDirection(float x, float y, float z) {
    float length = (float) Math.sqrt(x * x + y * y + z * z);
    if (!(length > 0f)) {
      throw new IllegalArgumentException("A light direction cannot be zero.");
    }
    directionX = x / length;
    directionY = y / length;
    directionZ = z / length;
    return this;
  }

  /**
   * Copies the normalized direction the light travels in into {@code out}.
   *
   * @param out The vector that receives the direction.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getDirection(@NotNull FlixelVector3 out) {
    return out.set(directionX, directionY, directionZ);
  }

  /**
   * Sets the color by copying another color. The alpha is ignored.
   *
   * @param color The new color, as it appears on screen.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setColor(@NotNull FlixelColor color) {
    this.color.set(color);
    return this;
  }

  /**
   * Sets the color from its components.
   *
   * @param r The red component, from 0 to 1.
   * @param g The green component, from 0 to 1.
   * @param b The blue component, from 0 to 1.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setColor(float r, float g, float b) {
    color.set(r, g, b, 1f);
    return this;
  }

  /**
   * Sets how strong the light is. {@code 1} is the light's full color, {@code 0} turns it off, and values above
   * {@code 1} make it brighter than its color.
   *
   * @param intensity The new intensity. Negative values count as {@code 0}.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setIntensity(float intensity) {
    this.intensity = Math.max(0f, intensity);
    return this;
  }

  public float getDirectionX() {
    return directionX;
  }

  public float getDirectionY() {
    return directionY;
  }

  public float getDirectionZ() {
    return directionZ;
  }

  /**
   * Returns the color. It is the light's own object: changing it changes the light.
   *
   * @return The live color.
   */
  public @NotNull FlixelColor getColor() {
    return color;
  }

  public float getIntensity() {
    return intensity;
  }

  public @NotNull Type getType() {
    return type;
  }

  public boolean isEnabled() {
    return enabled;
  }

  /**
   * Turns the light on or off without removing it from its scene.
   *
   * @param enabled {@code false} to stop the light from shining.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setEnabled(boolean enabled) {
    this.enabled = enabled;
    return this;
  }

  /** The kinds of light. More kinds will be added; code that switches on this enum should have a default case. */
  public enum Type {

    /** Shines the same way everywhere from infinitely far away, like the sun. Only its direction matters. */
    DIRECTIONAL
  }
}
