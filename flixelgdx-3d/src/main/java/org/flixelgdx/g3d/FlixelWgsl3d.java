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

import org.flixelgdx.backend.gpu.wgsl.FlixelWgsl;
import org.jetbrains.annotations.NotNull;

/**
 * The shader contract of FlixelGDX 3D: how a 3D shader file becomes a full shader module.
 *
 * <p>A 3D shader is one {@code .wgsl} file, usually kept in a {@code shaders/3d/} folder. It does not declare the
 * camera, the lights, the object's matrices, the material's color, the texture or the sampler. The renderer puts a
 * <em>preamble</em> ({@link #PREAMBLE}) in front of it, so every 3D shader sees the same names:
 *
 * <ul>
 *   <li>{@code Flixel3dVertexInput} and {@code Flixel3dVertexOutput}, the structs that carry a vertex (position,
 *       normal and texture coordinate) through the pipeline.</li>
 *   <li>Bind group 0, owned by the renderer: {@code flixelFrame} (camera matrices, camera position, ambient color
 *       and lights), {@code flixelObject} (the model and normal matrices), {@code flixelMaterial} (the base color),
 *       {@code flixelTexture} and {@code flixelSampler}.</li>
 *   <li>The default vertex entry point {@value #DEFAULT_VERTEX_ENTRY}, and the helpers
 *       {@code flixel3d_base_color(uv)}, {@code flixel3d_light(normal, worldPosition)},
 *       {@code flixel3d_to_linear(color)} and {@code flixel3d_to_srgb(color)}.</li>
 * </ul>
 *
 * <p>Your file supplies the rest. It must contain a fragment entry point named {@value #FRAGMENT_ENTRY}. It may
 * contain a vertex entry point named {@value #VERTEX_ENTRY}; when it does not, {@value #DEFAULT_VERTEX_ENTRY} is
 * used. Bind group 1 is yours, exactly like in a 2D shader: declare a single uniform struct at
 * {@code @group(1) @binding(0)} and set its members by name with
 * {@link FlixelMaterial#setUniform(String, float)} and friends.
 *
 * <p>A shader that splits the light into flat bands, for a hand-drawn look, looks like this:
 *
 * <pre>{@code
 * struct Params {
 *   bands: f32,
 * }
 * @group(1) @binding(0) var<uniform> params: Params;
 *
 * @fragment
 * fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
 *   let base = flixel3d_base_color(in.uv);
 *   let light = flixel3d_light(in.normal, in.worldPosition);
 *   let stepped = floor(light * params.bands) / params.bands;
 *   return vec4f(flixel3d_to_srgb(flixel3d_to_linear(base.rgb) * stepped), base.a);
 * }
 * }</pre>
 *
 * <p>Think of the preamble as a film set and the shader file as the scene being shot: the set (camera, lights,
 * props) is always built the same way, and each file only describes what happens on it.
 *
 * <h2>Colors</h2>
 *
 * <p>Like the 2D renderer, the 3D renderer stores colors as they appear on screen (sRGB) in its
 * {@code RGBA8_UNORM} targets: textures, the base color and the light colors are all sRGB, and
 * {@value #FRAGMENT_ENTRY} returns an sRGB color with straight (not premultiplied) alpha. Lighting adds and
 * multiplies light, which is only correct in linear space, so the built-in lit material converts with
 * {@code flixel3d_to_linear(...)} before lighting and {@code flixel3d_to_srgb(...)} after it, and
 * {@code flixel3d_light(...)} returns linear light.
 *
 * <h2>Two copies of the preamble</h2>
 *
 * <p>The same text ships as the resource {@code META-INF/shaders/preambles/3d.wgsl}, next to {@code 3d.properties},
 * so the shader plugin can check shaders in a {@code shaders/3d/} folder at build time. The renderer uses this
 * constant instead of reading the resource, because a browser has no class path to read it from at run time. A unit
 * test fails when the two copies differ, so change both together.
 */
public final class FlixelWgsl3d {

  /**
   * The WGSL text the renderer puts in front of every 3D shader file.
   *
   * <p>It must stay identical to {@code META-INF/shaders/preambles/3d.wgsl}: change both, or the unit tests fail.
   */
  public static final String PREAMBLE = """
      // FlixelGDX 3D WGSL preamble.
      //
      // The 3D renderer puts this text in front of every 3D shader before it is compiled, so shader files never
      // declare these names themselves. The shader plugin reads this file to check shaders in a shaders/3d/ folder at
      // build time, and the renderer uses the same text from the FlixelWgsl3d.PREAMBLE constant; a unit test fails the
      // build if the two ever differ.
      //
      // Bind group 0 belongs to the renderer and is bound for every draw:
      //   binding 0: Flixel3dFrame uniform (camera matrices, camera position, ambient color and lights)
      //   binding 1: Flixel3dObject uniform (the model matrix and the normal matrix of the object being drawn)
      //   binding 2: Flixel3dMaterial uniform (the material's base color)
      //   binding 3: the material's texture (a white pixel when the material has none)
      //   binding 4: the sampler (nearest or linear, following the texture's smooth setting; it repeats)
      //
      // Bind group 1 belongs to the shader. Declare one uniform struct at @group(1) @binding(0) and set its members
      // by name from Java with FlixelMaterial.setUniform(...).
      //
      // A shader file must define a fragment entry point named fs_main. It may also define a vertex entry point named
      // vs_main; when it does not, the default flixel3d_vs below is used.
      //
      // Colors are stored the way the 2D renderer stores them: as they appear on screen (sRGB), not linear. fs_main
      // returns such a color too. Lighting math is more correct in linear space, so flixel3d_to_linear(...) and
      // flixel3d_to_srgb(...) convert between the two, and flixel3d_light(...) returns linear light.

      // The most lights a scene sends to its shaders. Lights past this count are ignored.
      const FLIXEL3D_MAX_LIGHTS: u32 = 8u;

      // The light kind of a directional light, like the sun: same direction everywhere, no position.
      const FLIXEL3D_LIGHT_DIRECTIONAL: u32 = 0u;

      // One light of the scene.
      struct Flixel3dLight {
        // The direction the light travels in world space, normalized (directional lights).
        direction: vec3f,
        // The light kind, such as FLIXEL3D_LIGHT_DIRECTIONAL.
        kind: u32,
        // The light color, as it appears on screen (sRGB).
        color: vec3f,
        // How strong the light is. 1 is full strength.
        intensity: f32,
        // The position of the light in world space. Reserved for lights that have a position.
        position: vec3f,
        // How far the light reaches, in meters. Reserved for lights that have a position.
        range: f32,
        // The cosines of the inner and outer cone angles. Reserved for lights shaped like a cone.
        cone: vec2f,
      }

      // Everything that is the same for every object of one scene in one frame.
      struct Flixel3dFrame {
        // Maps world space to clip space: projection times view. Column-major.
        viewProjection: mat4x4f,
        // Maps world space to the camera's space, where the camera looks down -z.
        view: mat4x4f,
        // Maps the camera's space to clip space.
        projection: mat4x4f,
        // The camera's position in world space.
        cameraPosition: vec3f,
        // How many entries of lights are in use.
        lightCount: u32,
        // The ambient light color in rgb, as it appears on screen (sRGB). The alpha is not used.
        ambient: vec4f,
        // The lights of the scene (FLIXEL3D_MAX_LIGHTS of them). Only the first lightCount entries are valid.
        lights: array<Flixel3dLight, 8>,
      }

      // Everything that belongs to the object being drawn.
      struct Flixel3dObject {
        // Maps the object's own space to world space.
        model: mat4x4f,
        // Turns the object's normals into world space: the inverse transpose of the model matrix.
        normal: mat3x3f,
      }

      // The material settings every material has.
      struct Flixel3dMaterial {
        // The base color, multiplied with the texture. As it appears on screen (sRGB), with straight alpha.
        baseColor: vec4f,
      }

      @group(0) @binding(0) var<uniform> flixelFrame: Flixel3dFrame;
      @group(0) @binding(1) var<uniform> flixelObject: Flixel3dObject;
      @group(0) @binding(2) var<uniform> flixelMaterial: Flixel3dMaterial;
      @group(0) @binding(3) var flixelTexture: texture_2d<f32>;
      @group(0) @binding(4) var flixelSampler: sampler;

      // One vertex of a mesh: position and normal in the object's own space, and the texture coordinate.
      struct Flixel3dVertexInput {
        @location(0) position: vec3f,
        @location(1) normal: vec3f,
        @location(2) uv: vec2f,
      }

      // What the vertex stage hands to the fragment stage. Custom vertex shaders must return this struct.
      struct Flixel3dVertexOutput {
        @builtin(position) position: vec4f,
        @location(0) worldPosition: vec3f,
        @location(1) normal: vec3f,
        @location(2) uv: vec2f,
      }

      @vertex
      fn flixel3d_vs(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
        var out: Flixel3dVertexOutput;
        let world = flixelObject.model * vec4f(in.position, 1.0);
        out.position = flixelFrame.viewProjection * world;
        out.worldPosition = world.xyz;
        out.normal = flixelObject.normal * in.normal;
        out.uv = in.uv;
        return out;
      }

      // Returns the material's base color times its texture at uv, as it appears on screen (sRGB).
      fn flixel3d_base_color(uv: vec2f) -> vec4f {
        return textureSample(flixelTexture, flixelSampler, uv) * flixelMaterial.baseColor;
      }

      // Turns a color as it appears on screen (sRGB) into linear light.
      fn flixel3d_to_linear(color: vec3f) -> vec3f {
        return pow(max(color, vec3f(0.0)), vec3f(2.2));
      }

      // Turns linear light back into a color as it appears on screen (sRGB).
      fn flixel3d_to_srgb(color: vec3f) -> vec3f {
        return pow(max(color, vec3f(0.0)), vec3f(1.0 / 2.2));
      }

      // Returns the linear light that reaches a surface: the ambient light plus every light (Lambert).
      fn flixel3d_light(normal: vec3f, worldPosition: vec3f) -> vec3f {
        let n = normalize(normal);
        var total = flixel3d_to_linear(flixelFrame.ambient.rgb);
        let count = min(flixelFrame.lightCount, FLIXEL3D_MAX_LIGHTS);
        for (var i = 0u; i < count; i++) {
          let light = flixelFrame.lights[i];
          if (light.kind == FLIXEL3D_LIGHT_DIRECTIONAL) {
            let amount = max(dot(n, -light.direction), 0.0);
            total += flixel3d_to_linear(light.color) * light.intensity * amount;
          }
        }
        return total;
      }
      """;

  /** The name of the fragment entry point every 3D shader file must define. */
  public static final String FRAGMENT_ENTRY = "fs_main";

  /** The name a 3D shader file gives its optional custom vertex entry point. */
  public static final String VERTEX_ENTRY = "vs_main";

  /** The vertex entry point the preamble provides, used when a shader file defines no {@code vs_main}. */
  public static final String DEFAULT_VERTEX_ENTRY = "flixel3d_vs";

  /** The bind group the renderer owns (frame, object, material, texture and sampler). */
  public static final int FRAMEWORK_GROUP = 0;

  /** The bind group a shader's own uniform struct lives in. */
  public static final int SHADER_GROUP = 1;

  /** The binding index of the shader's uniform struct inside {@link #SHADER_GROUP}. */
  public static final int SHADER_BINDING = 0;

  /** The byte size of the {@code Flixel3dFrame} uniform at binding 0 of group 0. */
  public static final int FRAME_SIZE = 736;

  /** The byte size of the {@code Flixel3dObject} uniform at binding 1 of group 0. */
  public static final int OBJECT_SIZE = 112;

  /** The byte size of the {@code Flixel3dMaterial} uniform at binding 2 of group 0. */
  public static final int MATERIAL_SIZE = 16;

  /** The byte size of one {@code Flixel3dLight} inside the frame uniform. */
  public static final int LIGHT_SIZE = 64;

  /** The byte offset of the first light inside the frame uniform. */
  public static final int LIGHTS_OFFSET = 224;

  /** The most lights a scene sends to its shaders, the {@code FLIXEL3D_MAX_LIGHTS} constant of the preamble. */
  public static final int MAX_LIGHTS = 8;

  /** The byte size of one mesh vertex: a {@code vec3f} position, a {@code vec3f} normal and a {@code vec2f} uv. */
  public static final int VERTEX_STRIDE = 32;

  private FlixelWgsl3d() {}

  /**
   * Returns the full shader module text for a 3D shader file: the preamble, a line break, and the file.
   *
   * <p>This is exactly what the shader plugin compiles at build time, so line {@code n} of the file is always line
   * {@code n} plus the preamble's line count in the module, and error messages can be mapped back to the file.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return The source to compile as one WGSL module.
   */
  @NotNull
  public static String assemble(@NotNull String userSource) {
    return PREAMBLE + '\n' + userSource;
  }

  /**
   * Returns the name of the vertex entry point to use for a 3D shader file.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return {@value #VERTEX_ENTRY} when the file defines it, otherwise {@value #DEFAULT_VERTEX_ENTRY}.
   */
  @NotNull
  public static String vertexEntryOf(@NotNull String userSource) {
    return FlixelWgsl.definesFunction(userSource, VERTEX_ENTRY) ? VERTEX_ENTRY : DEFAULT_VERTEX_ENTRY;
  }

  /**
   * Returns whether a 3D shader file defines the fragment entry point {@value #FRAGMENT_ENTRY}.
   *
   * <p>Comments are ignored, so a commented-out {@code fn fs_main} does not count.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return {@code true} when the file defines {@code fn fs_main}.
   */
  public static boolean hasFragmentEntry(@NotNull String userSource) {
    return FlixelWgsl.definesFunction(userSource, FRAGMENT_ENTRY);
  }
}
