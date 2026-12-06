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

import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelOutlineTest {

  @Test
  void aNewOutlineIsOffBlackAndHasNoThickness() {
    FlixelOutline outline = new FlixelOutline();
    assertFalse(outline.isEnabled());
    assertFalse(outline.isPixels());
    assertEquals(0f, outline.getThickness());
    assertEquals(FlixelColor.BLACK.getRgba8888(), outline.getColor().getRgba8888());
  }

  @Test
  void settingAnOutlineTurnsItOnInMetersOrPixels() {
    FlixelColor red = new FlixelColor(FlixelColor.RED);
    FlixelOutline outline = new FlixelOutline();
    assertSame(outline, outline.set(red, 0.05f));
    red.set(FlixelColor.BLUE);
    assertTrue(outline.isEnabled());
    assertFalse(outline.isPixels());
    assertEquals(0.05f, outline.getThickness());
    assertEquals(FlixelColor.RED.getRgba8888(), outline.getColor().getRgba8888(), "the color was copied");
    assertSame(outline, outline.setPixels(FlixelColor.WHITE, 3f));
    assertTrue(outline.isEnabled());
    assertTrue(outline.isPixels());
    assertEquals(3f, outline.getThickness());
  }

  @Test
  void clearingOrAZeroThicknessTurnsItOff() {
    FlixelOutline outline = new FlixelOutline().set(FlixelColor.RED, 0.1f);
    assertSame(outline, outline.clear());
    assertFalse(outline.isEnabled());
    assertEquals(0.1f, outline.getThickness(), "clearing keeps the thickness");
    outline.set(FlixelColor.RED, 0f);
    assertFalse(outline.isEnabled(), "an outline 0 thick draws nothing");
    outline.setPixels(FlixelColor.RED, 0f);
    assertFalse(outline.isEnabled());
  }

  @Test
  void aBrokenThicknessIsRejectedAndChangesNothing() {
    FlixelOutline outline = new FlixelOutline().set(FlixelColor.RED, 0.1f);
    assertThrows(IllegalArgumentException.class, () -> outline.set(FlixelColor.BLUE, -1f));
    assertThrows(IllegalArgumentException.class, () -> outline.set(FlixelColor.BLUE, Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> outline.setPixels(FlixelColor.BLUE, Float.POSITIVE_INFINITY));
    assertEquals(0.1f, outline.getThickness());
    assertEquals(FlixelColor.RED.getRgba8888(), outline.getColor().getRgba8888());
  }

  @Test
  void copyingAnOutlineCopiesEverySetting() {
    FlixelOutline source = new FlixelOutline().setPixels(FlixelColor.GREEN, 2f);
    FlixelOutline copy = new FlixelOutline();
    assertSame(copy, copy.set(source));
    assertTrue(copy.isEnabled());
    assertTrue(copy.isPixels());
    assertEquals(2f, copy.getThickness());
    assertEquals(FlixelColor.GREEN.getRgba8888(), copy.getColor().getRgba8888());
    source.getColor().set(FlixelColor.RED);
    assertEquals(FlixelColor.GREEN.getRgba8888(), copy.getColor().getRgba8888());
    copy.set(new FlixelOutline());
    assertFalse(copy.isEnabled());
  }

  @Test
  void materialsAndModelsHaveTheirOwnOutline() {
    FlixelMaterial material = FlixelMaterial.toon(FlixelColor.WHITE);
    assertFalse(material.getOutline().isEnabled());
    assertSame(material, material.setOutline(FlixelColor.BLACK, 0.02f));
    assertTrue(material.getOutline().isEnabled());
    assertEquals(0.02f, material.getOutline().getThickness());
    assertSame(material, material.setOutlinePixels(FlixelColor.BLACK, 2f));
    assertTrue(material.getOutline().isPixels());
    assertSame(material, material.clearOutline());
    assertFalse(material.getOutline().isEnabled());
    assertThrows(IllegalArgumentException.class, () -> material.setOutline(FlixelColor.BLACK, -1f));

    FlixelModel model = new FlixelModel();
    assertFalse(model.getOutline().isEnabled());
    assertSame(model, model.setOutline(FlixelColor.RED, 0.1f));
    assertTrue(model.getOutline().isEnabled());
    assertSame(model, model.setOutlinePixels(FlixelColor.RED, 1f));
    assertTrue(model.getOutline().isPixels());
    assertSame(model, model.clearOutline());
    assertFalse(model.getOutline().isEnabled());
    assertThrows(IllegalArgumentException.class, () -> model.setOutlinePixels(FlixelColor.RED, Float.NaN));
  }
}
