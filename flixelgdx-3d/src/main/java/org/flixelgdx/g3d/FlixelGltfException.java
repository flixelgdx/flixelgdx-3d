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

import org.flixelgdx.file.FlixelFile;
import org.jetbrains.annotations.NotNull;

/**
 * Thrown when a glTF model file cannot be loaded because it is broken or needs something FlixelGDX 3D does not
 * support.
 *
 * <p>The message always starts with the path of the file, so a game that loads many models can tell which one failed
 * and why, for example {@code Could not load the glTF file 'models/car.glb': it requires the extension
 * 'KHR_draco_mesh_compression', which is not supported}.
 *
 * @see FlixelModel#loadModel(FlixelFile)
 * @see FlixelModelData
 */
public class FlixelGltfException extends RuntimeException {

  /**
   * Creates the exception.
   *
   * @param message What went wrong, including the file's path.
   */
  public FlixelGltfException(@NotNull String message) {
    super(message);
  }
}
