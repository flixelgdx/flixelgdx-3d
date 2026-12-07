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

import org.flixelgdx.g3d.math.FlixelFrustum;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.math.FlixelMatrix;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelShadowTest {

  private static final float EPS = 1e-3f;

  private static FlixelCamera3d camera(float x, float y, float z) {
    FlixelCamera3d camera = new FlixelCamera3d(x, y, z);
    camera.setAspect(16f / 9f);
    camera.lookAt(0f, 0f, 0f);
    return camera;
  }

  private static float[] clip(FlixelMatrix m, float x, float y, float z) {
    float[] v = m.val;
    float cx = v[0] * x + v[4] * y + v[8] * z + v[12];
    float cy = v[1] * x + v[5] * y + v[9] * z + v[13];
    float cz = v[2] * x + v[6] * y + v[10] * z + v[14];
    float cw = v[3] * x + v[7] * y + v[11] * z + v[15];
    return new float[] { cx / cw, cy / cw, cz / cw };
  }

  @Test
  void aDirectionalMapCoversEveryCornerOfTheCamerasViewUpToTheShadowDistance() {
    FlixelCamera3d camera = camera(3f, 2f, 5f);
    FlixelLight sun = FlixelLight.directional(-0.4f, -1f, -0.6f).setShadowDistance(20f);
    FlixelShadow shadow = new FlixelShadow();
    shadow.fitDirectional(sun, camera, 1024);
    float[] w = camera.getWorldMatrix().val;
    float tan = (float) Math.tan(camera.getFovRad() * 0.5f);
    float[] depths = { camera.getNear(), 20f };
    for (float d : depths) {
      for (int sx = -1; sx <= 1; sx += 2) {
        for (int sy = -1; sy <= 1; sy += 2) {
          float rx = sx * d * tan * camera.getAspect();
          float ry = sy * d * tan;
          float x = w[12] + w[0] * rx + w[4] * ry - w[8] * d;
          float y = w[13] + w[1] * rx + w[5] * ry - w[9] * d;
          float z = w[14] + w[2] * rx + w[6] * ry - w[10] * d;
          float[] c = clip(shadow.viewProjection, x, y, z);
          assertTrue(Math.abs(c[0]) <= 1f + EPS, "corner x inside: " + c[0]);
          assertTrue(Math.abs(c[1]) <= 1f + EPS, "corner y inside: " + c[1]);
          assertTrue(c[2] >= -EPS && c[2] <= 1f + EPS, "corner depth inside: " + c[2]);
        }
      }
    }
    assertFalse(shadow.perspective);
    assertEquals(1024, shadow.size);
    float[] m = shadow.projection.val;
    assertEquals(2f / (1024 * shadow.texelSize), m[FlixelMatrix.M00], 1e-5f, "the map is 1024 pixels wide");
  }

  @Test
  void anOrthographicCameraIsCoveredToo() {
    FlixelCamera3d camera = camera(0f, 5f, 5f);
    camera.setOrthographic(10f, -5f, 50f);
    FlixelShadow shadow = new FlixelShadow();
    shadow.fitDirectional(FlixelLight.directional(0f, -1f, 0f), camera, 512);
    float[] c = clip(shadow.viewProjection, 0f, 0f, 0f);
    assertTrue(Math.abs(c[0]) <= 1f && Math.abs(c[1]) <= 1f && c[2] >= 0f && c[2] <= 1f);
  }

  @Test
  void turningTheCameraKeepsTheSizeAndMovingItShiftsTheMapByWholePixels() {
    FlixelLight sun = FlixelLight.directional(-0.4f, -1f, -0.6f);
    FlixelShadow shadow = new FlixelShadow();
    int size = 2048;
    shadow.fitDirectional(sun, camera(3f, 2f, 5f), size);
    float scale = shadow.projection.val[FlixelMatrix.M00];
    float[] first = clip(shadow.viewProjection, 1f, 0f, 1f);
    float firstPixel = first[0] * size * 0.5f;
    float firstRow = first[1] * size * 0.5f;
    for (int i = 1; i <= 20; i++) {
      FlixelCamera3d moved = camera(3f + i * 0.013f, 2f - i * 0.007f, 5f + i * 0.011f);
      moved.lookAt(i * 0.1f, 0f, -i * 0.05f);
      shadow.fitDirectional(sun, moved, size);
      assertEquals(scale, shadow.projection.val[FlixelMatrix.M00], 1e-6f, "the map keeps its size");
      float[] c = clip(shadow.viewProjection, 1f, 0f, 1f);
      float pixel = c[0] * size * 0.5f - firstPixel;
      float row = c[1] * size * 0.5f - firstRow;
      assertEquals(Math.round(pixel), pixel, 0.01f, "a world point stays on the same spot of its pixel");
      assertEquals(Math.round(row), row, 0.01f);
    }
  }

  @Test
  void aSmallMoveInsideOnePixelKeepsTheSameMatrix() {
    FlixelLight sun = FlixelLight.directional(0f, -1f, 0f);
    FlixelShadow shadow = new FlixelShadow();
    shadow.fitDirectional(sun, camera(0.5f, 2f, 5f), 256);
    float[] before = shadow.viewProjection.val.clone();
    FlixelCamera3d moved = new FlixelCamera3d(0.5f + shadow.texelSize * 0.01f, 2f, 5f);
    moved.setAspect(16f / 9f);
    moved.lookAt(shadow.texelSize * 0.01f, 0f, 0f);
    shadow.fitDirectional(sun, moved, 256);
    int same = 0;
    for (int i = 0; i < 16; i++) {
      if (Math.abs(before[i] - shadow.viewProjection.val[i]) < 1e-6f) {
        same++;
      }
    }
    assertTrue(same == 16 || Math.abs(before[12] - shadow.viewProjection.val[12]) > 1e-4f,
        "either nothing changed or the map moved by a whole pixel");
  }

  @Test
  void castersBetweenTheLightAndTheViewAreKeptForCulling() {
    FlixelLight sun = FlixelLight.directional(0f, -1f, 0f);
    FlixelShadow shadow = new FlixelShadow();
    FlixelCamera3d camera = camera(0f, 2f, 5f);
    shadow.fitDirectional(sun, camera, 512);
    assertSame(FlixelFrustum.Result.INSIDE, shadow.frustum.testSphere(0f, 300f, 0f, 1f),
        "a tall tower far above still shades the view");
    assertTrue(clip(shadow.viewProjection, 0f, 300f, 0f)[2] < 0f, "it is flattened onto the near side");
    assertSame(FlixelFrustum.Result.OUTSIDE, shadow.frustum.testSphere(500f, 0f, 0f, 1f));
    assertSame(FlixelFrustum.Result.OUTSIDE, shadow.frustum.testSphere(0f, -500f, 0f, 1f),
        "nothing below the view casts into it");
  }

  @Test
  void theSampleMatrixTurnsClipSpaceIntoTextureCoordinatesOfTheMapsPart() {
    FlixelShadow shadow = new FlixelShadow();
    shadow.viewProjection.idt();
    FlixelMatrix sample = new FlixelMatrix();
    shadow.writeSampleMatrix(0.5f, sample);
    float[] topLeft = clip(sample, -1f, 1f, 0.25f);
    assertEquals(0f, topLeft[0], EPS);
    assertEquals(0f, topLeft[1], EPS);
    assertEquals(0.25f, topLeft[2], EPS);
    float[] bottomRight = clip(sample, 1f, -1f, 0.75f);
    assertEquals(0.5f, bottomRight[0], EPS);
    assertEquals(0.5f, bottomRight[1], EPS);
    assertEquals(0.75f, bottomRight[2], EPS);
    float[] center = clip(sample, 0f, 0f, 0f);
    assertEquals(0.25f, center[0], EPS);
    assertEquals(0.25f, center[1], EPS);
  }

  @Test
  void theFilterWeightsAddUpToOneAndFavorTheMiddle() {
    float sum = 0f;
    for (float a : FlixelShadow.PCF_WEIGHTS) {
      for (float b : FlixelShadow.PCF_WEIGHTS) {
        sum += a * b;
      }
    }
    assertEquals(1f, sum, 1e-6f);
    assertEquals(FlixelShadow.PCF_WEIGHTS[0], FlixelShadow.PCF_WEIGHTS[2]);
    assertTrue(FlixelShadow.PCF_WEIGHTS[1] > FlixelShadow.PCF_WEIGHTS[0]);
    float[] lit = new float[9];
    assertEquals(0f, FlixelShadow.filter(lit), 1e-6f);
    Arrays.fill(lit, 1f);
    assertEquals(1f, FlixelShadow.filter(lit), 1e-6f);
    lit[0] = 0f;
    lit[3] = 0f;
    lit[6] = 0f;
    assertEquals(0.75f, FlixelShadow.filter(lit), 1e-6f, "an edge along the left column");
    float[] middle = new float[9];
    middle[4] = 1f;
    assertEquals(0.25f, FlixelShadow.filter(middle), 1e-6f, "the middle pixel alone");
  }

  @Test
  void aLightAttachedToAnObjectUsesItsWorldDirection() {
    FlixelObject3d holder = new FlixelObject3d();
    FlixelLight sun = FlixelLight.directional(0f, 0f, -1f).attachTo(holder);
    holder.setAngleX(-90f);
    FlixelShadow shadow = new FlixelShadow();
    shadow.fitDirectional(sun, camera(0f, 2f, 5f), 256);
    FlixelVector3 down = sun.getWorldDirection(new FlixelVector3());
    float[] v = shadow.view.val;
    assertEquals(-down.y, v[FlixelMatrix.M21], 1e-4f, "the map looks along the light's world direction");
  }

  @Test
  void aSpotMapLooksFromTheLightAlongItsConeUpToItsRange() {
    FlixelLight torch = FlixelLight.spot(0f, 4f, 0f, 0f, -1f, 0f, 10f, 30f).setRange(8f);
    FlixelShadow shadow = new FlixelShadow();
    shadow.fitSpot(torch, 512);
    assertTrue(shadow.perspective);
    assertEquals(512, shadow.size);
    float[] below = clip(shadow.viewProjection, 0f, 0f, 0f);
    assertEquals(0f, below[0], EPS, "straight below the light is the middle of the map");
    assertEquals(0f, below[1], EPS);
    assertTrue(below[2] > 0f && below[2] < 1f);
    float edge = 4f * (float) Math.tan(Math.toRadians(30.0));
    float[] rim = clip(shadow.viewProjection, edge, 0f, 0f);
    assertTrue(Math.abs(rim[0]) < 1f && Math.abs(rim[0]) > 0.9f, "the outer cone is just inside the map: " + rim[0]);
    assertSame(FlixelFrustum.Result.OUTSIDE, shadow.frustum.testSphere(0f, 6f, 0f, 0.5f), "behind the light");
    assertSame(FlixelFrustum.Result.OUTSIDE, shadow.frustum.testSphere(0f, -6f, 0f, 0.5f), "past the range");
    assertSame(FlixelFrustum.Result.INSIDE, shadow.frustum.testSphere(0f, 1f, 0f, 0.5f));
    float tan = (float) Math.tan(Math.toRadians(31.0));
    assertEquals(2f * tan / 512f, shadow.texelSize, 1e-6f, "one map pixel per meter of distance");
  }

  @Test
  void aSpotLightWithoutARangeReachesItsShadowDistanceAndAWideConeIsCapped() {
    FlixelLight torch = FlixelLight.spot(0f, 0f, 0f, 1f, 0f, 0f, 60f, 90f).setShadowDistance(5f);
    FlixelShadow shadow = new FlixelShadow();
    shadow.fitSpot(torch, 128);
    assertSame(FlixelFrustum.Result.INSIDE, shadow.frustum.testSphere(4f, 0f, 0f, 0.5f));
    assertSame(FlixelFrustum.Result.OUTSIDE, shadow.frustum.testSphere(7f, 0f, 0f, 0.5f));
    float tan = (float) Math.tan(Math.toRadians(FlixelShadow.MAX_SPOT_FOV * 0.5));
    assertEquals(2f * tan / 128f, shadow.texelSize, 1e-5f);
  }
}
