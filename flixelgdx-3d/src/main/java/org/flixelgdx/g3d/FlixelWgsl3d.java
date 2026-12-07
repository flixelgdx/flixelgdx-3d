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
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * The shader contract of FlixelGDX 3D: how a 3D shader file becomes a full shader module.
 *
 * <p>A 3D shader is one {@code .wgsl} file, usually kept in a {@code shaders/3d/} folder. It does not declare the
 * camera, the lights, the object's matrices, the material's color, the texture or the sampler. The renderer puts a
 * <em>preamble</em> ({@link #PREAMBLE}) in front of it, so every 3D shader sees the same names:
 *
 * <ul>
 *   <li>{@code Flixel3dVertexInput} and {@code Flixel3dVertexOutput}, the structs that carry a vertex (position,
 *       normal and texture coordinate) through the pipeline, and {@code Flixel3dTangentVertexInput}, the vertex of a
 *       mesh that also carries tangents (in a second vertex buffer, at location 3). The output also holds the
 *       world-space tangent, filled by {@value #TANGENT_VERTEX_ENTRY} and zero otherwise.
 *       {@code Flixel3dSkinnedVertexInput} and {@code Flixel3dSkinnedTangentVertexInput} add the four joints and
 *       weights of a skinned mesh (in two more vertex buffers, at locations 4 and 5).</li>
 *   <li>Bind group 0, owned by the renderer: {@code flixelFrame} (camera matrices, camera position, ambient color,
 *       lights, fog and the size of the scene's color target), {@code flixelObject} (the model and normal matrices,
 *       the tint and texture coordinate transform of one draw, which sprites use to show one frame of a sheet, and
 *       the outline size of an outline draw), {@code flixelMaterial} (the base
 *       color, the alpha cutoff, the toon bands and rim light of {@link FlixelMaterial#toon(FlixelColor)}, and the
 *       emissive color, metallic, roughness, normal scale and occlusion strength of
 *       {@link FlixelMaterial#pbr(FlixelColor)}), {@code flixelTexture} (the base color texture),
 *       {@code flixelSampler} (shared by every texture of the material), {@code flixelMetallicRoughnessTexture},
 *       {@code flixelNormalTexture}, {@code flixelOcclusionTexture} and {@code flixelEmissiveTexture}, which hold a
 *       neutral pixel (white, or a flat normal) when the material has no such texture, {@code flixelShadowMap}
 *       with its comparison sampler {@code flixelShadowSampler}, and {@code flixelJoints}, the joint matrices of a
 *       skinned draw.</li>
 *   <li>The skinning helper {@code flixel3d_skin_matrix(joints, weights)} and the default vertex entry points for
 *       skinned meshes, {@value #DEFAULT_SKINNED_VERTEX_ENTRY} and {@value #SKINNED_TANGENT_VERTEX_ENTRY}.</li>
 *   <li>{@code Flixel3dInstance} and {@code Flixel3dSpriteInstance}, what one copy of an instanced draw reads from a
 *       vertex buffer that steps once per instance (at locations {@value #INSTANCE_LOCATION} and up), the default
 *       vertex entry points {@value #DEFAULT_INSTANCED_VERTEX_ENTRY}, {@value #INSTANCED_TANGENT_VERTEX_ENTRY} and
 *       {@value #DEFAULT_SPRITE_BATCH_VERTEX_ENTRY}, and the helpers {@code flixel3d_instance_matrix(inst)},
 *       {@code flixel3d_instance_normal_matrix(inst)} and {@code flixel3d_sprite_corner(corner, sprite)}. The tint of
 *       each copy reaches the fragment stage as {@code instanceTint} in {@code Flixel3dVertexOutput}, which is white
 *       in every other draw; the built-in shaders multiply their base color by it.</li>
 *   <li>The shadow helper {@code flixel3d_shadow(worldPosition, normal)}, how much of the scene's shadow-casting light
 *       ({@code flixelFrame.lights[flixelFrame.shadowLight]}, when {@code flixelFrame.shadowLight} is not -1) reaches
 *       a point. {@code flixel3d_light(...)}, {@code flixel3d_toon_light(...)} and {@code flixel3d_pbr_light(...)}
 *       already use it; a shader that lights surfaces its own way multiplies that light's direct light by it.</li>
 *   <li>The default vertex entry point {@value #DEFAULT_VERTEX_ENTRY}, and the helpers
 *       {@code flixel3d_base_color(uv)}, {@code flixel3d_uv(uv)}, {@code flixel3d_light(normal, worldPosition)},
 *       {@code flixel3d_toon_light(normal, worldPosition, bands)}, {@code flixel3d_toon_band(amount, bands)},
 *       {@code flixel3d_rim(normal, worldPosition, width)}, {@code flixel3d_to_linear(color)},
 *       {@code flixel3d_to_srgb(color)} and {@code flixel3d_apply_fog(color, worldPosition)}.</li>
 *   <li>The light helpers {@code flixel3d_light_at(light, worldPosition)} (the direction toward one light and how much
 *       of it reaches a point), {@code flixel3d_range_falloff(distanceSquared, range)} and
 *       {@code flixel3d_cone_falloff(cosAngle, cosInner, cosOuter)}, which follow the falloff of
 *       {@link FlixelLight}.</li>
 *   <li>The physically based helpers {@code flixel3d_surface_normal(in, uv, frontFacing)} (the normal, bent by the
 *       normal map), {@code flixel3d_pbr_light(albedo, metallic, roughness, normal, worldPosition, occlusion)} (every
 *       light and the ambient light through the Cook-Torrance model), and its terms
 *       {@code flixel3d_brdf_distribution(...)}, {@code flixel3d_brdf_visibility(...)},
 *       {@code flixel3d_brdf_fresnel(...)} and {@code flixel3d_brdf_ambient(...)}.</li>
 *   <li>The retro helpers {@code flixel3d_vertex_output(clip, worldPosition, normal, uv)},
 *       {@code flixel3d_snap(clip)}, {@code flixel3d_texture_uv(in)}, {@code flixel3d_dither(color, fragCoord)} and
 *       {@code flixel3d_dither_threshold(fragCoord)} (see below).</li>
 * </ul>
 *
 * <p>Your file supplies the rest. It must contain a fragment entry point named {@value #FRAGMENT_ENTRY}. It may
 * contain a vertex entry point named {@value #VERTEX_ENTRY}; when it does not, {@value #DEFAULT_VERTEX_ENTRY} is
 * used. It may also contain a vertex entry point for skinned meshes named {@value #SKINNED_VERTEX_ENTRY}; without it,
 * a file with a {@value #VERTEX_ENTRY} draws skinned meshes unbent. Likewise, {@value #INSTANCED_VERTEX_ENTRY} and
 * {@value #SPRITE_BATCH_VERTEX_ENTRY} draw instanced models and sprite batches; without them, a file with a
 * {@value #VERTEX_ENTRY} draws every copy of an instanced draw at the same place. Bind group 1 is yours, exactly like in a 2D
 * shader: declare a single uniform struct at {@code @group(1) @binding(0)} and set its members by name with
 * {@link FlixelMaterial#setUniform(String, float)} and friends.
 *
 * <p>A shader that tints the toon light of its material with a color of its own looks like this:
 *
 * <pre>{@code
 * struct Params {
 *   tint: vec4f,
 * }
 * @group(1) @binding(0) var<uniform> params: Params;
 *
 * @fragment
 * fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
 *   let base = flixel3d_base_color(in.uv);
 *   let light = flixel3d_toon_light(in.normal, in.worldPosition, flixelMaterial.bands);
 *   let lit = flixel3d_to_linear(base.rgb) * light * flixel3d_to_linear(params.tint.rgb);
 *   return flixel3d_apply_fog(vec4f(flixel3d_to_srgb(lit), base.a), in.worldPosition);
 * }
 * }</pre>
 *
 * <h2>Fog</h2>
 *
 * <p>The scene's fog ({@link FlixelScene3d#setLinearFog(float, float)} and
 * {@link FlixelScene3d#setExponentialFog(float)}) is in the frame uniform, and the built-in shaders apply it last. A
 * custom shader gets the same fog by ending its {@code fs_main} with
 * {@code return flixel3d_apply_fog(color, in.worldPosition);}, and can read how thick it is with
 * {@code flixel3d_fog_amount(worldPosition)}. Without fog, both leave the color as it is.
 *
 * <h2>Retro effects</h2>
 *
 * <p>The scene's early 3D console effects ({@link FlixelScene3d#setVertexSnapping(boolean)} and
 * {@link FlixelScene3d#setAffineMapping(boolean)}, and dithering) are bits of the frame uniform, and the preamble's helpers follow
 * them, so a custom shader opts in by calling them and the scene still turns each effect on and off:
 *
 * <ul>
 *   <li>A custom {@code vs_main} ends with
 *       {@code return flixel3d_vertex_output(clip, world.xyz, normal, flixel3d_uv(in.uv));}, which snaps the clip
 *       position with {@code flixel3d_snap(clip)} and fills {@code affineUv}.</li>
 *   <li>{@code fs_main} samples its texture at {@code flixel3d_texture_uv(in)} instead of {@code in.uv}.</li>
 *   <li>The color depth and dithering ({@link FlixelScene3d#setColorDepth(int)} and
 *       {@link FlixelScene3d#setDithering(boolean)}) need nothing: the entry point the renderer adds runs
 *       {@code flixel3d_dither(color, fragCoord)} on what {@code fs_main} returns, after its fog, so every surface is
 *       lowered right where it is drawn, like on the consoles it imitates. It finds the fragment position in a
 *       {@code @builtin(position)} parameter of {@code fs_main} or a struct it takes (such as
 *       {@code Flixel3dVertexOutput}), and adds that parameter itself when there is none.</li>
 * </ul>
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
 * <h2>Alpha modes</h2>
 *
 * <p>{@value #FRAGMENT_ENTRY} returns a plain color and never has to think about the material's
 * {@link FlixelMaterial.AlphaMode}. {@link #assemble(String)} turns it into a plain function and adds its own entry
 * point, {@value #ALPHA_FRAGMENT_ENTRY}, which calls it, lowers the color to the scene's color depth with
 * {@code flixel3d_dither(color, fragCoord)} (see below), and then applies the alpha mode, read from the pipeline
 * constant {@value #ALPHA_MODE_CONSTANT}: {@code OPAQUE} writes the color with an alpha of 1, {@code MASK} cuts out
 * pixels whose alpha is below the material's cutoff (and writes the rest with an alpha of 1), and {@code BLEND}
 * premultiplies the color by its alpha, the same way the framework's 2D renderer does before blending. A custom
 * shader therefore supports every alpha mode for free. The rewrite only replaces the {@code @fragment} and
 * {@code @location} attributes with spaces, so every line and column of the file stays where it was and error
 * messages still point at the right place. A {@value #FRAGMENT_ENTRY} that does not return a plain {@code vec4f} is
 * left alone: it is drawn opaque or blended as straight color, cannot cut out pixels, and is not dithered unless it
 * calls {@code flixel3d_dither(...)} itself.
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
  public static final String PREAMBLE =
      """
          // FlixelGDX 3D WGSL preamble.
          //
          // The 3D renderer puts this text in front of every 3D shader before it is compiled, so shader files never
          // declare these names themselves. The shader plugin reads this file to check shaders in a shaders/3d/ folder at
          // build time, and the renderer uses the same text from the FlixelWgsl3d.PREAMBLE constant; a unit test fails the
          // build if the two ever differ.
          //
          // Bind group 0 belongs to the renderer and is bound for every draw:
          //   binding 0: Flixel3dFrame uniform (camera matrices, camera position, ambient color, lights, fog and the size of the
          //              scene's color target)
          //   binding 1: Flixel3dObject uniform (the model and normal matrices, tint, texture transform and outline size of one
          //              draw)
          //   binding 2: Flixel3dMaterial uniform (the material's base color, alpha cutoff, toon bands, rim light and physically
          //              based values)
          //   binding 3: the material's base color texture (a white pixel when the material has none)
          //   binding 4: the sampler (from the material's filter and wrap modes), shared by every texture of the material
          //   binding 5: the metallic-roughness texture (metal in blue, roughness in green; a white pixel when there is none)
          //   binding 6: the normal map (a flat normal when there is none)
          //   binding 7: the occlusion texture (in red; a white pixel when there is none)
          //   binding 8: the emissive texture (a white pixel when there is none)
          //   binding 9: the shadow map of the scene's shadow-casting light (a placeholder when no light casts shadows)
          //   binding 10: the comparison sampler that reads the shadow map
          //   binding 11: Flixel3dJoints uniform (the joint matrices of a skinned draw; vertex stage only)
          //
          // Bind group 1 belongs to the shader. Declare one uniform struct at @group(1) @binding(0) and set its members
          // by name from Java with FlixelMaterial.setUniform(...).
          //
          // A shader file must define a fragment entry point named fs_main. It may also define a vertex entry point named
          // vs_main; when it does not, the default flixel3d_vs below is used, or flixel3d_vs_tangent for meshes that carry
          // tangents (FlixelMesh.hasTangents()). Tangents come in a second vertex buffer at location 3, so a custom vs_main works
          // with every mesh as long as it does not read location 3.
          //
          // Skinned meshes (FlixelMesh.isSkinned()) bring their joints and weights in two more vertex buffers, at locations 4 and 5,
          // and use flixel3d_vs_skinned (or flixel3d_vs_skinned_tangent), which bend every vertex with flixel3d_skin_matrix(...)
          // before placing it. A shader file may define a vertex entry point named vs_skinned for skinned meshes; when it defines
          // vs_main but no vs_skinned, its vs_main draws skinned meshes unbent, in the pose they were modeled in.
          //
          // Instanced draws (FlixelInstancedModel) draw many copies of one mesh at once. Each copy reads its own matrix rows and tint
          // from a vertex buffer that steps once per instance, at locations 6 to 9 (Flixel3dInstance), and uses flixel3d_vs_instanced
          // (or flixel3d_vs_instanced_tangent). Sprite batches (FlixelSpriteBatch3d) read one sprite per instance at locations 6 to
          // 10 (Flixel3dSpriteInstance) and use flixel3d_vs_sprite_batch. A shader file may define vs_instanced and vs_sprite_batch
          // for them; when it defines vs_main but not these, its vs_main is used and every copy is drawn at the same place. The
          // tint of each copy reaches the fragment stage as instanceTint (white in every other draw), and the built-in shaders
          // multiply their base color by it; a custom fs_main does the same to support instance tints.
          //
          // fs_main returns a plain color and never has to think about the material's alpha mode. The renderer adds its own
          // fragment entry point after the file, which calls fs_main, lowers the color to the scene's color depth with
          // flixel3d_dither(...), and then keeps the color opaque, cuts out pixels below the alpha cutoff
          // (FlixelMaterial.AlphaMode.MASK) or premultiplies the color for blending (BLEND).
          //
          // Shadows: flixel3d_light(...), flixel3d_toon_light(...) and flixel3d_pbr_light(...) already darken the light of the
          // scene's shadow-casting light where something blocks it. A shader that lights surfaces its own way multiplies that
          // light (flixelFrame.lights[flixelFrame.shadowLight]) by flixel3d_shadow(worldPosition, normal).
          //
          // Colors are stored the way the 2D renderer stores them: as they appear on screen (sRGB), not linear. fs_main
          // returns such a color too. Lighting math is more correct in linear space, so flixel3d_to_linear(...) and
          // flixel3d_to_srgb(...) convert between the two, and flixel3d_light(...) returns linear light.

          // The most lights a scene sends to its shaders. A scene with more enabled lights picks which ones to send every frame.
          const FLIXEL3D_MAX_LIGHTS: u32 = 8u;

          // The light kinds (FlixelLight.Type): a directional light, like the sun (same direction everywhere, no position), a
          // point light, like a light bulb (every direction from a position), and a spot light, like a flashlight (a cone from a
          // position).
          const FLIXEL3D_LIGHT_DIRECTIONAL: u32 = 0u;
          const FLIXEL3D_LIGHT_POINT: u32 = 1u;
          const FLIXEL3D_LIGHT_SPOT: u32 = 2u;

          // The fog kinds of a scene (FlixelScene3d.FogMode): no fog, fog that thickens evenly between a start and an end
          // distance, and fog that thickens exponentially with the distance.
          const FLIXEL3D_FOG_NONE: u32 = 0u;
          const FLIXEL3D_FOG_LINEAR: u32 = 1u;
          const FLIXEL3D_FOG_EXPONENTIAL: u32 = 2u;

          // The bits of Flixel3dFrame.retroFlags, the early 3D console effects a scene turns on: vertices snapped to the pixel
          // grid (FlixelScene3d.setVertexSnapping(...)), textures mapped without perspective correction
          // (FlixelScene3d.setAffineMapping(...)) and ordered dithering (FlixelScene3d.setDithering(...)).
          const FLIXEL3D_RETRO_SNAP: u32 = 1u;
          const FLIXEL3D_RETRO_AFFINE: u32 = 2u;
          const FLIXEL3D_RETRO_DITHER: u32 = 4u;

          // One light of the scene.
          struct Flixel3dLight {
            // The direction the light travels in world space, normalized (directional and spot lights).
            direction: vec3f,
            // The light kind, such as FLIXEL3D_LIGHT_DIRECTIONAL.
            kind: u32,
            // The light color, as it appears on screen (sRGB).
            color: vec3f,
            // How strong the light is. 1 is full strength for a directional light, and full strength at 1 meter for a point or
            // spot light.
            intensity: f32,
            // The position of the light in world space (point and spot lights).
            position: vec3f,
            // How far the light reaches, in meters, or 0 when it is never cut off (point and spot lights).
            range: f32,
            // The cosines of the inner and outer cone angles (spot lights).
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
            // The fog color, as it appears on screen (sRGB). The alpha is not used.
            fogColor: vec4f,
            // The fog kind, such as FLIXEL3D_FOG_LINEAR.
            fogMode: u32,
            // Where linear fog starts, in meters from the camera.
            fogStart: f32,
            // Where linear fog hides everything, in meters from the camera.
            fogEnd: f32,
            // How quickly exponential fog thickens, per meter.
            fogDensity: f32,
            // The size of the scene's color target in pixels, such as vec2f(320.0, 240.0) for a fixed low resolution.
            resolution: vec2f,
            // The retro effects the scene turns on, as FLIXEL3D_RETRO_ bits.
            retroFlags: u32,
            // How many steps above 0 each color channel keeps: 2 to the power of the scene's color depth in bits, minus 1, such
            // as 31.0 for 5 bits. 255.0 keeps every step of the color target.
            colorLevels: f32,
            // Maps a world position to the shadow map: after dividing by w, x and y are the texture coordinate in
            // flixelShadowMap and z is the depth to compare. See flixel3d_shadow(...).
            shadowMatrix: mat4x4f,
            // The index in lights of the light that casts shadows, or -1 when no light does.
            shadowLight: i32,
            // 1 when the shadow map was drawn with a perspective projection (a spot light), 0 for a directional light.
            shadowPerspective: u32,
            // One pixel of the shadow texture, in texture coordinates (1 divided by its size).
            shadowTexel: f32,
            // How much of the shadow texture the map fills, in texture coordinates from its top-left (1 when all of it).
            shadowExtent: f32,
            // The width of one shadow map pixel in meters for a directional light, or per meter of distance from a spot light.
            shadowTexelSize: f32,
            // How far a point is moved toward the light before it is tested, in meters (FlixelLight.setShadowBias(...)).
            shadowBias: f32,
            // How many shadow map pixels per unit of slope the point is moved further (FlixelLight.setShadowSlopeBias(...)).
            shadowSlopeBias: f32,
            // Not used; it keeps the size of the struct a multiple of 16 bytes.
            shadowPadding: f32,
          }

          // Everything that belongs to the object being drawn.
          struct Flixel3dObject {
            // Maps the object's own space to world space.
            model: mat4x4f,
            // Turns the object's normals into world space: the inverse transpose of the model matrix.
            normal: mat3x3f,
            // A color the base color is multiplied with for this draw only (a sprite's tint and alpha). White for models.
            tint: vec4f,
            // The first row of the texture coordinate transform: u = dot(uvU.xyz, vec3f(uv, 1.0)). See flixel3d_uv(...).
            uvU: vec4f,
            // The second row of the texture coordinate transform: v = dot(uvV.xyz, vec3f(uv, 1.0)).
            uvV: vec4f,
            // How far the outline draw of a mesh pushes its vertices out: x in meters, y in pixels of the color target. Both
            // are 0 in every other draw. In an outline draw, tint holds the outline color.
            outline: vec4f,
            // 1 when shadows fall on the object (FlixelObject3d.setReceiveShadows(...)), 0 when they do not.
            receiveShadows: u32,
          }

          // The material settings every material has.
          struct Flixel3dMaterial {
            // The base color, multiplied with the texture. As it appears on screen (sRGB), with straight alpha.
            baseColor: vec4f,
            // Pixels with a lower alpha are cut out when the material's alpha mode is MASK.
            alphaCutoff: f32,
            // How many flat bands toon shading splits the light into. See flixel3d_toon_light(...).
            bands: f32,
            // How wide the toon rim light is, from 0 (none) to 1 (the whole surface). See flixel3d_rim(...).
            rimWidth: f32,
            // How strongly the normal map bends the surface in its x and y directions. 0 when the material has no normal map,
            // so shaders skip it.
            normalScale: f32,
            // The rim light color in rgb, as it appears on screen (sRGB), and its strength in a. A strength of 0 turns it off.
            rimColor: vec4f,
            // The light the surface gives off by itself in rgb, as it appears on screen (sRGB), and its strength in a. It is
            // multiplied with the emissive texture.
            emissive: vec4f,
            // How metallic the surface is, from 0 to 1, multiplied with the blue channel of the metallic-roughness texture.
            metallic: f32,
            // How rough the surface is, from 0 (a mirror) to 1, multiplied with the green channel of that texture.
            roughness: f32,
            // How much the occlusion texture darkens the ambient light, from 0 (not at all) to 1 (fully).
            occlusionStrength: f32,
          }

          @group(0) @binding(0) var<uniform> flixelFrame: Flixel3dFrame;
          @group(0) @binding(1) var<uniform> flixelObject: Flixel3dObject;
          @group(0) @binding(2) var<uniform> flixelMaterial: Flixel3dMaterial;
          @group(0) @binding(3) var flixelTexture: texture_2d<f32>;
          @group(0) @binding(4) var flixelSampler: sampler;
          @group(0) @binding(5) var flixelMetallicRoughnessTexture: texture_2d<f32>;
          @group(0) @binding(6) var flixelNormalTexture: texture_2d<f32>;
          @group(0) @binding(7) var flixelOcclusionTexture: texture_2d<f32>;
          @group(0) @binding(8) var flixelEmissiveTexture: texture_2d<f32>;
          @group(0) @binding(9) var flixelShadowMap: texture_depth_2d;
          @group(0) @binding(10) var flixelShadowSampler: sampler_comparison;

          // The most joints one skin may have. The joint matrices of one skinned draw fill a 16 KB uniform window, which every
          // WebGPU device can bind, compatibility mode included.
          const FLIXEL3D_MAX_JOINTS: u32 = 256u;

          // The joint matrices of a skinned draw. Each one carries a vertex from where the mesh was modeled to where its joint has
          // moved it, in the space of the mesh's own node: the inverse of that node's world matrix, times the joint's world
          // matrix, times the joint's inverse bind matrix. Draws that are not skinned leave it alone.
          struct Flixel3dJoints {
            matrices: array<mat4x4f, 256>,
          }

          @group(0) @binding(11) var<uniform> flixelJoints: Flixel3dJoints;

          // One vertex of a mesh: position and normal in the object's own space, and the texture coordinate.
          struct Flixel3dVertexInput {
            @location(0) position: vec3f,
            @location(1) normal: vec3f,
            @location(2) uv: vec2f,
          }

          // One vertex of a mesh that carries tangents, for normal maps: the usual vertex, and its tangent in the object's own
          // space, with the handedness sign in w (the bitangent is cross(normal, tangent.xyz) * tangent.w).
          struct Flixel3dTangentVertexInput {
            @location(0) position: vec3f,
            @location(1) normal: vec3f,
            @location(2) uv: vec2f,
            @location(3) tangent: vec4f,
          }

          // What the vertex stage hands to the fragment stage. Custom vertex shaders must return this struct.
          struct Flixel3dVertexOutput {
            @builtin(position) position: vec4f,
            @location(0) worldPosition: vec3f,
            @location(1) normal: vec3f,
            @location(2) uv: vec2f,
            // The texture coordinate times the clip w, and the clip w, for texture mapping without perspective correction. See
            // flixel3d_texture_uv(...). Filled by flixel3d_vertex_output(...); left at zero, the usual uv is used.
            @location(3) affineUv: vec3f,
            // The tangent in world space, with the handedness sign in w, for normal maps. Only flixel3d_vs_tangent fills it; it
            // is zero for meshes without tangents, and shaders then work it out from screen-space derivatives.
            @location(4) tangent: vec4f,
            // The tint of the instance being drawn, as it appears on screen (sRGB), with straight alpha. It is white in draws that
            // are not instanced (flixel3d_vertex_output(...) sets it), so multiplying the base color by it is always safe.
            @location(5) instanceTint: vec4f,
          }

          @vertex
          fn flixel3d_vs(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
            let world = flixelObject.model * vec4f(in.position, 1.0);
            let normal = flixelObject.normal * in.normal;
            return flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
          }

          // The default vertex entry point for meshes that carry tangents: like flixel3d_vs, and it also turns the tangent into
          // world space. The sign flips for a mirrored model matrix, so the bitangent still points the right way.
          @vertex
          fn flixel3d_vs_tangent(in: Flixel3dTangentVertexInput) -> Flixel3dVertexOutput {
            let world = flixelObject.model * vec4f(in.position, 1.0);
            let normal = flixelObject.normal * in.normal;
            var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
            let tangent = (flixelObject.model * vec4f(in.tangent.xyz, 0.0)).xyz;
            out.tangent = vec4f(tangent, select(1.0, -1.0, in.tangent.w < 0.0) * flixel3d_mirror_sign());
            return out;
          }

          // One vertex of a skinned mesh: the usual vertex, the four joints that pull it (their index in the skin) and how much each
          // one pulls it (the weights add up to 1).
          struct Flixel3dSkinnedVertexInput {
            @location(0) position: vec3f,
            @location(1) normal: vec3f,
            @location(2) uv: vec2f,
            @location(4) joints: vec4u,
            @location(5) weights: vec4f,
          }

          // One vertex of a skinned mesh that also carries a tangent.
          struct Flixel3dSkinnedTangentVertexInput {
            @location(0) position: vec3f,
            @location(1) normal: vec3f,
            @location(2) uv: vec2f,
            @location(3) tangent: vec4f,
            @location(4) joints: vec4u,
            @location(5) weights: vec4f,
          }

          // The default vertex entry point for skinned meshes: like flixel3d_vs, after bending the position and the normal with the
          // vertex's joints.
          @vertex
          fn flixel3d_vs_skinned(in: Flixel3dSkinnedVertexInput) -> Flixel3dVertexOutput {
            let skin = flixel3d_skin_matrix(in.joints, in.weights);
            let world = flixelObject.model * (skin * vec4f(in.position, 1.0));
            let normal = flixelObject.normal * (skin * vec4f(in.normal, 0.0)).xyz;
            return flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
          }

          // The default vertex entry point for skinned meshes that carry tangents: like flixel3d_vs_tangent, after bending the
          // position, the normal and the tangent with the vertex's joints.
          @vertex
          fn flixel3d_vs_skinned_tangent(in: Flixel3dSkinnedTangentVertexInput) -> Flixel3dVertexOutput {
            let skin = flixel3d_skin_matrix(in.joints, in.weights);
            let world = flixelObject.model * (skin * vec4f(in.position, 1.0));
            let normal = flixelObject.normal * (skin * vec4f(in.normal, 0.0)).xyz;
            var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
            let tangent = (flixelObject.model * (skin * vec4f(in.tangent.xyz, 0.0))).xyz;
            out.tangent = vec4f(tangent, select(1.0, -1.0, in.tangent.w < 0.0) * flixel3d_mirror_sign());
            return out;
          }

          // Returns the matrix that bends one skinned vertex: the matrices of its four joints, mixed by its weights. A custom
          // vs_skinned multiplies the position (with w = 1) and the normal (with w = 0) by it before using them.
          fn flixel3d_skin_matrix(joints: vec4u, weights: vec4f) -> mat4x4f {
            return flixelJoints.matrices[joints.x] * weights.x + flixelJoints.matrices[joints.y] * weights.y
                + flixelJoints.matrices[joints.z] * weights.z + flixelJoints.matrices[joints.w] * weights.w;
          }

          // One copy of an instanced draw: the first three rows of the matrix that places the mesh inside the instanced model (the
          // fourth row is always 0, 0, 0, 1), and the copy's tint. They come from a vertex buffer that steps once per instance.
          struct Flixel3dInstance {
            @location(6) row0: vec4f,
            @location(7) row1: vec4f,
            @location(8) row2: vec4f,
            @location(9) tint: vec4f,
          }

          // One sprite of a sprite batch, from a vertex buffer that steps once per sprite. The quad's corners (0 to 1 in x and y)
          // are spread over rect along the batch's right and up axes (the first two columns of flixelObject.normal, which a sprite
          // batch fills with its billboard axes and the picture's normal).
          struct Flixel3dSpriteInstance {
            // Where the sprite's anchor is, in the batch's own space.
            @location(6) anchor: vec3f,
            // The picture in meters from the anchor: its left and bottom edges in xy, its width and height in zw.
            @location(7) rect: vec4f,
            // The two rows of the texture coordinate transform that shows the sprite's frame, like flixelObject.uvU and uvV.
            @location(8) uvU: vec3f,
            @location(9) uvV: vec3f,
            // The sprite's tint, as it appears on screen (sRGB), with straight alpha.
            @location(10) tint: vec4f,
          }

          // The default vertex entry point for instanced draws: like flixel3d_vs, with the instance's matrix applied inside the
          // model's own (world = model * instance * position), and its tint handed on as instanceTint.
          @vertex
          fn flixel3d_vs_instanced(in: Flixel3dVertexInput, inst: Flixel3dInstance) -> Flixel3dVertexOutput {
            let world = flixelObject.model * (flixel3d_instance_matrix(inst) * vec4f(in.position, 1.0));
            let normal = flixelObject.normal * (flixel3d_instance_normal_matrix(inst) * in.normal);
            var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
            out.instanceTint = inst.tint;
            return out;
          }

          // The default vertex entry point for instanced draws of meshes that carry tangents, like flixel3d_vs_tangent.
          @vertex
          fn flixel3d_vs_instanced_tangent(in: Flixel3dTangentVertexInput, inst: Flixel3dInstance) -> Flixel3dVertexOutput {
            let local = flixel3d_instance_matrix(inst);
            let world = flixelObject.model * (local * vec4f(in.position, 1.0));
            let normal = flixelObject.normal * (flixel3d_instance_normal_matrix(inst) * in.normal);
            var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
            let tangent = (flixelObject.model * (local * vec4f(in.tangent.xyz, 0.0))).xyz;
            let mirror = flixel3d_mirror_sign() * flixel3d_instance_mirror_sign(inst);
            out.tangent = vec4f(tangent, select(1.0, -1.0, in.tangent.w < 0.0) * mirror);
            out.instanceTint = inst.tint;
            return out;
          }

          // The default vertex entry point for sprite batches: the corner of the shared quad is placed on the sprite's rectangle,
          // along the batch's billboard axes, around the sprite's anchor, and the texture coordinate shows the sprite's frame.
          @vertex
          fn flixel3d_vs_sprite_batch(in: Flixel3dVertexInput, sprite: Flixel3dSpriteInstance) -> Flixel3dVertexOutput {
            let world = vec4f(flixel3d_sprite_corner(in.position.xy, sprite), 1.0);
            let p = vec3f(in.uv, 1.0);
            let uv = vec2f(dot(sprite.uvU, p), dot(sprite.uvV, p));
            var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, flixelObject.normal[2], uv);
            out.instanceTint = sprite.tint;
            return out;
          }

          // Returns the world position of a corner of a batched sprite: corner is the quad's own position, from (0, 0) at the
          // bottom-left to (1, 1) at the top-right. FlixelSpriteBatch3d.getSpriteCorner(...) is the same math in Java.
          fn flixel3d_sprite_corner(corner: vec2f, sprite: Flixel3dSpriteInstance) -> vec3f {
            let anchor = (flixelObject.model * vec4f(sprite.anchor, 1.0)).xyz;
            let offset = sprite.rect.xy + corner * sprite.rect.zw;
            return anchor + flixelObject.normal[0] * offset.x + flixelObject.normal[1] * offset.y;
          }

          // Returns the matrix that places the mesh of one instance inside the instanced model.
          fn flixel3d_instance_matrix(inst: Flixel3dInstance) -> mat4x4f {
            return transpose(mat4x4f(inst.row0, inst.row1, inst.row2, vec4f(0.0, 0.0, 0.0, 1.0)));
          }

          // Returns the matrix that turns the normals of one instance: the inverse transpose of its matrix, worked out here from
          // the cofactors of its upper 3x3 part (three cross products) divided by its determinant. It is exact for any scale,
          // even a different one on each axis, so instances need no normal matrix of their own in the vertex buffer.
          fn flixel3d_instance_normal_matrix(inst: Flixel3dInstance) -> mat3x3f {
            let c0 = vec3f(inst.row0.x, inst.row1.x, inst.row2.x);
            let c1 = vec3f(inst.row0.y, inst.row1.y, inst.row2.y);
            let c2 = vec3f(inst.row0.z, inst.row1.z, inst.row2.z);
            let x = cross(c1, c2);
            let det = dot(c0, x);
            // A matrix squashed flat has no inverse; its copy covers no pixels, so any finite normal does.
            let scale = select(1.0 / det, 1.0, abs(det) < 1e-20);
            return mat3x3f(x, cross(c2, c0), cross(c0, c1)) * scale;
          }

          // Returns -1 when the matrix of an instance mirrors it (an odd number of negative scales), and 1 otherwise.
          fn flixel3d_instance_mirror_sign(inst: Flixel3dInstance) -> f32 {
            let c0 = vec3f(inst.row0.x, inst.row1.x, inst.row2.x);
            let c1 = vec3f(inst.row0.y, inst.row1.y, inst.row2.y);
            let c2 = vec3f(inst.row0.z, inst.row1.z, inst.row2.z);
            return select(1.0, -1.0, dot(c0, cross(c1, c2)) < 0.0);
          }

          // Returns -1 when the model matrix mirrors the object (an odd number of negative scales), and 1 otherwise.
          fn flixel3d_mirror_sign() -> f32 {
            let m = flixelObject.model;
            return select(1.0, -1.0, determinant(mat3x3f(m[0].xyz, m[1].xyz, m[2].xyz)) < 0.0);
          }

          // Builds what a vertex hands to the fragment stage, with the scene's retro effects applied: the clip position is
          // snapped to the pixel grid by flixel3d_snap(...), and affineUv is filled for flixel3d_texture_uv(...). A custom
          // vs_main should end with it too: return flixel3d_vertex_output(clip, world.xyz, normal, flixel3d_uv(in.uv));
          fn flixel3d_vertex_output(clip: vec4f, worldPosition: vec3f, normal: vec3f, uv: vec2f) -> Flixel3dVertexOutput {
            var out: Flixel3dVertexOutput;
            out.position = flixel3d_snap(clip);
            out.worldPosition = worldPosition;
            out.normal = normal;
            out.uv = uv;
            out.affineUv = vec3f(uv * out.position.w, out.position.w);
            out.tangent = vec4f(0.0);
            out.instanceTint = vec4f(1.0);
            return out;
          }

          // Snaps a clip position to the pixel grid of the scene's color target when the scene turns vertex snapping on, and
          // returns it unchanged otherwise. Early 3D consoles placed vertices on whole pixels, so models wobble and jitter as
          // they move. Points behind the camera are left alone.
          fn flixel3d_snap(clip: vec4f) -> vec4f {
            if ((flixelFrame.retroFlags & FLIXEL3D_RETRO_SNAP) == 0u || clip.w <= 0.0) {
              return clip;
            }
            let size = max(flixelFrame.resolution, vec2f(1.0));
            let pixel = floor((clip.xy / clip.w * 0.5 + 0.5) * size + 0.5);
            return vec4f((pixel / size * 2.0 - 1.0) * clip.w, clip.zw);
          }

          // Returns the texture coordinate to sample at a pixel: in.uv, or, when the scene turns affine mapping on, the
          // coordinate spread evenly across the screen without perspective correction, which makes textures swim and bend on
          // large polygons like on early 3D consoles. The affine coordinate is rebuilt from uv * w and w, both interpolated with
          // the usual perspective correction, which their division cancels out. This works on every device, even those that
          // cannot interpolate without perspective correction.
          fn flixel3d_texture_uv(in: Flixel3dVertexOutput) -> vec2f {
            if ((flixelFrame.retroFlags & FLIXEL3D_RETRO_AFFINE) != 0u && in.affineUv.z > 0.0) {
              return in.affineUv.xy / in.affineUv.z;
            }
            return in.uv;
          }

          // Moves a mesh texture coordinate to the part of the texture this draw shows, such as the current frame of a
          // sprite sheet (flipped or rotated when needed). Models use the whole texture, so it returns uv unchanged for them.
          // A custom vs_main should pass its texture coordinate through this function too.
          fn flixel3d_uv(uv: vec2f) -> vec2f {
            let p = vec3f(uv, 1.0);
            return vec2f(dot(flixelObject.uvU.xyz, p), dot(flixelObject.uvV.xyz, p));
          }

          // Returns the material's base color times its texture at uv and the draw's tint, as it appears on screen (sRGB).
          fn flixel3d_base_color(uv: vec2f) -> vec4f {
            return textureSample(flixelTexture, flixelSampler, uv) * flixelMaterial.baseColor * flixelObject.tint;
          }

          // Turns a color as it appears on screen (sRGB) into linear light.
          fn flixel3d_to_linear(color: vec3f) -> vec3f {
            return pow(max(color, vec3f(0.0)), vec3f(2.2));
          }

          // Turns linear light back into a color as it appears on screen (sRGB).
          fn flixel3d_to_srgb(color: vec3f) -> vec3f {
            return pow(max(color, vec3f(0.0)), vec3f(1.0 / 2.2));
          }

          // Returns how much of a light's strength is left after it traveled some distance: glTF's recommended falloff,
          // clamp(1 - (distance / range)^4, 0, 1) / distance^2. The inverse square weakens it with distance, and the window takes
          // it smoothly to 0 at the range; a range of 0 never cuts it off. FlixelLight.rangeFalloff(...) is the same math.
          fn flixel3d_range_falloff(distanceSquared: f32, range: f32) -> f32 {
            let d2 = max(distanceSquared, 0.0001);
            var window = 1.0;
            if (range > 0.0) {
              let ratio = d2 / (range * range);
              window = clamp(1.0 - ratio * ratio, 0.0, 1.0);
            }
            return window / d2;
          }

          // Returns how much of a spot light reaches a direction: from 0 outside the outer cone to 1 inside the inner cone, with
          // a squared curve in between, as glTF recommends. cosAngle is the cosine of the angle between the light's direction and
          // the direction from the light to the point. FlixelLight.coneFalloff(...) is the same math.
          fn flixel3d_cone_falloff(cosAngle: f32, cosInner: f32, cosOuter: f32) -> f32 {
            let scale = 1.0 / max(0.001, cosInner - cosOuter);
            let amount = clamp((cosAngle - cosOuter) * scale, 0.0, 1.0);
            return amount * amount;
          }

          // Returns, for one light and a point in the world, the normalized direction from the point toward the light in xyz,
          // and how much of the light reaches the point in w (1 for a directional light, the distance falloff for a point light,
          // and the distance and cone falloff for a spot light). The light's color and intensity are not included.
          fn flixel3d_light_at(light: Flixel3dLight, worldPosition: vec3f) -> vec4f {
            if (light.kind == FLIXEL3D_LIGHT_DIRECTIONAL) {
              return vec4f(-light.direction, 1.0);
            }
            let offset = light.position - worldPosition;
            let distanceSquared = max(dot(offset, offset), 0.0001);
            let toLight = offset * inverseSqrt(distanceSquared);
            var amount = flixel3d_range_falloff(distanceSquared, light.range);
            if (light.kind == FLIXEL3D_LIGHT_SPOT) {
              amount *= flixel3d_cone_falloff(dot(light.direction, -toLight), light.cone.x, light.cone.y);
            }
            return vec4f(toLight, amount);
          }

          // Returns the linear light that reaches a surface: the ambient light plus every light (Lambert), each faded by its
          // distance and cone (see flixel3d_light_at(...)), and the shadow-casting light by its shadow.
          fn flixel3d_light(normal: vec3f, worldPosition: vec3f) -> vec3f {
            let n = normalize(normal);
            var total = flixel3d_to_linear(flixelFrame.ambient.rgb);
            let shadow = flixel3d_shadow(worldPosition, n);
            let count = min(flixelFrame.lightCount, FLIXEL3D_MAX_LIGHTS);
            for (var i = 0u; i < count; i++) {
              let light = flixelFrame.lights[i];
              let at = flixel3d_light_at(light, worldPosition);
              let amount = max(dot(n, at.xyz), 0.0) * at.w * flixel3d_shadow_of(i, shadow);
              total += flixel3d_to_linear(light.color) * light.intensity * amount;
            }
            return total;
          }

          // Returns how much of the shadow-casting light (flixelFrame.lights[flixelFrame.shadowLight]) reaches a point, from 0
          // (fully in shadow) to 1 (fully lit). It is 1 when no light casts shadows, when the object does not receive them, and
          // outside the part of the world the shadow map covers. normal is the surface normal in world space; it does not have to
          // be normalized. Multiply only that light's direct light by it, never the ambient light.
          //
          // The point is first moved toward the light by the bias (flixelFrame.shadowBias, plus flixelFrame.shadowSlopeBias map
          // pixels times the tangent of the angle between the surface and the light), so a surface does not shadow itself. Then
          // the 3 by 3 map pixels around it are tested with a comparison sampler, each test already smoothed between 4 pixels by
          // the sampler, and added with the weights 1/4, 1/2 and 1/4 along each axis (FlixelShadow.PCF_WEIGHTS), which softens
          // the edges of the shadow.
          fn flixel3d_shadow(worldPosition: vec3f, normal: vec3f) -> f32 {
            let index = flixelFrame.shadowLight;
            if (index < 0 || flixelObject.receiveShadows == 0u) {
              return 1.0;
            }
            let light = flixelFrame.lights[u32(index)];
            let toLight = flixel3d_light_at(light, worldPosition).xyz;
            let cosAngle = clamp(dot(normalize(normal), toLight), 0.0, 1.0);
            let tanAngle = min(sqrt(1.0 - cosAngle * cosAngle) / max(cosAngle, 0.0001), 10.0);
            var texelSize = flixelFrame.shadowTexelSize;
            if (flixelFrame.shadowPerspective != 0u) {
              texelSize *= length(light.position - worldPosition);
            }
            let offset = flixelFrame.shadowBias + flixelFrame.shadowSlopeBias * texelSize * tanAngle;
            let p = flixelFrame.shadowMatrix * vec4f(worldPosition + toLight * offset, 1.0);
            if (p.w <= 0.0) {
              return 1.0;
            }
            let coord = p.xyz / p.w;
            let extent = flixelFrame.shadowExtent;
            if (coord.x < 0.0 || coord.y < 0.0 || coord.x > extent || coord.y > extent || coord.z > 1.0) {
              return 1.0;
            }
            // The tests stay inside this scene's part of the texture, even at its edge.
            let step = flixelFrame.shadowTexel;
            let low = vec2f(step * 0.5);
            let high = vec2f(extent - step * 0.5);
            let depth = max(coord.z, 0.0);
            var weights = array<f32, 3>(0.25, 0.5, 0.25);
            var lit = 0.0;
            for (var y = 0; y < 3; y++) {
              for (var x = 0; x < 3; x++) {
                let uv = clamp(coord.xy + vec2f(f32(x - 1), f32(y - 1)) * step, low, high);
                lit += weights[x] * weights[y] * textureSampleCompareLevel(flixelShadowMap, flixelShadowSampler, uv, depth);
              }
            }
            return lit;
          }

          // Returns shadow when i is the index of the shadow-casting light in flixelFrame.lights, and 1 for every other light.
          fn flixel3d_shadow_of(i: u32, shadow: f32) -> f32 {
            return select(1.0, shadow, i32(i) == flixelFrame.shadowLight);
          }

          // Splits an amount of light from 0 to 1 into flat bands, for a hand-drawn (toon) look. With 3 bands, amounts below
          // 1/3 give 0, amounts below 2/3 give 0.5 and the rest give 1. Fewer than 2 bands give 1 everywhere.
          fn flixel3d_toon_band(amount: f32, bands: f32) -> f32 {
            let count = floor(bands);
            if (count < 2.0) {
              return 1.0;
            }
            let band = min(floor(clamp(amount, 0.0, 1.0) * count), count - 1.0);
            return band / (count - 1.0);
          }

          // Returns the linear light that reaches a surface like flixel3d_light(...), with the amount of every light (its angle,
          // distance, cone and shadow together) split into flat bands by flixel3d_toon_band(...). The ambient light is not
          // split, so the dark side keeps its color.
          fn flixel3d_toon_light(normal: vec3f, worldPosition: vec3f, bands: f32) -> vec3f {
            let n = normalize(normal);
            var total = flixel3d_to_linear(flixelFrame.ambient.rgb);
            let shadow = flixel3d_shadow(worldPosition, n);
            let count = min(flixelFrame.lightCount, FLIXEL3D_MAX_LIGHTS);
            for (var i = 0u; i < count; i++) {
              let light = flixelFrame.lights[i];
              let at = flixel3d_light_at(light, worldPosition);
              let amount = flixel3d_toon_band(max(dot(n, at.xyz), 0.0) * at.w * flixel3d_shadow_of(i, shadow), bands);
              total += flixel3d_to_linear(light.color) * light.intensity * amount;
            }
            return total;
          }

          // The physically based helpers below follow glTF's metallic-roughness model: a Cook-Torrance specular term (the GGX
          // distribution, the height-correlated Smith visibility and Schlick's Fresnel) over a Lambert diffuse term, in linear
          // light. FlixelBrdf in Java holds the same math for its unit tests.

          const FLIXEL3D_PI: f32 = 3.14159265;

          // How the tiny mirror-like facets of a surface spread around the normal (GGX, also called Trowbridge-Reitz). alpha is
          // the roughness squared: small values give a tight, bright highlight and 1 gives a wide, dim one.
          fn flixel3d_brdf_distribution(nDotH: f32, alpha: f32) -> f32 {
            let a2 = alpha * alpha;
            let d = nDotH * nDotH * (a2 - 1.0) + 1.0;
            return a2 / (FLIXEL3D_PI * d * d);
          }

          // How much of the light the facets hide from each other on its way in and out (the height-correlated Smith-GGX
          // visibility term, which already includes the 1 / (4 * nDotL * nDotV) of the specular formula).
          fn flixel3d_brdf_visibility(nDotV: f32, nDotL: f32, alpha: f32) -> f32 {
            let a2 = alpha * alpha;
            let v = nDotL * sqrt(nDotV * nDotV * (1.0 - a2) + a2);
            let l = nDotV * sqrt(nDotL * nDotL * (1.0 - a2) + a2);
            return 0.5 / max(v + l, 0.00001);
          }

          // How much light a surface reflects at an angle (Schlick's Fresnel): f0 when seen head-on, rising to white at grazing
          // angles, which is why a lake mirrors the sky near the horizon.
          fn flixel3d_brdf_fresnel(f0: vec3f, vDotH: f32) -> vec3f {
            let f = pow(1.0 - clamp(vDotH, 0.0, 1.0), 5.0);
            return f0 + (vec3f(1.0) - f0) * f;
          }

          // An approximation of how much of the light that comes from every direction a surface reflects (Karis's fit of the
          // split-sum lookup table), so metals still show some ambient light without an environment map.
          fn flixel3d_brdf_ambient(f0: vec3f, roughness: f32, nDotV: f32) -> vec3f {
            let r = roughness * vec4f(-1.0, -0.0275, -0.572, 0.022) + vec4f(1.0, 0.0425, 1.04, -0.04);
            let a = min(r.x * r.x, exp2(-9.28 * nDotV)) * r.x + r.y;
            let ab = vec2f(-1.04, 1.04) * a + r.zw;
            return f0 * ab.x + ab.y;
          }

          // Returns the normal of a physically based surface at a pixel: the interpolated normal, bent by the material's normal
          // map when it has one (flixelMaterial.normalScale is not 0), and turned around on back faces. The tangent comes from
          // the mesh (in.tangent) when it has tangents; otherwise it is worked out from how the position and texture coordinate
          // change between neighboring pixels, which needs no stored data but is less exact. Call it from fs_main itself, not
          // from inside an if, because it uses screen-space derivatives.
          fn flixel3d_surface_normal(in: Flixel3dVertexOutput, uv: vec2f, frontFacing: bool) -> vec3f {
            var n = normalize(in.normal);
            let dpx = dpdx(in.worldPosition);
            let dpy = dpdy(in.worldPosition);
            let duvx = dpdx(uv);
            let duvy = dpdy(uv);
            let sampled = textureSample(flixelNormalTexture, flixelSampler, uv).xyz * 2.0 - 1.0;
            if (flixelMaterial.normalScale != 0.0) {
              var t = in.tangent.xyz;
              var w = select(1.0, -1.0, in.tangent.w < 0.0);
              if (in.tangent.w == 0.0) {
                let det = duvx.x * duvy.y - duvy.x * duvx.y;
                t = (duvy.y * dpx - duvx.y * dpy) * select(1.0, -1.0, det < 0.0);
                w = 1.0;
              }
              t = t - n * dot(n, t);
              let length2 = dot(t, t);
              if (length2 > 1e-12) {
                t = t * inverseSqrt(length2);
                let b = cross(n, t) * w;
                let local = vec3f(sampled.xy * flixelMaterial.normalScale, sampled.z);
                n = normalize(t * local.x + b * local.y + n * local.z);
              }
            }
            return select(-n, n, frontFacing);
          }

          // Returns the linear light a physically based surface sends toward the camera: every light through the Cook-Torrance
          // specular and Lambert diffuse terms (the shadow-casting light darkened by its shadow), plus the scene's ambient light
          // occlusion). albedo is the linear base color, and normal must be normalized. A light of intensity 1 shining straight
          // onto a white, fully rough, non-metallic surface gives the same brightness as flixel3d_light(...), because the light
          // is multiplied by pi to cancel the 1 / pi of the diffuse term.
          fn flixel3d_pbr_light(albedo: vec3f, metallic: f32, roughness: f32, normal: vec3f, worldPosition: vec3f,
              occlusion: f32) -> vec3f {
            let v = normalize(flixelFrame.cameraPosition - worldPosition);
            let nDotV = max(dot(normal, v), 0.0001);
            let perceptual = clamp(roughness, 0.045, 1.0);
            let alpha = perceptual * perceptual;
            let metal = clamp(metallic, 0.0, 1.0);
            let f0 = mix(vec3f(0.04), albedo, metal);
            let diffuseColor = albedo * (1.0 - metal);
            var total = vec3f(0.0);
            let shadow = flixel3d_shadow(worldPosition, normal);
            let count = min(flixelFrame.lightCount, FLIXEL3D_MAX_LIGHTS);
            for (var i = 0u; i < count; i++) {
              let light = flixelFrame.lights[i];
              let at = flixel3d_light_at(light, worldPosition);
              let nDotL = dot(normal, at.xyz);
              if (nDotL <= 0.0 || at.w <= 0.0) {
                continue;
              }
              let h = normalize(at.xyz + v);
              let nDotH = max(dot(normal, h), 0.0);
              let f = flixel3d_brdf_fresnel(f0, dot(v, h));
              let specular = f * flixel3d_brdf_distribution(nDotH, alpha) * flixel3d_brdf_visibility(nDotV, nDotL, alpha);
              let diffuse = (vec3f(1.0) - f) * diffuseColor / FLIXEL3D_PI;
              let radiance = flixel3d_to_linear(light.color) * light.intensity * at.w * flixel3d_shadow_of(i, shadow)
                  * FLIXEL3D_PI;
              total += (diffuse + specular) * radiance * nDotL;
            }
            let ambient = flixel3d_to_linear(flixelFrame.ambient.rgb);
            return total + ambient * (diffuseColor + flixel3d_brdf_ambient(f0, perceptual, nDotV)) * occlusion;
          }

          // Returns 1 where a surface turns away from the camera enough to get rim light, and 0 elsewhere. The edge is hard,
          // for a toon look: with a width of 0.3, the surface is lit where its normal points more than about 73 degrees away
          // from the camera (the cosine of that angle is 1 - 0.3). A width of 0 or less gives no rim light.
          fn flixel3d_rim(normal: vec3f, worldPosition: vec3f, width: f32) -> f32 {
            if (width <= 0.0) {
              return 0.0;
            }
            let toCamera = normalize(flixelFrame.cameraPosition - worldPosition);
            let facing = 1.0 - max(dot(normalize(normal), toCamera), 0.0);
            return step(1.0 - width, facing);
          }

          // Returns the threshold of the 4x4 ordered (Bayer) dithering pattern at a pixel, from 1/32 to 31/32. Neighboring
          // pixels get thresholds far apart, so a color between two steps turns into a fine, even pattern of both.
          fn flixel3d_dither_threshold(fragCoord: vec4f) -> f32 {
            var pattern = array<f32, 16>(0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);
            let x = u32(fragCoord.x) % 4u;
            let y = u32(fragCoord.y) % 4u;
            return (pattern[y * 4u + x] + 0.5) / 16.0;
          }

          // Lowers a color (as it appears on screen) to the scene's color depth, with ordered dithering when the scene turns it
          // on, like the 15-bit colors of early 3D consoles. fragCoord is the @builtin(position) of the fragment. Each channel
          // keeps flixelFrame.colorLevels steps: without dithering it is rounded to the nearest step, and with dithering it
          // moves up a step where its remainder passes the pixel's threshold. The alpha is kept, and the color is returned as
          // it is when the scene changes neither. The renderer calls it on what every fs_main returns.
          fn flixel3d_dither(color: vec4f, fragCoord: vec4f) -> vec4f {
            let levels = flixelFrame.colorLevels;
            let dither = (flixelFrame.retroFlags & FLIXEL3D_RETRO_DITHER) != 0u;
            if ((!dither && levels >= 255.0) || levels < 1.0) {
              return color;
            }
            var threshold = 0.5;
            if (dither) {
              threshold = flixel3d_dither_threshold(fragCoord);
            }
            let steps = floor(clamp(color.rgb, vec3f(0.0), vec3f(1.0)) * levels + threshold);
            return vec4f(min(steps / levels, vec3f(1.0)), color.a);
          }

          // Returns how much fog covers a point, from 0 (none) to 1 (only fog), from its distance to the camera.
          fn flixel3d_fog_amount(worldPosition: vec3f) -> f32 {
            let distance = length(worldPosition - flixelFrame.cameraPosition);
            if (flixelFrame.fogMode == FLIXEL3D_FOG_LINEAR) {
              let range = max(flixelFrame.fogEnd - flixelFrame.fogStart, 0.0001);
              return clamp((distance - flixelFrame.fogStart) / range, 0.0, 1.0);
            }
            if (flixelFrame.fogMode == FLIXEL3D_FOG_EXPONENTIAL) {
              return clamp(1.0 - exp(-flixelFrame.fogDensity * distance), 0.0, 1.0);
            }
            return 0.0;
          }

          // Mixes a color (as it appears on screen) with the scene's fog color, by how much fog covers worldPosition. The
          // alpha is kept. Call it last in fs_main: return flixel3d_apply_fog(color, in.worldPosition);
          fn flixel3d_apply_fog(color: vec4f, worldPosition: vec3f) -> vec4f {
            return vec4f(mix(color.rgb, flixelFrame.fogColor.rgb, flixel3d_fog_amount(worldPosition)), color.a);
          }
          """;

  /** The name of the fragment entry point every 3D shader file must define. */
  public static final String FRAGMENT_ENTRY = "fs_main";

  /** The name a 3D shader file gives its optional custom vertex entry point. */
  public static final String VERTEX_ENTRY = "vs_main";

  /** The vertex entry point the preamble provides, used when a shader file defines no {@code vs_main}. */
  public static final String DEFAULT_VERTEX_ENTRY = "flixel3d_vs";

  /**
   * The vertex entry point the preamble provides for meshes that carry tangents ({@link FlixelMesh#hasTangents()}),
   * used when a shader file defines no {@code vs_main}. It also hands the world-space tangent to the fragment stage.
   */
  public static final String TANGENT_VERTEX_ENTRY = "flixel3d_vs_tangent";

  /**
   * The name a 3D shader file gives its optional vertex entry point for skinned meshes ({@link FlixelMesh#isSkinned()}).
   * It takes a {@code Flixel3dSkinnedVertexInput} and usually bends the vertex with {@code flixel3d_skin_matrix(...)}.
   */
  public static final String SKINNED_VERTEX_ENTRY = "vs_skinned";

  /**
   * The vertex entry point the preamble provides for skinned meshes, used when a shader file defines neither
   * {@code vs_main} nor {@code vs_skinned}. It bends every vertex with its joints before placing it.
   */
  public static final String DEFAULT_SKINNED_VERTEX_ENTRY = "flixel3d_vs_skinned";

  /**
   * The vertex entry point the preamble provides for skinned meshes that also carry tangents, like
   * {@value #DEFAULT_SKINNED_VERTEX_ENTRY} and {@value #TANGENT_VERTEX_ENTRY} together.
   */
  public static final String SKINNED_TANGENT_VERTEX_ENTRY = "flixel3d_vs_skinned_tangent";

  /**
   * The name a 3D shader file gives its optional vertex entry point for instanced draws ({@code FlixelInstancedModel}).
   * It takes a {@code Flixel3dVertexInput} and a {@code Flixel3dInstance}, and usually places the vertex with
   * {@code flixel3d_instance_matrix(inst)} inside {@code flixelObject.model}.
   */
  public static final String INSTANCED_VERTEX_ENTRY = "vs_instanced";

  /**
   * The vertex entry point the preamble provides for instanced draws, used when a shader file defines neither
   * {@code vs_main} nor {@code vs_instanced}.
   */
  public static final String DEFAULT_INSTANCED_VERTEX_ENTRY = "flixel3d_vs_instanced";

  /**
   * The vertex entry point the preamble provides for instanced draws of meshes that carry tangents, like
   * {@value #DEFAULT_INSTANCED_VERTEX_ENTRY} and {@value #TANGENT_VERTEX_ENTRY} together.
   */
  public static final String INSTANCED_TANGENT_VERTEX_ENTRY = "flixel3d_vs_instanced_tangent";

  /**
   * The name a 3D shader file gives its optional vertex entry point for sprite batches ({@code FlixelSpriteBatch3d}).
   * It takes a {@code Flixel3dVertexInput} and a {@code Flixel3dSpriteInstance}, and usually places the corner with
   * {@code flixel3d_sprite_corner(in.position.xy, sprite)}.
   */
  public static final String SPRITE_BATCH_VERTEX_ENTRY = "vs_sprite_batch";

  /**
   * The vertex entry point the preamble provides for sprite batches, used when a shader file defines neither
   * {@code vs_main} nor {@code vs_sprite_batch}.
   */
  public static final String DEFAULT_SPRITE_BATCH_VERTEX_ENTRY = "flixel3d_vs_sprite_batch";

  /** The bind group the renderer owns (frame, object, material, textures and sampler). */
  public static final int FRAMEWORK_GROUP = 0;

  /** The bind group a shader's own uniform struct lives in. */
  public static final int SHADER_GROUP = 1;

  /** The binding index of the shader's uniform struct inside {@link #SHADER_GROUP}. */
  public static final int SHADER_BINDING = 0;

  /** The fragment entry point {@link #assemble(String)} adds, which applies the material's alpha mode. */
  public static final String ALPHA_FRAGMENT_ENTRY = "flixel3d_fs";

  /**
   * The pipeline-overridable constant that tells {@value #ALPHA_FRAGMENT_ENTRY} the alpha mode: 0 for opaque, 1 for
   * mask and 2 for blend, the ordinals of {@link FlixelMaterial.AlphaMode}.
   */
  public static final String ALPHA_MODE_CONSTANT = "flixel3d_alpha_mode";

  /** The byte size of the {@code Flixel3dFrame} uniform at binding 0 of group 0. */
  public static final int FRAME_SIZE = 880;

  /** The byte size of the {@code Flixel3dObject} uniform at binding 1 of group 0. */
  public static final int OBJECT_SIZE = 192;

  /** The byte size of the {@code Flixel3dMaterial} uniform at binding 2 of group 0. */
  public static final int MATERIAL_SIZE = 80;

  /** The byte size of one {@code Flixel3dLight} inside the frame uniform. */
  public static final int LIGHT_SIZE = 64;

  /** The byte offset of the fog color inside the frame uniform; the fog mode, start, end and density follow it. */
  public static final int FOG_OFFSET = 736;

  /** The byte offset of the size of the scene's color target inside the frame uniform. */
  public static final int RESOLUTION_OFFSET = 768;

  /** The byte offset of the retro effect bits ({@code retroFlags}) inside the frame uniform. */
  public static final int RETRO_FLAGS_OFFSET = 776;

  /** The {@code retroFlags} bit that snaps vertices to the pixel grid, {@code FLIXEL3D_RETRO_SNAP} in the preamble. */
  public static final int RETRO_SNAP = 1;

  /**
   * The {@code retroFlags} bit that maps textures without perspective correction, {@code FLIXEL3D_RETRO_AFFINE} in
   * the preamble.
   */
  public static final int RETRO_AFFINE = 2;

  /**
   * The {@code retroFlags} bit that dithers colors with a 4x4 ordered pattern, {@code FLIXEL3D_RETRO_DITHER} in the
   * preamble.
   */
  public static final int RETRO_DITHER = 4;

  /** The byte offset of the number of color steps per channel ({@code colorLevels}) inside the frame uniform. */
  public static final int COLOR_LEVELS_OFFSET = 780;

  /**
   * The byte offset of the shadow matrix ({@code shadowMatrix}) inside the frame uniform; the index of the
   * shadow-casting light, the perspective flag, the size of one pixel of the shadow texture, the part of it the map
   * fills, the width of one map pixel in the world and the two biases follow it.
   */
  public static final int SHADOW_OFFSET = 784;

  /** The binding of the base color texture in {@link #FRAMEWORK_GROUP}; the other textures follow the sampler. */
  public static final int TEXTURE_BINDING = 3;

  /** The binding of the sampler in {@link #FRAMEWORK_GROUP}, shared by every texture of a material. */
  public static final int SAMPLER_BINDING = 4;

  /**
   * The binding of the metallic-roughness texture in {@link #FRAMEWORK_GROUP}; the normal map, occlusion and emissive
   * textures follow it, in the order of {@link FlixelMaterial.TextureSlot}.
   */
  public static final int EXTRA_TEXTURE_BINDING = 5;

  /** The binding of the shadow map ({@code texture_depth_2d}) in {@link #FRAMEWORK_GROUP}. */
  public static final int SHADOW_MAP_BINDING = 9;

  /** The binding of the comparison sampler that reads the shadow map in {@link #FRAMEWORK_GROUP}. */
  public static final int SHADOW_SAMPLER_BINDING = 10;

  /**
   * The binding of the joint matrices of a skinned draw ({@code flixelJoints}) in {@link #FRAMEWORK_GROUP}. It is a
   * window of the renderer's uniform ring, bound with a dynamic offset like the frame and object uniforms, and only the
   * vertex stage sees it.
   */
  public static final int JOINTS_BINDING = 11;

  /**
   * The number of bindings in {@link #FRAMEWORK_GROUP}: three uniforms, five textures, a sampler, the shadow map, its
   * comparison sampler and the joint matrices.
   */
  public static final int FRAMEWORK_BINDINGS = 12;

  /**
   * The most joints one skin may have, the {@code FLIXEL3D_MAX_JOINTS} constant of the preamble. A skinned node whose
   * skin has more is drawn without bending.
   */
  public static final int MAX_JOINTS = 256;

  /**
   * The byte size of the {@code Flixel3dJoints} uniform at {@link #JOINTS_BINDING}: {@value #MAX_JOINTS} matrices of 64
   * bytes. 16 KB is the largest uniform binding WebGPU promises on every device, compatibility mode included.
   */
  public static final int JOINTS_SIZE = MAX_JOINTS * 64;

  /** The byte offset of the outline size inside the object uniform. */
  public static final int OUTLINE_OFFSET = 160;

  /** The byte offset of the flag that says whether shadows fall on the object, inside the object uniform. */
  public static final int RECEIVE_SHADOWS_OFFSET = 176;

  /** The byte offset of the first light inside the frame uniform. */
  public static final int LIGHTS_OFFSET = 224;

  /** The most lights a scene sends to its shaders, the {@code FLIXEL3D_MAX_LIGHTS} constant of the preamble. */
  public static final int MAX_LIGHTS = 8;

  /** The byte size of one mesh vertex: a {@code vec3f} position, a {@code vec3f} normal and a {@code vec2f} uv. */
  public static final int VERTEX_STRIDE = 32;

  /** The byte size of one tangent in the second vertex buffer of meshes that carry tangents: a {@code vec4f}. */
  public static final int TANGENT_STRIDE = 16;

  /** The shader location of the tangent, in {@code Flixel3dTangentVertexInput}. */
  public static final int TANGENT_LOCATION = 3;

  /** The byte size of the four joints of one vertex of a skinned mesh, in their own vertex buffer: a {@code uint16x4}. */
  public static final int JOINTS_STRIDE = 8;

  /** The byte size of the four weights of one vertex of a skinned mesh, in their own vertex buffer: a {@code vec4f}. */
  public static final int WEIGHTS_STRIDE = 16;

  /** The shader location of the joints, in {@code Flixel3dSkinnedVertexInput}. */
  public static final int JOINTS_LOCATION = 4;

  /** The shader location of the weights, in {@code Flixel3dSkinnedVertexInput}. */
  public static final int WEIGHTS_LOCATION = 5;

  /**
   * The shader location of the first per-instance attribute, the first matrix row of {@code Flixel3dInstance} or the
   * anchor of {@code Flixel3dSpriteInstance}. The others follow it, one location each.
   */
  public static final int INSTANCE_LOCATION = 6;

  /**
   * The byte size of one instance of an instanced draw: three matrix rows and a tint, four {@code vec4f}s
   * ({@code Flixel3dInstance}).
   */
  public static final int INSTANCE_STRIDE = 64;

  /**
   * The byte size of one sprite of a sprite batch: a {@code vec3f} anchor, a {@code vec4f} rectangle, two
   * {@code vec3f} texture coordinate rows and a {@code vec4f} tint ({@code Flixel3dSpriteInstance}).
   */
  public static final int SPRITE_INSTANCE_STRIDE = 68;

  /** The name of the parameter {@value #ALPHA_FRAGMENT_ENTRY} adds when {@code fs_main} has no fragment position. */
  static final String FRAG_COORD = "flixel3d_frag_coord";

  private FlixelWgsl3d() {}

  /**
   * Returns the full shader module text for a 3D shader file: the preamble, a line break, and the file, with the
   * alpha-mode fragment entry point added after it when the file allows it (see the class description).
   *
   * <p>The preamble and the file are what the shader plugin compiles at build time, and the rewrite keeps every
   * line of the file in place, so line {@code n} of the file is always line {@code n} plus the preamble's line count
   * in the module, and error messages can be mapped back to the file.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return The source to compile as one WGSL module.
   */
  @NotNull
  public static String assemble(@NotNull String userSource) {
    String wrapped = wrapFragment(userSource);
    return PREAMBLE + '\n' + (wrapped != null ? wrapped : userSource);
  }

  /**
   * Returns the name of the fragment entry point to use for a 3D shader file.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return {@value #ALPHA_FRAGMENT_ENTRY} when {@link #assemble(String)} adds it, which is the case for any
   *     {@value #FRAGMENT_ENTRY} returning a plain {@code vec4f}; otherwise {@value #FRAGMENT_ENTRY}.
   */
  @NotNull
  public static String fragmentEntryOf(@NotNull String userSource) {
    return wrapFragment(userSource) != null ? ALPHA_FRAGMENT_ENTRY : FRAGMENT_ENTRY;
  }

  /**
   * Rewrites a shader file so {@value #FRAGMENT_ENTRY} becomes a plain function called by the alpha-mode entry
   * point.
   *
   * @param source The text of the {@code .wgsl} file.
   * @return The rewritten text, or {@code null} when the file has no {@code @fragment fn fs_main(...) -> vec4f}.
   */
  @Nullable
  static String wrapFragment(@NotNull String source) {
    Tokens t = new Tokens(source);
    int fn = -1;
    for (int i = 0; i + 1 < t.size; i++) {
      if (t.is(i, "fn") && t.is(i + 1, FRAGMENT_ENTRY)) {
        fn = i;
        break;
      }
    }
    // Only the usual form, a lone @fragment right before fn, is rewritten.
    if (fn < 2 || !t.is(fn - 2, "@") || !t.is(fn - 1, "fragment") || !t.is(fn + 2, "(")) {
      return null;
    }
    char[] out = source.toCharArray();
    blank(out, t.start(fn - 2), t.end(fn - 1));

    // Attributes are only allowed on entry points, so they are blanked here and kept, as written, on the generated
    // entry point, which passes every parameter on by name.
    int open = fn + 2;
    int close = -1;
    int depth = 0;
    StringBuilder names = new StringBuilder();
    // How the entry point reads the fragment position for dithering: a @builtin(position) parameter, or the position
    // member of a struct parameter.
    String fragName = null;
    String fragMember = null;
    boolean positionNext = false;
    for (int i = open; i < t.size; i++) {
      if (t.is(i, "(")) {
        depth++;
      } else if (t.is(i, ")")) {
        depth--;
        if (depth == 0) {
          close = i;
          break;
        }
      } else if (depth == 1 && t.is(i, "@")) {
        positionNext |= isPositionBuiltin(t, i);
        int end = attributeEnd(t, i);
        blank(out, t.start(i), t.end(end));
        i = end;
      } else if (depth == 1 && t.is(i + 1, ":") && isIdentifier(t.get(i))) {
        String name = t.get(i);
        if (names.length() > 0) {
          names.append(", ");
        }
        names.append(name);
        if (fragName == null) {
          fragMember = positionNext ? "" : positionMember(t, i + 2 < t.size ? t.get(i + 2) : "");
          fragName = fragMember != null ? name : null;
        }
        positionNext = false;
      }
    }
    if (close < 0 || !t.is(close + 1, "-") || !t.is(close + 2, ">")) {
      return null;
    }
    int j = close + 3;
    while (t.is(j, "@")) {
      int end = attributeEnd(t, j);
      blank(out, t.start(j), t.end(end));
      j = end + 1;
    }
    StringBuilder type = new StringBuilder();
    while (j < t.size && !t.is(j, "{")) {
      type.append(t.get(j));
      j++;
    }
    String returned = type.toString();
    if (!returned.equals("vec4f") && !returned.equals("vec4<f32>")) {
      return null;
    }
    String params = source.substring(t.end(open), t.start(close));
    String fragCoord = fragName == null ? null : fragMember.isEmpty() ? fragName : fragName + "." + fragMember;
    if (fragCoord == null) {
      // fs_main never sees the fragment position, so the entry point asks for it on its own.
      String kept = params.strip();
      if (kept.endsWith(",")) {
        kept = kept.substring(0, kept.length() - 1);
      }
      params = (kept.isEmpty() ? "" : kept + ", ") + "@builtin(position) " + FRAG_COORD + ": vec4f";
      fragCoord = FRAG_COORD;
    }
    return new StringBuilder(out.length + 600).append(out)
        .append("\n\n// Added by FlixelGDX 3D: applies the material's alpha mode to what ").append(FRAGMENT_ENTRY)
        .append(" returns.\n")
        .append("override ").append(ALPHA_MODE_CONSTANT).append(": u32 = 0u;\n\n")
        .append("@fragment\n")
        .append("fn ").append(ALPHA_FRAGMENT_ENTRY).append('(').append(params).append(") -> @location(0) vec4f {\n")
        .append("  let color = flixel3d_dither(").append(FRAGMENT_ENTRY).append('(').append(names).append("), ")
        .append(fragCoord).append(");\n")
        .append("  if (").append(ALPHA_MODE_CONSTANT).append(" == 2u) {\n")
        .append("    return vec4f(color.rgb * color.a, color.a);\n")
        .append("  }\n")
        .append("  if (").append(ALPHA_MODE_CONSTANT).append(" == 1u && color.a < flixelMaterial.alphaCutoff) {\n")
        .append("    discard;\n")
        .append("  }\n")
        .append("  return vec4f(color.rgb, 1.0);\n")
        .append("}\n")
        .toString();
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
   * Returns the vertex entry point the GPU runs for a 3D shader file when it draws a skinned mesh without tangents.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return {@value #SKINNED_VERTEX_ENTRY} when the file defines it, else {@value #VERTEX_ENTRY} when the file defines
   *     that (which draws the mesh unbent), else {@value #DEFAULT_SKINNED_VERTEX_ENTRY}.
   */
  @NotNull
  public static String skinnedVertexEntryOf(@NotNull String userSource) {
    if (FlixelWgsl.definesFunction(userSource, SKINNED_VERTEX_ENTRY)) {
      return SKINNED_VERTEX_ENTRY;
    }
    return FlixelWgsl.definesFunction(userSource, VERTEX_ENTRY) ? VERTEX_ENTRY : DEFAULT_SKINNED_VERTEX_ENTRY;
  }

  /**
   * Returns the vertex entry point the GPU runs for a 3D shader file when it draws an instanced mesh without tangents.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return {@value #INSTANCED_VERTEX_ENTRY} when the file defines it, else {@value #VERTEX_ENTRY} when the file
   *     defines that (which draws every copy at the same place), else {@value #DEFAULT_INSTANCED_VERTEX_ENTRY}.
   */
  @NotNull
  public static String instancedVertexEntryOf(@NotNull String userSource) {
    if (FlixelWgsl.definesFunction(userSource, INSTANCED_VERTEX_ENTRY)) {
      return INSTANCED_VERTEX_ENTRY;
    }
    return FlixelWgsl.definesFunction(userSource, VERTEX_ENTRY) ? VERTEX_ENTRY : DEFAULT_INSTANCED_VERTEX_ENTRY;
  }

  /**
   * Returns the vertex entry point the GPU runs for a 3D shader file when it draws a sprite batch.
   *
   * @param userSource The text of the {@code .wgsl} file.
   * @return {@value #SPRITE_BATCH_VERTEX_ENTRY} when the file defines it, else {@value #VERTEX_ENTRY} when the file
   *     defines that (which draws every sprite at the same place), else {@value #DEFAULT_SPRITE_BATCH_VERTEX_ENTRY}.
   */
  @NotNull
  public static String spriteBatchVertexEntryOf(@NotNull String userSource) {
    if (FlixelWgsl.definesFunction(userSource, SPRITE_BATCH_VERTEX_ENTRY)) {
      return SPRITE_BATCH_VERTEX_ENTRY;
    }
    return FlixelWgsl.definesFunction(userSource, VERTEX_ENTRY) ? VERTEX_ENTRY : DEFAULT_SPRITE_BATCH_VERTEX_ENTRY;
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

  // Returns whether the attribute that starts at the "@" token at index at is @builtin(position).
  private static boolean isPositionBuiltin(Tokens t, int at) {
    return t.is(at + 1, "builtin") && t.is(at + 2, "(") && t.is(at + 3, "position");
  }

  /**
   * Returns the member of a struct type that holds the fragment position, or {@code null} when the type is not a
   * struct of the file or the preamble with a {@code @builtin(position)} member.
   */
  @Nullable
  private static String positionMember(Tokens t, String type) {
    if (type.equals("Flixel3dVertexOutput")) {
      return "position";
    }
    for (int i = 0; i + 2 < t.size; i++) {
      if (!t.is(i, "struct") || !t.is(i + 1, type) || !t.is(i + 2, "{")) {
        continue;
      }
      boolean position = false;
      for (int j = i + 3; j < t.size && !t.is(j, "}"); j++) {
        if (t.is(j, "@")) {
          position |= isPositionBuiltin(t, j);
          j = attributeEnd(t, j);
        } else if (t.is(j + 1, ":") && isIdentifier(t.get(j))) {
          if (position) {
            return t.get(j);
          }
        }
      }
      return null;
    }
    return null;
  }

  // Returns the index of the last token of the attribute that starts at the "@" token at index at.
  private static int attributeEnd(Tokens t, int at) {
    if (!t.is(at + 2, "(")) {
      return at + 1;
    }
    int depth = 0;
    for (int i = at + 2; i < t.size; i++) {
      if (t.is(i, "(")) {
        depth++;
      } else if (t.is(i, ")") && --depth == 0) {
        return i;
      }
    }
    return t.size - 1;
  }

  // Replaces a range with spaces, keeping line breaks so every later line keeps its number.
  private static void blank(char[] text, int from, int to) {
    for (int i = from; i < to; i++) {
      if (text[i] != '\n' && text[i] != '\r') {
        text[i] = ' ';
      }
    }
  }

  private static boolean isIdentifier(String token) {
    char c = token.isEmpty() ? '0' : token.charAt(0);
    return c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }

  /**
   * The tokens of a WGSL text: identifiers, numbers and single punctuation characters, with comments and white
   * space skipped. Only used once per shader, when it is created.
   */
  private static final class Tokens {

    private final String source;
    private int[] starts = new int[256];
    private int[] ends = new int[256];
    private int size;

    private Tokens(String source) {
      this.source = source;
      int n = source.length();
      int i = 0;
      while (i < n) {
        char c = source.charAt(i);
        if (Character.isWhitespace(c)) {
          i++;
        } else if (c == '/' && i + 1 < n && source.charAt(i + 1) == '/') {
          while (i < n && source.charAt(i) != '\n') {
            i++;
          }
        } else if (c == '/' && i + 1 < n && source.charAt(i + 1) == '*') {
          // Block comments nest in WGSL.
          int depth = 0;
          while (i < n) {
            if (source.startsWith("/*", i)) {
              depth++;
              i += 2;
            } else if (source.startsWith("*/", i)) {
              depth--;
              i += 2;
              if (depth == 0) {
                break;
              }
            } else {
              i++;
            }
          }
        } else if (Character.isLetterOrDigit(c) || c == '_') {
          int start = i;
          while (i < n && (Character.isLetterOrDigit(source.charAt(i)) || source.charAt(i) == '_'
              || source.charAt(i) == '.' && Character.isDigit(source.charAt(start)))) {
            i++;
          }
          add(start, i);
        } else {
          add(i, i + 1);
          i++;
        }
      }
    }

    private void add(int start, int end) {
      if (size == starts.length) {
        starts = Arrays.copyOf(starts, size * 2);
        ends = Arrays.copyOf(ends, size * 2);
      }
      starts[size] = start;
      ends[size] = end;
      size++;
    }

    private boolean is(int index, String text) {
      return index >= 0 && index < size && ends[index] - starts[index] == text.length()
          && source.startsWith(text, starts[index]);
    }

    private String get(int index) {
      return source.substring(starts[index], ends[index]);
    }

    private int start(int index) {
      return starts[index];
    }

    private int end(int index) {
      return ends[index];
    }
  }
}
