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
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * A light that shines on the lit, toon and physically based materials of a {@link FlixelScene3d}.
 *
 * <p>There are three kinds of light, the same three glTF describes with its {@code KHR_lights_punctual} extension:
 *
 * <ul>
 *   <li>{@link Type#DIRECTIONAL Directional} lights shine the same way everywhere, from infinitely far away, like the
 *       sun. Only their direction matters, not their position.</li>
 *   <li>{@link Type#POINT Point} lights shine in every direction from one position, like a light bulb.</li>
 *   <li>{@link Type#SPOT Spot} lights shine from one position in a cone around their direction, like a flashlight or
 *       a stage light.</li>
 * </ul>
 *
 * <p>A surface facing straight toward a light gets its full color and intensity, a surface at an angle gets less, and
 * a surface facing away gets none (that side only shows the scene's ambient color). Unlit materials ignore lights.
 *
 * <pre>{@code
 * // A warm evening sun shining down at an angle from the front left.
 * scene.addLight(FlixelLight.directional(1f, -1f, -0.5f).setColor(1f, 0.85f, 0.6f).setIntensity(1.2f));
 *
 * // A light bulb hanging 2 meters above the table, reaching 6 meters.
 * scene.addLight(FlixelLight.point(0f, 2f, 0f).setIntensity(4f).setRange(6f));
 *
 * // A flashlight carried by the player: it follows the player and turns with it.
 * scene.addLight(FlixelLight.spot(0f, 1.5f, 0f, 0f, 0f, -1f).setCone(15f, 25f).setIntensity(20f).attachTo(player));
 * }</pre>
 *
 * <h2>How light fades</h2>
 *
 * <p>Point and spot lights follow the falloff glTF recommends. Their light spreads out over a sphere that grows with
 * the distance, so it gets weaker with the square of the distance: an intensity of 1 gives the light's full color at 1
 * meter, a quarter of it at 2 meters, and a ninth at 3 meters (an intensity of 9 gives the full color at 3 meters).
 * {@link #setRange(float)} adds a smooth window, {@code 1 - (distance / range)^4}, that takes the light down to exactly
 * nothing at the range, so a light does not reach the whole world. A spot light also fades from its inner cone
 * (full light) to its outer cone (no light), with a smooth, squared curve in between.
 * {@link #getAmountAt(float, float, float)} returns how much of a light reaches a point with this same math.
 *
 * <h2>Following an object</h2>
 *
 * <p>A light can be attached to a 3D object with {@link #attachTo(FlixelObject3d)}. Its position and direction then
 * count in the object's own space, the way a child of the object would: a headlight at {@code (0, 0.5, -2)} pointing
 * down {@code -z} stays at the front of a car as the car drives and turns. The object is only read; it does not own the
 * light, and the light still has to be added to the scene with {@link FlixelScene3d#addLight(FlixelLight)}. The light
 * reads the object's world matrix when the scene is drawn, so it follows the object without any extra code.
 *
 * <h2>Shadows</h2>
 *
 * <p>{@link #setCastShadows(boolean)} lets a light cast real-time shadows: objects between the light and a surface
 * keep that light's direct light off it (the ambient light still reaches it). Directional lights and spot lights can
 * cast shadows; point lights cannot yet. A scene draws the shadows of one light: the first enabled directional light
 * that casts shadows, in the order the lights were added, or, when there is none, the first enabled spot light that
 * does (it must also be among the lights the scene sends that frame).
 *
 * <pre>{@code
 * FlixelLight sun = scene.addLight(FlixelLight.directional(-0.4f, -1f, -0.6f).setCastShadows(true));
 * }</pre>
 *
 * <p>The scene first draws how far every object is from the light into a picture called a shadow map
 * ({@link #setShadowMapSize(int)} pixels on each side), then, while it draws the scene, checks for each pixel
 * whether something nearer to the light covers it. A directional light's map covers the part of the camera's view up
 * to {@link #setShadowDistance(float)} meters away; a spot light's map covers its cone. A surface can wrongly shadow
 * itself in a fine striped pattern ("shadow acne") because the map has a limited number of pixels; the two bias
 * settings move the tested point toward the light to hide it: {@link #setShadowBias(float)} by a fixed distance in
 * meters, and {@link #setShadowSlopeBias(float)} by a number of shadow map pixels that grows as the surface turns away
 * from the light. Too much bias makes shadows start a little away from the objects that cast them.
 *
 * <h2>Limits</h2>
 *
 * <p>A scene sends up to {@value FlixelWgsl3d#MAX_LIGHTS} enabled lights to its shaders. When it has more, it picks
 * them again every frame: directional lights first (in the order they were added, since they reach everything), then
 * the point and spot lights whose reach is nearest to the camera (see {@link FlixelScene3d#addLight(FlixelLight)}).
 */
public class FlixelLight {

  /** The outer cone angle a new spot light gets, in degrees (45, glTF's default). */
  public static final float DEFAULT_OUTER_CONE = 45f;

  /** The number of pixels on each side of a new light's shadow map. */
  public static final int DEFAULT_SHADOW_MAP_SIZE = 2048;

  /** The smallest shadow map size, in pixels on each side. */
  public static final int MIN_SHADOW_MAP_SIZE = 16;

  /** The largest shadow map size, in pixels on each side: the largest texture every WebGPU device can create. */
  public static final int MAX_SHADOW_MAP_SIZE = 8192;

  /** The distance a new light moves a tested point toward itself to hide shadow acne, in meters. */
  public static final float DEFAULT_SHADOW_BIAS = 0.02f;

  /** The number of shadow map pixels a new light adds to its bias per unit of surface slope. */
  public static final float DEFAULT_SHADOW_SLOPE_BIAS = 2f;

  /** How far from the camera a new directional light draws shadows, in meters. */
  public static final float DEFAULT_SHADOW_DISTANCE = 30f;

  private static final float DEGREES_TO_RADIANS = (float) (Math.PI / 180.0);
  private static final float MAX_CONE_RAD = (float) (Math.PI / 2.0);
  // The smallest squared distance the falloff divides by, so a surface touching a light does not get infinite light.
  private static final float MIN_DISTANCE_SQUARED = 0.0001f;

  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
  // Reused by getAmountAt(...), so asking how lit a point is creates nothing.
  private final FlixelVector3 scratch = new FlixelVector3();
  private final Type type;
  @Nullable
  private FlixelObject3d parent;
  private float directionX;
  private float directionY = -1f;
  private float directionZ;
  private float x;
  private float y;
  private float z;
  private float intensity = 1f;
  private float range;
  private float innerCone;
  private float outerCone = DEFAULT_OUTER_CONE * DEGREES_TO_RADIANS;
  private int shadowMapSize = DEFAULT_SHADOW_MAP_SIZE;
  private float shadowBias = DEFAULT_SHADOW_BIAS;
  private float shadowSlopeBias = DEFAULT_SHADOW_SLOPE_BIAS;
  private float shadowDistance = DEFAULT_SHADOW_DISTANCE;

  private boolean enabled = true;
  private boolean castShadows;

  /** Creates a white directional light of full intensity that shines straight down, like the sun at noon. */
  public FlixelLight() {
    this(Type.DIRECTIONAL);
  }

  /**
   * Creates a white light of full intensity of the given kind, at the origin and shining straight down.
   *
   * @param type The kind of light.
   */
  public FlixelLight(@NotNull Type type) {
    this.type = Objects.requireNonNull(type, "The light type cannot be null.");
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
   * Creates a white point light of intensity 1 at a position, shining in every direction with no range limit.
   *
   * <p>An intensity of 1 only gives the full color at 1 meter, so lamps that light a room usually need more, such as
   * {@code setIntensity(10f)}; see the class description.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @return The new light.
   */
  public static @NotNull FlixelLight point(float x, float y, float z) {
    return new FlixelLight(Type.POINT).setPosition(x, y, z);
  }

  /**
   * Creates a white spot light of intensity 1 at a position, shining in a cone around a direction.
   *
   * <p>The cone is fully lit up to its inner angle (0 degrees, so only the very center) and fades out at its outer
   * angle ({@value #DEFAULT_OUTER_CONE} degrees), measured from the direction, like glTF's defaults. Change them with
   * {@link #setCone(float, float)}.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @param directionX The x component of the direction the light shines in.
   * @param directionY The y component of the direction the light shines in.
   * @param directionZ The z component of the direction the light shines in.
   * @return The new light.
   * @throws IllegalArgumentException If the direction is zero.
   */
  public static @NotNull FlixelLight spot(float x, float y, float z, float directionX, float directionY,
      float directionZ) {
    return new FlixelLight(Type.SPOT).setPosition(x, y, z).setDirection(directionX, directionY, directionZ);
  }

  /**
   * Creates a white spot light of intensity 1 with its cone angles in degrees.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @param directionX The x component of the direction the light shines in.
   * @param directionY The y component of the direction the light shines in.
   * @param directionZ The z component of the direction the light shines in.
   * @param innerCone The angle from the direction inside which the light is full, in degrees.
   * @param outerCone The angle from the direction where the light has faded out, in degrees.
   * @return The new light.
   * @throws IllegalArgumentException If the direction is zero or the angles are not valid (see
   *     {@link #setCone(float, float)}).
   */
  public static @NotNull FlixelLight spot(float x, float y, float z, float directionX, float directionY,
      float directionZ, float innerCone, float outerCone) {
    return spot(x, y, z, directionX, directionY, directionZ).setCone(innerCone, outerCone);
  }

  /**
   * Creates a white spot light of intensity 1 with its cone angles in radians.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @param directionX The x component of the direction the light shines in.
   * @param directionY The y component of the direction the light shines in.
   * @param directionZ The z component of the direction the light shines in.
   * @param innerCone The angle from the direction inside which the light is full, in radians.
   * @param outerCone The angle from the direction where the light has faded out, in radians.
   * @return The new light.
   * @throws IllegalArgumentException If the direction is zero or the angles are not valid (see
   *     {@link #setConeRad(float, float)}).
   */
  public static @NotNull FlixelLight spotRad(float x, float y, float z, float directionX, float directionY,
      float directionZ, float innerCone, float outerCone) {
    return spot(x, y, z, directionX, directionY, directionZ).setConeRad(innerCone, outerCone);
  }

  /**
   * Returns how much of a light's strength is left after it traveled some distance, without its intensity.
   *
   * <p>This is glTF's recommended falloff: {@code clamp(1 - (distance / range)^4, 0, 1) / distance^2}. The inverse
   * square makes the light weaker with distance, and the window takes it smoothly to 0 at the range. The squared
   * distance is never taken below 0.0001, so a point on the light gets a large but finite amount.
   *
   * @param distanceSquared The squared distance from the light, in square meters.
   * @param range The range in meters, or 0 for a light that is never cut off.
   * @return The amount, 1 at 1 meter without a range.
   */
  static float rangeFalloff(float distanceSquared, float range) {
    float d2 = Math.max(distanceSquared, MIN_DISTANCE_SQUARED);
    float window = 1f;
    if (range > 0f) {
      float ratio = d2 / (range * range);
      window = Math.max(0f, Math.min(1f, 1f - ratio * ratio));
    }
    return window / d2;
  }

  /**
   * Returns how much of a spot light reaches a direction inside or outside its cone.
   *
   * <p>This is glTF's recommended cone falloff: the cosine of the angle is mapped from the outer cone (0) to the inner
   * cone (1), clamped, and squared for a smooth edge.
   *
   * @param cosAngle The cosine of the angle between the light's direction and the direction toward the point.
   * @param cosInner The cosine of the inner cone angle.
   * @param cosOuter The cosine of the outer cone angle.
   * @return The amount, from 0 (outside the outer cone) to 1 (inside the inner cone).
   */
  static float coneFalloff(float cosAngle, float cosInner, float cosOuter) {
    float scale = 1f / Math.max(0.001f, cosInner - cosOuter);
    float amount = Math.max(0f, Math.min(1f, (cosAngle - cosOuter) * scale));
    return amount * amount;
  }

  /**
   * Sets the direction the light travels in, which is the opposite of where it comes from.
   *
   * <p>The direction is normalized, so only where it points matters, not its length. For example,
   * {@code setDirection(0f, -1f, 0f)} shines straight down. Point lights shine everywhere and ignore it. On an attached
   * light ({@link #attachTo(FlixelObject3d)}) it is in the object's own space.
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
   * Copies the normalized direction the light travels in into {@code out}, as it was set (in the attached object's
   * space for an attached light).
   *
   * @param out The vector that receives the direction.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getDirection(@NotNull FlixelVector3 out) {
    return out.set(directionX, directionY, directionZ);
  }

  /**
   * Sets where the light is. Directional lights are infinitely far away and ignore it.
   *
   * <p>On an attached light ({@link #attachTo(FlixelObject3d)}) the position is in the object's own space, so
   * {@code (0, 0, 0)} is the object's origin.
   *
   * @param x The x position, in meters.
   * @param y The y position, in meters.
   * @param z The z position, in meters.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setPosition(float x, float y, float z) {
    this.x = x;
    this.y = y;
    this.z = z;
    return this;
  }

  /**
   * Copies the position of the light into {@code out}, as it was set (in the attached object's space for an attached
   * light).
   *
   * @param out The vector that receives the position.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getPosition(@NotNull FlixelVector3 out) {
    return out.set(x, y, z);
  }

  /**
   * Copies where the light is in the world into {@code out}: its position, moved by the object it is attached to.
   *
   * @param out The vector that receives the world position.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getWorldPosition(@NotNull FlixelVector3 out) {
    if (parent == null) {
      return out.set(x, y, z);
    }
    float[] m = parent.getWorldMatrix().val;
    return out.set(m[FlixelMatrix.M00] * x + m[FlixelMatrix.M01] * y + m[FlixelMatrix.M02] * z + m[FlixelMatrix.M03],
        m[FlixelMatrix.M10] * x + m[FlixelMatrix.M11] * y + m[FlixelMatrix.M12] * z + m[FlixelMatrix.M13],
        m[FlixelMatrix.M20] * x + m[FlixelMatrix.M21] * y + m[FlixelMatrix.M22] * z + m[FlixelMatrix.M23]);
  }

  /**
   * Copies the normalized direction the light travels in the world into {@code out}: its direction, turned by the
   * object it is attached to.
   *
   * @param out The vector that receives the world direction.
   * @return {@code out}, for chaining.
   */
  public @NotNull FlixelVector3 getWorldDirection(@NotNull FlixelVector3 out) {
    if (parent == null) {
      return out.set(directionX, directionY, directionZ);
    }
    float[] m = parent.getWorldMatrix().val;
    float dx = m[FlixelMatrix.M00] * directionX + m[FlixelMatrix.M01] * directionY + m[FlixelMatrix.M02] * directionZ;
    float dy = m[FlixelMatrix.M10] * directionX + m[FlixelMatrix.M11] * directionY + m[FlixelMatrix.M12] * directionZ;
    float dz = m[FlixelMatrix.M20] * directionX + m[FlixelMatrix.M21] * directionY + m[FlixelMatrix.M22] * directionZ;
    float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (!(length > 0f)) {
      // An object scaled to nothing has no direction; the light keeps the one it was given.
      return out.set(directionX, directionY, directionZ);
    }
    return out.set(dx / length, dy / length, dz / length);
  }

  /**
   * Returns how strong this light is at a point in the world, before the surface there turns toward or away from it.
   *
   * <p>It is the intensity times the falloff the shaders use (see the class description): the full intensity for a
   * directional light, the distance falloff for a point light, and the distance and cone falloff for a spot light. A
   * disabled light gives 0. Use it for game logic, such as checking whether the player stands in a lit area.
   *
   * @param x The x position of the point, in meters.
   * @param y The y position of the point, in meters.
   * @param z The z position of the point, in meters.
   * @return The amount of light, 0 or more. An intensity of 1 at 1 meter from a point light gives 1.
   */
  public float getAmountAt(float x, float y, float z) {
    if (!enabled) {
      return 0f;
    }
    if (type == Type.DIRECTIONAL) {
      return intensity;
    }
    FlixelVector3 position = getWorldPosition(scratch);
    float dx = x - position.x;
    float dy = y - position.y;
    float dz = z - position.z;
    float d2 = dx * dx + dy * dy + dz * dz;
    float amount = intensity * rangeFalloff(d2, range);
    if (type == Type.SPOT) {
      float length = (float) Math.sqrt(d2);
      float cos = 1f;
      if (length > 0f) {
        FlixelVector3 direction = getWorldDirection(scratch);
        cos = (direction.x * dx + direction.y * dy + direction.z * dz) / length;
      }
      amount *= coneFalloff(cos, getCosInner(), getCosOuter());
    }
    return amount;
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
   * Sets how strong the light is. {@code 0} turns it off, and higher values make it brighter.
   *
   * <p>For a directional light, {@code 1} is the light's full color. Point and spot lights fade with distance, so
   * {@code 1} gives the full color at 1 meter (see the class description).
   *
   * @param intensity The new intensity. Negative values count as {@code 0}.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setIntensity(float intensity) {
    this.intensity = Math.max(0f, intensity);
    return this;
  }

  /**
   * Sets how far a point or spot light reaches. Past the range it gives no light at all.
   *
   * <p>The light does not stop suddenly: it fades smoothly to nothing as it nears the range (see the class
   * description). A range also lets the scene skip lights that are far from the camera when it has more than
   * {@value FlixelWgsl3d#MAX_LIGHTS}. Directional lights ignore it.
   *
   * @param range The range in meters, or 0 (the default) for a light that is never cut off.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code range} is negative, infinite or not a number.
   */
  public @NotNull FlixelLight setRange(float range) {
    if (!(range >= 0f) || Float.isInfinite(range)) {
      throw new IllegalArgumentException("A light range must be 0 or more, not " + range + ".");
    }
    this.range = range;
    return this;
  }

  /**
   * Sets the cone of a spot light, with angles in degrees measured from its direction.
   *
   * <p>Inside the inner angle the light is full; between the two angles it fades out smoothly; outside the outer angle
   * there is none. A small gap between the two gives a hard-edged circle, like a stage light, and a large one gives a
   * soft glow. Other kinds of light ignore it.
   *
   * @param inner The inner angle, from 0 up to (but not including) {@code outer}.
   * @param outer The outer angle, up to 90 degrees.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code inner} is negative, {@code outer} is above 90 degrees, or
   *     {@code inner} is not below {@code outer}.
   */
  public @NotNull FlixelLight setCone(float inner, float outer) {
    return setConeRad(inner * DEGREES_TO_RADIANS, outer * DEGREES_TO_RADIANS);
  }

  /**
   * Sets the cone of a spot light, with angles in radians measured from its direction.
   *
   * @param inner The inner angle, from 0 up to (but not including) {@code outer}.
   * @param outer The outer angle, up to {@code PI / 2}.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code inner} is negative, {@code outer} is above {@code PI / 2}, or
   *     {@code inner} is not below {@code outer}.
   * @see #setCone(float, float)
   */
  public @NotNull FlixelLight setConeRad(float inner, float outer) {
    if (!(inner >= 0f) || !(outer <= MAX_CONE_RAD + 1e-6f) || !(inner < outer)) {
      throw new IllegalArgumentException("A spot light cone needs 0 <= inner < outer <= 90 degrees, not inner "
          + inner + " and outer " + outer + " radians.");
    }
    innerCone = inner;
    outerCone = Math.min(outer, MAX_CONE_RAD);
    return this;
  }

  /**
   * Returns the inner cone angle of a spot light.
   *
   * @return The angle in degrees, 0 by default.
   */
  public float getInnerCone() {
    return innerCone / DEGREES_TO_RADIANS;
  }

  /**
   * Returns the outer cone angle of a spot light.
   *
   * @return The angle in degrees, {@value #DEFAULT_OUTER_CONE} by default.
   */
  public float getOuterCone() {
    return outerCone / DEGREES_TO_RADIANS;
  }

  // The cosines the shaders receive, which is how they compare angles without measuring the angle itself.
  float getCosInner() {
    return (float) Math.cos(innerCone);
  }

  float getCosOuter() {
    return (float) Math.cos(outerCone);
  }

  /**
   * Sets how many pixels the shadow map has on each side. More pixels give sharper shadows and cost more memory and
   * drawing time: a map of 2048 by 2048 pixels takes 16 MB of GPU memory, one of 1024 by 1024 takes 4 MB.
   *
   * @param size The size in pixels, from {@value #MIN_SHADOW_MAP_SIZE} to {@value #MAX_SHADOW_MAP_SIZE}.
   *     {@value #DEFAULT_SHADOW_MAP_SIZE} by default.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code size} is outside that range.
   */
  public @NotNull FlixelLight setShadowMapSize(int size) {
    if (size < MIN_SHADOW_MAP_SIZE || size > MAX_SHADOW_MAP_SIZE) {
      throw new IllegalArgumentException("A shadow map size must be from " + MIN_SHADOW_MAP_SIZE + " to "
          + MAX_SHADOW_MAP_SIZE + " pixels, not " + size + ".");
    }
    shadowMapSize = size;
    return this;
  }

  /**
   * Sets how far a point is moved toward the light before the shadow map is checked, which hides shadow acne on
   * surfaces facing the light.
   *
   * @param meters The distance in meters, 0 or more. {@value #DEFAULT_SHADOW_BIAS} by default.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code meters} is negative, infinite or not a number.
   */
  public @NotNull FlixelLight setShadowBias(float meters) {
    shadowBias = requireBias(meters, "bias");
    return this;
  }

  /**
   * Sets how much farther a point is moved toward the light on surfaces that turn away from it, where shadow acne is
   * worst.
   *
   * <p>The extra distance is this number of shadow map pixels (measured in meters at the point) times the tangent of
   * the angle between the surface and the light, which is 0 for a surface facing the light and grows as it turns away
   * (it stops growing at 10, about 84 degrees).
   *
   * @param texels The number of shadow map pixels per unit of slope, 0 or more. {@value #DEFAULT_SHADOW_SLOPE_BIAS}
   *     by default.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code texels} is negative, infinite or not a number.
   */
  public @NotNull FlixelLight setShadowSlopeBias(float texels) {
    shadowSlopeBias = requireBias(texels, "slope bias");
    return this;
  }

  /**
   * Sets how far shadows reach.
   *
   * <p>For a directional light it is how far from the camera shadows are drawn: the shadow map covers the part of the
   * camera's view up to this distance, so a smaller distance spreads the same pixels over less ground and gives
   * sharper shadows. For a spot light without a range ({@link #setRange(float)}) it is how far from the light its
   * shadows reach; with a range, the range is used.
   *
   * @param meters The distance in meters, more than 0. {@value #DEFAULT_SHADOW_DISTANCE} by default.
   * @return This light, for chaining.
   * @throws IllegalArgumentException If {@code meters} is not more than 0, infinite or not a number.
   */
  public @NotNull FlixelLight setShadowDistance(float meters) {
    if (!(meters > 0f) || Float.isInfinite(meters)) {
      throw new IllegalArgumentException("A shadow distance must be more than 0, not " + meters + ".");
    }
    shadowDistance = meters;
    return this;
  }

  private static float requireBias(float value, String name) {
    if (!(value >= 0f) || Float.isInfinite(value)) {
      throw new IllegalArgumentException("A shadow " + name + " must be 0 or more, not " + value + ".");
    }
    return value;
  }

  /**
   * Makes the light follow a 3D object: its position and direction then count in the object's own space.
   *
   * <p>The light reads the object's world matrix whenever it is needed, so moving, turning or scaling the object (or
   * its parents) moves the light with it. A scale changes where the light sits, but not its range. See the class
   * description for an example.
   *
   * @param object The object to follow, or {@code null} to stop following one; the position and direction then count
   *     in the world again, unchanged.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight attachTo(@Nullable FlixelObject3d object) {
    parent = object;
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

  public float getX() {
    return x;
  }

  public float getY() {
    return y;
  }

  public float getZ() {
    return z;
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

  /**
   * Returns how far a point or spot light reaches.
   *
   * @return The range in meters, or 0 for a light that is never cut off.
   */
  public float getRange() {
    return range;
  }

  /**
   * Returns the inner cone angle of a spot light.
   *
   * @return The angle in radians, 0 by default.
   */
  public float getInnerConeRad() {
    return innerCone;
  }

  /**
   * Returns the outer cone angle of a spot light.
   *
   * @return The angle in radians, {@code PI / 4} by default.
   */
  public float getOuterConeRad() {
    return outerCone;
  }

  /**
   * Returns the object this light follows.
   *
   * @return The object, or {@code null} when the light is placed in the world directly.
   */
  public @Nullable FlixelObject3d getParent() {
    return parent;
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

  /**
   * Returns whether this light casts shadows. A point light never does, even when this returns {@code true}.
   *
   * @return {@code true} when shadows were turned on with {@link #setCastShadows(boolean)}.
   */
  public boolean isCastShadows() {
    return castShadows;
  }

  /**
   * Sets whether this light casts real-time shadows (see the class description).
   *
   * <p>Only directional and spot lights cast shadows; a point light ignores this setting. A scene draws the shadows
   * of one light at a time, so when several lights cast shadows, the first enabled directional light wins, then the
   * first enabled spot light.
   *
   * @param castShadows {@code true} to cast shadows. {@code false} by default.
   * @return This light, for chaining.
   */
  public @NotNull FlixelLight setCastShadows(boolean castShadows) {
    this.castShadows = castShadows;
    return this;
  }

  public int getShadowMapSize() {
    return shadowMapSize;
  }

  public float getShadowBias() {
    return shadowBias;
  }

  public float getShadowSlopeBias() {
    return shadowSlopeBias;
  }

  public float getShadowDistance() {
    return shadowDistance;
  }

  /** The kinds of light, matching glTF's punctual lights. Code that switches on this enum should have a default case. */
  public enum Type {

    /** Shines the same way everywhere from infinitely far away, like the sun. Only its direction matters. */
    DIRECTIONAL,

    /** Shines in every direction from one position, like a light bulb, and fades with distance. */
    POINT,

    /** Shines from one position in a cone around its direction, like a flashlight, and fades with distance. */
    SPOT
  }
}
