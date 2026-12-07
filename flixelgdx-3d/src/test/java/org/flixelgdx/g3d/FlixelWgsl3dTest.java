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

import org.flixelgdx.backend.gpu.wgsl.FlixelWgslLayout;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelWgsl3dTest {

  private static final String PREAMBLES = "/META-INF/shaders/preambles/";

  private static String resource(String name) throws IOException {
    try (InputStream in = FlixelWgsl3dTest.class.getResourceAsStream(PREAMBLES + name)) {
      assertNotNull(in, name + " is missing from the resources");
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static Properties contract() throws IOException {
    Properties p = new Properties();
    p.load(new StringReader(resource("3d.properties")));
    return p;
  }

  @Test
  void thePreambleResourceIsTheSameTextAsTheConstant() throws IOException {
    assertEquals(resource("3d.wgsl"), FlixelWgsl3d.PREAMBLE,
        "FlixelWgsl3d.PREAMBLE and META-INF/shaders/preambles/3d.wgsl differ; update both to the same text.");
  }

  @Test
  void theContractNamesTheEntryPointsAndGroupsOfTheConstants() throws IOException {
    Properties p = contract();
    assertEquals(FlixelWgsl3d.FRAGMENT_ENTRY, p.getProperty("entry.fragment"));
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, p.getProperty("entry.vertex"));
    assertEquals(FlixelWgsl3d.DEFAULT_VERTEX_ENTRY, p.getProperty("entry.defaultVertex"));
    assertEquals(FlixelWgsl3d.FRAMEWORK_GROUP, Integer.parseInt(p.getProperty("framework.group")));
    assertEquals(FlixelWgsl3d.SHADER_GROUP, Integer.parseInt(p.getProperty("shader.group")));
    assertEquals(FlixelWgsl3d.SHADER_BINDING, Integer.parseInt(p.getProperty("shader.binding")));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn " + FlixelWgsl3d.DEFAULT_VERTEX_ENTRY + "("));
  }

  @Test
  void theContractBindingsMatchTheRendererSizes() throws IOException {
    Properties p = contract();
    assertEquals("uniform " + FlixelWgsl3d.FRAME_SIZE + " vertex fragment", p.getProperty("framework.binding.0"));
    assertEquals("uniform " + FlixelWgsl3d.OBJECT_SIZE + " vertex fragment", p.getProperty("framework.binding.1"));
    assertEquals("uniform " + FlixelWgsl3d.MATERIAL_SIZE + " vertex fragment",
        p.getProperty("framework.binding.2"));
    assertEquals("texture_2d fragment", p.getProperty("framework.binding." + FlixelWgsl3d.TEXTURE_BINDING));
    assertEquals("sampler fragment", p.getProperty("framework.binding." + FlixelWgsl3d.SAMPLER_BINDING));
    for (int i = 0; i < FlixelMaterial.SLOT_COUNT - 1; i++) {
      assertEquals("texture_2d fragment",
          p.getProperty("framework.binding." + (FlixelWgsl3d.EXTRA_TEXTURE_BINDING + i)));
    }
    assertEquals("texture_depth_2d fragment",
        p.getProperty("framework.binding." + FlixelWgsl3d.SHADOW_MAP_BINDING));
    assertEquals("sampler_comparison fragment",
        p.getProperty("framework.binding." + FlixelWgsl3d.SHADOW_SAMPLER_BINDING));
    assertEquals("uniform " + FlixelWgsl3d.JOINTS_SIZE + " vertex",
        p.getProperty("framework.binding." + FlixelWgsl3d.JOINTS_BINDING));
    assertEquals(FlixelWgsl3d.SHADOW_SAMPLER_BINDING + 1, FlixelWgsl3d.JOINTS_BINDING);
    assertEquals(FlixelWgsl3d.FRAMEWORK_BINDINGS - 1, FlixelWgsl3d.JOINTS_BINDING);
    assertEquals(null, p.getProperty("framework.binding." + FlixelWgsl3d.FRAMEWORK_BINDINGS));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@group(0) @binding(" + FlixelWgsl3d.SHADOW_MAP_BINDING
        + ") var flixelShadowMap: texture_depth_2d;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@group(0) @binding(" + FlixelWgsl3d.SHADOW_SAMPLER_BINDING
        + ") var flixelShadowSampler: sampler_comparison;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@group(0) @binding(" + FlixelWgsl3d.JOINTS_BINDING
        + ") var<uniform> flixelJoints: Flixel3dJoints;"));
    String[] names = { "flixelMetallicRoughnessTexture", "flixelNormalTexture", "flixelOcclusionTexture",
        "flixelEmissiveTexture" };
    for (int i = 0; i < names.length; i++) {
      assertTrue(FlixelWgsl3d.PREAMBLE.contains("@group(0) @binding(" + (FlixelWgsl3d.EXTRA_TEXTURE_BINDING + i)
          + ") var " + names[i] + ": texture_2d<f32>;"), names[i]);
    }
  }

  @Test
  void theContractVertexLayoutMatchesTheMeshVertex() throws IOException {
    Properties p = contract();
    assertEquals("position:float32x3,normal:float32x3,uv:float32x2", p.getProperty("vertex.attributes"));
    assertEquals(FlixelWgsl3d.VERTEX_STRIDE, Integer.parseInt(p.getProperty("vertex.stride")));
  }

  @Test
  void theUniformStructsHaveTheSizesTheRendererWrites() {
    assertEquals(FlixelWgsl3d.FRAME_SIZE,
        FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame").getSize());
    assertEquals(FlixelWgsl3d.OBJECT_SIZE,
        FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dObject").getSize());
    assertEquals(FlixelWgsl3d.MATERIAL_SIZE,
        FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dMaterial").getSize());
    assertEquals(FlixelWgsl3d.LIGHT_SIZE,
        FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dLight").getSize());
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_MAX_JOINTS: u32 = " + FlixelWgsl3d.MAX_JOINTS + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("matrices: array<mat4x4f, " + FlixelWgsl3d.MAX_JOINTS + ">,"));
    assertEquals(FlixelWgsl3d.MAX_JOINTS * 64, FlixelWgsl3d.JOINTS_SIZE);
    assertTrue(FlixelWgsl3d.JOINTS_SIZE <= 16384, "every WebGPU device binds 16 KB uniforms");
    FlixelWgslLayout frame = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame");
    assertEquals(FlixelWgsl3d.LIGHTS_OFFSET, frame.getOffset(frame.find("lights[0].direction")));
    assertEquals(FlixelWgsl3d.LIGHTS_OFFSET + FlixelWgsl3d.LIGHT_SIZE,
        frame.getOffset(frame.find("lights[1].direction")));
    assertEquals(204, frame.getOffset(frame.find("lightCount")));
    assertEquals(208, frame.getOffset(frame.find("ambient")));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_MAX_LIGHTS: u32 = " + FlixelWgsl3d.MAX_LIGHTS + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("array<Flixel3dLight, " + FlixelWgsl3d.MAX_LIGHTS + ">"));
    FlixelWgslLayout light = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dLight");
    assertEquals(32, light.getOffset(light.find("position")));
    assertEquals(44, light.getOffset(light.find("range")));
    assertEquals(48, light.getOffset(light.find("cone")));
    for (FlixelLight.Type type : FlixelLight.Type.values()) {
      assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_LIGHT_" + type.name() + ": u32 = " + type.ordinal()
          + "u;"), type.name());
    }
  }

  @Test
  void theMaterialUniformHoldsThePhysicallyBasedValuesTheRendererWrites() {
    FlixelWgslLayout material = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dMaterial");
    assertEquals(28, material.getOffset(material.find("normalScale")));
    assertEquals(32, material.getOffset(material.find("rimColor")));
    assertEquals(48, material.getOffset(material.find("emissive")));
    assertEquals(64, material.getOffset(material.find("metallic")));
    assertEquals(68, material.getOffset(material.find("roughness")));
    assertEquals(72, material.getOffset(material.find("occlusionStrength")));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn " + FlixelWgsl3d.TANGENT_VERTEX_ENTRY + "("));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + FlixelWgsl3d.TANGENT_LOCATION + ") tangent: vec4f"));
  }

  @Test
  void theFogFollowsTheLightsInTheFrameUniform() {
    FlixelWgslLayout frame = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame");
    assertEquals(FlixelWgsl3d.FOG_OFFSET, frame.getOffset(frame.find("fogColor")));
    assertEquals(FlixelWgsl3d.FOG_OFFSET + 16, frame.getOffset(frame.find("fogMode")));
    assertEquals(FlixelWgsl3d.FOG_OFFSET + 20, frame.getOffset(frame.find("fogStart")));
    assertEquals(FlixelWgsl3d.FOG_OFFSET + 24, frame.getOffset(frame.find("fogEnd")));
    assertEquals(FlixelWgsl3d.FOG_OFFSET + 28, frame.getOffset(frame.find("fogDensity")));
    assertEquals(FlixelWgsl3d.RESOLUTION_OFFSET, FlixelWgsl3d.FOG_OFFSET + 32);
    assertEquals(FlixelWgsl3d.LIGHTS_OFFSET + FlixelWgsl3d.MAX_LIGHTS * FlixelWgsl3d.LIGHT_SIZE,
        FlixelWgsl3d.FOG_OFFSET);
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_FOG_NONE: u32 = "
        + FlixelScene3d.FogMode.NONE.ordinal() + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_FOG_LINEAR: u32 = "
        + FlixelScene3d.FogMode.LINEAR.ordinal() + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_FOG_EXPONENTIAL: u32 = "
        + FlixelScene3d.FogMode.EXPONENTIAL.ordinal() + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_apply_fog(color: vec4f, worldPosition: vec3f) -> vec4f"));
    assertTrue(FlixelShader3d.unlit().getSource().contains("flixel3d_apply_fog("));
    assertTrue(FlixelShader3d.lit().getSource().contains("flixel3d_apply_fog("));
  }

  @Test
  void theObjectUniformCarriesTheTintAndTextureTransformAfterTheMatrices() {
    FlixelWgslLayout object = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dObject");
    assertEquals(64, object.getOffset(object.find("normal")));
    assertEquals(112, object.getOffset(object.find("tint")));
    assertEquals(128, object.getOffset(object.find("uvU")));
    assertEquals(144, object.getOffset(object.find("uvV")));
    assertEquals(FlixelRenderer3d.EXTRA_FLOATS, 4 + 3 + 3);
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("normal, flixel3d_uv(in.uv));"));
  }

  @Test
  void assemblingPutsThePreambleAndALineBreakInFrontOfTheFile() {
    String source = "fn fs_main() -> vec4f { return vec4f(1.0); }";
    String full = FlixelWgsl3d.assemble(source);
    assertTrue(full.startsWith(FlixelWgsl3d.PREAMBLE));
    assertEquals(FlixelWgsl3d.PREAMBLE + "\n" + source, full, "a file without @fragment is left alone");
  }

  @Test
  void aPlainFragmentEntryIsWrappedByTheAlphaModeEntryWithoutMovingAnyLine() {
    String source = """
        // fn fs_main() in a comment does not count.
        /* Neither does /* a nested */ one: fn fs_main() */
        @fragment
        fn fs_main(@builtin(position) pos: vec4f,
                   in: Flixel3dVertexOutput) -> @location(0) vec4f {
          return vec4f(pos.x * 0.5, 1.0, 0.0, 1.0);
        }
        """;
    String wrapped = FlixelWgsl3d.wrapFragment(source);
    assertNotNull(wrapped);
    String[] before = source.split("\n", -1);
    String[] after = wrapped.split("\n", -1);
    assertTrue(after.length > before.length);
    for (int i = 0; i < before.length - 1; i++) {
      assertEquals(before[i].length(), after[i].length(), "line " + i + " keeps its columns");
    }
    assertFalse(after[2].contains("@fragment"));
    assertFalse(after[3].contains("@builtin"));
    assertFalse(after[4].contains("@location"));
    assertTrue(wrapped.contains("override " + FlixelWgsl3d.ALPHA_MODE_CONSTANT + ": u32 = 0u;"));
    assertTrue(wrapped.contains("fn " + FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY + "(@builtin(position) pos: vec4f,"));
    assertTrue(wrapped.contains("let color = flixel3d_dither(fs_main(pos, in), pos);"));
    assertTrue(wrapped.contains("color.a < flixelMaterial.alphaCutoff"));
    assertTrue(wrapped.contains("discard;"));
    assertTrue(wrapped.contains("vec4f(color.rgb * color.a, color.a)"), "blending premultiplies like the 2D renderer");
    assertEquals(FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY, FlixelWgsl3d.fragmentEntryOf(source));
    assertEquals(FlixelWgsl3d.PREAMBLE + "\n" + wrapped, FlixelWgsl3d.assemble(source));
  }

  @Test
  void aFragmentEntryThatIsNotAPlainColorIsLeftAlone() {
    assertNull(FlixelWgsl3d.wrapFragment(TestShaders.STRUCT_OUTPUT));
    assertEquals(FlixelWgsl3d.FRAGMENT_ENTRY, FlixelWgsl3d.fragmentEntryOf(TestShaders.STRUCT_OUTPUT));
    assertNull(FlixelWgsl3d.wrapFragment("fn other() {}"));
    assertNull(FlixelWgsl3d.wrapFragment("@fragment fn fs_main() {}"));
    assertNull(FlixelWgsl3d.wrapFragment("@fragment fn fs_main"));
    assertNotNull(FlixelWgsl3d.wrapFragment("@fragment fn fs_main() -> vec4<f32> { return vec4f(0.5); }"));
  }

  @Test
  void theVertexEntryIsTheFilesOwnOnlyWhenItDefinesOne() {
    assertEquals(FlixelWgsl3d.DEFAULT_VERTEX_ENTRY, FlixelWgsl3d.vertexEntryOf("fn fs_main() {}"));
    assertEquals(FlixelWgsl3d.DEFAULT_VERTEX_ENTRY, FlixelWgsl3d.vertexEntryOf("// fn vs_main() {}"));
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelWgsl3d.vertexEntryOf("@vertex fn vs_main() {}"));
  }

  @Test
  void theInstancedAndSpriteBatchEntriesAreTheFilesOwnOrItsVsMainOrThePreamblesOnes() {
    assertEquals(FlixelWgsl3d.DEFAULT_INSTANCED_VERTEX_ENTRY, FlixelWgsl3d.instancedVertexEntryOf("fn fs_main() {}"));
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelWgsl3d.instancedVertexEntryOf("@vertex fn vs_main() {}"));
    assertEquals(FlixelWgsl3d.INSTANCED_VERTEX_ENTRY,
        FlixelWgsl3d.instancedVertexEntryOf("@vertex fn vs_main() {} @vertex fn vs_instanced() {}"));
    assertEquals(FlixelWgsl3d.DEFAULT_SPRITE_BATCH_VERTEX_ENTRY,
        FlixelWgsl3d.spriteBatchVertexEntryOf("// fn vs_sprite_batch() {}"));
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelWgsl3d.spriteBatchVertexEntryOf("@vertex fn vs_main() {}"));
    assertEquals(FlixelWgsl3d.SPRITE_BATCH_VERTEX_ENTRY,
        FlixelWgsl3d.spriteBatchVertexEntryOf("@vertex fn vs_main() {} @vertex fn vs_sprite_batch() {}"));
    for (String entry : new String[] { FlixelWgsl3d.DEFAULT_INSTANCED_VERTEX_ENTRY,
        FlixelWgsl3d.INSTANCED_TANGENT_VERTEX_ENTRY, FlixelWgsl3d.DEFAULT_SPRITE_BATCH_VERTEX_ENTRY }) {
      assertTrue(FlixelWgsl3d.PREAMBLE.contains("@vertex\nfn " + entry + "("), entry);
    }
  }

  @Test
  void theInstanceStructsMatchTheStridesAndLocationsTheRendererUses() {
    int at = FlixelWgsl3d.INSTANCE_LOCATION;
    for (int i = 0; i < 3; i++) {
      assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + (at + i) + ") row" + i + ": vec4f,"), "row " + i);
    }
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + (at + 3) + ") tint: vec4f,"));
    assertEquals(4 * 16, FlixelWgsl3d.INSTANCE_STRIDE, "three rows and a tint");
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + at + ") anchor: vec3f,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + (at + 1) + ") rect: vec4f,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + (at + 2) + ") uvU: vec3f,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + (at + 3) + ") uvV: vec3f,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + (at + 4) + ") tint: vec4f,"));
    assertEquals(12 + 16 + 12 + 12 + 16, FlixelWgsl3d.SPRITE_INSTANCE_STRIDE);
    assertTrue(at > FlixelWgsl3d.WEIGHTS_LOCATION, "instances never share a location with a skin");
  }

  @Test
  void everyDrawHandsAnInstanceTintThatTheBuiltInShadersMultiplyIn() {
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(5) instanceTint: vec4f,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("out.instanceTint = vec4f(1.0);"), "white outside instanced draws");
    for (FlixelShader3d shader : new FlixelShader3d[] { FlixelShader3d.unlit(), FlixelShader3d.lit(),
        FlixelShader3d.toon(), FlixelShader3d.pbr() }) {
      assertTrue(shader.getSource().contains("* in.instanceTint"), shader.getLabel());
      assertEquals(FlixelWgsl3d.DEFAULT_INSTANCED_VERTEX_ENTRY, shader.getInstancedVertexEntry());
      assertEquals(FlixelWgsl3d.DEFAULT_SPRITE_BATCH_VERTEX_ENTRY, shader.getSpriteBatchVertexEntry());
    }
  }

  @Test
  void theSkinnedVertexEntryIsTheFilesOwnOrItsVsMainOrThePreamblesOne() {
    assertEquals(FlixelWgsl3d.DEFAULT_SKINNED_VERTEX_ENTRY, FlixelWgsl3d.skinnedVertexEntryOf("fn fs_main() {}"));
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, FlixelWgsl3d.skinnedVertexEntryOf("@vertex fn vs_main() {}"));
    assertEquals(FlixelWgsl3d.SKINNED_VERTEX_ENTRY,
        FlixelWgsl3d.skinnedVertexEntryOf("@vertex fn vs_main() {} @vertex fn vs_skinned() {}"));
    for (String entry : new String[] { FlixelWgsl3d.DEFAULT_SKINNED_VERTEX_ENTRY,
        FlixelWgsl3d.SKINNED_TANGENT_VERTEX_ENTRY }) {
      assertTrue(FlixelWgsl3d.PREAMBLE.contains("@vertex\nfn " + entry + "("), entry);
    }
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + FlixelWgsl3d.JOINTS_LOCATION + ") joints: vec4u,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(" + FlixelWgsl3d.WEIGHTS_LOCATION + ") weights: vec4f,"));
    assertEquals(4 * 2, FlixelWgsl3d.JOINTS_STRIDE);
    assertEquals(4 * 4, FlixelWgsl3d.WEIGHTS_STRIDE);
  }

  @Test
  void aFileWithoutFsMainHasNoFragmentEntry() {
    assertTrue(FlixelWgsl3d.hasFragmentEntry("@fragment fn fs_main() {}"));
    assertFalse(FlixelWgsl3d.hasFragmentEntry("/* fn fs_main() */ fn other() {}"));
  }

  @Test
  void theMaterialUniformCarriesTheToonBandsAndRimLightAfterTheCutoff() {
    FlixelWgslLayout material = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dMaterial");
    assertEquals(0, material.getOffset(material.find("baseColor")));
    assertEquals(16, material.getOffset(material.find("alphaCutoff")));
    assertEquals(20, material.getOffset(material.find("bands")));
    assertEquals(24, material.getOffset(material.find("rimWidth")));
    assertEquals(32, material.getOffset(material.find("rimColor")));
    assertEquals(80, FlixelWgsl3d.MATERIAL_SIZE);
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_toon_band(amount: f32, bands: f32) -> f32"));
    assertTrue(
        FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_toon_light(normal: vec3f, worldPosition: vec3f, bands: f32)"));
    assertTrue(
        FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_rim(normal: vec3f, worldPosition: vec3f, width: f32) -> f32"));
    String toon = FlixelShader3d.toon().getSource();
    assertTrue(toon.contains("flixel3d_toon_light(in.normal, in.worldPosition, flixelMaterial.bands)"));
    assertTrue(toon.contains("flixel3d_apply_fog("));
    assertEquals(FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY, FlixelShader3d.toon().getFragmentEntry());
  }

  @Test
  void theShadowsFollowTheTargetSizeAndTheReceiveFlagFollowsTheOutlineSize() {
    FlixelWgslLayout frame = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame");
    assertEquals(FlixelWgsl3d.RESOLUTION_OFFSET, frame.getOffset(frame.find("resolution")));
    assertEquals(FlixelWgsl3d.SHADOW_OFFSET, FlixelWgsl3d.RESOLUTION_OFFSET + 16);
    FlixelWgslLayout object = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dObject");
    assertEquals(FlixelWgsl3d.OUTLINE_OFFSET, object.getOffset(object.find("outline")));
    assertEquals(FlixelWgsl3d.RECEIVE_SHADOWS_OFFSET, object.getOffset(object.find("receiveShadows")));
    assertEquals(FlixelWgsl3d.RECEIVE_SHADOWS_OFFSET, FlixelWgsl3d.OUTLINE_OFFSET + 16);
    assertEquals(FlixelWgsl3d.OBJECT_SIZE, FlixelWgsl3d.RECEIVE_SHADOWS_OFFSET + 16);
    String outline = FlixelShader3d.outline().getSource();
    assertTrue(outline.contains("flixelObject.outline.x"));
    assertTrue(outline.contains("flixelObject.outline.y"));
    assertTrue(outline.contains("flixelFrame.resolution"));
    assertTrue(outline.contains("flixel3d_apply_fog("));
  }

  @Test
  void theRetroBitsFollowTheTargetSizeAndEveryBuiltInShaderUsesTheHelpers() {
    FlixelWgslLayout frame = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame");
    assertEquals(FlixelWgsl3d.RETRO_FLAGS_OFFSET, frame.getOffset(frame.find("retroFlags")));
    assertEquals(FlixelWgsl3d.RESOLUTION_OFFSET + 8, FlixelWgsl3d.RETRO_FLAGS_OFFSET);
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_RETRO_SNAP: u32 = " + FlixelWgsl3d.RETRO_SNAP + "u;"));
    assertTrue(
        FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_RETRO_AFFINE: u32 = " + FlixelWgsl3d.RETRO_AFFINE + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("@location(3) affineUv: vec3f,"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_snap(clip: vec4f) -> vec4f"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_texture_uv(in: Flixel3dVertexOutput) -> vec2f"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("floor((clip.xy / clip.w * 0.5 + 0.5) * size + 0.5)"),
        "the shader snaps like FlixelStyle.snap(...)");
    assertTrue(FlixelWgsl3d.PREAMBLE.contains(
        "return flixel3d_vertex_output(flixelFrame.viewProjection * world, world.xyz, normal, flixel3d_uv(in.uv));"));
    FlixelShader3d[] builtIn = { FlixelShader3d.unlit(), FlixelShader3d.lit(), FlixelShader3d.toon(),
        FlixelShader3d.outline() };
    for (FlixelShader3d shader : builtIn) {
      assertTrue(shader.getSource().contains("flixel3d_texture_uv(in)"), shader.getLabel());
      assertFalse(shader.getSource().contains("flixel3d_base_color(in.uv)"), shader.getLabel());
    }
    assertTrue(FlixelShader3d.outline().getSource().contains("flixel3d_vertex_output(clip,"));
  }

  @Test
  void theColorLevelsCloseTheFrameAndTheEntryPointDithersWhatFsMainReturns() {
    FlixelWgslLayout frame = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame");
    assertEquals(FlixelWgsl3d.COLOR_LEVELS_OFFSET, frame.getOffset(frame.find("colorLevels")));
    assertEquals(FlixelWgsl3d.SHADOW_OFFSET, FlixelWgsl3d.COLOR_LEVELS_OFFSET + 4);
    assertTrue(
        FlixelWgsl3d.PREAMBLE.contains("const FLIXEL3D_RETRO_DITHER: u32 = " + FlixelWgsl3d.RETRO_DITHER + "u;"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_dither(color: vec4f, fragCoord: vec4f) -> vec4f"));
    String struct = FlixelWgsl3d.wrapFragment(FlixelShader3d.lit().getSource());
    assertTrue(struct.contains("let color = flixel3d_dither(fs_main(in), in.position);"));
  }

  @Test
  void theEntryPointFindsOrAddsTheFragmentPosition() {
    String plain = FlixelWgsl3d.wrapFragment("""
        @fragment
        fn fs_main(@location(2) uv: vec2f,) -> @location(0) vec4f { return vec4f(uv, 0.0, 1.0); }
        """);
    assertTrue(plain.contains("(@location(2) uv: vec2f, @builtin(position) " + FlixelWgsl3d.FRAG_COORD + ": vec4f)"),
        plain);
    assertTrue(plain.contains("flixel3d_dither(fs_main(uv), " + FlixelWgsl3d.FRAG_COORD + ")"));
    String empty = FlixelWgsl3d.wrapFragment("@fragment fn fs_main() -> @location(0) vec4f { return vec4f(1.0); }");
    assertTrue(empty.contains("(@builtin(position) " + FlixelWgsl3d.FRAG_COORD + ": vec4f)"));
    assertTrue(empty.contains("flixel3d_dither(fs_main(), " + FlixelWgsl3d.FRAG_COORD + ")"));
    String custom = FlixelWgsl3d.wrapFragment("""
        struct Pixel {
          @location(0) worldPosition: vec3f,
          @builtin(position) @invariant where: vec4f,
        }
        struct Other {
          @location(1) normal: vec3f,
        }
        @fragment
        fn fs_main(other: Other, pixel: Pixel) -> @location(0) vec4f { return vec4f(pixel.worldPosition, 1.0); }
        """);
    assertTrue(custom.contains("flixel3d_dither(fs_main(other, pixel), pixel.where)"), custom);
    assertFalse(custom.contains(FlixelWgsl3d.FRAG_COORD));
  }

  @Test
  void theShadowSettingsCloseTheFrameWhereTheRendererWritesThem() {
    FlixelWgslLayout frame = FlixelWgslLayout.parseStruct(FlixelWgsl3d.PREAMBLE, "Flixel3dFrame");
    int at = FlixelWgsl3d.SHADOW_OFFSET;
    assertEquals(at, frame.getOffset(frame.find("shadowMatrix")));
    String[] names = { "shadowLight", "shadowPerspective", "shadowTexel", "shadowExtent", "shadowTexelSize",
        "shadowBias", "shadowSlopeBias", "shadowPadding" };
    for (int i = 0; i < names.length; i++) {
      assertEquals(at + 64 + i * 4, frame.getOffset(frame.find(names[i])), names[i]);
    }
    assertEquals(FlixelWgsl3d.FRAME_SIZE, at + 96);
  }

  @Test
  void theShadowFilterUsesTheWeightsOfTheCpuReference() {
    float[] w = FlixelShadow.PCF_WEIGHTS;
    assertTrue(
        FlixelWgsl3d.PREAMBLE.contains("var weights = array<f32, 3>(" + w[0] + ", " + w[1] + ", " + w[2] + ");"));
    assertTrue(FlixelWgsl3d.PREAMBLE.contains("fn flixel3d_shadow(worldPosition: vec3f, normal: vec3f) -> f32"));
    assertTrue(
        FlixelWgsl3d.PREAMBLE.contains("textureSampleCompareLevel(flixelShadowMap, flixelShadowSampler, uv, depth)"));
  }

  @Test
  void theLitToonAndPhysicallyBasedLightShadowOnlyTheShadowCastingLight() {
    String preamble = FlixelWgsl3d.PREAMBLE;
    int uses = 0;
    for (int at = preamble.indexOf("flixel3d_shadow_of(i, shadow)"); at >= 0;
        at = preamble.indexOf("flixel3d_shadow_of(i, shadow)", at + 1)) {
      uses++;
    }
    assertEquals(3, uses, "flixel3d_light, flixel3d_toon_light and flixel3d_pbr_light");
    assertTrue(preamble.contains("return select(1.0, shadow, i32(i) == flixelFrame.shadowLight);"));
    assertTrue(preamble.contains("let ambient = flixel3d_to_linear(flixelFrame.ambient.rgb);"),
        "the ambient light is added without the shadow");
    assertTrue(FlixelShader3d.lit().getSource().contains("flixel3d_light("));
    assertTrue(FlixelShader3d.toon().getSource().contains("flixel3d_toon_light("));
    assertTrue(FlixelShader3d.pbr().getSource().contains("flixel3d_pbr_light("));
  }
}
