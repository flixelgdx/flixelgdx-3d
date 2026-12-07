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

import com.sun.management.ThreadMXBean;

import org.flixelgdx.Flixel;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.graphics.FlixelFrame;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelNoopTexture;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelSpriteBatch3dTest {

  private static final float EPSILON = 1e-4f;

  private static FlixelGraphic graphic(FlixelTexture texture) {
    return new FlixelGraphic(Flixel.assets, "test://batch", texture);
  }

  private static FlixelSpriteBatch3d batch() {
    return new FlixelSpriteBatch3d().loadGraphic(graphic(new FlixelNoopTexture(64, 32)), 32, 32);
  }

  // Places the corner (s, t) of the shared quad with the draw matrix of a single sprite, the reference.
  private static FlixelVector3 spriteCorner(FlixelSprite3d sprite, FlixelCamera3d camera, float s, float t) {
    FlixelMatrix m = new FlixelMatrix();
    assertTrue(sprite.getDrawMatrix(camera, m));
    return new FlixelVector3(s, t, 0f).transformPoint(m);
  }

  @Test
  void everyBillboardModePlacesCornersLikeASingleSprite() {
    FlixelCamera3d camera = new FlixelCamera3d();
    camera.setPosition(3f, 4f, 6f).lookAt(0f, 1f, 0f);
    FlixelVector3 corner = new FlixelVector3();
    for (FlixelSprite3d.Billboard mode : FlixelSprite3d.Billboard.values()) {
      for (boolean flip : new boolean[] { false, true }) {
        FlixelSpriteBatch3d batch = batch().setBillboard(mode).setAnchor(0.25f, 0.1f).setPixelsPerUnit(16f);
        batch.setPosition(1f, -1f, 2f);
        if (mode == FlixelSprite3d.Billboard.NONE) {
          batch.setAngles(10f, 30f, 0f);
          batch.setScale(2f);
        }
        batch.addSprite(0f, 0f, 0f);
        int index = batch.addSprite(0.5f, 1f, -2f, 1);
        batch.setSpriteScale(index, 2f, 3f).setSpriteFlip(index, flip, !flip);
        FlixelSprite3d sprite = new FlixelSprite3d().loadGraphic(graphic(new FlixelNoopTexture(64, 32)), 32, 32)
            .setBillboard(mode).setAnchor(0.25f, 0.1f).setPixelsPerUnit(16f);
        sprite.animation.add("one", new int[] { 1 }, 1, false);
        sprite.animation.play("one");
        sprite.flip(flip, !flip);
        if (mode == FlixelSprite3d.Billboard.NONE) {
          sprite.setAngles(10f, 30f, 0f);
          FlixelVector3 anchor = new FlixelVector3(0.5f, 1f, -2f).transformPoint(batch.getWorldMatrix());
          sprite.setPosition(anchor.x, anchor.y, anchor.z).setScale(4f, 6f, 2f);
        } else {
          sprite.setPosition(1.5f, 0f, 0f).setScale(2f, 3f, 1f);
        }
        for (float s = 0f; s <= 1f; s += 1f) {
          for (float t = 0f; t <= 1f; t += 1f) {
            assertTrue(batch.getSpriteCorner(index, s, t, camera, corner));
            FlixelVector3 expected = spriteCorner(sprite, camera, s, t);
            String where = mode + " flip " + flip + " corner " + s + ", " + t;
            assertEquals(expected.x, corner.x, EPSILON, where);
            assertEquals(expected.y, corner.y, EPSILON, where);
            assertEquals(expected.z, corner.z, EPSILON, where);
          }
        }
        batch.destroy();
        sprite.destroy();
      }
    }
  }

  @Test
  void spritesAreAddedSetAndReadBackByIndex() {
    FlixelSpriteBatch3d batch = batch();
    assertEquals(2, batch.getFrameCount());
    assertEquals(0, batch.addSprite(1f, 2f, 3f));
    assertEquals(1, batch.addSprite(4f, 5f, 6f, 1));
    assertEquals(2, batch.getSpriteCount());
    assertEquals(1f, batch.getSpriteX(0));
    assertEquals(5f, batch.getSpriteY(1));
    assertEquals(6f, batch.getSpriteZ(1));
    assertEquals(1, batch.getSpriteFrame(1));
    batch.setSpritePosition(0, 7f, 8f, 9f).setSpriteFrame(0, 1).setSpriteFlip(0, true, false);
    assertEquals(9f, batch.getSpriteZ(0));
    assertEquals(1, batch.getSpriteFrame(0));
    assertTrue(batch.isSpriteFlipX(0));
    assertFalse(batch.isSpriteFlipY(0));
    FlixelColor color = batch.getSpriteColor(0, new FlixelColor());
    assertEquals(1f, color.getAlpha(), "new sprites are white");
    batch.setSpriteColor(0, FlixelColor.BLUE);
    assertEquals(0f, batch.getSpriteColor(0, color).getRed());
    assertEquals(1, batch.removeSprite(0));
    assertEquals(4f, batch.getSpriteX(0), "the last sprite moved into the hole");
    assertEquals(1, batch.getSpriteFrame(0));
    batch.clearSprites();
    assertEquals(0, batch.getSpriteCount());
    assertThrows(IndexOutOfBoundsException.class, () -> batch.getSpriteX(0));
    assertThrows(IllegalArgumentException.class, () -> batch.ensureCapacity(-2));
    assertThrows(IllegalArgumentException.class, () -> batch.setPixelsPerUnit(0f));
    batch.destroy();
  }

  @Test
  void changingOneSpriteMarksOnlyItsRowAndTheArraysGrowOnlyWhenFull() {
    FlixelSpriteBatch3d batch = batch().ensureCapacity(64);
    int capacity = batch.getCapacity();
    for (int i = 0; i < capacity; i++) {
      batch.addSprite(i, 0f, 0f);
    }
    assertEquals(capacity, batch.getCapacity());
    batch.addSprite(0f, 0f, 0f);
    assertEquals(capacity * 2, batch.getCapacity());
    FlixelInstanceBuffer rows = batch.getInstances();
    rows.clear();
    for (int i = 0; i < 10; i++) {
      rows.add();
    }
    batch.setSpriteFrame(5, 1);
    assertEquals(5, rows.getDirtyStart());
    assertEquals(6, rows.getDirtyEnd());
    batch.setAnchor(0f, 0f);
    assertEquals(0, rows.getDirtyStart(), "a new anchor writes every sprite");
    assertEquals(10, rows.getDirtyEnd());
    batch.destroy();
  }

  @Test
  void aFrameOutsideTheSheetShowsNothingAndFramesMustShareOneTexture() {
    FlixelTexture texture = new FlixelNoopTexture(64, 32);
    FlixelArray<FlixelFrame> frames = new FlixelArray<>(FlixelFrame[]::new);
    frames.add(new FlixelFrame(texture, 0, 0, 16, 16));
    frames.add(new FlixelFrame(new FlixelNoopTexture(8, 8), 0, 0, 8, 8));
    FlixelSpriteBatch3d batch = new FlixelSpriteBatch3d();
    FlixelGraphic sheet = graphic(texture);
    assertThrows(IllegalArgumentException.class, () -> batch.loadFrames(sheet, frames));
    frames.pop();
    batch.loadFrames(sheet, frames);
    assertSame(sheet, batch.getGraphic());
    int index = batch.addSprite(0f, 0f, 0f, 3);
    float[] rows = batch.getInstances().getData();
    assertEquals(0f, rows[index * FlixelSpriteBatch3d.FLOATS + 5], "no width");
    batch.setSpriteFrame(index, 0);
    assertEquals(0.16f, rows[index * FlixelSpriteBatch3d.FLOATS + 5], EPSILON);
    batch.destroy();
    assertNull(batch.getGraphic());
  }

  @Test
  void theWholeBatchIsOneDrawAndIsCulledAsAWhole() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    scene.getCamera().setPosition(0f, 1f, 10f).lookAt(0f, 1f, 0f);
    FlixelSpriteBatch3d batch = batch();
    for (int i = 0; i < 300; i++) {
      batch.addSprite(i % 20 - 10f, 0f, -(i / 20f), i % 2);
    }
    scene.add(batch);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    renderer.countScene(scene);
    assertEquals(1, renderer.drawLog.getSize());
    assertSame(batch.getMaterial(), renderer.drawLog.get(0));
    batch.setPosition(0f, 0f, 500f);
    renderer.drawLog.clear();
    renderer.countScene(scene);
    assertEquals(0, renderer.drawLog.getSize(), "the batch is behind the camera");
    assertEquals(1, scene.getCulledCount());
    scene.destroy();
  }

  @Test
  void theMaterialCanBeLitBlendedOrReplaced() {
    FlixelSpriteBatch3d batch = batch();
    FlixelMaterial first = batch.getMaterial();
    assertEquals(FlixelMaterial.AlphaMode.MASK, first.getAlphaMode());
    assertTrue(first.isDoubleSided());
    batch.setAlphaMode(FlixelMaterial.AlphaMode.BLEND).setLit(true);
    assertNotSame(first, batch.getMaterial());
    assertTrue(first.isDestroyed());
    assertSame(FlixelShader3d.lit(), batch.getMaterial().getShader());
    assertEquals(FlixelMaterial.AlphaMode.BLEND, batch.getMaterial().getAlphaMode(), "the settings carry over");
    batch.setLit(true);
    FlixelMaterial own = FlixelMaterial.unlit(FlixelColor.WHITE);
    batch.setMaterial(own).setAntialiasing(true);
    assertTrue(batch.isAntialiasing());
    assertEquals(FlixelSprite3d.Billboard.CYLINDRICAL, batch.getBillboard());
    assertEquals(0.5f, batch.getAnchorX());
    assertEquals(0f, batch.getAnchorY());
    assertEquals(FlixelSprite3d.DEFAULT_PIXELS_PER_UNIT, batch.getPixelsPerUnit());
    batch.getColor().setAlpha(0.5f);
    batch.destroy();
    assertFalse(own.isDestroyed(), "a material that was given is never destroyed");
  }

  @Test
  void movingAndAnimatingThousandsOfSpritesEveryFrameAllocatesNothing() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelSpriteBatch3d batch = batch().ensureCapacity(5000);
    for (int i = 0; i < 5000; i++) {
      batch.addSprite(i % 50, 0f, -(i / 50f));
    }
    scene.add(batch);
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    for (int frame = 0; frame < 20; frame++) {
      animate(batch, frame);
      renderer.countScene(scene);
    }
    ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    long before = bean.getCurrentThreadAllocatedBytes();
    for (int frame = 0; frame < 30; frame++) {
      animate(batch, frame);
      renderer.countScene(scene);
    }
    long used = bean.getCurrentThreadAllocatedBytes() - before;
    assertEquals(1, scene.getDrawnCount());
    assertTrue(used < 4096, "30 frames of 5000 moving sprites allocated " + used + " bytes");
    scene.destroy();
  }

  private static void animate(FlixelSpriteBatch3d batch, int frame) {
    for (int i = 0, n = batch.getSpriteCount(); i < n; i++) {
      batch.setSpritePosition(i, i % 50, frame * 0.01f, -(i / 50f)).setSpriteFrame(i, (frame + i) % 2);
    }
  }
}
