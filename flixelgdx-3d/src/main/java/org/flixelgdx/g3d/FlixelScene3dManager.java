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
import org.flixelgdx.backend.gpu.FlixelGpuGraphics;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.graphics.FlixelBatch;
import org.flixelgdx.graphics.FlixelGraphicsManager;
import org.flixelgdx.manager.FlixelManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuCommandEncoder;

/**
 * The manager that renders every 3D scene once per frame, before the 2D cameras draw.
 *
 * <p>It is added to {@code Flixel.managers} the first time a {@link FlixelScene3d} is created, so a game never has
 * to register it. Its draw hook runs just before the framework's render manager ({@link #ORDER}), which is where the
 * framework's WebGPU renderer allows outside code to record its own passes: the 3D work lands in the frame before
 * any camera samples the scenes' color targets.
 */
final class FlixelScene3dManager implements FlixelManager {

  /** The manager's order: just before the render manager, so the scenes are ready before any camera draws. */
  static final int ORDER = FlixelManager.ORDER_RENDER - 50;

  /** How many frames a scene may go without being drawn by a 2D camera before it stops being rendered. */
  static final int IDLE_FRAMES = 2;

  @Nullable
  private static FlixelScene3dManager instance;

  private long frame;

  private final FlixelArray<FlixelScene3d> scenes = new FlixelArray<>(FlixelScene3d[]::new);
  private final FlixelRenderer3d renderer = new FlixelRenderer3d();

  private FlixelScene3dManager() {}

  /**
   * Returns the manager, creating it and adding it to {@code Flixel.managers} the first time.
   *
   * @return The manager.
   */
  @NotNull
  static FlixelScene3dManager get() {
    FlixelScene3dManager current = instance;
    if (current == null) {
      current = new FlixelScene3dManager();
      instance = current;
      Flixel.managers.add(current);
    }
    return current;
  }

  void add(@NotNull FlixelScene3d scene) {
    if (!scenes.contains(scene, true)) {
      scenes.add(scene);
    }
  }

  void remove(@NotNull FlixelScene3d scene) {
    scenes.removeValue(scene, true);
  }

  @Override
  public void draw(@NotNull FlixelBatch batch) {
    frame++;
    render(Flixel.graphics);
  }

  /**
   * Renders every scene that should be rendered this frame through one external pass of the WebGPU renderer, and
   * always gives the command encoder back, even when a scene throws.
   *
   * @param graphics The active graphics backend. Anything but a {@link FlixelGpuGraphics} with an active frame
   *     renders nothing.
   */
  void render(@NotNull FlixelGraphicsManager graphics) {
    if (!(graphics instanceof FlixelGpuGraphics gpu) || !gpu.isFrameActive() || gpu.isExternalPassActive()) {
      return;
    }
    if (!hasWork() || !renderer.beginFrame(gpu)) {
      return;
    }
    GpuCommandEncoder encoder = gpu.beginExternalPass();
    try {
      FlixelScene3d[] items = scenes.begin();
      try {
        for (int i = 0, n = scenes.getSize(); i < n; i++) {
          FlixelScene3d scene = items[i];
          if (scene.shouldRender(frame)) {
            renderer.renderScene(scene, encoder);
          }
        }
      } finally {
        scenes.end();
      }
    } finally {
      gpu.endExternalPass();
    }
  }

  private boolean hasWork() {
    for (int i = 0, n = scenes.getSize(); i < n; i++) {
      if (scenes.get(i).shouldRender(frame)) {
        return true;
      }
    }
    return false;
  }

  /** Frees every GPU object of the 3D renderer when the game closes, and forgets the scenes. */
  @Override
  public void destroy() {
    renderer.dispose();
    scenes.clear();
    if (instance == this) {
      instance = null;
    }
  }

  @Override
  public int getOrder() {
    return ORDER;
  }

  @NotNull
  @Override
  public String getName() {
    return "flixelgdx3d.scenes";
  }

  /**
   * Returns the manager if one was created, without creating it.
   *
   * @return The manager, or {@code null}.
   */
  @Nullable
  static FlixelScene3dManager peek() {
    return instance;
  }

  long getFrame() {
    return frame;
  }

  @NotNull
  FlixelRenderer3d getRenderer() {
    return renderer;
  }

  @NotNull
  FlixelArray<FlixelScene3d> getScenes() {
    return scenes;
  }
}
