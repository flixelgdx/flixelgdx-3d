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

import org.flixelgdx.Flixel;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.graphics.FlixelUniformBuffer;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.math.FlixelVector;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuBindGroup;
import io.github.stringdotjar.jwebgpu.GpuBuffer;
import io.github.stringdotjar.jwebgpu.GpuSampler;
import io.github.stringdotjar.jwebgpu.GpuTextureView;

import java.util.Objects;

/**
 * How the surface of a mesh looks: a shader, a base color, an optional texture, and the shader's own settings.
 *
 * <p>If a mesh is the shape of a statue, the material is the paint: the same box can be a wooden crate or a shiny
 * gift depending on the material it is drawn with. A material can be shared by many models, so changing its color
 * changes all of them at once.
 *
 * <pre>{@code
 * // A flat, unlit color, like a sticker.
 * FlixelMaterial glow = FlixelMaterial.unlit(FlixelColor.CYAN);
 *
 * // A lit surface with a texture: the texture is tinted by the base color and shaded by the scene's lights.
 * FlixelMaterial crate = FlixelMaterial.lit(FlixelColor.WHITE).loadTexture(Flixel.files.internal("crate.png"));
 *
 * // A custom shader from shaders/3d/, with its own uniforms set by name.
 * FlixelMaterial lake = FlixelMaterial.load(Flixel.files.internal("shaders/3d/water.wgsl")).setUniform("waveHeight", 0.1f);
 * }</pre>
 *
 * <h2>Colors and textures</h2>
 *
 * <p>The base color is multiplied with the texture, so a white base color shows the texture as it is and a
 * material without a texture shows the base color. Colors are given as they appear on screen, like everywhere
 * else in FlixelGDX (see {@link FlixelWgsl3d} for how the lit shader still lights them correctly). The texture is
 * sampled smoothly when {@link FlixelTexture#isSmooth()} is {@code true} and with sharp pixels otherwise, and it
 * repeats when texture coordinates go past its edges. {@link #setFilter(TextureFilter)} and
 * {@link #setWrap(TextureWrap, TextureWrap)} change that for this material only, without touching the texture, which
 * may be shared with sprites.
 *
 * <h2>Toon shading</h2>
 *
 * <p>{@link #toon(FlixelColor)} creates a material that lights the surface in a few flat bands, like a cartoon. Its
 * settings ({@link #setBands(int)}, {@link #setRimLight(FlixelColor, float)} and {@link #setRimWidth(float)}) live in
 * every material's uniform, so a custom shader can use them too (see {@link FlixelWgsl3d}).
 *
 * <h2>Outlines</h2>
 *
 * <p>{@link #setOutline(FlixelColor, float)} and {@link #setOutlinePixels(FlixelColor, float)} draw a solid line
 * around every mesh painted with the material, like the ink lines of a cartoon (see {@link FlixelOutline}).
 *
 * <h2>Transparency</h2>
 *
 * <p>The {@link AlphaMode alpha mode} decides what the alpha of the base color and texture does, like the alpha modes
 * of glTF (models loaded from glTF files get theirs from the file):
 *
 * <ul>
 *   <li>{@link AlphaMode#OPAQUE} (the default) ignores alpha: the surface is solid, like a wall.</li>
 *   <li>{@link AlphaMode#MASK} cuts out every pixel whose alpha is below {@link #getAlphaCutoff()} and keeps the rest
 *       solid, like a stencil. Use it for leaves, fences and grass, which are either there or not.</li>
 *   <li>{@link AlphaMode#BLEND} mixes the surface with what is behind it, like tinted glass. Blended meshes are drawn
 *       after every solid one, from the farthest to the nearest, and do not hide what is drawn after them.</li>
 * </ul>
 *
 * <pre>{@code
 * // A see-through blue window: half of the light behind it comes through.
 * FlixelMaterial glass = FlixelMaterial.lit(FlixelColor.BLUE).setAlphaMode(FlixelMaterial.AlphaMode.BLEND);
 * glass.getColor().setAlpha(0.5f);
 * }</pre>
 *
 * <p>Every alpha mode works with custom shaders too: {@code fs_main} only returns a color, and the renderer applies
 * the alpha mode after it (see {@link FlixelWgsl3d}).
 *
 * <h2>Physically based materials</h2>
 *
 * <p>{@link #pbr(FlixelColor)} creates a material that reflects light the way real surfaces do, following glTF's
 * metallic-roughness model (models loaded from glTF files get one, unless the file marks the material unlit). Besides
 * the base color it uses:
 *
 * <ul>
 *   <li>{@link #setMetallic(float)}: 0 for plastic, wood, stone or skin, 1 for bare metal. Metals tint their
 *       reflections with the base color and have no diffuse color.</li>
 *   <li>{@link #setRoughness(float)}: 0 for a mirror, 1 for chalk. Rough surfaces spread their highlights wide.</li>
 *   <li>{@link #setEmissive(float, float, float)} and {@link #setEmissiveStrength(float)}: light the surface gives off
 *       by itself, like a screen or a lava crack, which shows even in the dark.</li>
 *   <li>Up to five textures, one per {@link TextureSlot}: the base color, the metallic-roughness texture (metal in
 *       blue, roughness in green, each multiplied with its value), the normal map (bumps that bend the light, scaled
 *       by {@link #setNormalScale(float)}), the occlusion texture (dark creases that ambient light does not reach, by
 *       {@link #setOcclusionStrength(float)}) and the emissive texture (multiplied with the emissive color).</li>
 * </ul>
 *
 * <pre>{@code
 * // A brushed gold-colored plate with a normal map for its scratches.
 * FlixelMaterial gold = FlixelMaterial.pbr(FlixelColor.YELLOW).setMetallic(1f).setRoughness(0.35f)
 *     .loadTexture(FlixelMaterial.TextureSlot.NORMAL, Flixel.files.internal("models/scratches_normal.png"));
 *
 * // A glowing red warning light.
 * FlixelMaterial lamp = FlixelMaterial.pbr(FlixelColor.BLACK).setEmissive(1f, 0.1f, 0.1f).setEmissiveStrength(3f);
 * }</pre>
 *
 * <p>Every texture of a material is sampled with the same filter and wrap modes. The other built-in shaders only use
 * the base color texture; custom shaders can read all five (see {@link FlixelWgsl3d}). Normal maps work best on
 * meshes with tangents ({@link FlixelMesh#generateTangents()}); without them the shader works the tangent out per
 * pixel.
 *
 * <h2>Uniforms</h2>
 *
 * <p>A custom shader may declare one uniform struct at {@code @group(1) @binding(0)}. Each material gets its own
 * copy of those values, set by member name with {@link #setUniform(String, float)} and its overloads. Names that the
 * shader does not declare are ignored, like in a 2D shader.
 *
 * <p>The values a material holds are sent to the GPU once per frame, right before the first model that uses it is
 * drawn. Changing a material in the middle of a frame (for example from an object's {@code draw3d(...)} call)
 * therefore affects every model drawn with it in that frame.
 */
public class FlixelMaterial {

  /** How many bands toon shading splits the light into by default. */
  public static final int DEFAULT_BANDS = 3;

  /** How wide the rim light of toon shading is by default, from 0 (none) to 1 (the whole surface). */
  public static final float DEFAULT_RIM_WIDTH = 0.3f;

  /** The number of texture slots a material has, one per {@link TextureSlot}. */
  static final int SLOT_COUNT = 5;

  @Nullable
  GpuBuffer materialBuffer;
  @Nullable
  GpuBuffer uniformBuffer;
  @Nullable
  GpuBindGroup shaderGroup;
  // The framework bind groups, one per sampler filter (nearest, then linear), so a material drawn in a scene that
  // forces nearest filtering and in one that does not keeps both instead of rebuilding one every draw. Each group
  // remembers the texture views (one per texture slot), sampler and ring it was built with.
  final GpuBindGroup[] frameworkGroups = new GpuBindGroup[2];
  final GpuTextureView[] boundViews = new GpuTextureView[2 * SLOT_COUNT];
  final GpuSampler[] boundSamplers = new GpuSampler[2];
  final GpuBuffer[] boundRings = new GpuBuffer[2];
  final GpuTextureView[] boundShadowMaps = new GpuTextureView[2];
  // The bind group of the shadow pass for cut-out materials, with the base color view, sampler and ring it was built
  // with.
  @Nullable
  GpuBindGroup shadowGroup;
  @Nullable
  GpuTextureView shadowBoundView;
  @Nullable
  GpuSampler shadowBoundSampler;
  @Nullable
  GpuBuffer shadowBoundRing;
  int generation;
  final float[] uploadedValues = new float[FlixelWgsl3d.MATERIAL_SIZE / 4];

  private final FlixelShader3d shader;
  private final FlixelColor color = new FlixelColor(FlixelColor.WHITE);
  private final FlixelColor emissive = new FlixelColor(FlixelColor.BLACK);
  private final FlixelColor rimColor = new FlixelColor(FlixelColor.WHITE);
  private final FlixelOutline outline = new FlixelOutline();
  @Nullable
  private final FlixelUniformBuffer uniforms;
  // One texture per slot, and the graphic each one was loaded from with loadTexture(...), if it was.
  private final FlixelTexture[] textures = new FlixelTexture[SLOT_COUNT];
  private final FlixelGraphic[] graphics = new FlixelGraphic[SLOT_COUNT];
  private TextureFilter filter = TextureFilter.DEFAULT;
  private TextureWrap wrapU = TextureWrap.REPEAT;
  private TextureWrap wrapV = TextureWrap.REPEAT;
  private AlphaMode alphaMode = AlphaMode.OPAQUE;
  private float alphaCutoff = 0.5f;
  private float metallic;
  private float roughness = 1f;
  private float emissiveStrength = 1f;
  private float normalScale = 1f;
  private float occlusionStrength = 1f;
  private int bands = DEFAULT_BANDS;
  private float rimStrength;
  private float rimWidth = DEFAULT_RIM_WIDTH;

  boolean colorUploaded;

  private boolean doubleSided;
  private boolean destroyed;

  /** Creates a white material with the built-in unlit shader. */
  public FlixelMaterial() {
    this(FlixelShader3d.unlit());
  }

  /**
   * Creates a white material with the given shader.
   *
   * @param shader The shader to draw with. It may be shared with other materials.
   */
  public FlixelMaterial(@NotNull FlixelShader3d shader) {
    this.shader = Objects.requireNonNull(shader, "The shader cannot be null.");
    this.uniforms = shader.hasUniforms() ? new FlixelUniformBuffer(shader.getLayout()) : null;
  }

  /**
   * Creates a material with the built-in unlit shader, which ignores lights.
   *
   * @param color The base color, copied into the material.
   * @return The new material.
   * @see FlixelShader3d#unlit()
   */
  public static @NotNull FlixelMaterial unlit(@NotNull FlixelColor color) {
    return new FlixelMaterial(FlixelShader3d.unlit()).setColor(color);
  }

  /**
   * Creates a material with the built-in lit shader, which is shaded by the scene's ambient color and lights.
   *
   * @param color The base color, copied into the material.
   * @return The new material.
   * @see FlixelShader3d#lit()
   */
  public static @NotNull FlixelMaterial lit(@NotNull FlixelColor color) {
    return new FlixelMaterial(FlixelShader3d.lit()).setColor(color);
  }

  /**
   * Creates a material with the built-in toon shader, which lights the surface in a few flat bands, like a cartoon.
   *
   * <p>Think of a comic book: a face is not shaded smoothly from light to dark, it gets one flat color for the lit
   * side, one for the half-lit side and one for the shadow. The scene's lights, ambient color and fog, the texture
   * and every alpha mode work as with {@link #lit(FlixelColor)}; only the amount of light is split into
   * {@link #getBands()} steps ({@value #DEFAULT_BANDS} by default). A rim of light along the silhouette can be added
   * with {@link #setRimLight(FlixelColor, float)}.
   *
   * <pre>{@code
   * FlixelMaterial skin = FlixelMaterial.toon(FlixelColor.ORANGE)
   *     .setBands(2)                              // Only lit and shadow.
   *     .setRimLight(FlixelColor.WHITE, 0.6f);    // A soft white edge.
   * }</pre>
   *
   * @param color The base color, copied into the material.
   * @return The new material.
   * @see FlixelShader3d#toon()
   */
  public static @NotNull FlixelMaterial toon(@NotNull FlixelColor color) {
    return new FlixelMaterial(FlixelShader3d.toon()).setColor(color);
  }

  /**
   * Creates a physically based material with the built-in PBR shader, following glTF's metallic-roughness model.
   *
   * <p>Think of the difference between a billiard ball and a steel ball under the same lamp: both are smooth, but the
   * plastic one shows its own color with a small white highlight, while the steel one has almost no color of its own
   * and mirrors the light tinted by the metal. Metallic and roughness describe exactly that. The new material is not
   * metallic (0) and fully rough (1), like glTF's defaults for a material without values; see the class description
   * for the other settings and textures.
   *
   * <pre>{@code
   * FlixelMaterial plastic = FlixelMaterial.pbr(FlixelColor.RED).setRoughness(0.4f);
   * FlixelMaterial steel = FlixelMaterial.pbr(FlixelColor.GRAY).setMetallic(1f).setRoughness(0.25f);
   * }</pre>
   *
   * @param color The base color, copied into the material.
   * @return The new material.
   * @see FlixelShader3d#pbr()
   */
  public static @NotNull FlixelMaterial pbr(@NotNull FlixelColor color) {
    return new FlixelMaterial(FlixelShader3d.pbr()).setColor(color);
  }

  /**
   * Creates a white material with a custom shader loaded from a WGSL file.
   *
   * <p>Each call loads the file again and creates a new shader. To share one shader between several materials, load
   * it once with {@link FlixelShader3d#load(FlixelFile)} and pass it to {@link #FlixelMaterial(FlixelShader3d)}.
   *
   * @param file The {@code .wgsl} file, usually in a {@code shaders/3d/} folder.
   * @return The new material.
   */
  public static @NotNull FlixelMaterial load(@NotNull FlixelFile file) {
    return new FlixelMaterial(FlixelShader3d.load(file));
  }

  /**
   * Sets the base color by copying another color.
   *
   * @param color The new base color, as it appears on screen, with straight alpha.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setColor(@NotNull FlixelColor color) {
    this.color.set(color);
    return this;
  }

  /**
   * Sets the base color from its components.
   *
   * @param r The red component, from 0 to 1.
   * @param g The green component, from 0 to 1.
   * @param b The blue component, from 0 to 1.
   * @param a The alpha component, from 0 to 1.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setColor(float r, float g, float b, float a) {
    color.set(r, g, b, a);
    return this;
  }

  /**
   * Sets the texture, which the base color is multiplied with.
   *
   * <p>The material does not own the texture: destroying the material leaves it alone. A texture loaded with
   * {@link #loadTexture(FlixelFile)} before is released.
   *
   * @param texture The texture, or {@code null} for none.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setTexture(@Nullable FlixelTexture texture) {
    return setTexture(TextureSlot.BASE_COLOR, texture);
  }

  /**
   * Sets the texture of one slot, such as the normal map of a physically based material.
   *
   * <p>The material does not own the texture: destroying the material leaves it alone. A texture loaded into the same
   * slot with {@link #loadTexture(TextureSlot, FlixelFile)} before is released.
   *
   * @param slot The slot to fill.
   * @param texture The texture, or {@code null} for none (the slot then reads as a neutral pixel: white, or a flat
   *     normal).
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setTexture(@NotNull TextureSlot slot, @Nullable FlixelTexture texture) {
    int index = slot.ordinal();
    releaseGraphic(index);
    textures[index] = texture;
    return this;
  }

  /**
   * Loads an image through the framework's asset system and uses it as the texture.
   *
   * <p>The image is shared through {@code Flixel.assets} exactly like a sprite's graphic: loading the same file in
   * many materials and sprites keeps one copy in memory. The material holds on to it until it gets another texture
   * or is destroyed.
   *
   * @param file The image file, such as a {@code .png}.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial loadTexture(@NotNull FlixelFile file) {
    return loadTexture(TextureSlot.BASE_COLOR, file);
  }

  /**
   * Loads an image through the framework's asset system into one texture slot, like
   * {@link #loadTexture(FlixelFile)} does for the base color.
   *
   * @param slot The slot to fill.
   * @param file The image file, such as a {@code .png}.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial loadTexture(@NotNull TextureSlot slot, @NotNull FlixelFile file) {
    Objects.requireNonNull(file, "The texture file cannot be null.");
    int index = slot.ordinal();
    FlixelGraphic loaded = Flixel.assets.<FlixelGraphic>get(file.getPath()).retain().get();
    releaseGraphic(index);
    graphics[index] = loaded;
    textures[index] = loaded.getTexture();
    return this;
  }

  /**
   * Returns whether the shader declares a uniform with the given name.
   *
   * @param name The member name, such as {@code bands} or {@code light.color}.
   * @return {@code true} when {@link #setUniform(String, float)} and its overloads would change something.
   */
  public boolean hasUniform(@NotNull String name) {
    return uniforms != null && uniforms.has(name);
  }

  /**
   * Sets a {@code f32} (or {@code i32} / {@code u32}) uniform of the shader by name.
   *
   * @param name The member name in the shader's uniform struct.
   * @param value The new value.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, float value) {
    if (uniforms != null) {
      uniforms.setFloat(name, value);
    }
    return this;
  }

  /**
   * Sets an {@code i32} or {@code u32} uniform of the shader by name. On an {@code f32} member the value is converted.
   *
   * @param name The member name in the shader's uniform struct.
   * @param value The new value.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, int value) {
    if (uniforms != null) {
      uniforms.setInt(name, value);
    }
    return this;
  }

  /**
   * Sets a {@code vec2} uniform of the shader by name from a 2D vector.
   *
   * @param name The member name in the shader's uniform struct.
   * @param value The new value.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, @NotNull FlixelVector value) {
    return setUniform(name, value.x, value.y);
  }

  /**
   * Sets a {@code vec3} uniform of the shader by name from a 3D vector.
   *
   * @param name The member name in the shader's uniform struct.
   * @param value The new value.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, @NotNull FlixelVector3 value) {
    return setUniform(name, value.x, value.y, value.z);
  }

  /**
   * Sets a {@code vec4} (or smaller) uniform of the shader by name from a color, as red, green, blue and alpha.
   *
   * @param name The member name in the shader's uniform struct.
   * @param value The new value.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, @NotNull FlixelColor value) {
    if (uniforms != null) {
      uniforms.setColor(name, value);
    }
    return this;
  }

  /**
   * Sets a matrix uniform of the shader by name.
   *
   * @param name The member name in the shader's uniform struct.
   * @param value The new value. Only as many columns and rows as the member has are copied.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, @NotNull FlixelMatrix value) {
    if (uniforms != null) {
      uniforms.setMatrix(name, value);
    }
    return this;
  }

  /**
   * Sets a {@code vec2} uniform of the shader by name.
   *
   * @param name The member name in the shader's uniform struct.
   * @param x The first component.
   * @param y The second component.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, float x, float y) {
    if (uniforms != null) {
      uniforms.set(name, x, y);
    }
    return this;
  }

  /**
   * Sets a {@code vec3} uniform of the shader by name.
   *
   * @param name The member name in the shader's uniform struct.
   * @param x The first component.
   * @param y The second component.
   * @param z The third component.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, float x, float y, float z) {
    if (uniforms != null) {
      uniforms.set(name, x, y, z);
    }
    return this;
  }

  /**
   * Sets a {@code vec4} uniform of the shader by name.
   *
   * @param name The member name in the shader's uniform struct.
   * @param x The first component.
   * @param y The second component.
   * @param z The third component.
   * @param w The fourth component.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setUniform(@NotNull String name, float x, float y, float z, float w) {
    if (uniforms != null) {
      uniforms.set(name, x, y, z, w);
    }
    return this;
  }

  /**
   * Chooses how the texture is sampled when it is drawn bigger or smaller than its pixel size.
   *
   * <p>{@link TextureFilter#DEFAULT} follows the texture's own {@link FlixelTexture#isSmooth()} flag, like a sprite.
   * The other values override it for this material only, so a texture shared with sprites keeps its own setting.
   *
   * @param filter The filter to use.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setFilter(@NotNull TextureFilter filter) {
    this.filter = Objects.requireNonNull(filter, "The filter cannot be null.");
    return this;
  }

  /**
   * Chooses what the texture shows where texture coordinates go past its edges.
   *
   * @param wrapU What happens past the left and right edges.
   * @param wrapV What happens past the top and bottom edges.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setWrap(@NotNull TextureWrap wrapU, @NotNull TextureWrap wrapV) {
    this.wrapU = Objects.requireNonNull(wrapU, "The horizontal wrap mode cannot be null.");
    this.wrapV = Objects.requireNonNull(wrapV, "The vertical wrap mode cannot be null.");
    return this;
  }

  /**
   * Sets how the alpha of the base color and texture is treated: ignored, used to cut out pixels, or blended.
   *
   * <p>See the class description for what each mode does. The alpha mode is part of the GPU pipeline a material is
   * drawn with, so switching between modes is cheap after each mode was drawn once.
   *
   * @param alphaMode The alpha mode.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setAlphaMode(@NotNull AlphaMode alphaMode) {
    this.alphaMode = Objects.requireNonNull(alphaMode, "The alpha mode cannot be null.");
    return this;
  }

  /**
   * Sets how many flat bands toon shading splits the light into.
   *
   * <p>The amount of light from each lamp (0 when a surface faces away, 1 when it faces the lamp head-on) is cut
   * into this many equal parts, and each part gets one flat brightness, evenly spaced from dark to fully lit. With 3
   * bands, a surface is either in shadow (only the ambient light), half lit, or fully lit. 1 band lights the whole
   * surface fully, like an unlit material that still gets the light's color. The built-in toon shader uses it, and a
   * custom shader can read it as {@code flixelMaterial.bands}; other shaders ignore it.
   *
   * @param bands How many bands, at least 1. {@value #DEFAULT_BANDS} by default.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code bands} is below 1.
   */
  public @NotNull FlixelMaterial setBands(int bands) {
    if (bands < 1) {
      throw new IllegalArgumentException("Toon shading needs at least 1 band, not " + bands + ".");
    }
    this.bands = bands;
    return this;
  }

  /**
   * Adds a hard rim of light along the silhouette of toon-shaded meshes, as if a lamp stood behind them.
   *
   * <p>The rim lights the parts of a surface that turn away from the camera (how much of it is set with
   * {@link #setRimWidth(float)}), in a flat band like the rest of toon shading. It is added on top of the other
   * light, so it also shows on the shadow side. The built-in toon shader uses it, and a custom shader can read it as
   * {@code flixelMaterial.rimColor} (with the strength in its alpha) and {@code flixelMaterial.rimWidth}.
   *
   * @param color The rim color, as it appears on screen, copied into the material. Its alpha is not used.
   * @param strength How strong the rim is: 0 turns it off (the default) and 1 adds the full color.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code strength} is negative or not a number.
   */
  public @NotNull FlixelMaterial setRimLight(@NotNull FlixelColor color, float strength) {
    if (!(strength >= 0f) || Float.isInfinite(strength)) {
      throw new IllegalArgumentException("The rim light strength cannot be negative: " + strength + ".");
    }
    rimColor.set(color);
    rimStrength = strength;
    return this;
  }

  /**
   * Draws a solid outline around every mesh painted with this material, with a thickness in meters.
   *
   * <p>See {@link FlixelOutline} for how it is drawn and its limits. A model with its own outline
   * ({@link FlixelModel#setOutline(FlixelColor, float)}) draws that one instead. Meshes in
   * {@link AlphaMode#BLEND} mode get no outline.
   *
   * <pre>{@code
   * FlixelMaterial skin = FlixelMaterial.toon(FlixelColor.ORANGE).setOutline(FlixelColor.BLACK, 0.02f);
   * }</pre>
   *
   * @param color The outline color, as it appears on screen, copied into the material.
   * @param thickness How far the outline reaches out of the mesh, in meters. 0 turns it off.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code thickness} is negative, infinite or not a number.
   */
  public @NotNull FlixelMaterial setOutline(@NotNull FlixelColor color, float thickness) {
    outline.set(color, thickness);
    return this;
  }

  /**
   * Draws a solid outline around every mesh painted with this material, with a width in pixels of the scene's color
   * target, so it looks equally wide at every distance.
   *
   * @param color The outline color, as it appears on screen, copied into the material.
   * @param pixels How wide the outline is, in pixels. 0 turns it off.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code pixels} is negative, infinite or not a number.
   * @see #setOutline(FlixelColor, float)
   */
  public @NotNull FlixelMaterial setOutlinePixels(@NotNull FlixelColor color, float pixels) {
    outline.setPixels(color, pixels);
    return this;
  }

  /**
   * Stops drawing an outline around meshes painted with this material.
   *
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial clearOutline() {
    outline.clear();
    return this;
  }

  /**
   * Frees the GPU objects of this material and releases a texture loaded with {@link #loadTexture(FlixelFile)}.
   *
   * <p>The shader and a texture set with {@link #setTexture(FlixelTexture)} are not destroyed, because other
   * materials may share them. Models that still use a destroyed material draw nothing.
   */
  public void destroy() {
    if (destroyed) {
      return;
    }
    destroyed = true;
    for (int i = 0; i < SLOT_COUNT; i++) {
      releaseGraphic(i);
      textures[i] = null;
    }
    releaseGpu();
  }

  private static float checkAmount(float value, String what) {
    if (!(value >= 0f) || Float.isInfinite(value)) {
      throw new IllegalArgumentException("The " + what + " must be 0 or more, not " + value + ".");
    }
    return value;
  }

  void releaseGpu() {
    for (int i = 0; i < frameworkGroups.length; i++) {
      if (frameworkGroups[i] != null) {
        frameworkGroups[i].release();
        frameworkGroups[i] = null;
      }
      boundSamplers[i] = null;
      boundRings[i] = null;
      boundShadowMaps[i] = null;
    }
    for (int i = 0; i < boundViews.length; i++) {
      boundViews[i] = null;
    }
    if (shaderGroup != null) {
      shaderGroup.release();
      shaderGroup = null;
    }
    if (shadowGroup != null) {
      shadowGroup.release();
      shadowGroup = null;
    }
    shadowBoundView = null;
    shadowBoundSampler = null;
    shadowBoundRing = null;
    if (materialBuffer != null) {
      materialBuffer.release();
      materialBuffer = null;
    }
    if (uniformBuffer != null) {
      uniformBuffer.release();
      uniformBuffer = null;
    }
    colorUploaded = false;
    generation = 0;
  }

  private void releaseGraphic(int slot) {
    if (graphics[slot] != null) {
      graphics[slot].release();
      graphics[slot] = null;
    }
  }

  /**
   * Sets the emissive color by copying another color. The alpha is ignored.
   *
   * @param color The light the surface gives off by itself, as it appears on screen.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setEmissive(@NotNull FlixelColor color) {
    emissive.set(color.getRed(), color.getGreen(), color.getBlue(), 1f);
    return this;
  }

  /**
   * Sets the emissive color from its components.
   *
   * @param r The red component, from 0 to 1.
   * @param g The green component, from 0 to 1.
   * @param b The blue component, from 0 to 1.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setEmissive(float r, float g, float b) {
    emissive.set(r, g, b, 1f);
    return this;
  }

  /**
   * Sets how strongly the emissive color shines, like glTF's {@code KHR_materials_emissive_strength}.
   *
   * <p>The emissive color stops at full white, so a strength above 1 makes a surface glow brighter than that, which
   * shows once it is lit on top or blended. The final color is still clipped to white on screen.
   *
   * @param strength The strength, 0 or more.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code strength} is negative, infinite or not a number.
   */
  public @NotNull FlixelMaterial setEmissiveStrength(float strength) {
    emissiveStrength = checkAmount(strength, "emissive strength");
    return this;
  }

  /**
   * Sets how strongly the normal map bends the surface: its x and y directions are multiplied by this value, as glTF's
   * {@code normalTexture.scale} does. 0 flattens it, and values above 1 make the bumps deeper.
   *
   * @param scale The scale.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code scale} is infinite or not a number.
   */
  public @NotNull FlixelMaterial setNormalScale(float scale) {
    if (Float.isNaN(scale) || Float.isInfinite(scale)) {
      throw new IllegalArgumentException("The normal scale must be a finite number, not " + scale + ".");
    }
    normalScale = scale;
    return this;
  }

  /**
   * Sets how much the occlusion texture darkens the ambient light, as glTF's {@code occlusionTexture.strength} does:
   * 0 ignores the texture and 1 applies it fully. The lights themselves are not darkened.
   *
   * @param strength The strength, from 0 to 1.
   * @return This material, for chaining.
   * @throws IllegalArgumentException If {@code strength} is negative, infinite or not a number.
   */
  public @NotNull FlixelMaterial setOcclusionStrength(float strength) {
    occlusionStrength = checkAmount(strength, "occlusion strength");
    return this;
  }

  /**
   * Returns the base color texture.
   *
   * @return The texture, or {@code null} for none.
   */
  public @Nullable FlixelTexture getTexture() {
    return textures[0];
  }

  /**
   * Returns the texture of one slot.
   *
   * @param slot The slot to read.
   * @return The texture, or {@code null} when the slot is empty.
   */
  public @Nullable FlixelTexture getTexture(@NotNull TextureSlot slot) {
    return textures[slot.ordinal()];
  }

  // Returns the texture of the slot with the given ordinal, without the enum, for the renderer.
  @Nullable
  FlixelTexture getTextureAt(int slot) {
    return textures[slot];
  }

  public @NotNull FlixelShader3d getShader() {
    return shader;
  }

  /**
   * Returns the base color. It is the material's own object: changing it changes the material.
   *
   * @return The live base color.
   */
  public @NotNull FlixelColor getColor() {
    return color;
  }

  /**
   * Returns the shader's uniform values of this material, or {@code null} when the shader declares none.
   *
   * @return The uniform buffer, whose bytes are sent to the GPU when they change.
   */
  public @Nullable FlixelUniformBuffer getUniforms() {
    return uniforms;
  }

  /**
   * Returns whether both sides of each triangle are drawn.
   *
   * @return {@code true} when back faces are drawn too.
   */
  public boolean isDoubleSided() {
    return doubleSided;
  }

  /**
   * Chooses whether both sides of each triangle are drawn.
   *
   * <p>By default only the front side (the side the triangle's normal points to) is drawn, which skips the inside of
   * closed shapes and halves the work. Make a material double-sided for thin things seen from both sides, such as a
   * leaf, a flag or a sheet of paper.
   *
   * @param doubleSided {@code true} to draw back faces too.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setDoubleSided(boolean doubleSided) {
    this.doubleSided = doubleSided;
    return this;
  }

  public @NotNull TextureFilter getFilter() {
    return filter;
  }

  public @NotNull TextureWrap getWrapU() {
    return wrapU;
  }

  public @NotNull TextureWrap getWrapV() {
    return wrapV;
  }

  public @NotNull AlphaMode getAlphaMode() {
    return alphaMode;
  }

  /**
   * Returns the alpha below which a pixel is cut out in {@link AlphaMode#MASK} mode.
   *
   * @return The cutoff, 0.5 by default.
   */
  public float getAlphaCutoff() {
    return alphaCutoff;
  }

  /**
   * Sets the alpha below which a pixel is cut out in {@link AlphaMode#MASK} mode.
   *
   * @param alphaCutoff The cutoff, from 0 (nothing is cut out) to 1 (only fully opaque pixels are kept).
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setAlphaCutoff(float alphaCutoff) {
    this.alphaCutoff = alphaCutoff;
    return this;
  }

  /**
   * Returns the emissive color, the light the surface gives off by itself. It is the material's own object.
   *
   * <p>It is stored as it appears on screen, like the base color, and is black by default. The physically based shader
   * adds it, times the emissive texture and {@link #getEmissiveStrength()}, on top of the lit color; other built-in
   * shaders ignore it.
   *
   * @return The live emissive color.
   */
  public @NotNull FlixelColor getEmissive() {
    return emissive;
  }

  /**
   * Returns how metallic the surface is, from 0 (not at all) to 1 (bare metal).
   *
   * @return The metallic value, 0 by default. The physically based shader uses it.
   */
  public float getMetallic() {
    return metallic;
  }

  /**
   * Sets how metallic the surface is, multiplied with the blue channel of the metallic-roughness texture.
   *
   * <p>Real surfaces are almost always either 0 (plastic, wood, stone, skin) or 1 (bare metal); values in between are
   * for blends, such as rusty or dusty metal. The shader clamps it to the 0 to 1 range.
   *
   * @param metallic The metallic value, from 0 to 1.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setMetallic(float metallic) {
    this.metallic = metallic;
    return this;
  }

  /**
   * Returns how rough the surface is, from 0 (a mirror) to 1 (fully matte).
   *
   * @return The roughness value, 1 by default. The physically based shader uses it.
   */
  public float getRoughness() {
    return roughness;
  }

  /**
   * Sets how rough the surface is, multiplied with the green channel of the metallic-roughness texture.
   *
   * <p>A smooth surface (near 0) shows small, sharp highlights; a rough one (near 1) spreads them into a soft glow.
   * The shader keeps it between 0.045 and 1, because a perfect mirror would show a highlight too small to see.
   *
   * @param roughness The roughness value, from 0 to 1.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setRoughness(float roughness) {
    this.roughness = roughness;
    return this;
  }

  /**
   * Returns how strongly the emissive color shines.
   *
   * @return The strength, 1 by default.
   */
  public float getEmissiveStrength() {
    return emissiveStrength;
  }

  /**
   * Returns how strongly the normal map bends the surface.
   *
   * @return The scale, 1 by default.
   */
  public float getNormalScale() {
    return normalScale;
  }

  /**
   * Returns how much the occlusion texture darkens the ambient light.
   *
   * @return The strength, 1 by default.
   */
  public float getOcclusionStrength() {
    return occlusionStrength;
  }

  /**
   * Returns how many flat bands toon shading splits the light into.
   *
   * @return The number of bands, {@value #DEFAULT_BANDS} by default.
   */
  public int getBands() {
    return bands;
  }

  /**
   * Returns the color of the toon rim light. It is the material's own object: changing it changes the material.
   *
   * @return The live rim color, white by default. Its alpha is not used.
   */
  public @NotNull FlixelColor getRimColor() {
    return rimColor;
  }

  /**
   * Returns how strong the toon rim light is.
   *
   * @return The strength, 0 (off) by default.
   */
  public float getRimStrength() {
    return rimStrength;
  }

  public float getRimWidth() {
    return rimWidth;
  }

  /**
   * Sets how much of a toon-shaded surface the rim light covers.
   *
   * <p>A surface gets rim light where its normal points away from the camera by enough: at 0.3 (the default), where
   * the normal is more than about 73 degrees from pointing at the camera, which gives a thin edge on a sphere. 0
   * gives no rim and 1 covers every surface that does not face the camera exactly.
   *
   * @param width The width, from 0 to 1.
   * @return This material, for chaining.
   */
  public @NotNull FlixelMaterial setRimWidth(float width) {
    rimWidth = width;
    return this;
  }

  /**
   * Returns the outline drawn around meshes painted with this material. It is the material's own object: changing it
   * changes the material.
   *
   * @return The live outline, off by default.
   */
  public @NotNull FlixelOutline getOutline() {
    return outline;
  }

  public boolean isDestroyed() {
    return destroyed;
  }

  /**
   * The textures a material can hold, in the order of glTF's metallic-roughness material. The built-in unlit, lit and
   * toon shaders only use {@link #BASE_COLOR}; the physically based shader uses all of them.
   */
  public enum TextureSlot {
    /** The base color texture, multiplied with the base color. Stored as it appears on screen. */
    BASE_COLOR,
    /**
     * How metallic (blue channel) and how rough (green channel) each point is, multiplied with the material's values.
     * Stored as plain numbers, not colors.
     */
    METALLIC_ROUGHNESS,
    /** The normal map: the direction each point faces along the surface, with x right, y up and z out. */
    NORMAL,
    /** How much ambient light reaches each point (red channel), from 0 (none) to 1 (all). */
    OCCLUSION,
    /** The light each point gives off by itself, multiplied with the emissive color. Stored as it appears on screen. */
    EMISSIVE
  }

  /** How a texture is sampled when it is drawn bigger or smaller than its pixel size. */
  public enum TextureFilter {
    /** Follow the texture's own smooth flag ({@link FlixelTexture#isSmooth()}). */
    DEFAULT,
    /** Sharp pixels, for pixel art. */
    NEAREST,
    /** Smooth blending between pixels. */
    LINEAR
  }

  /** What a texture shows where texture coordinates go past its edges. */
  public enum TextureWrap {
    /** The texture repeats, like floor tiles. */
    REPEAT,
    /** The edge pixels are stretched outward. */
    CLAMP,
    /** The texture repeats, flipped every other time, like reflections between two mirrors. */
    MIRROR
  }

  /** How the alpha of a material is treated, matching the alpha modes of glTF. */
  public enum AlphaMode {
    /** Alpha is ignored and the surface is fully opaque. */
    OPAQUE,
    /** Pixels with an alpha below the cutoff are cut out; the rest are opaque. */
    MASK,
    /** The surface is blended with what is behind it. */
    BLEND
  }
}
