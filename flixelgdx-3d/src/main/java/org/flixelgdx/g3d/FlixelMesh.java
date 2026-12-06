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

import org.flixelgdx.g3d.math.FlixelBox3;
import org.jetbrains.annotations.NotNull;

import io.github.stringdotjar.jwebgpu.GpuBuffer;
import io.github.stringdotjar.jwebgpu.GpuBufferDescriptor;
import io.github.stringdotjar.jwebgpu.GpuBufferUsage;
import io.github.stringdotjar.jwebgpu.GpuDevice;
import io.github.stringdotjar.jwebgpu.GpuQueue;

import java.util.Objects;

/**
 * The shape of a 3D object: a list of vertices and a list of triangles that connect them.
 *
 * <p>Think of a mesh as a wireframe sculpture. The vertices are the joints, each with a position, a normal (the
 * direction the surface faces at that joint, used for lighting) and a texture coordinate (which point of a texture
 * is glued to that joint). The indices say which three joints make each triangle. A mesh only describes the shape;
 * a {@link FlixelModel} pairs it with a {@link FlixelMaterial} and a place in the world.
 *
 * <pre>{@code
 * FlixelMesh crate = FlixelMesh.box(1f, 1f, 1f);
 * FlixelMesh ground = FlixelMesh.plane(20f, 20f);
 * FlixelMesh ball = FlixelMesh.sphere(0.5f);
 *
 * scene.add(new FlixelModel(crate, FlixelMaterial.lit(FlixelColor.ORANGE)));
 * }</pre>
 *
 * <h2>Data layout</h2>
 *
 * <p>Each vertex is {@value #FLOATS_PER_VERTEX} floats in this order: position x, y, z, normal x, y, z, then
 * texture coordinate u, v. That matches the {@code Flixel3dVertexInput} struct of the 3D shader preamble (see
 * {@link FlixelWgsl3d}). Positions use the extension's coordinates: y-up, right-handed, and 1 unit is 1 meter.
 * Texture coordinates start at the top-left of the texture, like every FlixelGDX texture. Triangles are wound
 * counterclockwise when seen from the side the surface faces, which is the side that is drawn unless the material
 * is double-sided.
 *
 * <h2>Bounds</h2>
 *
 * <p>When a mesh is created it measures the box around its vertices once ({@link #getBounds()}). The renderer moves
 * that box into the world to skip meshes the camera cannot see, and sorts see-through meshes by its center, so the
 * vertices are never walked again while drawing.
 *
 * <h2>GPU memory</h2>
 *
 * <p>The data is copied to the GPU the first time the mesh is drawn, once, and the GPU copy is reused every frame
 * after that. The arrays stay in memory too, so the mesh can be uploaded again if the GPU is lost (for example when
 * a mobile game returns from the background). One mesh can be shared by any number of models. Call
 * {@link #destroy()} when no model uses it anymore to free its GPU memory.
 */
public class FlixelMesh {

  /** The number of floats in one vertex: a position (3), a normal (3) and a texture coordinate (2). */
  public static final int FLOATS_PER_VERTEX = 8;

  private static final int DEFAULT_SPHERE_SEGMENTS = 32;
  private static final int DEFAULT_SPHERE_RINGS = 16;

  // The six faces of a box: the outward normal, then the right (u) and up (v) directions seen from outside.
  private static final float[][] BOX_FACES = {
      { 1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f },
      { -1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f },
      { 0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, -1f },
      { 0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f },
      { 0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f },
      { 0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f },
  };

  private final float[] vertices;
  private final int[] indices;
  private final FlixelBox3 bounds = new FlixelBox3();
  private final int vertexCount;
  private GpuBuffer vertexBuffer;
  private GpuBuffer indexBuffer;
  private int generation;

  private boolean destroyed;

  /**
   * Creates a mesh from vertex and index data.
   *
   * <p>The arrays are kept, not copied, so do not change them after the mesh was drawn for the first time: the GPU
   * would keep showing the old data.
   *
   * @param vertices The vertices, {@value #FLOATS_PER_VERTEX} floats each, in the order described above.
   * @param indices The triangles, three vertex indices each.
   * @throws IllegalArgumentException If {@code vertices} is not a whole number of vertices, {@code indices} is not
   *     a whole number of triangles, or an index points past the last vertex.
   */
  public FlixelMesh(float @NotNull [] vertices, int @NotNull [] indices) {
    Objects.requireNonNull(vertices, "The vertices cannot be null.");
    Objects.requireNonNull(indices, "The indices cannot be null.");
    if (vertices.length % FLOATS_PER_VERTEX != 0) {
      throw new IllegalArgumentException("The vertex array has " + vertices.length + " floats, which is not a "
          + "multiple of " + FLOATS_PER_VERTEX + ".");
    }
    if (indices.length % 3 != 0) {
      throw new IllegalArgumentException("The index array has " + indices.length + " indices, which is not a "
          + "multiple of 3.");
    }
    int count = vertices.length / FLOATS_PER_VERTEX;
    for (int index : indices) {
      if (index < 0 || index >= count) {
        throw new IllegalArgumentException("The index " + index + " points outside the " + count + " vertices.");
      }
    }
    this.vertices = vertices;
    this.indices = indices;
    this.vertexCount = count;
    for (int v = 0; v < vertices.length; v += FLOATS_PER_VERTEX) {
      bounds.extend(vertices[v], vertices[v + 1], vertices[v + 2]);
    }
  }

  /**
   * Builds a cube with sides of the given length, centered on the origin.
   *
   * @param size The length of each side, in meters.
   * @return The new mesh.
   * @see #box(float, float, float)
   */
  public static @NotNull FlixelMesh box(float size) {
    return box(size, size, size);
  }

  /**
   * Builds a box centered on the origin.
   *
   * <p>Each of the six faces has its own four vertices, so every face has a flat normal and shows a whole texture,
   * like a crate with the same picture glued on every side. That makes 24 vertices and 12 triangles.
   *
   * @param width The size on the x axis, in meters.
   * @param height The size on the y axis, in meters.
   * @param depth The size on the z axis, in meters.
   * @return The new mesh.
   */
  public static @NotNull FlixelMesh box(float width, float height, float depth) {
    float hx = width * 0.5f;
    float hy = height * 0.5f;
    float hz = depth * 0.5f;
    float[] vertices = new float[6 * 4 * FLOATS_PER_VERTEX];
    int[] indices = new int[6 * 6];
    int v = 0;
    int i = 0;
    for (int face = 0; face < BOX_FACES.length; face++) {
      float[] f = BOX_FACES[face];
      int first = face * 4;
      for (int corner = 0; corner < 4; corner++) {
        // Corners go bottom-left, bottom-right, top-right, top-left as seen from outside.
        float su = corner == 0 || corner == 3 ? -1f : 1f;
        float sv = corner < 2 ? -1f : 1f;
        vertices[v++] = (f[0] + su * f[3] + sv * f[6]) * hx;
        vertices[v++] = (f[1] + su * f[4] + sv * f[7]) * hy;
        vertices[v++] = (f[2] + su * f[5] + sv * f[8]) * hz;
        vertices[v++] = f[0];
        vertices[v++] = f[1];
        vertices[v++] = f[2];
        vertices[v++] = su < 0f ? 0f : 1f;
        vertices[v++] = sv < 0f ? 1f : 0f;
      }
      i = quad(indices, i, first, first + 1, first + 2, first + 3);
    }
    return new FlixelMesh(vertices, indices);
  }

  /**
   * Builds a flat square on the ground (the xz plane), facing up, centered on the origin.
   *
   * @param width The size on the x axis, in meters.
   * @param depth The size on the z axis, in meters.
   * @return The new mesh.
   * @see #plane(float, float, int, int)
   */
  public static @NotNull FlixelMesh plane(float width, float depth) {
    return plane(width, depth, 1, 1);
  }

  /**
   * Builds a flat grid on the ground (the xz plane), facing up ({@code +y}), centered on the origin.
   *
   * <p>A plane with more segments has more vertices, which matters for custom vertex shaders that move vertices
   * around, such as waves on water. The texture is stretched once over the whole plane; the top of the texture is
   * at the far end ({@code -z}).
   *
   * @param width The size on the x axis, in meters.
   * @param depth The size on the z axis, in meters.
   * @param segmentsX How many cells the plane is split into along x. Must be at least 1.
   * @param segmentsZ How many cells the plane is split into along z. Must be at least 1.
   * @return The new mesh.
   * @throws IllegalArgumentException If a segment count is below 1.
   */
  public static @NotNull FlixelMesh plane(float width, float depth, int segmentsX, int segmentsZ) {
    if (segmentsX < 1 || segmentsZ < 1) {
      throw new IllegalArgumentException("A plane needs at least one segment on each axis.");
    }
    int columns = segmentsX + 1;
    float[] vertices = new float[columns * (segmentsZ + 1) * FLOATS_PER_VERTEX];
    int[] indices = new int[segmentsX * segmentsZ * 6];
    int v = 0;
    for (int row = 0; row <= segmentsZ; row++) {
      float t = (float) row / segmentsZ;
      for (int column = 0; column <= segmentsX; column++) {
        float s = (float) column / segmentsX;
        vertices[v++] = (s - 0.5f) * width;
        vertices[v++] = 0f;
        vertices[v++] = (0.5f - t) * depth;
        vertices[v++] = 0f;
        vertices[v++] = 1f;
        vertices[v++] = 0f;
        vertices[v++] = s;
        vertices[v++] = 1f - t;
      }
    }
    int i = 0;
    for (int row = 0; row < segmentsZ; row++) {
      for (int column = 0; column < segmentsX; column++) {
        int a = row * columns + column;
        i = quad(indices, i, a, a + 1, a + columns + 1, a + columns);
      }
    }
    return new FlixelMesh(vertices, indices);
  }

  /**
   * Builds a smooth sphere centered on the origin, with 32 segments around and 16 rings from pole to pole.
   *
   * @param radius The radius, in meters.
   * @return The new mesh.
   * @see #sphere(float, int, int)
   */
  public static @NotNull FlixelMesh sphere(float radius) {
    return sphere(radius, DEFAULT_SPHERE_SEGMENTS, DEFAULT_SPHERE_RINGS);
  }

  /**
   * Builds a smooth sphere centered on the origin, made like a globe: rings of latitude from the north pole
   * ({@code +y}) to the south pole, each split into segments of longitude.
   *
   * <p>The normals point straight out from the center, so the lighting is smooth. The texture wraps around once,
   * like a world map on a globe: its left edge starts at {@code +z} and goes around toward {@code +x}, and its top
   * is the north pole. More segments and rings make a rounder sphere with more vertices.
   *
   * @param radius The radius, in meters. Must be greater than zero.
   * @param segments How many slices go around the sphere. Must be at least 3.
   * @param rings How many bands go from pole to pole. Must be at least 2.
   * @return The new mesh.
   * @throws IllegalArgumentException If the radius is not positive or a count is too small.
   */
  public static @NotNull FlixelMesh sphere(float radius, int segments, int rings) {
    if (!(radius > 0f)) {
      throw new IllegalArgumentException("A sphere needs a radius greater than zero.");
    }
    if (segments < 3 || rings < 2) {
      throw new IllegalArgumentException("A sphere needs at least 3 segments and 2 rings.");
    }
    int columns = segments + 1;
    float[] vertices = new float[columns * (rings + 1) * FLOATS_PER_VERTEX];
    // The top and bottom bands have one triangle per segment (the other one would be flat), the rest have two.
    int[] indices = new int[(rings - 1) * segments * 6];
    int v = 0;
    for (int ring = 0; ring <= rings; ring++) {
      double phi = Math.PI * ring / rings;
      float y = (float) Math.cos(phi);
      float sinPhi = (float) Math.sin(phi);
      for (int segment = 0; segment <= segments; segment++) {
        double theta = 2.0 * Math.PI * segment / segments;
        float nx = ring == 0 || ring == rings ? 0f : sinPhi * (float) Math.sin(theta);
        float nz = ring == 0 || ring == rings ? 0f : sinPhi * (float) Math.cos(theta);
        float ny = ring == 0 ? 1f : ring == rings ? -1f : y;
        vertices[v++] = nx * radius;
        vertices[v++] = ny * radius;
        vertices[v++] = nz * radius;
        vertices[v++] = nx;
        vertices[v++] = ny;
        vertices[v++] = nz;
        vertices[v++] = (float) segment / segments;
        vertices[v++] = (float) ring / rings;
      }
    }
    int i = 0;
    for (int ring = 0; ring < rings; ring++) {
      for (int segment = 0; segment < segments; segment++) {
        int upperLeft = ring * columns + segment;
        int upperRight = upperLeft + 1;
        int lowerLeft = upperLeft + columns;
        int lowerRight = lowerLeft + 1;
        if (ring != rings - 1) {
          indices[i++] = lowerLeft;
          indices[i++] = lowerRight;
          indices[i++] = upperRight;
        }
        if (ring != 0) {
          indices[i++] = lowerLeft;
          indices[i++] = upperRight;
          indices[i++] = upperLeft;
        }
      }
    }
    return new FlixelMesh(vertices, indices);
  }

  /**
   * Frees the GPU copy of this mesh. A destroyed mesh is skipped when drawn, and cannot be used again.
   *
   * <p>The mesh is not destroyed when a model that uses it is destroyed, because other models may share it.
   */
  public void destroy() {
    if (destroyed) {
      return;
    }
    destroyed = true;
    releaseBuffers();
  }

  /**
   * Makes sure the GPU copy exists on the given device, uploading the data once.
   *
   * @param device The device to create the buffers on.
   * @param queue The queue to copy the data through.
   * @param deviceGeneration The renderer's device generation. When it changed since the last upload, the old
   *     buffers belong to a lost device and are replaced.
   * @param descriptor A reusable descriptor to fill.
   * @return {@code true} when the buffers are ready to draw from.
   */
  boolean upload(GpuDevice device, GpuQueue queue, int deviceGeneration, GpuBufferDescriptor descriptor) {
    if (destroyed || indices.length == 0) {
      return false;
    }
    if (vertexBuffer != null && generation == deviceGeneration) {
      return true;
    }
    releaseBuffers();
    descriptor.reset();
    descriptor.label = "flixel3d mesh vertices";
    descriptor.usage = GpuBufferUsage.VERTEX | GpuBufferUsage.COPY_DST;
    descriptor.size = (long) vertices.length * 4L;
    vertexBuffer = device.createBuffer(descriptor);
    descriptor.reset();
    descriptor.label = "flixel3d mesh indices";
    descriptor.usage = GpuBufferUsage.INDEX | GpuBufferUsage.COPY_DST;
    descriptor.size = (long) indices.length * 4L;
    indexBuffer = device.createBuffer(descriptor);
    if (vertexBuffer == null || indexBuffer == null) {
      releaseBuffers();
      return false;
    }
    queue.writeBuffer(vertexBuffer, 0L, vertices, 0, vertices.length);
    queue.writeBuffer(indexBuffer, 0L, indices, 0, indices.length);
    generation = deviceGeneration;
    return true;
  }

  private void releaseBuffers() {
    if (vertexBuffer != null) {
      vertexBuffer.release();
      vertexBuffer = null;
    }
    if (indexBuffer != null) {
      indexBuffer.release();
      indexBuffer = null;
    }
  }

  // Writes the two counterclockwise triangles of a quad whose corners go bottom-left, bottom-right, top-right,
  // top-left, and returns the next free index.
  private static int quad(int[] indices, int at, int bottomLeft, int bottomRight, int topRight, int topLeft) {
    indices[at] = bottomLeft;
    indices[at + 1] = bottomRight;
    indices[at + 2] = topRight;
    indices[at + 3] = bottomLeft;
    indices[at + 4] = topRight;
    indices[at + 5] = topLeft;
    return at + 6;
  }

  /**
   * Returns the number of indices, three per triangle.
   *
   * @return The length of the index array.
   */
  public int getIndexCount() {
    return indices.length;
  }

  /**
   * Returns the number of triangles.
   *
   * @return The index count divided by 3.
   */
  public int getTriangleCount() {
    return indices.length / 3;
  }

  /**
   * Returns whether the data is on the GPU right now.
   *
   * @return {@code true} after the mesh was drawn and until it is destroyed.
   */
  public boolean isUploaded() {
    return vertexBuffer != null;
  }

  GpuBuffer getVertexBuffer() {
    return vertexBuffer;
  }

  GpuBuffer getIndexBuffer() {
    return indexBuffer;
  }

  /**
   * Returns the vertex data. The array belongs to the mesh; read it, but do not change it.
   *
   * @return The vertices, {@value #FLOATS_PER_VERTEX} floats each.
   */
  public float @NotNull [] getVertices() {
    return vertices;
  }

  /**
   * Returns the triangle data. The array belongs to the mesh; read it, but do not change it.
   *
   * @return The vertex indices, three per triangle.
   */
  public int @NotNull [] getIndices() {
    return indices;
  }

  /**
   * Returns the box around every vertex of the mesh, in the mesh's own space, measured once when it was created.
   *
   * <p>The box belongs to the mesh; read it, or copy it, but do not change it. A mesh without vertices has an empty
   * box.
   *
   * @return The local bounds.
   */
  public @NotNull FlixelBox3 getBounds() {
    return bounds;
  }

  public int getVertexCount() {
    return vertexCount;
  }

  public boolean isDestroyed() {
    return destroyed;
  }

}
