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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlixelMeshTest {

  private static final float EPSILON = 1e-5f;

  private static float component(FlixelMesh mesh, int vertex, int offset) {
    return mesh.getVertices()[vertex * FlixelMesh.FLOATS_PER_VERTEX + offset];
  }

  private static void assertIndicesInRange(FlixelMesh mesh) {
    for (int index : mesh.getIndices()) {
      assertTrue(index >= 0 && index < mesh.getVertexCount(), "index " + index + " is out of range");
    }
  }

  private static void assertUnitNormals(FlixelMesh mesh) {
    for (int v = 0; v < mesh.getVertexCount(); v++) {
      float nx = component(mesh, v, 3);
      float ny = component(mesh, v, 4);
      float nz = component(mesh, v, 5);
      assertEquals(1f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz), EPSILON, "normal of vertex " + v);
    }
  }

  private static void assertUvsInRange(FlixelMesh mesh) {
    for (int v = 0; v < mesh.getVertexCount(); v++) {
      float u = component(mesh, v, 6);
      float t = component(mesh, v, 7);
      assertTrue(u >= 0f && u <= 1f && t >= 0f && t <= 1f, "uv of vertex " + v);
    }
  }

  // Every triangle is counterclockwise seen from the side its normals point to, and not flat.
  private static void assertWindingFollowsNormals(FlixelMesh mesh) {
    int[] idx = mesh.getIndices();
    for (int t = 0; t < idx.length; t += 3) {
      int a = idx[t];
      int b = idx[t + 1];
      int c = idx[t + 2];
      float abx = component(mesh, b, 0) - component(mesh, a, 0);
      float aby = component(mesh, b, 1) - component(mesh, a, 1);
      float abz = component(mesh, b, 2) - component(mesh, a, 2);
      float acx = component(mesh, c, 0) - component(mesh, a, 0);
      float acy = component(mesh, c, 1) - component(mesh, a, 1);
      float acz = component(mesh, c, 2) - component(mesh, a, 2);
      float fx = aby * acz - abz * acy;
      float fy = abz * acx - abx * acz;
      float fz = abx * acy - aby * acx;
      float nx = component(mesh, a, 3) + component(mesh, b, 3) + component(mesh, c, 3);
      float ny = component(mesh, a, 4) + component(mesh, b, 4) + component(mesh, c, 4);
      float nz = component(mesh, a, 5) + component(mesh, b, 5) + component(mesh, c, 5);
      assertTrue(fx * nx + fy * ny + fz * nz > 0f, "triangle " + t / 3 + " is wound against its normals");
    }
  }

  @Test
  void aVertexIsAsWideAsThePreambleVertex() {
    assertEquals(FlixelWgsl3d.VERTEX_STRIDE, FlixelMesh.FLOATS_PER_VERTEX * 4);
  }

  @Test
  void aBoxHasFourVerticesAndTwoTrianglesPerFace() {
    FlixelMesh box = FlixelMesh.box(2f, 4f, 6f);
    assertEquals(24, box.getVertexCount());
    assertEquals(36, box.getIndexCount());
    assertEquals(12, box.getTriangleCount());
    assertIndicesInRange(box);
    assertUnitNormals(box);
    assertUvsInRange(box);
    assertWindingFollowsNormals(box);
  }

  @Test
  void boxNormalsPointOutOfTheFaceTheyBelongTo() {
    FlixelMesh box = FlixelMesh.box(2f, 4f, 6f);
    for (int v = 0; v < box.getVertexCount(); v++) {
      float x = component(box, v, 0);
      float y = component(box, v, 1);
      float z = component(box, v, 2);
      assertEquals(1f, Math.abs(x), EPSILON);
      assertEquals(2f, Math.abs(y), EPSILON);
      assertEquals(3f, Math.abs(z), EPSILON);
      float nx = component(box, v, 3);
      float ny = component(box, v, 4);
      float nz = component(box, v, 5);
      // The normal points along the axis of the face the vertex sits on, toward the outside.
      assertTrue(nx * x + ny * y + nz * z > 0f, "vertex " + v);
    }
    assertEquals(FlixelMesh.box(3f).getVertexCount(), 24);
  }

  @Test
  void aPlaneIsAGridFacingUp() {
    FlixelMesh plane = FlixelMesh.plane(4f, 2f, 4, 2);
    assertEquals(5 * 3, plane.getVertexCount());
    assertEquals(4 * 2 * 6, plane.getIndexCount());
    assertIndicesInRange(plane);
    assertUnitNormals(plane);
    assertUvsInRange(plane);
    assertWindingFollowsNormals(plane);
    for (int v = 0; v < plane.getVertexCount(); v++) {
      assertEquals(0f, component(plane, v, 1));
      assertEquals(1f, component(plane, v, 4));
      assertTrue(Math.abs(component(plane, v, 0)) <= 2f + EPSILON);
      assertTrue(Math.abs(component(plane, v, 2)) <= 1f + EPSILON);
    }
    // The first vertex is the near left corner, where the bottom-left of the texture goes.
    assertEquals(-2f, component(plane, 0, 0), EPSILON);
    assertEquals(1f, component(plane, 0, 2), EPSILON);
    assertEquals(0f, component(plane, 0, 6), EPSILON);
    assertEquals(1f, component(plane, 0, 7), EPSILON);
    assertEquals(4, FlixelMesh.plane(1f, 1f).getVertexCount());
  }

  @Test
  void aSphereHasUnitNormalsPointingAwayFromItsCenter() {
    FlixelMesh sphere = FlixelMesh.sphere(2f, 12, 6);
    assertEquals(13 * 7, sphere.getVertexCount());
    assertEquals(5 * 12 * 6, sphere.getIndexCount());
    assertIndicesInRange(sphere);
    assertUnitNormals(sphere);
    assertUvsInRange(sphere);
    assertWindingFollowsNormals(sphere);
    for (int v = 0; v < sphere.getVertexCount(); v++) {
      float x = component(sphere, v, 0);
      float y = component(sphere, v, 1);
      float z = component(sphere, v, 2);
      assertEquals(2f, (float) Math.sqrt(x * x + y * y + z * z), EPSILON);
      assertEquals(x / 2f, component(sphere, v, 3), EPSILON);
      assertEquals(y / 2f, component(sphere, v, 4), EPSILON);
      assertEquals(z / 2f, component(sphere, v, 5), EPSILON);
    }
    assertEquals(2f, component(sphere, 0, 1), EPSILON, "the first ring is the north pole");
  }

  @Test
  void theSmallestSphereStillClosesAtBothPoles() {
    FlixelMesh sphere = FlixelMesh.sphere(1f, 3, 2);
    assertEquals(3 * 2 * 3, sphere.getIndexCount());
    assertWindingFollowsNormals(sphere);
    assertEquals(33 * 17, FlixelMesh.sphere(1f).getVertexCount());
  }

  @Test
  void invalidShapesAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> FlixelMesh.sphere(0f));
    assertThrows(IllegalArgumentException.class, () -> FlixelMesh.sphere(1f, 2, 4));
    assertThrows(IllegalArgumentException.class, () -> FlixelMesh.sphere(1f, 8, 1));
    assertThrows(IllegalArgumentException.class, () -> FlixelMesh.plane(1f, 1f, 0, 1));
    assertThrows(IllegalArgumentException.class, () -> FlixelMesh.plane(1f, 1f, 1, 0));
  }

  @Test
  void customDataIsCheckedAndKept() {
    float[] vertices = new float[3 * FlixelMesh.FLOATS_PER_VERTEX];
    int[] indices = { 0, 1, 2 };
    FlixelMesh mesh = new FlixelMesh(vertices, indices);
    assertSame(vertices, mesh.getVertices());
    assertSame(indices, mesh.getIndices());
    assertEquals(3, mesh.getVertexCount());
    assertThrows(IllegalArgumentException.class, () -> new FlixelMesh(new float[7], new int[0]));
    assertThrows(IllegalArgumentException.class, () -> new FlixelMesh(vertices, new int[] { 0, 1 }));
    assertThrows(IllegalArgumentException.class, () -> new FlixelMesh(vertices, new int[] { 0, 1, 3 }));
    assertThrows(IllegalArgumentException.class, () -> new FlixelMesh(vertices, new int[] { 0, -1, 2 }));
    assertThrows(NullPointerException.class, () -> new FlixelMesh(null, indices));
  }

  @Test
  void destroyingAMeshThatWasNeverUploadedOnlyMarksIt() {
    FlixelMesh mesh = FlixelMesh.box(1f);
    assertFalse(mesh.isUploaded());
    mesh.destroy();
    mesh.destroy();
    assertTrue(mesh.isDestroyed());
    assertFalse(mesh.isUploaded());
  }

  @Test
  void theBuiltInShapesMeasureTheirBoundsOnce() {
    FlixelMesh box = FlixelMesh.box(2f, 4f, 6f);
    assertBounds(box, -1f, -2f, -3f, 1f, 2f, 3f);
    assertSame(box.getBounds(), box.getBounds());
    assertBounds(FlixelMesh.plane(10f, 4f), -5f, 0f, -2f, 5f, 0f, 2f);
    assertBounds(FlixelMesh.sphere(0.5f), -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f);
    assertTrue(new FlixelMesh(new float[0], new int[0]).getBounds().isEmpty());
  }

  private static void assertBounds(FlixelMesh mesh, float minX, float minY, float minZ, float maxX, float maxY,
      float maxZ) {
    assertEquals(minX, mesh.getBounds().getMinX(), EPSILON);
    assertEquals(minY, mesh.getBounds().getMinY(), EPSILON);
    assertEquals(minZ, mesh.getBounds().getMinZ(), EPSILON);
    assertEquals(maxX, mesh.getBounds().getMaxX(), EPSILON);
    assertEquals(maxY, mesh.getBounds().getMaxY(), EPSILON);
    assertEquals(maxZ, mesh.getBounds().getMaxZ(), EPSILON);
  }
}
