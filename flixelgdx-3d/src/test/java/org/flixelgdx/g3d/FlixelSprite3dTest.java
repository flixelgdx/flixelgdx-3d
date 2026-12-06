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
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.graphics.FlixelFrame;
import org.flixelgdx.graphics.FlixelGraphic;
import org.flixelgdx.graphics.FlixelNoopTexture;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelSprite3dTest {

  private static final float EPSILON = 1e-4f;

  private static FlixelGraphic graphic(int width, int height) {
    return new FlixelGraphic(Flixel.assets, "test://sheet", new FlixelNoopTexture(width, height));
  }

  private static FlixelSprite3d sprite(int width, int height, int frameWidth, int frameHeight) {
    return new FlixelSprite3d().loadGraphic(graphic(width, height), frameWidth, frameHeight);
  }

  private static void assertColumn(FlixelMatrix m, int column, float x, float y, float z) {
    assertEquals(x, m.val[column * 4], EPSILON, "column " + column + " x");
    assertEquals(y, m.val[column * 4 + 1], EPSILON, "column " + column + " y");
    assertEquals(z, m.val[column * 4 + 2], EPSILON, "column " + column + " z");
  }

  private static float dot(FlixelMatrix m, int a, int b) {
    return m.val[a * 4] * m.val[b * 4] + m.val[a * 4 + 1] * m.val[b * 4 + 1] + m.val[a * 4 + 2] * m.val[b * 4 + 2];
  }

  @Test
  void theSizeComesFromTheFramePixelsPerUnitAndScale() {
    FlixelSprite3d hero = sprite(64, 32, 32, 32);
    assertEquals(32f, hero.getFrameWidth());
    assertEquals(32f, hero.getFrameHeight());
    assertEquals(FlixelSprite3d.DEFAULT_PIXELS_PER_UNIT, hero.getPixelsPerUnit());
    assertEquals(0.32f, hero.getDisplayWidth(), EPSILON);
    assertEquals(0.32f, hero.getDisplayHeight(), EPSILON);
    hero.setPixelsPerUnit(32f).setScale(2f, -3f, 1f);
    assertEquals(2f, hero.getDisplayWidth(), EPSILON);
    assertEquals(3f, hero.getDisplayHeight(), EPSILON, "a negative scale still has a size");
    assertThrows(IllegalArgumentException.class, () -> hero.setPixelsPerUnit(0f));
    assertThrows(IllegalArgumentException.class, () -> hero.setPixelsPerUnit(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> hero.setPixelsPerUnit(Float.POSITIVE_INFINITY));
  }

  @Test
  void theHitboxStandsOnTheAnchor() {
    FlixelSprite3d hero = sprite(32, 64, 32, 64);
    assertEquals(0.32f, hero.getWidth(), EPSILON, "sized when the graphic is loaded");
    hero.setPixelsPerUnit(32f).updateHitbox();
    assertEquals(1f, hero.getWidth(), EPSILON);
    assertEquals(2f, hero.getHeight(), EPSILON);
    assertEquals(1f, hero.getDepth(), EPSILON, "as deep as it is wide");
    FlixelBox3 box = hero.setPosition(5f, 0f, 0f).getHitbox(new FlixelBox3());
    assertEquals(0f, box.getMinY(), EPSILON, "the feet are on the position");
    assertEquals(2f, box.getMaxY(), EPSILON);
    assertEquals(4.5f, box.getMinX(), EPSILON);
    hero.setAnchor(0f, 1f).updateHitbox();
    hero.getHitbox(box);
    assertEquals(5f, box.getMinX(), EPSILON);
    assertEquals(-2f, box.getMinY(), EPSILON);
    assertTrue(new FlixelSprite3d().updateHitbox().isHitboxEmpty(), "no frame, no hitbox");
  }

  @Test
  void withoutBillboardingTheAnchorAndTheObjectsTransformPlaceTheQuad() {
    FlixelSprite3d sign = sprite(32, 32, 32, 32).setPixelsPerUnit(32f).setBillboard(FlixelSprite3d.Billboard.NONE)
        .setPosition(1f, 2f, 3f);
    FlixelCamera3d camera = new FlixelCamera3d(0f, 0f, 10f);
    FlixelMatrix m = new FlixelMatrix();
    assertTrue(sign.getDrawMatrix(camera, m));
    assertColumn(m, 0, 1f, 0f, 0f);
    assertColumn(m, 1, 0f, 1f, 0f);
    assertColumn(m, 2, 0f, 0f, 1f);
    assertColumn(m, 3, 0.5f, 2f, 3f);
    assertEquals(1f, m.val[15]);

    sign.setAnchor(0.5f, 0.5f);
    sign.getDrawMatrix(camera, m);
    assertColumn(m, 3, 0.5f, 1.5f, 3f);

    sign.setAnchor(0.5f, 0f).setAngleY(90f).setScale(2f);
    sign.getDrawMatrix(camera, m);
    assertColumn(m, 0, 0f, 0f, -2f);
    assertColumn(m, 1, 0f, 2f, 0f);
    assertColumn(m, 3, 1f, 2f, 4f);
    assertFalse(new FlixelSprite3d().getDrawMatrix(camera, m), "nothing to draw without a frame");
  }

  @Test
  void aSphericalBillboardFacesTheCamera() {
    FlixelSprite3d coin = sprite(32, 32, 32, 32).setPixelsPerUnit(32f).setAnchor(0.5f, 0.5f)
        .setBillboard(FlixelSprite3d.Billboard.SPHERICAL);
    FlixelCamera3d camera = new FlixelCamera3d(3f, 4f, 5f);
    camera.lookAt(0f, 0f, 0f);
    FlixelMatrix m = new FlixelMatrix();
    assertTrue(coin.getDrawMatrix(camera, m));
    float length = (float) Math.sqrt(50.0);
    assertColumn(m, 2, 3f / length, 4f / length, 5f / length);
    assertEquals(0f, dot(m, 0, 1), EPSILON);
    assertEquals(0f, dot(m, 0, 2), EPSILON);
    assertEquals(1f, dot(m, 0, 0), EPSILON);
    assertEquals(1f, dot(m, 1, 1), EPSILON);
    float[] w = camera.getWorldMatrix().val;
    assertColumn(m, 0, w[0], w[1], w[2]);
    assertColumn(m, 1, w[4], w[5], w[6]);
    assertColumn(m, 3, -0.5f * (w[0] + w[4]), -0.5f * (w[1] + w[5]), -0.5f * (w[2] + w[6]));
    assertFalse(FlixelRenderer3d.isMirrored(m));

    coin.setScale(2f, 3f, 1f).setAngleY(45f);
    coin.getDrawMatrix(camera, m);
    assertEquals(2f, (float) Math.sqrt(dot(m, 0, 0)), EPSILON, "the scale still counts, the rotation does not");
    assertEquals(3f, (float) Math.sqrt(dot(m, 1, 1)), EPSILON);
    assertColumn(m, 2, 3f / length, 4f / length, 5f / length);
  }

  @Test
  void aCylindricalBillboardTurnsAroundTheUpAxisOnly() {
    FlixelSprite3d guard = sprite(32, 32, 32, 32).setPixelsPerUnit(32f);
    assertSame(FlixelSprite3d.Billboard.CYLINDRICAL, guard.getBillboard(), "the default");
    guard.setPosition(1f, 0f, 0f);
    FlixelCamera3d camera = new FlixelCamera3d(4f, 4f, 5f);
    camera.lookAt(1f, 0f, 0f);
    FlixelMatrix m = new FlixelMatrix();
    assertTrue(guard.getDrawMatrix(camera, m));
    float length = (float) Math.sqrt(34.0);
    assertColumn(m, 1, 0f, 1f, 0f);
    assertColumn(m, 2, 3f / length, 0f, 5f / length);
    assertColumn(m, 0, 5f / length, 0f, -3f / length);
    assertColumn(m, 3, 1f - 0.5f * 5f / length, 0f, 0.5f * 3f / length);
    assertFalse(FlixelRenderer3d.isMirrored(m));

    camera.setPosition(0f, 10f, 0f).setAngles(-90f, 0f, 0f);
    assertTrue(guard.getDrawMatrix(camera, m), "a camera looking straight down still gives a heading");
    assertColumn(m, 1, 0f, 1f, 0f);
    assertEquals(1f, dot(m, 2, 2), EPSILON);
    assertEquals(0f, m.val[9], EPSILON);
  }

  @Test
  void theTextureTransformShowsTheFrameFlippedOrNot() {
    FlixelTexture texture = new FlixelNoopTexture(64, 32);
    FlixelFrame frame = new FlixelFrame(texture, 32, 0, 32, 32);
    float[] t = new float[6];
    FlixelSprite3d.writeTextureTransform(frame, false, false, t, 0);
    assertArrayClose(new float[] { 0.5f, 0f, 0.5f, 0f, 1f, 0f }, t);
    FlixelSprite3d.writeTextureTransform(frame, true, false, t, 0);
    assertArrayClose(new float[] { -0.5f, 0f, 1f, 0f, 1f, 0f }, t);
    FlixelSprite3d.writeTextureTransform(frame, false, true, t, 0);
    assertArrayClose(new float[] { 0.5f, 0f, 0.5f, 0f, -1f, 1f }, t);
  }

  @Test
  void aFramePackedRotatedIsTurnedBack() {
    FlixelTexture texture = new FlixelNoopTexture(16, 32);
    FlixelFrame frame = new FlixelFrame(texture, 0, 0, 16, 32);
    frame.rotated = true;
    frame.originalWidth = 32;
    frame.originalHeight = 16;
    float[] t = new float[6];
    FlixelSprite3d.writeTextureTransform(frame, false, false, t, 0);
    // The picture's top-left (s, t) = (0, 0) is the region's top-right; its bottom-left is the region's top-left.
    assertEquals(1f, t[0] * 0f + t[1] * 0f + t[2], EPSILON);
    assertEquals(0f, t[3] * 0f + t[4] * 0f + t[5], EPSILON);
    assertEquals(0f, t[0] * 0f + t[1] * 1f + t[2], EPSILON);
    assertEquals(0f, t[3] * 0f + t[4] * 1f + t[5], EPSILON);
    assertEquals(1f, t[3] * 1f + t[4] * 0f + t[5], EPSILON, "the picture's right edge is the region's bottom");

    FlixelSprite3d sprite = new FlixelSprite3d().setPixelsPerUnit(1f).setBillboard(FlixelSprite3d.Billboard.NONE)
        .setAnchor(0f, 0f);
    FlixelArray<FlixelFrame> frames = new FlixelArray<>(FlixelFrame[]::new);
    frames.add(frame);
    sprite.loadFrames(new FlixelGraphic(Flixel.assets, "test://rotated", texture), frames);
    FlixelMatrix m = new FlixelMatrix();
    sprite.getDrawMatrix(new FlixelCamera3d(), m);
    assertColumn(m, 0, 32f, 0f, 0f);
    assertColumn(m, 1, 0f, 16f, 0f);
  }

  @Test
  void aTrimmedFrameSitsInsideItsUntrimmedBoxLikeIn2d() {
    FlixelTexture texture = new FlixelNoopTexture(64, 64);
    FlixelFrame frame = new FlixelFrame(texture, 0, 0, 10, 20);
    frame.originalWidth = 32;
    frame.originalHeight = 32;
    frame.offsetX = 4;
    frame.offsetY = 6;
    FlixelArray<FlixelFrame> frames = new FlixelArray<>(FlixelFrame[]::new);
    frames.add(frame);
    FlixelSprite3d sprite = new FlixelSprite3d().setPixelsPerUnit(1f).setBillboard(FlixelSprite3d.Billboard.NONE)
        .setAnchor(0f, 0f).loadFrames(new FlixelGraphic(Flixel.assets, "test://trimmed", texture), frames);
    assertEquals(32f, sprite.getWidth(), EPSILON, "the hitbox covers the untrimmed box");
    FlixelMatrix m = new FlixelMatrix();
    sprite.getDrawMatrix(new FlixelCamera3d(), m);
    assertColumn(m, 0, 10f, 0f, 0f);
    assertColumn(m, 1, 0f, 20f, 0f);
    assertColumn(m, 3, 4f, 6f, 0f);
    sprite.setFlipX(true);
    sprite.getDrawMatrix(new FlixelCamera3d(), m);
    assertColumn(m, 3, 18f, 6f, 0f);
    sprite.setFlipX(false).setOffset(2f, -3f);
    sprite.getDrawMatrix(new FlixelCamera3d(), m);
    assertColumn(m, 3, 2f, 3f, 0f);
  }

  @Test
  void theAnimationAdvancesTheFrameOverUpdates() {
    FlixelSprite3d hero = sprite(96, 32, 32, 32);
    assertEquals(0, hero.getCurrentFrame().getRegionX());
    hero.animation.add("walk", new int[] { 0, 1, 2 }, 10, true);
    hero.animation.play("walk");
    hero.update(0.05f);
    assertEquals(0, hero.getCurrentFrame().getRegionX());
    hero.update(0.1f);
    assertEquals(32, hero.getCurrentFrame().getRegionX());
    hero.update(0.1f);
    assertEquals(64, hero.getCurrentFrame().getRegionX());
    hero.update(0.1f);
    assertEquals(0, hero.getCurrentFrame().getRegionX(), "the clip loops");
    assertSame(hero, hero.animation.getOwner());
  }

  @Test
  void atlasFramesCanBePlayedByIndex() {
    FlixelTexture texture = new FlixelNoopTexture(64, 64);
    FlixelArray<FlixelFrame> frames = new FlixelArray<>(FlixelFrame[]::new);
    frames.add(new FlixelFrame(texture, 0, 0, 16, 16));
    frames.add(new FlixelFrame(texture, 16, 0, 16, 32));
    FlixelSprite3d bird = new FlixelSprite3d().loadFrames(new FlixelGraphic(Flixel.assets, "test://atlas", texture),
        frames);
    assertSame(frames.get(0), bird.getCurrentFrame());
    bird.animation.addFromAtlas("fly", new int[] { 1, 0 }, 0.5f, false);
    bird.animation.play("fly");
    assertSame(frames.get(1), bird.getCurrentFrame());
    bird.update(0.6f);
    assertSame(frames.get(0), bird.getCurrentFrame());
    assertNotNull(bird.getGraphic());
  }

  @Test
  void colorFlipsAnchorAndSamplingHaveDefaultsAndSetters() {
    FlixelSprite3d sprite = new FlixelSprite3d();
    assertEquals(FlixelColor.WHITE.getRgba8888(), sprite.getColor().getRgba8888());
    assertEquals(0.5f, sprite.getAnchorX());
    assertEquals(0f, sprite.getAnchorY());
    assertFalse(sprite.isFlipX());
    assertFalse(sprite.isFlipY());
    assertFalse(sprite.isAntialiasing());
    assertNull(sprite.getCurrentFrame());
    assertEquals(0f, sprite.getDisplayWidth());
    sprite.setColor(FlixelColor.RED).setAlpha(0.25f).flip(true, true).setAntialiasing(true);
    assertEquals(0.25f, sprite.getAlpha());
    assertEquals(1f, sprite.getColor().getRed());
    assertTrue(sprite.isFlipX());
    assertTrue(sprite.isFlipY());
    assertTrue(sprite.isAntialiasing());
    sprite.setColor(0f, 1f, 0f, 1f).setFlipY(false);
    assertEquals(1f, sprite.getColor().getGreen());
    assertFalse(sprite.isFlipY());
    assertThrows(NullPointerException.class, () -> sprite.setBillboard(null));
  }

  @Test
  void theMaterialStartsUnlitMaskedAndDoubleSidedAndCanBeLitOrShared() {
    FlixelSprite3d sprite = new FlixelSprite3d();
    FlixelMaterial own = sprite.getMaterial();
    assertSame(FlixelShader3d.unlit(), own.getShader());
    assertFalse(sprite.isLit());
    assertSame(FlixelMaterial.AlphaMode.MASK, sprite.getAlphaMode());
    assertEquals(FlixelSprite3d.DEFAULT_ALPHA_CUTOFF, own.getAlphaCutoff());
    assertTrue(own.isDoubleSided());

    sprite.setAlphaMode(FlixelMaterial.AlphaMode.BLEND).setLit(true);
    assertTrue(sprite.isLit());
    assertNotSame(own, sprite.getMaterial());
    assertTrue(own.isDestroyed(), "the old own material is let go");
    assertSame(FlixelMaterial.AlphaMode.BLEND, sprite.getAlphaMode(), "settings carry over");
    assertSame(sprite, sprite.setLit(true));

    FlixelMaterial shared = FlixelMaterial.unlit(FlixelColor.WHITE);
    sprite.setMaterial(shared).setMaterial(shared);
    assertSame(shared, sprite.getMaterial());
    sprite.setLit(false);
    assertFalse(shared.isDestroyed(), "a shared material is never destroyed by the sprite");
    sprite.setMaterial(shared);
    sprite.destroy();
    assertFalse(shared.isDestroyed());

    FlixelSprite3d owner = new FlixelSprite3d();
    owner.destroy();
    assertTrue(owner.getMaterial().isDestroyed());
  }

  @Test
  void spritesShareOneQuad() {
    FlixelMesh quad = FlixelSprite3d.getQuad();
    assertSame(quad, FlixelSprite3d.getQuad());
    assertEquals(2, quad.getTriangleCount());
    assertEquals(0f, quad.getBounds().getMinX());
    assertEquals(1f, quad.getBounds().getMaxY());
    assertEquals(0f, quad.getBounds().getDepth());
  }

  @Test
  void spritesAreCulledAndBlendedSpritesSorted() {
    FlixelScene3d scene = new FlixelScene3d(0f, 0f, 64f, 32f);
    FlixelSprite3d near = sprite(32, 32, 32, 32).setAlphaMode(FlixelMaterial.AlphaMode.BLEND).setPosition(0f, 0f, 1f);
    FlixelSprite3d far = sprite(32, 32, 32, 32).setAlphaMode(FlixelMaterial.AlphaMode.BLEND).setPosition(0f, 0f, -8f);
    FlixelSprite3d solid = sprite(32, 32, 32, 32).setPosition(0f, 0f, -2f);
    FlixelSprite3d behind = sprite(32, 32, 32, 32).setPosition(0f, 0f, 20f);
    FlixelSprite3d hidden = sprite(32, 32, 32, 32);
    hidden.visible = false;
    scene.add(near);
    scene.add(far);
    scene.add(solid);
    scene.add(behind);
    scene.add(hidden);
    scene.add(new FlixelSprite3d());
    FlixelRenderer3d renderer = new FlixelRenderer3d();
    renderer.drawLog = new FlixelArray<>(FlixelMaterial[]::new);
    renderer.countScene(scene);
    assertEquals(3, renderer.drawLog.getSize());
    assertSame(solid.getMaterial(), renderer.drawLog.get(0));
    assertSame(far.getMaterial(), renderer.drawLog.get(1));
    assertSame(near.getMaterial(), renderer.drawLog.get(2));
    assertEquals(1, scene.getCulledCount(), "the sprite behind the camera");
    assertSame(solid.getCurrentFrame().getTexture(), solid.getMaterial().getTexture(), "the frame's texture is used");
    scene.destroy();
  }

  @Test
  void graphicsAreReleasedOnceWhenReplacedOrDestroyed() {
    FlixelGraphic sheet = graphic(64, 32).retain().retain();
    FlixelSprite3d sprite = new FlixelSprite3d().loadGraphic(sheet, 32, 32);
    assertSame(sheet, sprite.getGraphic());
    assertEquals(2, sheet.getRefCount(), "the sprite takes over a reference instead of adding one");

    FlixelGraphic atlas = graphic(64, 64).retain().retain();
    FlixelGraphic merged = graphic(32, 32).retain().retain();
    FlixelArray<FlixelFrame> frames = new FlixelArray<>(FlixelFrame[]::new);
    frames.add(new FlixelFrame(atlas.getTexture(), 0, 0, 16, 16));
    sprite.loadFrames(atlas, frames);
    assertEquals(1, sheet.getRefCount(), "the old graphic is released");
    FlixelArray<FlixelFrame> more = new FlixelArray<>(FlixelFrame[]::new);
    more.add(new FlixelFrame(merged.getTexture(), 0, 0, 8, 8));
    sprite.mergeSparrowAtlas(merged, more);
    assertSame(atlas, sprite.getGraphic(), "a merged atlas does not replace the first graphic");
    assertEquals(2, merged.getRefCount());

    FlixelGraphic next = graphic(16, 16).retain().retain();
    sprite.loadGraphic(next);
    assertEquals(1, atlas.getRefCount());
    assertEquals(1, merged.getRefCount(), "a merged atlas is released when a new graphic replaces it");
    assertNull(sprite.getAtlasRegions());
    assertNotNull(sprite.getFrames());

    sprite.destroy();
    assertEquals(1, next.getRefCount());
    assertNull(sprite.getGraphic());
    assertNull(sprite.getCurrentFrame());
    sprite.destroy();
    assertEquals(1, next.getRefCount(), "destroying again releases nothing more");
    assertEquals(1, atlas.getRefCount());
    assertEquals(1, merged.getRefCount());
    assertEquals(1, sheet.getRefCount());
  }

  @Test
  void mergedAtlasesKeepTheirClipsAndPlayFramesFromEverySheet() {
    FlixelTexture first = new FlixelNoopTexture(32, 32);
    FlixelTexture second = new FlixelNoopTexture(64, 64);
    FlixelArray<FlixelFrame> frames = new FlixelArray<>(FlixelFrame[]::new);
    frames.add(new FlixelFrame(first, 0, 0, 16, 16));
    frames.add(new FlixelFrame(first, 16, 0, 16, 16));
    FlixelSprite3d bird = new FlixelSprite3d().setAntialiasing(true)
        .loadFrames(new FlixelGraphic(Flixel.assets, "test://first", first), frames);
    assertTrue(first.isSmooth(), "the sprite's sampling reaches its graphic");
    bird.animation.addFromAtlas("idle", new int[] { 0, 1 }, 0.5f, true);

    FlixelArray<FlixelFrame> more = new FlixelArray<>(FlixelFrame[]::new);
    more.add(new FlixelFrame(second, 0, 0, 32, 48));
    FlixelFrame shown = bird.getCurrentFrame();
    bird.mergeSparrowAtlas(new FlixelGraphic(Flixel.assets, "test://second", second), more);
    assertSame(shown, bird.getCurrentFrame(), "merging keeps the frame shown");
    assertEquals(3, bird.getAtlasRegions().getSize());
    assertTrue(second.isSmooth(), "a merged sheet samples like the rest of the sprite");
    assertTrue(bird.animation.getAnimations().containsKey("idle"), "merging keeps the clips");

    bird.animation.addFromAtlas("dive", new int[] { 2, 0 }, 0.5f, false);
    bird.animation.play("dive");
    assertSame(second, bird.getCurrentFrame().getTexture());
    assertEquals(0.32f, bird.getWidth(), EPSILON, "an atlas clip fits the hitbox to its frame");
    assertEquals(0.48f, bird.getHeight(), EPSILON);
    bird.update(0.6f);
    assertSame(first, bird.getCurrentFrame().getTexture());
    bird.animation.play("idle");
    assertEquals(0.16f, bird.getWidth(), EPSILON);
    bird.setAntialiasing(false);
    assertFalse(first.isSmooth());
    assertFalse(second.isSmooth());
  }

  @Test
  void anEmptyAtlasShowsNothing() {
    FlixelSprite3d sprite = sprite(32, 32, 32, 32);
    sprite.loadFrames(graphic(8, 8), new FlixelArray<>(FlixelFrame[]::new));
    assertNull(sprite.getCurrentFrame());
    assertTrue(sprite.isHitboxEmpty());
    assertFalse(sprite.getDrawMatrix(new FlixelCamera3d(), new FlixelMatrix()));
  }

  @Test
  void perAnimationOffsetsMoveThePictureInPixelsOfTheFrame() {
    FlixelSprite3d hero = sprite(64, 32, 32, 32).setPixelsPerUnit(32f).setBillboard(FlixelSprite3d.Billboard.NONE)
        .setAnchor(0f, 0f);
    hero.animation.add("idle", new int[] { 0 }, 1, true);
    hero.animation.add("jump", new int[] { 1 }, 1, true);
    hero.animation.addOffset("jump", 16f, -32f);
    hero.animation.play("jump");
    assertEquals(16f, hero.getOffsetX());
    assertEquals(-32f, hero.getOffsetY());
    FlixelMatrix m = new FlixelMatrix();
    hero.getDrawMatrix(new FlixelCamera3d(), m);
    assertColumn(m, 3, -0.5f, -1f, 0f);
    hero.setScale(2f);
    hero.getDrawMatrix(new FlixelCamera3d(), m);
    assertColumn(m, 3, -1f, -2f, 0f);
    hero.animation.play("idle");
    assertEquals(0f, hero.getOffsetX(), "a clip without an offset resets it");
    assertEquals(0f, hero.getOffsetY());
  }

  @Test
  void fittingTheHitboxToTheFrameUpdatesIt() {
    FlixelSprite3d hero = sprite(64, 32, 32, 32);
    hero.setScale(3f);
    assertEquals(0.32f, hero.getWidth(), EPSILON);
    hero.fitHitboxToFrame();
    assertEquals(0.96f, hero.getWidth(), EPSILON);
    assertEquals(0.96f, hero.getHeight(), EPSILON);
    hero.setHitbox(0.1f, 0.1f, 0.1f);
    hero.animation.add("walk", new int[] { 0, 1 }, 1, true);
    hero.animation.play("walk");
    assertEquals(0.1f, hero.getWidth(), EPSILON, "grid clips keep a customized hitbox, like in 2D");
  }

  @Test
  void centeringPutsThePictureOnTheHitbox() {
    FlixelSprite3d hero = sprite(32, 32, 32, 32).setPixelsPerUnit(1f).setBillboard(FlixelSprite3d.Billboard.NONE)
        .setAnchor(0f, 0f).updateHitbox();
    hero.animation.centerOffsets();
    assertEquals(0f, hero.getOffsetX(), EPSILON, "a hitbox from updateHitbox() already surrounds the picture");
    assertEquals(0f, hero.getOffsetY(), EPSILON);

    hero.setHitbox(16f, 16f, 16f, 8f, 8f, 0f);
    hero.animation.centerOffsets();
    assertEquals(8f, hero.getOffsetX(), EPSILON);
    assertEquals(-8f, hero.getOffsetY(), EPSILON);
    assertPictureCenteredOnHitbox(hero);
    assertEquals(0f, hero.getX(), "the position does not move without adjustPosition");

    hero.setAnchor(0.5f, 0f).setScale(2f).setPosition(1f, 2f, 3f).setHitbox(8f, 24f, 8f, 10f, -4f, 0f);
    hero.setOffset(5f, 5f);
    FlixelMatrix m = new FlixelMatrix();
    hero.getDrawMatrix(new FlixelCamera3d(), m);
    float beforeX = m.val[12];
    float beforeY = m.val[13];
    hero.animation.centerOffsets(true);
    hero.getDrawMatrix(new FlixelCamera3d(), m);
    assertEquals(beforeX, m.val[12], EPSILON, "the picture stays where it was");
    assertEquals(beforeY, m.val[13], EPSILON);
    assertPictureCenteredOnHitbox(hero);

    hero.setScale(0f, 1f, 1f).setOffset(1f, 2f);
    hero.centerOnFrame(hero.getCurrentFrame(), true);
    assertEquals(1f, hero.getOffsetX(), "nothing changes while a scale is zero");
    assertEquals(2f, hero.getOffsetY());
  }

  private static void assertPictureCenteredOnHitbox(FlixelSprite3d sprite) {
    FlixelMatrix m = new FlixelMatrix();
    assertTrue(sprite.getDrawMatrix(new FlixelCamera3d(), m));
    FlixelBox3 box = sprite.getHitbox(new FlixelBox3());
    float centerX = m.val[12] + 0.5f * (m.val[0] + m.val[4]);
    float centerY = m.val[13] + 0.5f * (m.val[1] + m.val[5]);
    assertEquals(0.5f * (box.getMinX() + box.getMaxX()), centerX, EPSILON, "picture center x");
    assertEquals(0.5f * (box.getMinY() + box.getMaxY()), centerY, EPSILON, "picture center y");
  }

  private static void assertArrayClose(float[] expected, float[] actual) {
    for (int i = 0; i < expected.length; i++) {
      assertEquals(expected[i], actual[i], EPSILON, "index " + i);
    }
  }
}
