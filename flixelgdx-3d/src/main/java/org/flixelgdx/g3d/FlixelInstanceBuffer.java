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

import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuBuffer;
import io.github.stringdotjar.jwebgpu.GpuBufferDescriptor;
import io.github.stringdotjar.jwebgpu.GpuBufferUsage;
import io.github.stringdotjar.jwebgpu.GpuDevice;
import io.github.stringdotjar.jwebgpu.GpuQueue;

import java.util.Arrays;

/**
 * The per-instance data of an instanced draw, kept on the CPU and copied into a GPU vertex buffer that steps once per
 * instance.
 *
 * <p>Think of a spreadsheet with one row per tree of a forest: every row holds the same columns (where the tree
 * stands, how it is turned, its color), and the GPU reads one row for each copy of the mesh it draws. When a few rows
 * change, only the rows between the first and the last changed one are copied to the GPU again.
 *
 * <p>The rows live in one float array that only grows, doubling when it is full, so adding instances one by one costs
 * a copy only now and then. The GPU buffer is as large as the array; it is created again (and filled with every row)
 * only when the array grew past it or the device changed. Nothing is allocated while drawing.
 */
final class FlixelInstanceBuffer {

  /** The kind of a buffer that places copies of a mesh: three rows of a matrix and a tint per instance. */
  static final int KIND_MODEL = 0;

  /** The kind of a buffer that holds the sprites of a sprite batch: an anchor, a rectangle, a frame and a tint. */
  static final int KIND_SPRITE = 1;

  private static final int INITIAL_CAPACITY = 16;

  // Every byte written to the GPU since the buffer was created; tests read it to check that only changes are sent.
  private long uploadedBytes;

  /**
   * The billboard axes of a sprite batch draw, three columns of three floats (right, up and the picture's normal),
   * written into the normal matrix of the object uniform. Set by the batch right before it draws; unused for models.
   */
  final float[] axes = new float[9];
  private final int floats;
  private final int kind;
  private float[] data;
  @Nullable
  private GpuBuffer buffer;
  private int count;
  private int gpuCapacity;
  private int generation;
  // The rows that changed since the last upload, from dirtyStart (inclusive) to dirtyEnd (exclusive).
  private int dirtyStart = Integer.MAX_VALUE;
  private int dirtyEnd;

  private boolean destroyed;

  /**
   * Creates an empty buffer.
   *
   * @param floats How many floats one instance takes.
   * @param kind {@link #KIND_MODEL} or {@link #KIND_SPRITE}.
   */
  FlixelInstanceBuffer(int floats, int kind) {
    this.floats = floats;
    this.kind = kind;
    this.data = new float[floats * INITIAL_CAPACITY];
  }

  /**
   * Makes room for at least a number of instances, growing the array to twice its size (or more) when it is too
   * small. The rows already written are kept.
   *
   * @param instances How many instances must fit.
   */
  void ensureCapacity(int instances) {
    int capacity = getCapacity();
    if (instances <= capacity) {
      return;
    }
    data = Arrays.copyOf(data, Math.max(instances, capacity * 2) * floats);
  }

  /**
   * Adds one instance at the end, making room for it first when needed. Its row is not written; the caller fills it
   * with {@link #getData()} and {@link #markChanged(int)}.
   *
   * @return The index of the new instance.
   */
  int add() {
    ensureCapacity(count + 1);
    return count++;
  }

  /**
   * Removes an instance by moving the last one into its place, so the rows stay packed.
   *
   * @param index The instance to remove.
   * @return The index the last instance had before it moved, which is {@code index} itself when the last instance was
   *     removed.
   */
  int removeSwap(int index) {
    int last = --count;
    if (index != last) {
      System.arraycopy(data, last * floats, data, index * floats, floats);
      markChanged(index);
    }
    return last;
  }

  /** Removes every instance. The array and the GPU buffer are kept for the next ones. */
  void clear() {
    count = 0;
    dirtyStart = Integer.MAX_VALUE;
    dirtyEnd = 0;
  }

  /**
   * Remembers that the row of an instance changed, so the next upload sends it.
   *
   * @param index The instance whose row changed.
   */
  void markChanged(int index) {
    dirtyStart = Math.min(dirtyStart, index);
    dirtyEnd = Math.max(dirtyEnd, index + 1);
  }

  /** Remembers that every row changed, so the next upload sends all of them. */
  void markAllChanged() {
    if (count > 0) {
      dirtyStart = 0;
      dirtyEnd = count;
    }
  }

  /**
   * Makes sure the GPU buffer exists on the given device and holds every row, copying only the rows that changed
   * since the last upload. A new buffer, made when the device changed or the array outgrew the old buffer, gets every
   * row at once.
   *
   * @param device The device to create the buffer on.
   * @param queue The queue to copy the rows through.
   * @param deviceGeneration The renderer's device generation, which changes after a device loss.
   * @param descriptor A reusable descriptor to fill.
   * @return {@code true} when the buffer is ready to draw from.
   */
  boolean upload(GpuDevice device, GpuQueue queue, int deviceGeneration, GpuBufferDescriptor descriptor) {
    if (destroyed || count == 0) {
      return false;
    }
    if (buffer == null || generation != deviceGeneration || gpuCapacity < count) {
      releaseBuffer();
      int capacity = getCapacity();
      descriptor.reset();
      descriptor.label = "flixel3d instances";
      descriptor.usage = GpuBufferUsage.VERTEX | GpuBufferUsage.COPY_DST;
      descriptor.size = (long) capacity * floats * 4L;
      buffer = device.createBuffer(descriptor);
      if (buffer == null) {
        return false;
      }
      gpuCapacity = capacity;
      generation = deviceGeneration;
      dirtyStart = 0;
      dirtyEnd = count;
    }
    int end = Math.min(dirtyEnd, count);
    if (dirtyStart < end) {
      int length = (end - dirtyStart) * floats;
      queue.writeBuffer(buffer, (long) dirtyStart * floats * 4L, data, dirtyStart * floats, length);
      uploadedBytes += length * 4L;
    }
    dirtyStart = Integer.MAX_VALUE;
    dirtyEnd = 0;
    return true;
  }

  /** Frees the GPU buffer for good. A destroyed buffer never uploads again. */
  void destroy() {
    destroyed = true;
    releaseBuffer();
  }

  private void releaseBuffer() {
    if (buffer != null) {
      buffer.release();
      buffer = null;
    }
    gpuCapacity = 0;
  }

  /** Returns how many instances can be held before the array grows. */
  int getCapacity() {
    return data.length / floats;
  }

  /** Returns the GPU buffer of the last upload, or {@code null} before the first one. */
  @Nullable
  GpuBuffer getBuffer() {
    return buffer;
  }

  /** Returns the array that holds the rows; {@link #getFloats()} floats per instance. It is replaced when it grows. */
  float[] getData() {
    return data;
  }

  /** Returns how many instances the GPU buffer holds, or 0 before the first upload. */
  int getGpuCapacity() {
    return gpuCapacity;
  }

  /** Returns the first changed row that is waiting for an upload, or {@link Integer#MAX_VALUE} when none is. */
  int getDirtyStart() {
    return dirtyStart;
  }

  /** Returns the row after the last changed one that is waiting for an upload, or 0 when none is. */
  int getDirtyEnd() {
    return dirtyEnd;
  }

  long getUploadedBytes() {
    return uploadedBytes;
  }

  int getCount() {
    return count;
  }

  int getFloats() {
    return floats;
  }

  int getKind() {
    return kind;
  }

  boolean isDestroyed() {
    return destroyed;
  }
}
