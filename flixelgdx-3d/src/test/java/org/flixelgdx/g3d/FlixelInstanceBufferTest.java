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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelInstanceBufferTest {

  @Test
  void theArrayGrowsOnlyWhenItIsFullAndKeepsTheRows() {
    FlixelInstanceBuffer buffer = new FlixelInstanceBuffer(4, FlixelInstanceBuffer.KIND_MODEL);
    int capacity = buffer.getCapacity();
    float[] first = buffer.getData();
    for (int i = 0; i < capacity; i++) {
      assertEquals(i, buffer.add());
      buffer.getData()[i * 4] = i;
    }
    assertSame(first, buffer.getData(), "filling the array does not grow it");
    buffer.add();
    assertEquals(capacity * 2, buffer.getCapacity(), "a full array doubles");
    for (int i = 0; i < capacity; i++) {
      assertEquals(i, buffer.getData()[i * 4]);
    }
    float[] grown = buffer.getData();
    buffer.ensureCapacity(capacity + 3);
    assertSame(grown, buffer.getData(), "asking for less than the capacity changes nothing");
    buffer.ensureCapacity(capacity * 5);
    assertEquals(capacity * 5, buffer.getCapacity(), "asking for more than double grows to exactly that");
    assertEquals(capacity + 1, buffer.getCount());
  }

  @Test
  void changedRowsAreTrackedAsOneRange() {
    FlixelInstanceBuffer buffer = new FlixelInstanceBuffer(16, FlixelInstanceBuffer.KIND_MODEL);
    for (int i = 0; i < 10; i++) {
      buffer.add();
    }
    assertEquals(Integer.MAX_VALUE, buffer.getDirtyStart());
    assertEquals(0, buffer.getDirtyEnd());
    buffer.markChanged(6);
    buffer.markChanged(3);
    assertEquals(3, buffer.getDirtyStart());
    assertEquals(7, buffer.getDirtyEnd());
    buffer.markAllChanged();
    assertEquals(0, buffer.getDirtyStart());
    assertEquals(10, buffer.getDirtyEnd());
    buffer.clear();
    assertEquals(0, buffer.getCount());
    assertEquals(Integer.MAX_VALUE, buffer.getDirtyStart(), "clearing forgets the changes");
    buffer.markAllChanged();
    assertEquals(Integer.MAX_VALUE, buffer.getDirtyStart(), "an empty buffer has nothing to send");
  }

  @Test
  void removingMovesTheLastRowIntoTheHole() {
    FlixelInstanceBuffer buffer = new FlixelInstanceBuffer(2, FlixelInstanceBuffer.KIND_SPRITE);
    for (int i = 0; i < 4; i++) {
      buffer.add();
      buffer.getData()[i * 2] = i;
      buffer.getData()[i * 2 + 1] = i * 10;
    }
    assertEquals(3, buffer.removeSwap(1));
    assertEquals(3, buffer.getCount());
    assertEquals(3f, buffer.getData()[2]);
    assertEquals(30f, buffer.getData()[3]);
    assertEquals(1, buffer.getDirtyStart());
    assertEquals(2, buffer.getDirtyEnd());
    buffer.clear();
    buffer.add();
    buffer.add();
    assertEquals(1, buffer.removeSwap(1), "the last instance needs no move");
    assertEquals(Integer.MAX_VALUE, buffer.getDirtyStart());
    assertEquals(FlixelInstanceBuffer.KIND_SPRITE, buffer.getKind());
    assertEquals(2, buffer.getFloats());
  }

  @Test
  void aBufferWithoutAGpuHasNothingToUpload() {
    FlixelInstanceBuffer buffer = new FlixelInstanceBuffer(16, FlixelInstanceBuffer.KIND_MODEL);
    assertFalse(buffer.upload(null, null, 1, null), "an empty buffer is never drawn");
    assertNull(buffer.getBuffer());
    assertEquals(0, buffer.getGpuCapacity());
    buffer.add();
    buffer.destroy();
    assertTrue(buffer.isDestroyed());
    assertFalse(buffer.upload(null, null, 1, null), "a destroyed buffer is never drawn");
    assertEquals(0L, buffer.getUploadedBytes());
  }
}
