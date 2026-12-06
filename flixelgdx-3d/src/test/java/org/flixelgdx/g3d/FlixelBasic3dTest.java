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
import org.flixelgdx.backend.FlixelRuntimeDevice;
import org.flixelgdx.backend.FlixelRuntimeMode;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.logging.FlixelDefaultLogger;
import org.flixelgdx.logging.FlixelLogLevel;
import org.flixelgdx.logging.FlixelLogMode;
import org.flixelgdx.logging.FlixelLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelBasic3dTest {

  private final FlixelArray<String> warnings = new FlixelArray<>(String[]::new);
  private FlixelRuntimeDevice savedRuntime;
  private FlixelLogger savedLog;

  @BeforeEach
  void captureLogs() {
    savedRuntime = Flixel.runtime;
    savedLog = Flixel.log;
    FlixelDefaultLogger logger = new FlixelDefaultLogger(FlixelLogMode.SIMPLE);
    logger.setConsoleSink(null);
    logger.addSink(entry -> {
      if (entry.getLevel() == FlixelLogLevel.WARN) {
        warnings.add(entry.getMessage().toString());
      }
    });
    Flixel.log = logger;
  }

  @AfterEach
  void restore() {
    Flixel.runtime = savedRuntime;
    Flixel.log = savedLog;
  }

  private static void useMode(FlixelRuntimeMode mode) {
    Flixel.runtime = new FlixelRuntimeDevice() {
      @Override
      public FlixelRuntimeMode getMode() {
        return mode;
      }
    };
  }

  private static final class DebugProbe extends FlixelBasic3d {
  }

  private static final class OtherDebugProbe extends FlixelBasic3d {
  }

  private static final class ReleaseProbe extends FlixelBasic3d {
  }

  @Test
  void drawWarnsOncePerClassInDebugMode() {
    useMode(FlixelRuntimeMode.DEBUG);
    DebugProbe first = new DebugProbe();
    first.draw(null);
    first.draw(null);
    new DebugProbe().draw(null);
    assertEquals(1, warnings.getSize());
    assertTrue(warnings.get(0).contains("DebugProbe"));
    assertTrue(warnings.get(0).contains("FlixelScene3d"));
    new OtherDebugProbe().draw(null);
    assertEquals(2, warnings.getSize());
    assertTrue(warnings.get(1).contains("OtherDebugProbe"));
  }

  @Test
  void drawStaysQuietInReleaseMode() {
    useMode(FlixelRuntimeMode.RELEASE);
    new ReleaseProbe().draw(null);
    assertEquals(0, warnings.getSize());
  }

  @Test
  void idsAreUnique() {
    assertNotEquals(new ReleaseProbe().id, new ReleaseProbe().id);
  }

  @Test
  void killReviveAndToggles() {
    FlixelBasic3d b = new ReleaseProbe();
    assertTrue(b.isExists());
    assertFalse(b.isKilled());
    b.kill();
    assertFalse(b.alive);
    assertFalse(b.isExists());
    assertTrue(b.isKilled());
    b.revive();
    assertTrue(b.alive);
    assertTrue(b.isExists());
    b.toggleKilled();
    assertTrue(b.isKilled());
    b.toggleKilled();
    assertFalse(b.isKilled());
    b.setKilled(true);
    assertTrue(b.isKilled());
    b.setKilled(false);
    assertFalse(b.isKilled());
    b.setExists(false);
    assertFalse(b.isExists());
    b.setActive(false);
    assertFalse(b.isActive());
    b.setVisible(false);
    assertFalse(b.isVisible());
    b.toggleVisible();
    assertTrue(b.isVisible());
  }

  @Test
  void destroyResetsTheFlags() {
    FlixelBasic3d b = new ReleaseProbe();
    b.kill();
    b.visible = false;
    b.destroy();
    assertFalse(b.active);
    assertTrue(b.alive);
    assertFalse(b.exists);
    assertTrue(b.visible);
  }

  @Test
  void toStringNamesTheClassAndId() {
    FlixelBasic3d b = new ReleaseProbe();
    assertEquals("ReleaseProbe(ID=" + b.id + ")", b.toString());
  }
}
