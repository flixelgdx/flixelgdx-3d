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

import org.flixelgdx.functional.IFlixelBasic;
import org.flixelgdx.graphics.FlixelBatch;
import org.jetbrains.annotations.NotNull;

/**
 * The contract every 3D object implements: the full {@link IFlixelBasic} lifecycle (update, draw, kill, revive,
 * visibility and destroy), marked as belonging to 3D space, plus {@link #draw3d(FlixelRenderer3d)}, the 3D draw call.
 *
 * <p>3D objects only live inside a 3D scene, which only accepts this type. That is what this interface is for:
 * it lets the scene, and {@link FlixelGroup3d}, reject 2D objects at compile time, the same way a 2D state accepts
 * any {@link IFlixelBasic}.
 *
 * <p>Extend {@link FlixelBasic3d} (or {@link FlixelObject3d} for something with a position, or {@link FlixelModel}
 * for something drawn from a mesh) when you want the default implementation. Implement this interface yourself only
 * when you need a custom base class.
 *
 * @see FlixelBasic3d
 * @see FlixelObject3d
 */
public interface IFlixelBasic3d extends IFlixelBasic {

  /**
   * Draws this object into the 3D scene it belongs to.
   *
   * <p>It is the 3D twin of {@link IFlixelBasic#draw(FlixelBatch)}: once per frame, the scene calls it on every child
   * that exists and is visible, and a group passes it on to its own members. Instead of a 2D batch it receives the
   * scene's {@link FlixelRenderer3d}, which draws meshes with a material at a place in the world. The scene renders
   * once per frame, no matter how many 2D cameras show it.
   *
   * <p>Most objects never override this, because {@link FlixelModel} already draws its mesh. Override it to draw
   * something else, for example several meshes that move together:
   *
   * <pre>{@code
   * @Override
   * public void draw3d(FlixelRenderer3d renderer) {
   *   renderer.drawMesh(bodyMesh, paint, getWorldMatrix(), isWorldMirrored());
   *   renderer.drawMesh(wheelMesh, rubber, wheelMatrix); // A matrix kept in a field and updated in update().
   * }
   * }</pre>
   *
   * <p>When a light of the scene casts shadows ({@link FlixelLight#setCastShadows(boolean)}), the scene calls it twice
   * per frame: first to draw the shadow map, while {@link FlixelRenderer3d#isShadowPass()} returns {@code true}, then
   * to draw the scene itself. Draw the same meshes both times; skip the first call to cast no shadow.
   *
   * <p>Like {@code draw(batch)}, this runs every frame, so it must not create objects.
   *
   * @param renderer The scene's renderer, valid only during this call.
   */
  void draw3d(@NotNull FlixelRenderer3d renderer);
}
