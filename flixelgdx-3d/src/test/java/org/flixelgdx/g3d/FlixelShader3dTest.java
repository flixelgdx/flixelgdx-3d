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
import org.flixelgdx.logging.FlixelDefaultLogger;
import org.flixelgdx.logging.FlixelLogMode;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelShader3dTest {

  private FlixelLogger savedLog;

  @BeforeEach
  void quietLogs() {
    savedLog = Flixel.log;
    FlixelDefaultLogger logger = new FlixelDefaultLogger(FlixelLogMode.SIMPLE);
    logger.setConsoleSink(null);
    Flixel.log = logger;
  }

  @AfterEach
  void restoreLogs() {
    Flixel.log = savedLog;
  }

  @Test
  void theBuiltInShadersAreSharedAndValid() {
    assertSame(FlixelShader3d.unlit(), FlixelShader3d.unlit());
    assertSame(FlixelShader3d.lit(), FlixelShader3d.lit());
    assertTrue(FlixelShader3d.unlit().isValid());
    assertTrue(FlixelShader3d.lit().isValid());
    assertFalse(FlixelShader3d.lit().hasUniforms());
    assertEquals(FlixelWgsl3d.DEFAULT_VERTEX_ENTRY, FlixelShader3d.lit().getVertexEntry());
  }

  @Test
  void aShaderWithAUniformStructIsLaidOutByName() {
    FlixelShader3d shader = new FlixelShader3d(TestShaders.TINT, "tint");
    assertTrue(shader.isValid());
    assertTrue(shader.hasUniforms());
    assertEquals(32, shader.getLayout().getSize());
    assertEquals(16, shader.getLayout().getOffset(shader.getLayout().find("tint")));
    assertEquals("tint", shader.getLabel());
    assertSame(TestShaders.TINT, shader.getSource());
  }

  @Test
  void aCustomVertexEntryIsUsedWhenTheFileDefinesOne() {
    assertEquals(FlixelWgsl3d.VERTEX_ENTRY, new FlixelShader3d(TestShaders.WAVE).getVertexEntry());
  }

  @Test
  void aFileWithoutFsMainOrWithAnUnreadableUniformIsInvalid() {
    assertFalse(new FlixelShader3d("@vertex fn vs_main() {}").isValid());
    FlixelShader3d weird = new FlixelShader3d("""
        @group(1) @binding(0) var<uniform> params: NoSuchType;
        @fragment fn fs_main() -> @location(0) vec4f { return vec4f(1.0); }
        """);
    assertFalse(weird.isValid());
    assertFalse(weird.hasUniforms());
  }

  @Test
  void loadingReadsTheFileAndAMissingFileGivesAnInvalidShader() {
    FlixelShader3d loaded = FlixelShader3d.load(TestShaders.file("shaders/3d/tint.wgsl", TestShaders.TINT));
    assertTrue(loaded.isValid());
    assertEquals("shaders/3d/tint.wgsl", loaded.getLabel());
    FlixelShader3d missing = FlixelShader3d.load(TestShaders.file("shaders/3d/nope.wgsl", null));
    assertFalse(missing.isValid());
  }

  @Test
  void everyShaderGetsItsOwnId() {
    assertNotEquals(new FlixelShader3d(TestShaders.TINT).getId(), new FlixelShader3d(TestShaders.TINT).getId());
  }

  @Test
  void destroyingACustomShaderMakesItInvalidButABuiltInOneStaysUsable() {
    FlixelShader3d shader = new FlixelShader3d(TestShaders.TINT);
    shader.destroy();
    assertTrue(shader.isDestroyed());
    assertFalse(shader.isValid());
    FlixelShader3d.unlit().destroy();
    assertTrue(FlixelShader3d.unlit().isValid());
  }
}
