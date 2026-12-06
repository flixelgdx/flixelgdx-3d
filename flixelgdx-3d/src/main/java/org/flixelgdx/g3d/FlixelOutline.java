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

import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;

/**
 * A solid line drawn around the silhouette of a mesh, like the ink lines of a cartoon.
 *
 * <p>Materials and models each have one ({@link FlixelMaterial#getOutline()} and {@link FlixelModel#getOutline()}),
 * off by default. A material's outline is drawn around every mesh painted with it; a model's outline, when it is on,
 * replaces the outline of its materials, so one character can be outlined without outlining everything else that
 * shares its materials.
 *
 * <pre>{@code
 * FlixelMaterial skin = FlixelMaterial.toon(FlixelColor.ORANGE).setOutline(FlixelColor.BLACK, 0.02f); // 2 cm.
 * hero.setOutlinePixels(FlixelColor.YELLOW, 2f); // This model only: 2 pixels wide, however far away it is.
 * }</pre>
 *
 * <h2>How it is drawn</h2>
 *
 * <p>The renderer uses the <em>inverted hull</em> method. Imagine blowing up a balloon copy of the mesh a little and
 * painting it black, then looking at it from the outside with its front half cut away: only the back of the balloon
 * is left, and it peeks out around the edges of the real mesh as a rim. In GPU terms, the mesh is drawn a second time
 * right after itself with the built-in outline shader, which pushes every vertex out along its normal by the
 * thickness and paints the outline color, and with front faces culled instead of back faces (both swapped for
 * mirrored meshes). The scene's fog applies to the outline too.
 *
 * <p>The thickness is either in meters ({@link #set(FlixelColor, float)}), so the line gets thinner far away like a
 * real object, or in pixels of the scene's color target ({@link #setPixels(FlixelColor, float)}), so it keeps the same
 * width on screen at every distance.
 *
 * <h2>Limits</h2>
 *
 * <ul>
 *   <li>Meshes drawn with a {@link FlixelMaterial.AlphaMode#BLEND} material get no outline: the hull would show
 *       through the see-through surface. {@link FlixelMaterial.AlphaMode#MASK} materials do, and the outline is cut
 *       out where the texture is.</li>
 *   <li>The vertices move along the normals the mesh has. On hard edges, such as the corners of
 *       {@link FlixelMesh#box(float)}, each face has its own copy of a corner with its own normal, so the copies move
 *       apart and the outline shows gaps at the corners. Smooth meshes (spheres, most characters) have none. The usual
 *       fix, a second set of smoothed normals made when the mesh loads and used only by the outline, is planned.</li>
 *   <li>Flat meshes, like {@link FlixelMesh#plane(float, float)} and 3D sprites, have no back to show, so outlines
 *       suit closed shapes. {@link FlixelSprite3d} never draws one.</li>
 *   <li>Each outlined mesh costs a second draw.</li>
 * </ul>
 */
public final class FlixelOutline {

  private final FlixelColor color = new FlixelColor(FlixelColor.BLACK);
  private float thickness;

  private boolean pixels;
  private boolean enabled;

  /** Creates an outline that is off, black and 0 thick. */
  public FlixelOutline() {}

  /**
   * Copies another outline: whether it is on, its color, thickness and unit.
   *
   * @param other The outline to copy.
   * @return This outline, for chaining.
   */
  public @NotNull FlixelOutline set(@NotNull FlixelOutline other) {
    color.set(other.color);
    thickness = other.thickness;
    pixels = other.pixels;
    enabled = other.enabled;
    return this;
  }

  /**
   * Turns the outline on with a thickness in meters, so it looks thinner the farther away the mesh is.
   *
   * @param color The outline color, as it appears on screen, copied into the outline.
   * @param thickness How far the outline reaches out of the mesh, in meters. 0 turns the outline off.
   * @return This outline, for chaining.
   * @throws IllegalArgumentException If {@code thickness} is negative, infinite or not a number.
   */
  public @NotNull FlixelOutline set(@NotNull FlixelColor color, float thickness) {
    return apply(color, thickness, false);
  }

  /**
   * Turns the outline on with a thickness in pixels of the scene's color target, so it keeps the same width on screen
   * at every distance.
   *
   * <p>With a fixed low resolution ({@link FlixelScene3d#setResolution(int, int)}), a pixel is one of the big pixels
   * of that resolution.
   *
   * @param color The outline color, as it appears on screen, copied into the outline.
   * @param pixels How wide the outline is, in pixels. 0 turns the outline off.
   * @return This outline, for chaining.
   * @throws IllegalArgumentException If {@code pixels} is negative, infinite or not a number.
   */
  public @NotNull FlixelOutline setPixels(@NotNull FlixelColor color, float pixels) {
    return apply(color, pixels, true);
  }

  /**
   * Turns the outline off. Its color and thickness are kept.
   *
   * @return This outline, for chaining.
   */
  public @NotNull FlixelOutline clear() {
    enabled = false;
    return this;
  }

  private FlixelOutline apply(FlixelColor color, float thickness, boolean pixels) {
    if (!(thickness >= 0f) || Float.isInfinite(thickness)) {
      throw new IllegalArgumentException("An outline thickness cannot be negative: " + thickness + ".");
    }
    this.color.set(color);
    this.thickness = thickness;
    this.pixels = pixels;
    this.enabled = true;
    return this;
  }

  /**
   * Returns whether the outline is drawn.
   *
   * @return {@code true} when it was turned on with a thickness above 0 and not cleared since.
   */
  public boolean isEnabled() {
    return enabled && thickness > 0f;
  }

  /**
   * Returns the outline color. It is the outline's own object: changing it changes the outline.
   *
   * @return The live color, black by default. Its alpha only matters for {@link FlixelMaterial.AlphaMode#MASK}
   *     materials, where pixels below the cutoff are cut out.
   */
  public @NotNull FlixelColor getColor() {
    return color;
  }

  /**
   * Returns how thick the outline is, in meters or pixels (see {@link #isPixels()}).
   *
   * @return The thickness.
   */
  public float getThickness() {
    return thickness;
  }

  /**
   * Returns whether the thickness is in pixels of the color target rather than in meters.
   *
   * @return {@code true} after {@link #setPixels(FlixelColor, float)}.
   */
  public boolean isPixels() {
    return pixels;
  }
}
