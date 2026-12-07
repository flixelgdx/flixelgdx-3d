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

import org.flixelgdx.g3d.math.FlixelFrustum;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.math.FlixelMath;
import org.flixelgdx.math.FlixelMatrix;
import org.jetbrains.annotations.NotNull;

/**
 * The light's point of view of one scene's shadow map: where the shadow-casting light looks from, what it covers, and
 * how a point of the world finds its pixel in the map.
 *
 * <p>Think of a stage light with a camera taped to it: the camera photographs how far every surface is from the light
 * (the shadow map), and a surface that is farther away than what the photograph saw in its direction is behind
 * something, so it is in shadow. This class aims that camera; the renderer takes the photograph and the shaders read
 * it.
 *
 * <h2>Directional lights</h2>
 *
 * <p>The sun is infinitely far away, so its camera is orthographic. It only has to cover what the scene's camera
 * sees up to the light's {@link FlixelLight#getShadowDistance() shadow distance}. That slice of the view is wrapped in
 * the smallest sphere through its eight corners, and the map is the square around that sphere, seen along the light's
 * direction. A sphere looks the same from every direction, so turning the camera never changes the size of the map's
 * square, and the square is then moved only in whole steps of one map pixel. Without these two rules every pixel of
 * the map would land on a slightly different spot of the world each frame, and shadow edges would crawl and shimmer
 * while the camera moves.
 *
 * <p>The depth range of the map covers only the sphere, for precision. Objects between the light and the sphere still
 * cast their shadows into it: the depth pass flattens them onto the near side of the map ("pancaking") instead of
 * clipping them away, and the culling frustum reaches {@value #CULL_REACH} meters further toward the light, so they are
 * not skipped either.
 *
 * <h2>Spot lights</h2>
 *
 * <p>A spot light's camera is a perspective camera at the light, looking along its direction, with a field of view a
 * little wider than its outer cone (at most {@value #MAX_SPOT_FOV} degrees, so a cone wider than about 80 degrees
 * is only shadowed in its middle). It sees from {@value #SPOT_NEAR} meters to the light's range, or to its shadow
 * distance when it has no range. The map does not depend on the scene's camera, so it never shimmers.
 */
final class FlixelShadow {

  /** How far past the covered sphere, toward a directional light, objects are still kept as shadow casters. */
  static final float CULL_REACH = 1000f;

  /** The near plane of a spot light's shadow camera, in meters from the light. */
  static final float SPOT_NEAR = 0.05f;

  /** The widest field of view of a spot light's shadow camera, in degrees. */
  static final float MAX_SPOT_FOV = 160f;

  /** How much wider than its cone a spot light's shadow camera sees, in degrees, so the edge of the cone is covered. */
  static final float SPOT_MARGIN = 2f;

  /**
   * The weights of the shadow filter along one axis. The filter tests the 3 by 3 map pixels around a point and adds
   * the results with the product of the weights of their column and row, so the middle pixel counts 4 times as much as
   * a corner and the total is 1 (a tent filter). The preamble's {@code flixel3d_shadow(...)} uses the same numbers.
   */
  static final float[] PCF_WEIGHTS = { 0.25f, 0.5f, 0.25f };

  /** The byte size of the uniform the depth pass reads at binding 0: the light's view-projection and a flag. */
  static final int FRAME_SIZE = 80;

  /** The vertex entry point of {@link #DEPTH_SOURCE}. */
  static final String VERTEX_ENTRY = "flixel3d_shadow_vs";

  /** The vertex entry point of {@link #DEPTH_SOURCE} for skinned meshes, which bends them like the scene pass does. */
  static final String SKINNED_VERTEX_ENTRY = "flixel3d_shadow_vs_skinned";

  /**
   * The vertex entry point of {@link #DEPTH_SOURCE} for instanced draws, which places each copy with its instance row
   * like the scene pass does, and hands its tint's alpha to the cut-out test.
   */
  static final String INSTANCED_VERTEX_ENTRY = "flixel3d_shadow_vs_instanced";

  /**
   * The vertex entry point of {@link #DEPTH_SOURCE} for sprite batches, which places each sprite along the billboard
   * axes the batch writes into the object's normal matrix, like the scene pass does.
   */
  static final String SPRITE_BATCH_VERTEX_ENTRY = "flixel3d_shadow_vs_sprite_batch";

  /** The fragment entry point of {@link #DEPTH_SOURCE}, only used by cut-out ({@code MASK}) materials. */
  static final String FRAGMENT_ENTRY = "flixel3d_shadow_fs";

  /**
   * The WGSL of the depth pass that draws the shadow map. It reads the same object and material uniforms as the
   * scene's own shaders (only their first members), so the renderer reuses the object's uniform slice code. Solid
   * meshes are drawn without a fragment stage at all; cut-out meshes run the fragment stage, which throws away the
   * pixels whose alpha is below the material's cutoff, exactly like the alpha-mode entry point of the scene pass.
   * Skinned meshes read the same joint matrices as the scene pass at binding 11, so their shadows follow the pose.
   * Instanced draws and sprite batches read the same per-instance vertex buffer as the scene pass.
   */
  static final String DEPTH_SOURCE = """
      // The FlixelGDX 3D shadow map pass: only how far every surface is from the light is written.

      struct ShadowFrame {
        // Maps world space to the light's clip space.
        viewProjection: mat4x4f,
        // 1 to flatten what lies between the light and the map onto its near side (orthographic maps only).
        flatten: u32,
      }

      struct ShadowObject {
        model: mat4x4f,
        normal: mat3x3f,
        tint: vec4f,
        uvU: vec4f,
        uvV: vec4f,
      }

      struct ShadowMaterial {
        baseColor: vec4f,
        alphaCutoff: f32,
      }

      @group(0) @binding(0) var<uniform> shadowFrame: ShadowFrame;
      @group(0) @binding(1) var<uniform> shadowObject: ShadowObject;
      @group(0) @binding(2) var<uniform> shadowMaterial: ShadowMaterial;
      @group(0) @binding(3) var shadowTexture: texture_2d<f32>;
      @group(0) @binding(4) var shadowSampler: sampler;

      struct ShadowJoints {
        matrices: array<mat4x4f, 256>,
      }

      @group(0) @binding(11) var<uniform> shadowJoints: ShadowJoints;

      struct ShadowVertexOutput {
        @builtin(position) position: vec4f,
        @location(0) uv: vec2f,
        // The alpha of an instance's tint, 1 outside instanced draws.
        @location(1) alpha: f32,
      }

      @vertex
      fn flixel3d_shadow_vs(@location(0) position: vec3f, @location(2) uv: vec2f) -> ShadowVertexOutput {
        return shadow_output(position, uv);
      }

      @vertex
      fn flixel3d_shadow_vs_skinned(@location(0) position: vec3f, @location(2) uv: vec2f,
          @location(4) joints: vec4u, @location(5) weights: vec4f) -> ShadowVertexOutput {
        let skin = shadowJoints.matrices[joints.x] * weights.x + shadowJoints.matrices[joints.y] * weights.y
            + shadowJoints.matrices[joints.z] * weights.z + shadowJoints.matrices[joints.w] * weights.w;
        return shadow_output((skin * vec4f(position, 1.0)).xyz, uv);
      }

      @vertex
      fn flixel3d_shadow_vs_instanced(@location(0) position: vec3f, @location(2) uv: vec2f,
          @location(6) row0: vec4f, @location(7) row1: vec4f, @location(8) row2: vec4f,
          @location(9) tint: vec4f) -> ShadowVertexOutput {
        let local = transpose(mat4x4f(row0, row1, row2, vec4f(0.0, 0.0, 0.0, 1.0)));
        let p = vec3f(uv, 1.0);
        let shown = vec2f(dot(shadowObject.uvU.xyz, p), dot(shadowObject.uvV.xyz, p));
        return shadow_world(shadowObject.model * (local * vec4f(position, 1.0)), shown, tint.a);
      }

      @vertex
      fn flixel3d_shadow_vs_sprite_batch(@location(0) position: vec3f, @location(2) uv: vec2f,
          @location(6) anchor: vec3f, @location(7) rect: vec4f, @location(8) uvU: vec3f, @location(9) uvV: vec3f,
          @location(10) tint: vec4f) -> ShadowVertexOutput {
        let origin = (shadowObject.model * vec4f(anchor, 1.0)).xyz;
        let offset = rect.xy + position.xy * rect.zw;
        let world = origin + shadowObject.normal[0] * offset.x + shadowObject.normal[1] * offset.y;
        let p = vec3f(uv, 1.0);
        return shadow_world(vec4f(world, 1.0), vec2f(dot(uvU, p), dot(uvV, p)), tint.a);
      }

      fn shadow_output(position: vec3f, uv: vec2f) -> ShadowVertexOutput {
        let p = vec3f(uv, 1.0);
        let shown = vec2f(dot(shadowObject.uvU.xyz, p), dot(shadowObject.uvV.xyz, p));
        return shadow_world(shadowObject.model * vec4f(position, 1.0), shown, 1.0);
      }

      fn shadow_world(world: vec4f, uv: vec2f, alpha: f32) -> ShadowVertexOutput {
        var out: ShadowVertexOutput;
        var clip = shadowFrame.viewProjection * world;
        if (shadowFrame.flatten != 0u) {
          // A caster between the light and the map would be clipped away; flattened onto depth 0 it still covers
          // everything behind it. w is 1 in an orthographic projection, so this clamps the depth itself.
          clip.z = max(clip.z, 0.0);
        }
        out.position = clip;
        out.uv = uv;
        out.alpha = alpha;
        return out;
      }

      @fragment
      fn flixel3d_shadow_fs(in: ShadowVertexOutput) {
        let alpha = textureSample(shadowTexture, shadowSampler, in.uv).a * shadowMaterial.baseColor.a
            * shadowObject.tint.a * in.alpha;
        if (alpha < shadowMaterial.alphaCutoff) {
          discard;
        }
      }
      """;

  final FlixelMatrix view = new FlixelMatrix();
  final FlixelMatrix projection = new FlixelMatrix();
  final FlixelMatrix viewProjection = new FlixelMatrix();
  final FlixelFrustum frustum = new FlixelFrustum();
  // The width of one map pixel in meters for a directional light, or per meter of distance for a spot light.
  float texelSize;
  int size;
  private final FlixelMatrix scratch = new FlixelMatrix();
  private final FlixelVector3 vector = new FlixelVector3();

  // True when the map was taken with a perspective projection (a spot light).
  boolean perspective;

  /**
   * Aims the shadow camera of a directional light at what a scene camera sees, as the class description explains.
   *
   * @param light The directional light.
   * @param camera The scene's camera, with its aspect ratio already set.
   * @param mapSize The number of pixels on each side of the shadow map.
   */
  void fitDirectional(@NotNull FlixelLight light, @NotNull FlixelCamera3d camera, int mapSize) {
    FlixelVector3 direction = light.getWorldDirection(vector);
    float dx = direction.x;
    float dy = direction.y;
    float dz = direction.z;
    // Any up axis works as long as it only depends on the light's direction, so the map does not turn with the camera.
    boolean vertical = Math.abs(dy) > 0.99f;
    FlixelMatrix3d.lookAt(0f, 0f, 0f, dx, dy, dz, 0f, vertical ? 0f : 1f, vertical ? -1f : 0f, view);

    float near = camera.getNear();
    float far = Math.max(near + 0.001f, Math.min(camera.getFar(), light.getShadowDistance()));
    float aspect = camera.getAspect();
    float centerDistance;
    float radius;
    if (camera.isOrthographic()) {
      float halfHeight = camera.getOrthoHeight() * 0.5f;
      float halfWidth = halfHeight * aspect;
      float halfDepth = (far - near) * 0.5f;
      centerDistance = (near + far) * 0.5f;
      radius = (float) Math.sqrt(halfDepth * halfDepth + halfHeight * halfHeight + halfWidth * halfWidth);
    } else {
      // k2 is the squared distance from the view axis to a corner, per meter of depth. The center is the point on the
      // axis as far from the near corners as from the far ones, or the far plane's center when that is closer.
      float tan = (float) Math.tan(camera.getFovRad() * 0.5f);
      float k2 = tan * tan * (1f + aspect * aspect);
      centerDistance = (far + near) * (1f + k2) * 0.5f;
      if (centerDistance >= far) {
        centerDistance = far;
        radius = far * (float) Math.sqrt(k2);
      } else {
        float along = centerDistance - near;
        radius = (float) Math.sqrt(along * along + near * near * k2);
      }
    }

    float[] w = camera.getWorldMatrix().val;
    float fx = -w[FlixelMatrix.M02];
    float fy = -w[FlixelMatrix.M12];
    float fz = -w[FlixelMatrix.M22];
    float length = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
    float scale = length > 0f ? centerDistance / length : 0f;
    float cx = w[FlixelMatrix.M03] + fx * scale;
    float cy = w[FlixelMatrix.M13] + fy * scale;
    float cz = w[FlixelMatrix.M23] + fz * scale;

    // The center in the light's space, moved to the corner of the map pixel it falls in.
    float[] v = view.val;
    float texel = 2f * radius / mapSize;
    float lx = v[FlixelMatrix.M00] * cx + v[FlixelMatrix.M01] * cy + v[FlixelMatrix.M02] * cz;
    float ly = v[FlixelMatrix.M10] * cx + v[FlixelMatrix.M11] * cy + v[FlixelMatrix.M12] * cz;
    float depth = -(v[FlixelMatrix.M20] * cx + v[FlixelMatrix.M21] * cy + v[FlixelMatrix.M22] * cz);
    lx = (float) Math.floor(lx / texel) * texel;
    ly = (float) Math.floor(ly / texel) * texel;

    FlixelMatrix3d.ortho(lx - radius, lx + radius, ly - radius, ly + radius, depth - radius - CULL_REACH,
        depth + radius, true, scratch);
    FlixelMatrix3d.mul(scratch, view, scratch);
    frustum.set(scratch, true);
    FlixelMatrix3d.ortho(lx - radius, lx + radius, ly - radius, ly + radius, depth - radius, depth + radius, true,
        projection);
    FlixelMatrix3d.mul(projection, view, viewProjection);
    texelSize = texel;
    size = mapSize;
    perspective = false;
  }

  /**
   * Aims the shadow camera of a spot light along its cone, as the class description explains.
   *
   * @param light The spot light.
   * @param mapSize The number of pixels on each side of the shadow map.
   */
  void fitSpot(@NotNull FlixelLight light, int mapSize) {
    FlixelVector3 direction = light.getWorldDirection(vector);
    float dx = direction.x;
    float dy = direction.y;
    float dz = direction.z;
    FlixelVector3 position = light.getWorldPosition(vector);
    boolean vertical = Math.abs(dy) > 0.99f;
    FlixelMatrix3d.lookAt(position.x, position.y, position.z, position.x + dx, position.y + dy, position.z + dz, 0f,
        vertical ? 0f : 1f, vertical ? -1f : 0f, view);
    float fov = Math.min(2f * light.getOuterCone() + SPOT_MARGIN, MAX_SPOT_FOV) * FlixelMath.DEG_TO_RAD;
    float far = light.getRange() > 0f ? light.getRange() : light.getShadowDistance();
    far = Math.max(far, SPOT_NEAR * 2f);
    FlixelMatrix3d.perspectiveRad(fov, 1f, SPOT_NEAR, far, true, projection);
    FlixelMatrix3d.mul(projection, view, viewProjection);
    frustum.set(viewProjection, true);
    texelSize = 2f * (float) Math.tan(fov * 0.5f) / mapSize;
    size = mapSize;
    perspective = true;
  }

  /**
   * Writes the matrix the shaders use to find a world point in the shadow texture: the light's view-projection
   * followed by the move from clip space to texture coordinates. After dividing by {@code w}, x and y are the texture
   * coordinate (with y pointing down, like every texture) and z is the depth to compare with the map.
   *
   * @param extent The part of the shadow texture the map fills, from 0 to 1 on each axis, measured from its top-left.
   * @param out The matrix that receives the result.
   */
  void writeSampleMatrix(float extent, @NotNull FlixelMatrix out) {
    float[] m = viewProjection.val;
    float[] o = out.val;
    float half = 0.5f * extent;
    for (int column = 0; column < 4; column++) {
      int at = column * 4;
      float x = m[at];
      float y = m[at + 1];
      float w = m[at + 3];
      o[at] = half * (x + w);
      o[at + 1] = half * (w - y);
      o[at + 2] = m[at + 2];
      o[at + 3] = w;
    }
  }

  /**
   * Filters 9 shadow tests the way the preamble's {@code flixel3d_shadow(...)} does: each test is weighted by the
   * product of {@link #PCF_WEIGHTS} for its column and row. Used to check the shader's math in unit tests.
   *
   * @param lit The 3 by 3 test results, row by row from the top-left: 1 where the point is lit (nearer to the light
   *     than the map), 0 where it is shadowed, or anything in between for a filtered test.
   * @return How lit the point is, from 0 (fully shadowed) to 1 (fully lit).
   */
  static float filter(@NotNull float[] lit) {
    float total = 0f;
    for (int row = 0; row < 3; row++) {
      for (int column = 0; column < 3; column++) {
        total += PCF_WEIGHTS[row] * PCF_WEIGHTS[column] * lit[row * 3 + column];
      }
    }
    return total;
  }
}
