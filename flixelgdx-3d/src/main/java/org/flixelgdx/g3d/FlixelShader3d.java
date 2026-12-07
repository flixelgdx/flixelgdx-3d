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
import org.flixelgdx.backend.gpu.wgsl.FlixelWgslLayout;
import org.flixelgdx.file.FlixelFile;
import org.flixelgdx.graphics.FlixelUniformLayout;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuBindGroupLayout;
import io.github.stringdotjar.jwebgpu.GpuPipelineLayout;
import io.github.stringdotjar.jwebgpu.GpuShaderModule;

import java.util.Objects;

/**
 * A 3D shader: one WGSL file that decides what color every pixel of a mesh gets.
 *
 * <p>A shader is the recipe, and a {@link FlixelMaterial} is one dish cooked from it: several materials can share
 * one shader and still have their own color, texture and uniform values. Most games never create a shader
 * themselves, because {@link FlixelMaterial#unlit(FlixelColor)}, {@link FlixelMaterial#lit(FlixelColor)},
 * {@link FlixelMaterial#toon(FlixelColor)} and {@link FlixelMaterial#pbr(FlixelColor)} use the built-in ones
 * ({@link #unlit()}, {@link #lit()}, {@link #toon()} and {@link #pbr()}). Load your own from a file in a {@code shaders/3d/} folder:
 *
 * <pre>{@code
 * FlixelShader3d water = FlixelShader3d.load(Flixel.files.internal("shaders/3d/water.wgsl"));
 * FlixelMaterial lake = new FlixelMaterial(water).setColor(FlixelColor.BLUE).setUniform("waveHeight", 0.1f);
 * FlixelMaterial sea = new FlixelMaterial(water).setColor(FlixelColor.NAVY).setUniform("waveHeight", 0.6f);
 * }</pre>
 *
 * <p>The file follows the contract described in {@link FlixelWgsl3d}: it defines {@code fs_main}, may define
 * {@code vs_main}, and may declare one uniform struct at {@code @group(1) @binding(0)}. The struct is laid out when
 * the shader is created, so {@link FlixelMaterial#setUniform(String, float)} knows where each member goes. The GPU
 * compiles the shader the first time a material that uses it is drawn. When the file breaks the contract, or the
 * GPU rejects it, an error is logged and every material that uses it draws nothing.
 *
 * <p>Only the main thread may use a shader, like the rest of the renderer.
 */
public final class FlixelShader3d {

  private static final String UNLIT_SOURCE = """
      // The built-in unlit shader: the base color times the texture, with no lighting, then the scene's fog.

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        return flixel3d_apply_fog(flixel3d_base_color(flixel3d_texture_uv(in)) * in.instanceTint, in.worldPosition);
      }
      """;

  private static final String LIT_SOURCE = """
      // The built-in lit shader: the base color times the texture, lit by the scene's ambient color and lights
      // with Lambert's rule (a surface gets brighter the more directly it faces a light). The lighting happens in
      // linear space, then the color is turned back into how it appears on screen, and the scene's fog is mixed in.

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        let base = flixel3d_base_color(flixel3d_texture_uv(in)) * in.instanceTint;
        let light = flixel3d_light(in.normal, in.worldPosition);
        let lit = vec4f(flixel3d_to_srgb(flixel3d_to_linear(base.rgb) * light), base.a);
        return flixel3d_apply_fog(lit, in.worldPosition);
      }
      """;

  private static final String TOON_SOURCE = """
      // The built-in toon shader: like the lit shader, but the light of every lamp is split into a few flat bands
      // (flixelMaterial.bands), and a hard rim of light (flixelMaterial.rimColor and rimWidth) can follow the
      // silhouette. The scene's fog is mixed in last.

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        let base = flixel3d_base_color(flixel3d_texture_uv(in)) * in.instanceTint;
        let light = flixel3d_toon_light(in.normal, in.worldPosition, flixelMaterial.bands);
        let rim = flixel3d_rim(in.normal, in.worldPosition, flixelMaterial.rimWidth);
        let glow = flixel3d_to_linear(flixelMaterial.rimColor.rgb) * flixelMaterial.rimColor.a * rim;
        let lit = vec4f(flixel3d_to_srgb(flixel3d_to_linear(base.rgb) * light + glow), base.a);
        return flixel3d_apply_fog(lit, in.worldPosition);
      }
      """;

  private static final String PBR_SOURCE = """
      // The built-in physically based shader, following glTF's metallic-roughness model. The base color, the
      // metallic-roughness texture (metal in blue, roughness in green), the normal map, the occlusion texture (red)
      // and the emissive texture are read at the same texture coordinate. The lights and the ambient light go through
      // flixel3d_pbr_light(...) in linear space, the emissive light is added, and the result is turned back into how
      // it appears on screen before the scene's fog is mixed in.

      @fragment
      fn fs_main(in: Flixel3dVertexOutput, @builtin(front_facing) frontFacing: bool) -> @location(0) vec4f {
        let uv = flixel3d_texture_uv(in);
        let base = flixel3d_base_color(uv) * in.instanceTint;
        let surface = textureSample(flixelMetallicRoughnessTexture, flixelSampler, uv);
        let occlusionSample = textureSample(flixelOcclusionTexture, flixelSampler, uv).r;
        let emissiveSample = textureSample(flixelEmissiveTexture, flixelSampler, uv).rgb;
        let normal = flixel3d_surface_normal(in, uv, frontFacing);
        let metallic = flixelMaterial.metallic * surface.b;
        let roughness = flixelMaterial.roughness * surface.g;
        let occlusion = 1.0 + flixelMaterial.occlusionStrength * (occlusionSample - 1.0);
        let emissive = flixel3d_to_linear(flixelMaterial.emissive.rgb * emissiveSample) * flixelMaterial.emissive.a;
        let light = flixel3d_pbr_light(flixel3d_to_linear(base.rgb), metallic, roughness, normal, in.worldPosition,
            occlusion);
        return flixel3d_apply_fog(vec4f(flixel3d_to_srgb(light + emissive), base.a), in.worldPosition);
      }
      """;

  private static final String OUTLINE_SOURCE = """
      // The built-in outline shader, the second draw of an outlined mesh (the inverted hull method). Every vertex is
      // pushed out along its normal, by flixelObject.outline.x meters and then by flixelObject.outline.y pixels of
      // the color target. The renderer culls the front faces of this draw, so only the back of the swollen copy
      // shows, as a rim around the mesh. The tint of this draw holds the outline color.

      @vertex
      fn vs_main(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
        return outline_vertex(in.position, in.normal, in.uv);
      }

      // Skinned meshes are bent by their joints first, so the outline follows the pose.
      @vertex
      fn vs_skinned(in: Flixel3dSkinnedVertexInput) -> Flixel3dVertexOutput {
        let skin = flixel3d_skin_matrix(in.joints, in.weights);
        return outline_vertex((skin * vec4f(in.position, 1.0)).xyz, (skin * vec4f(in.normal, 0.0)).xyz, in.uv);
      }

      fn outline_vertex(position: vec3f, meshNormal: vec3f, uv: vec2f) -> Flixel3dVertexOutput {
        let normal = normalize(flixelObject.normal * meshNormal);
        let world = flixelObject.model * vec4f(position, 1.0) + vec4f(normal * flixelObject.outline.x, 0.0);
        var clip = flixelFrame.viewProjection * world;
        let pixels = flixelObject.outline.y;
        if (pixels > 0.0 && clip.w > 0.0) {
          // The direction the normal points on screen, in pixels, from how the clip position moves along it.
          let size = max(flixelFrame.resolution, vec2f(1.0));
          let along = flixelFrame.viewProjection * vec4f(normal, 0.0);
          let direction = (along.xy - clip.xy / clip.w * along.w) * size;
          let amount = length(direction);
          if (amount > 0.0) {
            let shift = direction / amount * pixels * 2.0 / size;
            clip = vec4f(clip.xy + shift * clip.w, clip.zw);
          }
        }
        return flixel3d_vertex_output(clip, world.xyz, normal, flixel3d_uv(uv));
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        // The tint is the outline color, so this alpha is the texture's, the base color's and the outline's together.
        let alpha = flixel3d_base_color(flixel3d_texture_uv(in)).a;
        return flixel3d_apply_fog(vec4f(flixelObject.tint.rgb, alpha), in.worldPosition);
      }
      """;

  private static int nextId = 1;
  @Nullable
  private static FlixelShader3d unlit;
  @Nullable
  private static FlixelShader3d lit;
  @Nullable
  private static FlixelShader3d toon;
  @Nullable
  private static FlixelShader3d outline;
  @Nullable
  private static FlixelShader3d pbr;

  @Nullable
  GpuShaderModule module;
  @Nullable
  GpuBindGroupLayout shaderGroupLayout;
  @Nullable
  GpuPipelineLayout pipelineLayout;
  int generation;

  private final int id;
  private final String source;
  private final String label;
  private final String vertexEntry;
  private final String skinnedVertexEntry;
  private final String instancedVertexEntry;
  private final String spriteBatchVertexEntry;
  private final String fragmentEntry;
  private final FlixelWgslLayout layout;

  private volatile boolean failed;
  private boolean destroyed;
  private boolean instancedWarned;

  /**
   * Creates a shader from WGSL text.
   *
   * @param source The text of the shader file, without the preamble.
   */
  public FlixelShader3d(@NotNull String source) {
    this(source, "shader");
  }

  /**
   * Creates a shader from WGSL text, with a name for log messages and GPU debugging tools.
   *
   * <p>When the text has no {@code fs_main}, or its uniform struct uses a type that cannot be laid out, an error is
   * logged and the shader is created invalid ({@link #isValid()} returns {@code false}), so it draws nothing.
   *
   * @param source The text of the shader file, without the preamble.
   * @param label A short name, such as the file name.
   */
  public FlixelShader3d(@NotNull String source, @NotNull String label) {
    this.id = nextId++;
    this.source = Objects.requireNonNull(source, "The shader source cannot be null.");
    this.label = Objects.requireNonNull(label, "The shader label cannot be null.");
    this.vertexEntry = FlixelWgsl3d.vertexEntryOf(source);
    this.skinnedVertexEntry = FlixelWgsl3d.skinnedVertexEntryOf(source);
    this.instancedVertexEntry = FlixelWgsl3d.instancedVertexEntryOf(source);
    this.spriteBatchVertexEntry = FlixelWgsl3d.spriteBatchVertexEntryOf(source);
    this.fragmentEntry = FlixelWgsl3d.fragmentEntryOf(source);
    FlixelWgslLayout parsed = FlixelWgslLayout.EMPTY;
    try {
      parsed = FlixelWgslLayout.parse(source);
    } catch (RuntimeException e) {
      fail("its uniform struct could not be laid out: " + e.getMessage());
    }
    this.layout = parsed;
    if (!FlixelWgsl3d.hasFragmentEntry(source)) {
      fail("it has no fragment entry point named " + FlixelWgsl3d.FRAGMENT_ENTRY + ".");
    } else if (!handlesAlpha()) {
      Flixel.warn("3D shader '{}' does not have a plain '@fragment fn {}(...) -> @location(0) vec4f', so materials"
          + " that use it cannot cut out pixels (alpha mode MASK) and blend as straight color.", label,
          FlixelWgsl3d.FRAGMENT_ENTRY);
    }
  }

  /**
   * Returns the built-in unlit shader, shared by every unlit material.
   *
   * <p>It shows the base color times the texture, ignoring every light, like a sticker: useful for things that
   * glow, for user interface in 3D, and for flat, stylized looks.
   *
   * @return The shared unlit shader.
   */
  public static @NotNull FlixelShader3d unlit() {
    if (unlit == null) {
      unlit = new FlixelShader3d(UNLIT_SOURCE, "flixel3d unlit");
    }
    return unlit;
  }

  /**
   * Returns the built-in lit shader, shared by every lit material.
   *
   * <p>It shows the base color times the texture, lit by the scene's ambient color and its lights with Lambert's
   * rule: a surface is brightest when it faces a light head-on and gets darker as it turns away, like the side of a
   * mountain facing the morning sun.
   *
   * @return The shared lit shader.
   */
  public static @NotNull FlixelShader3d lit() {
    if (lit == null) {
      lit = new FlixelShader3d(LIT_SOURCE, "flixel3d lit");
    }
    return lit;
  }

  /**
   * Returns the built-in toon shader, shared by every toon material.
   *
   * <p>It lights the base color times the texture like {@link #lit()}, but splits the light of every lamp into a few
   * flat bands ({@link FlixelMaterial#setBands(int)}), like the shading of a cartoon, and can add a hard rim of light
   * along the silhouette ({@link FlixelMaterial#setRimLight(FlixelColor, float)}). Pair it with an outline
   * ({@link FlixelMaterial#setOutline(FlixelColor, float)}) for the usual cartoon look.
   *
   * @return The shared toon shader.
   */
  public static @NotNull FlixelShader3d toon() {
    if (toon == null) {
      toon = new FlixelShader3d(TOON_SOURCE, "flixel3d toon");
    }
    return toon;
  }

  /**
   * Returns the built-in physically based shader, shared by every physically based material.
   *
   * <p>It follows glTF's metallic-roughness model, the model most 3D tools export: a surface is described by its base
   * color, how metallic it is and how rough it is, plus optional normal, occlusion and emissive maps (see
   * {@link FlixelMaterial#pbr(FlixelColor)}). Light is reflected the way real materials reflect it (the Cook-Torrance
   * model with the GGX distribution, the height-correlated Smith visibility and Schlick's Fresnel), so a polished
   * metal ball shows a small, sharp highlight tinted by its color and a rough clay ball a wide, soft one. The scene's
   * ambient color lights it from every direction, darkened by the occlusion map; reflections of the surroundings
   * (environment maps) are not drawn.
   *
   * <p>The lighting happens in linear space and is turned back into how it appears on screen at the end, with no tone
   * mapping, so light brighter than white is clipped to white. The scene's fog and retro effects still apply.
   *
   * @return The shared physically based shader.
   */
  public static @NotNull FlixelShader3d pbr() {
    if (pbr == null) {
      pbr = new FlixelShader3d(PBR_SOURCE, "flixel3d pbr");
    }
    return pbr;
  }

  /**
   * Returns the built-in outline shader, which the renderer draws a second time with for outlined meshes.
   *
   * @return The shared outline shader.
   * @see FlixelOutline
   */
  static @NotNull FlixelShader3d outline() {
    if (outline == null) {
      outline = new FlixelShader3d(OUTLINE_SOURCE, "flixel3d outline");
    }
    return outline;
  }

  /**
   * Loads a shader from a WGSL file.
   *
   * <p>When the file does not exist, an error is logged and the returned shader is invalid, so materials that use
   * it draw nothing instead of crashing the game.
   *
   * @param file The {@code .wgsl} file, usually in a {@code shaders/3d/} folder.
   * @return The shader.
   */
  public static @NotNull FlixelShader3d load(@NotNull FlixelFile file) {
    Objects.requireNonNull(file, "The shader file cannot be null.");
    String path = file.getPath();
    if (!file.exists()) {
      FlixelShader3d missing = new FlixelShader3d("", path);
      missing.fail("the file does not exist.");
      return missing;
    }
    return new FlixelShader3d(file.readString(), path);
  }

  /**
   * Releases the GPU objects of this shader. Materials that still use it draw nothing afterward.
   *
   * <p>The built-in shaders are shared, so destroying one of them only frees its GPU objects; it is rebuilt the next
   * time it is drawn.
   */
  public void destroy() {
    FlixelScene3dManager manager = FlixelScene3dManager.peek();
    if (manager != null) {
      manager.getRenderer().forget(this);
    }
    releaseGpu();
    if (this != unlit && this != lit && this != toon && this != outline && this != pbr) {
      destroyed = true;
    }
  }

  /**
   * Marks this shader as unusable and logs why.
   *
   * @param reason The end of the sentence "Shader 'name' cannot be used because ...".
   */
  void fail(@NotNull String reason) {
    if (!failed) {
      failed = true;
      Flixel.error("3D shader '{}' cannot be used because {}", label, reason);
    }
  }

  void releaseGpu() {
    if (pipelineLayout != null) {
      pipelineLayout.release();
      pipelineLayout = null;
    }
    if (shaderGroupLayout != null) {
      shaderGroupLayout.release();
      shaderGroupLayout = null;
    }
    if (module != null) {
      module.release();
      module = null;
    }
    generation = 0;
  }

  /**
   * Returns whether materials can draw with this shader.
   *
   * @return {@code false} when the file broke the contract, the GPU rejected it, or it was destroyed.
   */
  public boolean isValid() {
    return !failed && !destroyed;
  }

  /**
   * Returns whether the shader declares its own uniform struct at {@code @group(1) @binding(0)}.
   *
   * @return {@code true} when there is at least one uniform to set.
   */
  public boolean hasUniforms() {
    return !layout.isEmpty();
  }

  /**
   * Logs a warning, once per shader, that its {@code vs_main} draws an instanced model or a sprite batch: it does not
   * read the instance buffer, so every copy lands at the same place. Defining {@code vs_instanced} or
   * {@code vs_sprite_batch} fixes it.
   */
  void warnNotInstanced() {
    if (instancedWarned) {
      return;
    }
    instancedWarned = true;
    Flixel.warn("3D shader '{}' has a {} but no {} or {}, so it draws every instance of an instanced model or sprite"
        + " batch at the same place.", label, FlixelWgsl3d.VERTEX_ENTRY, FlixelWgsl3d.INSTANCED_VERTEX_ENTRY,
        FlixelWgsl3d.SPRITE_BATCH_VERTEX_ENTRY);
  }

  /**
   * Returns whether the renderer's alpha-mode entry point wraps this shader's {@code fs_main}.
   *
   * @return {@code true} when the material's alpha mode is applied in the shader, including cutting out pixels.
   */
  boolean handlesAlpha() {
    return FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY.equals(fragmentEntry);
  }

  int getId() {
    return id;
  }

  public @NotNull String getSource() {
    return source;
  }

  public @NotNull String getLabel() {
    return label;
  }

  /**
   * Returns the vertex entry point the GPU runs.
   *
   * @return {@code vs_main} when the file defines it, otherwise the preamble's {@code flixel3d_vs}.
   */
  public @NotNull String getVertexEntry() {
    return vertexEntry;
  }

  /**
   * Returns the vertex entry point the GPU runs for skinned meshes ({@link FlixelMesh#isSkinned()}) without tangents.
   *
   * @return {@code vs_skinned} when the file defines it, else {@code vs_main} when the file defines that (which draws
   *     skinned meshes unbent), else the preamble's {@code flixel3d_vs_skinned}.
   */
  public @NotNull String getSkinnedVertexEntry() {
    return skinnedVertexEntry;
  }

  /**
   * Returns the vertex entry point the GPU runs for instanced draws of meshes without tangents.
   *
   * @return {@code vs_instanced} when the file defines it, else {@code vs_main} when the file defines that (which
   *     draws every copy at the same place), else the preamble's {@code flixel3d_vs_instanced}.
   */
  public @NotNull String getInstancedVertexEntry() {
    return instancedVertexEntry;
  }

  /**
   * Returns the vertex entry point the GPU runs for sprite batches.
   *
   * @return {@code vs_sprite_batch} when the file defines it, else {@code vs_main} when the file defines that (which
   *     draws every sprite at the same place), else the preamble's {@code flixel3d_vs_sprite_batch}.
   */
  public @NotNull String getSpriteBatchVertexEntry() {
    return spriteBatchVertexEntry;
  }

  /**
   * Returns the fragment entry point the GPU runs.
   *
   * @return The alpha-mode entry point {@code flixel3d_fs} that the renderer adds (see {@link FlixelWgsl3d}), or
   *     {@code fs_main} itself for a file whose {@code fs_main} could not be wrapped.
   */
  public @NotNull String getFragmentEntry() {
    return fragmentEntry;
  }

  /**
   * Returns the layout of the shader's own uniform struct, the "floor plan" that says where each member lives.
   *
   * @return The layout, which is empty when the shader declares no uniform struct.
   */
  public @NotNull FlixelUniformLayout getLayout() {
    return layout;
  }

  public boolean isDestroyed() {
    return destroyed;
  }
}
