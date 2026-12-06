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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelRenderer3dTest {

  @Test
  void theAlphaModeIsPartOfThePipelineKey() {
    FlixelShader3d shader = FlixelShader3d.unlit();
    long opaque = FlixelRenderer3d.pipelineKey(shader, false, FlixelMaterial.AlphaMode.OPAQUE);
    long mask = FlixelRenderer3d.pipelineKey(shader, false, FlixelMaterial.AlphaMode.MASK);
    long blend = FlixelRenderer3d.pipelineKey(shader, false, FlixelMaterial.AlphaMode.BLEND);
    long doubleSided = FlixelRenderer3d.pipelineKey(shader, true, FlixelMaterial.AlphaMode.OPAQUE);
    assertNotEquals(opaque, mask);
    assertNotEquals(opaque, blend);
    assertNotEquals(mask, blend);
    assertNotEquals(opaque, doubleSided);
    assertNotEquals(blend, doubleSided);
    assertEquals(opaque, FlixelRenderer3d.pipelineKey(shader, false, FlixelMaterial.AlphaMode.OPAQUE));
    assertNotEquals(opaque, FlixelRenderer3d.pipelineKey(FlixelShader3d.lit(), false,
        FlixelMaterial.AlphaMode.OPAQUE), "every shader has its own pipelines");
  }

  @Test
  void onlyBlendedPipelinesLeaveTheDepthAlone() {
    assertTrue(FlixelRenderer3d.writesDepth(FlixelMaterial.AlphaMode.OPAQUE));
    assertTrue(FlixelRenderer3d.writesDepth(FlixelMaterial.AlphaMode.MASK));
    assertFalse(FlixelRenderer3d.writesDepth(FlixelMaterial.AlphaMode.BLEND));
  }

  @Test
  void theBuiltInShadersApplyTheAlphaModeAndAStructOutputCannot() {
    assertTrue(FlixelShader3d.unlit().handlesAlpha());
    assertEquals(FlixelWgsl3d.ALPHA_FRAGMENT_ENTRY, FlixelShader3d.lit().getFragmentEntry());
    FlixelShader3d struct = new FlixelShader3d(TestShaders.STRUCT_OUTPUT, "struct output");
    assertTrue(struct.isValid());
    assertFalse(struct.handlesAlpha());
    assertEquals(FlixelWgsl3d.FRAGMENT_ENTRY, struct.getFragmentEntry());
  }
}
