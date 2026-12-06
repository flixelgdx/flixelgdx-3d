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

/**
 * The contract every 3D object implements: the full {@link IFlixelBasic} lifecycle (update, draw, kill, revive,
 * visibility and destroy), marked as belonging to 3D space.
 *
 * <p>3D objects only live inside a 3D scene, which only accepts this type. That is what this interface is for:
 * it lets the scene, and {@link FlixelGroup3d}, reject 2D objects at compile time, the same way a 2D state accepts
 * any {@link IFlixelBasic}.
 *
 * <p>Extend {@link FlixelBasic3d} (or {@link FlixelObject3d} for something with a position) when you want the
 * default implementation. Implement this interface yourself only when you need a custom base class.
 *
 * <p>The interface adds no methods yet. The 3D draw call is part of the renderer, which comes with the 3D scene,
 * and it will be added here then.
 *
 * @see FlixelBasic3d
 * @see FlixelObject3d
 */
public interface IFlixelBasic3d extends IFlixelBasic {
}
