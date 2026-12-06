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

import org.flixelgdx.g3d.math.FlixelQuaternion;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class FlixelModelTest {

  @Test
  void aModelDrawsItsMeshWithItsMaterialOnlyWhenItHasBothAndIsVisible() {
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = FlixelMaterial.unlit(FlixelColor.RED);
    FlixelModel model = new FlixelModel(mesh, material);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount());
    model.setVisible(false);
    model.draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "a hidden model draws nothing");
    model.setVisible(true);
    model.setMesh(null).draw3d(renderer);
    model.setMesh(mesh).setMaterial(null).draw3d(renderer);
    assertEquals(1, renderer.getDrawCount(), "a model without a mesh or a material draws nothing");
  }

  @Test
  void typedSettersKeepTheChainOnTheModel() {
    FlixelModel model = new FlixelModel(null, null, 1f, 2f, 3f)
        .setPosition(1f, 2f, 3f)
        .setX(4f)
        .setY(5f)
        .setZ(6f)
        .translate(1f, 1f, 1f)
        .setScale(2f)
        .setScale(2f, 2f, 2f)
        .setRotation(new FlixelQuaternion())
        .rotate(0f, 1f, 0f, 45f)
        .rotateRad(0f, 1f, 0f, 0f)
        .setAngles(0f, 10f, 0f)
        .setAnglesRad(0f, 0f, 0f)
        .setAngleX(1f)
        .setAngleXRad(0f)
        .setAngleY(2f)
        .setAngleYRad(0f)
        .setAngleZ(3f)
        .setAngleZRad(0f)
        .setVelocity(1f, 0f, 0f)
        .lookAt(0f, 0f, 0f);
    assertEquals(5f, model.getX());
    assertEquals(2f, model.getScaleY());
    assertEquals(1f, model.getVelocityX());
  }

  @Test
  void destroyingLetsGoOfTheSharedMeshAndMaterialWithoutDestroyingThem() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    FlixelMaterial material = new FlixelMaterial();
    FlixelModel model = new FlixelModel(mesh, material);
    assertSame(mesh, model.getMesh());
    assertSame(material, model.getMaterial());
    model.destroy();
    assertNull(model.getMesh());
    assertNull(model.getMaterial());
    assertEquals(false, mesh.isDestroyed());
    assertEquals(false, material.isDestroyed());
  }
}
