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

import org.flixelgdx.file.FlixelFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Shader sources and an in-memory file for the 3D tests. */
final class TestShaders {

  static final String TINT = """
      struct Params {
        amount: f32,
        tint: vec4f,
      }
      @group(1) @binding(0) var<uniform> params: Params;

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        let base = flixel3d_base_color(in.uv);
        return vec4f(mix(base.rgb, params.tint.rgb, params.amount), base.a);
      }
      """;

  static final String WAVE = """
      @vertex
      fn vs_main(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
        var out: Flixel3dVertexOutput;
        let world = flixelObject.model * vec4f(in.position + vec3f(0.0, sin(in.position.x), 0.0), 1.0);
        out.position = flixelFrame.viewProjection * world;
        out.worldPosition = world.xyz;
        out.normal = flixelObject.normal * in.normal;
        out.uv = in.uv;
        return out;
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        return vec4f(flixel3d_to_srgb(flixel3d_light(in.normal, in.worldPosition)), 1.0);
      }
      """;

  static final String STRUCT_OUTPUT = """
      struct Out {
        @location(0) color: vec4f,
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> Out {
        var out: Out;
        out.color = flixel3d_base_color(in.uv);
        return out;
      }
      """;

  static final String FOGGY = """
      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        let base = flixel3d_base_color(in.uv);
        let thick = flixel3d_fog_amount(in.worldPosition);
        return flixel3d_apply_fog(vec4f(base.rgb * (1.0 - thick * 0.5), base.a), in.worldPosition);
      }
      """;

  static final String RETRO = """
      @vertex
      fn vs_main(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
        let world = flixelObject.model * vec4f(in.position * 1.1, 1.0);
        let clip = flixel3d_snap(flixelFrame.viewProjection * world);
        return flixel3d_vertex_output(clip, world.xyz, flixelObject.normal * in.normal, flixel3d_uv(in.uv));
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        let base = flixel3d_base_color(flixel3d_texture_uv(in));
        return flixel3d_apply_fog(base, in.worldPosition);
      }
      """;

  static final String UV_ONLY = """
      @fragment
      fn fs_main(@location(2) uv: vec2f) -> @location(0) vec4f {
        return vec4f(uv, 0.5, 1.0);
      }
      """;

  static final String DITHERED_STRUCT = """
      struct Out {
        @location(0) color: vec4f,
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> Out {
        var out: Out;
        out.color = flixel3d_dither(flixel3d_base_color(flixel3d_texture_uv(in)), in.position);
        return out;
      }
      """;

  static final String SKINNED = """
      @vertex
      fn vs_main(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
        let world = flixelObject.model * vec4f(in.position, 1.0);
        return flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, in.normal, flixel3d_uv(in.uv));
      }

      @vertex
      fn vs_skinned(in: Flixel3dSkinnedVertexInput) -> Flixel3dVertexOutput {
        let skin = flixel3d_skin_matrix(in.joints, in.weights);
        let world = flixelObject.model * (skin * vec4f(in.position, 1.0));
        let normal = (skin * vec4f(in.normal, 0.0)).xyz;
        return flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        return flixel3d_base_color(flixel3d_texture_uv(in));
      }
      """;

  static final String INSTANCED = """
      @vertex
      fn vs_main(in: Flixel3dVertexInput) -> Flixel3dVertexOutput {
        let world = flixelObject.model * vec4f(in.position, 1.0);
        return flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, in.normal, flixel3d_uv(in.uv));
      }

      @vertex
      fn vs_instanced(in: Flixel3dVertexInput, inst: Flixel3dInstance) -> Flixel3dVertexOutput {
        let world = flixelObject.model * (flixel3d_instance_matrix(inst) * vec4f(in.position * 0.5, 1.0));
        var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, in.normal, flixel3d_uv(in.uv));
        out.instanceTint = inst.tint;
        return out;
      }

      @vertex
      fn vs_sprite_batch(in: Flixel3dVertexInput, sprite: Flixel3dSpriteInstance) -> Flixel3dVertexOutput {
        let world = vec4f(flixel3d_sprite_corner(in.position.xy, sprite), 1.0);
        var out = flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, flixelObject.normal[2], in.uv);
        out.instanceTint = sprite.tint;
        return out;
      }

      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        return flixel3d_base_color(flixel3d_texture_uv(in)) * in.instanceTint;
      }
      """;

  static final String BROKEN = """
      @fragment
      fn fs_main(in: Flixel3dVertexOutput) -> @location(0) vec4f {
        return notDefinedAnywhere(in.uv);
      }
      """;

  private TestShaders() {}

  static FlixelFile file(@NotNull String path, @Nullable String text) {
    return new FlixelFile() {
      @Override
      public String getPath() {
        return path;
      }

      @Override
      public boolean exists() {
        return text != null;
      }

      @Override
      public String readString() {
        return text;
      }
    };
  }
}
