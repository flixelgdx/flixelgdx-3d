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
import org.jetbrains.annotations.Nullable;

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
 * <h2>Tangents</h2>
 *
 * <p>A normal map bends the light on a surface without adding vertices, like the bumps painted into the bark of a
 * tree. Its colors are directions measured along the surface, so the shader needs to
 * know which way the texture's right ({@code u}) runs on the surface at each vertex: that is the <em>tangent</em>. A
 * mesh may carry one tangent per vertex, {@value #FLOATS_PER_TANGENT} floats each: the direction x, y, z (at right
 * angles to the normal, in the direction {@code u} grows), and a sign w of 1 or -1 that says which way the texture's
 * up runs ({@code bitangent = cross(normal, tangent.xyz) * w}, pointing toward the top of the image).
 *
 * <p>Tangents are optional. A mesh without them keeps the plain {@value #FLOATS_PER_VERTEX}-float layout and costs
 * no extra memory; the physically based shader then works the tangent out per pixel from screen-space derivatives,
 * which needs nothing stored but is less exact. {@link #generateTangents()} computes them once from the positions,
 * normals and texture coordinates, and glTF models get them from the file or have them computed when their material
 * has a normal map. They are kept in their own array and GPU buffer, next to the vertices, so meshes without normal maps
 * never pay for them.
 *
 * <h2>Skinning</h2>
 *
 * <p>A skinned mesh bends with a skeleton, like a glove on a hand. Each vertex names up to four <em>joints</em> (the
 * bones of the skeleton, by their index in the model file's skin) and how much each one pulls it (its
 * <em>weights</em>, which add up to 1): a vertex on the elbow may follow the upper arm by half and the forearm by
 * half. The joints and weights are optional, {@value #INFLUENCES} of each per vertex, kept in their own arrays and GPU
 * buffers like tangents, so meshes that do not bend never pay for them. A glTF model's skinned meshes get them from the
 * file; {@link FlixelModel} poses the skeleton and the renderer bends the vertices on the GPU.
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

  /** The number of floats in one tangent: a direction (3) and the handedness sign (1). */
  public static final int FLOATS_PER_TANGENT = 4;

  /** The number of joints that may pull each vertex of a skinned mesh, and of weights that say how much. */
  public static final int INFLUENCES = 4;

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
  private float @Nullable [] tangents;
  private final short @Nullable [] joints;
  private final float @Nullable [] weights;
  private GpuBuffer vertexBuffer;
  private GpuBuffer indexBuffer;
  @Nullable
  private GpuBuffer tangentBuffer;
  @Nullable
  private GpuBuffer jointBuffer;
  @Nullable
  private GpuBuffer weightBuffer;
  private int generation;

  private boolean destroyed;
  // Set when the vertices (and tangents) were changed in place, so the next upload writes them again.
  private boolean changed;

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
    this(vertices, indices, null);
  }

  /**
   * Creates a mesh from vertex, index and tangent data.
   *
   * <p>The arrays are kept, not copied, so do not change them after the mesh was drawn for the first time: the GPU
   * would keep showing the old data.
   *
   * @param vertices The vertices, {@value #FLOATS_PER_VERTEX} floats each, in the order described above.
   * @param indices The triangles, three vertex indices each.
   * @param tangents One tangent per vertex, {@value #FLOATS_PER_TANGENT} floats each (see the class description), or
   *     {@code null} for none.
   * @throws IllegalArgumentException If {@code vertices} is not a whole number of vertices, {@code indices} is not
   *     a whole number of triangles, an index points past the last vertex, or {@code tangents} does not hold one
   *     tangent per vertex.
   */
  public FlixelMesh(float @NotNull [] vertices, int @NotNull [] indices, float @Nullable [] tangents) {
    this(vertices, indices, tangents, null, null);
  }

  /**
   * Creates a mesh from vertex, index, tangent and skin data.
   *
   * <p>The arrays are kept, not copied, so do not change them after the mesh was drawn for the first time: the GPU
   * would keep showing the old data.
   *
   * @param vertices The vertices, {@value #FLOATS_PER_VERTEX} floats each, in the order described above.
   * @param indices The triangles, three vertex indices each.
   * @param tangents One tangent per vertex, {@value #FLOATS_PER_TANGENT} floats each (see the class description), or
   *     {@code null} for none.
   * @param joints {@value #INFLUENCES} joint indices per vertex, as unsigned 16-bit values (read them with
   *     {@code joint & 0xFFFF}), or {@code null} for a mesh that is not skinned.
   * @param weights {@value #INFLUENCES} weights per vertex, one for each of its joints, adding up to 1 (see
   *     {@link #normalizeWeights(float[])}), or {@code null} for a mesh that is not skinned.
   * @throws IllegalArgumentException If {@code vertices} is not a whole number of vertices, {@code indices} is not
   *     a whole number of triangles, an index points past the last vertex, {@code tangents} does not hold one
   *     tangent per vertex, only one of {@code joints} and {@code weights} is given, or they do not hold
   *     {@value #INFLUENCES} values per vertex.
   */
  public FlixelMesh(float @NotNull [] vertices, int @NotNull [] indices, float @Nullable [] tangents,
      short @Nullable [] joints, float @Nullable [] weights) {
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
    if (tangents != null && tangents.length != count * FLOATS_PER_TANGENT) {
      throw new IllegalArgumentException("The tangent array has " + tangents.length + " floats, but " + count
          + " vertices need " + count * FLOATS_PER_TANGENT + ".");
    }
    if ((joints == null) != (weights == null)) {
      throw new IllegalArgumentException("A skinned mesh needs both joints and weights.");
    }
    if (joints != null && (joints.length != count * INFLUENCES || weights.length != count * INFLUENCES)) {
      throw new IllegalArgumentException("A skinned mesh needs " + INFLUENCES + " joints and " + INFLUENCES
          + " weights for each of its " + count + " vertices.");
    }
    this.vertices = vertices;
    this.indices = indices;
    this.tangents = tangents;
    this.joints = joints;
    this.weights = weights;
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
   * Computes one tangent per vertex from the positions, normals and texture coordinates of a mesh's data.
   *
   * <p>It follows the idea of MikkTSpace, the method most modeling tools bake normal maps with: every triangle works
   * out the directions in which {@code u} and {@code v} grow across it, each vertex adds those of its triangles up,
   * weighted by the angle the triangle makes at that corner, and the sum is turned to lie flat on the surface (at
   * right angles to the vertex normal) and normalized. The sign w is 1 when the texture's up runs along
   * {@code cross(normal, tangent)}, as it does for a texture that is not mirrored, and -1 otherwise. Unlike the full
   * MikkTSpace, vertices are never split, so at a seam where a mirrored half of a texture meets the other half the
   * result can differ a little from a baked map. A vertex whose triangles have no usable texture coordinates gets any
   * direction at right angles to its normal, so it is never broken.
   *
   * <pre>{@code
   * // 4 vertices of a quad facing +z, with the texture upright: every tangent is (1, 0, 0, 1).
   * float[] tangents = FlixelMesh.computeTangents(vertices, indices);
   * }</pre>
   *
   * @param vertices The vertices, {@value #FLOATS_PER_VERTEX} floats each.
   * @param indices The triangles, three vertex indices each.
   * @return A new array with {@value #FLOATS_PER_TANGENT} floats per vertex.
   */
  public static float @NotNull [] computeTangents(float @NotNull [] vertices, int @NotNull [] indices) {
    int count = vertices.length / FLOATS_PER_VERTEX;
    float[] sumT = new float[count * 3];
    float[] sumB = new float[count * 3];
    for (int t = 0; t + 2 < indices.length; t += 3) {
      int a = indices[t];
      int b = indices[t + 1];
      int c = indices[t + 2];
      int pa = a * FLOATS_PER_VERTEX;
      int pb = b * FLOATS_PER_VERTEX;
      int pc = c * FLOATS_PER_VERTEX;
      float e1x = vertices[pb] - vertices[pa];
      float e1y = vertices[pb + 1] - vertices[pa + 1];
      float e1z = vertices[pb + 2] - vertices[pa + 2];
      float e2x = vertices[pc] - vertices[pa];
      float e2y = vertices[pc + 1] - vertices[pa + 1];
      float e2z = vertices[pc + 2] - vertices[pa + 2];
      float du1 = vertices[pb + 6] - vertices[pa + 6];
      float dv1 = vertices[pb + 7] - vertices[pa + 7];
      float du2 = vertices[pc + 6] - vertices[pa + 6];
      float dv2 = vertices[pc + 7] - vertices[pa + 7];
      float det = du1 * dv2 - du2 * dv1;
      if (!(Math.abs(det) > 1e-12f)) {
        continue;
      }
      float r = 1f / det;
      // The directions in which u and v grow across the triangle (dP/du and dP/dv), normalized.
      float tx = (e1x * dv2 - e2x * dv1) * r;
      float ty = (e1y * dv2 - e2y * dv1) * r;
      float tz = (e1z * dv2 - e2z * dv1) * r;
      float bx = (e2x * du1 - e1x * du2) * r;
      float by = (e2y * du1 - e1y * du2) * r;
      float bz = (e2z * du1 - e1z * du2) * r;
      float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
      float bl = (float) Math.sqrt(bx * bx + by * by + bz * bz);
      if (!(tl > 0f) || !(bl > 0f)) {
        continue;
      }
      tx /= tl;
      ty /= tl;
      tz /= tl;
      bx /= bl;
      by /= bl;
      bz /= bl;
      addCorner(sumT, sumB, a, angle(vertices, pa, pb, pc), tx, ty, tz, bx, by, bz);
      addCorner(sumT, sumB, b, angle(vertices, pb, pc, pa), tx, ty, tz, bx, by, bz);
      addCorner(sumT, sumB, c, angle(vertices, pc, pa, pb), tx, ty, tz, bx, by, bz);
    }
    float[] out = new float[count * FLOATS_PER_TANGENT];
    for (int v = 0; v < count; v++) {
      int p = v * FLOATS_PER_VERTEX;
      float nx = vertices[p + 3];
      float ny = vertices[p + 4];
      float nz = vertices[p + 5];
      float tx = sumT[v * 3];
      float ty = sumT[v * 3 + 1];
      float tz = sumT[v * 3 + 2];
      // Gram-Schmidt: remove the part along the normal, so the tangent lies flat on the surface.
      float along = nx * tx + ny * ty + nz * tz;
      tx -= nx * along;
      ty -= ny * along;
      tz -= nz * along;
      float length = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
      if (!(length > 1e-6f)) {
        // No usable texture coordinates: any direction at right angles to the normal, from the axis it is least
        // aligned with.
        float ax = Math.abs(nx) < 0.9f ? 1f : 0f;
        float ay = 1f - ax;
        tx = ay * nz;
        ty = -ax * nz;
        tz = ax * ny - ay * nx;
        length = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (!(length > 0f)) {
          tx = 1f;
          ty = 0f;
          tz = 0f;
          length = 1f;
        }
      }
      tx /= length;
      ty /= length;
      tz /= length;
      // cross(normal, tangent) points toward the top of the image when the texture is not mirrored, which is where
      // v shrinks, so it points away from dP/dv.
      float cx = ny * tz - nz * ty;
      float cy = nz * tx - nx * tz;
      float cz = nx * ty - ny * tx;
      float handedness = cx * sumB[v * 3] + cy * sumB[v * 3 + 1] + cz * sumB[v * 3 + 2];
      int at = v * FLOATS_PER_TANGENT;
      out[at] = tx;
      out[at + 1] = ty;
      out[at + 2] = tz;
      out[at + 3] = handedness > 0f ? -1f : 1f;
    }
    return out;
  }

  /**
   * Computes this mesh's tangents with {@link #computeTangents(float[], int[])}, if it has none yet, so normal maps
   * drawn on it use them.
   *
   * <p>Call it once, when the mesh is created (it allocates the tangent array); a mesh that already has tangents keeps
   * them. They are sent to the GPU the next time the mesh is drawn.
   *
   * <pre>{@code
   * FlixelMesh wall = FlixelMesh.box(4f, 3f, 0.2f).generateTangents();
   * }</pre>
   *
   * @return This mesh, for chaining.
   */
  public @NotNull FlixelMesh generateTangents() {
    if (tangents == null) {
      tangents = computeTangents(vertices, indices);
    }
    return this;
  }

  // Returns the angle at corner p of the triangle (p, q, r), in radians.
  private static float angle(float[] vertices, int p, int q, int r) {
    float ax = vertices[q] - vertices[p];
    float ay = vertices[q + 1] - vertices[p + 1];
    float az = vertices[q + 2] - vertices[p + 2];
    float bx = vertices[r] - vertices[p];
    float by = vertices[r + 1] - vertices[p + 1];
    float bz = vertices[r + 2] - vertices[p + 2];
    float la = (float) Math.sqrt(ax * ax + ay * ay + az * az);
    float lb = (float) Math.sqrt(bx * bx + by * by + bz * bz);
    if (!(la > 0f) || !(lb > 0f)) {
      return 0f;
    }
    float cos = (ax * bx + ay * by + az * bz) / (la * lb);
    return (float) Math.acos(Math.max(-1f, Math.min(1f, cos)));
  }

  private static void addCorner(float[] sumT, float[] sumB, int vertex, float weight, float tx, float ty, float tz,
      float bx, float by, float bz) {
    int at = vertex * 3;
    sumT[at] += tx * weight;
    sumT[at + 1] += ty * weight;
    sumT[at + 2] += tz * weight;
    sumB[at] += bx * weight;
    sumB[at + 1] += by * weight;
    sumB[at + 2] += bz * weight;
  }

  /**
   * Makes the {@value #INFLUENCES} weights of every vertex add up to 1, the way skinning expects them.
   *
   * <p>Negative weights count as 0. A vertex whose weights add up to 0 gets a weight of 1 on its first joint, so it
   * still follows the skeleton instead of collapsing to the origin.
   *
   * @param weights {@value #INFLUENCES} weights per vertex, changed in place.
   */
  public static void normalizeWeights(float @NotNull [] weights) {
    for (int at = 0; at + INFLUENCES <= weights.length; at += INFLUENCES) {
      float sum = 0f;
      for (int i = 0; i < INFLUENCES; i++) {
        float weight = weights[at + i] > 0f ? weights[at + i] : 0f;
        weights[at + i] = weight;
        sum += weight;
      }
      if (sum > 0f && Float.isFinite(sum)) {
        for (int i = 0; i < INFLUENCES; i++) {
          weights[at + i] /= sum;
        }
      } else {
        weights[at] = 1f;
        for (int i = 1; i < INFLUENCES; i++) {
          weights[at + i] = 0f;
        }
      }
    }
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
      if (changed) {
        changed = false;
        queue.writeBuffer(vertexBuffer, 0L, vertices, 0, vertices.length);
        if (tangentBuffer != null) {
          queue.writeBuffer(tangentBuffer, 0L, tangents, 0, tangents.length);
        }
      }
      return (tangents == null || tangentBuffer != null || uploadTangents(device, queue, descriptor))
          && (joints == null || jointBuffer != null || uploadSkin(device, queue, descriptor));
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
    changed = false;
    return (tangents == null || uploadTangents(device, queue, descriptor))
        && (joints == null || uploadSkin(device, queue, descriptor));
  }

  /**
   * Remembers that the vertices (and tangents) were changed in place, as a model does when it blends morph targets,
   * so the next draw uploads them again into the same GPU buffers, and measures the bounds again.
   */
  void verticesChanged() {
    changed = true;
    bounds.clear();
    for (int v = 0; v < vertices.length; v += FLOATS_PER_VERTEX) {
      bounds.extend(vertices[v], vertices[v + 1], vertices[v + 2]);
    }
  }

  // Uploads the joints and weights into two buffers of their own, next to the vertices.
  private boolean uploadSkin(GpuDevice device, GpuQueue queue, GpuBufferDescriptor descriptor) {
    short[] jointData = joints;
    float[] weightData = weights;
    descriptor.reset();
    descriptor.label = "flixel3d mesh joints";
    descriptor.usage = GpuBufferUsage.VERTEX | GpuBufferUsage.COPY_DST;
    descriptor.size = (long) jointData.length * 2L;
    jointBuffer = device.createBuffer(descriptor);
    descriptor.reset();
    descriptor.label = "flixel3d mesh weights";
    descriptor.usage = GpuBufferUsage.VERTEX | GpuBufferUsage.COPY_DST;
    descriptor.size = (long) weightData.length * 4L;
    weightBuffer = device.createBuffer(descriptor);
    if (jointBuffer == null || weightBuffer == null) {
      if (jointBuffer != null) {
        jointBuffer.release();
        jointBuffer = null;
      }
      if (weightBuffer != null) {
        weightBuffer.release();
        weightBuffer = null;
      }
      return false;
    }
    queue.writeBuffer(jointBuffer, 0L, jointData, 0, jointData.length);
    queue.writeBuffer(weightBuffer, 0L, weightData, 0, weightData.length);
    return true;
  }

  // Uploads the tangents into their own buffer, next to the vertices.
  private boolean uploadTangents(GpuDevice device, GpuQueue queue, GpuBufferDescriptor descriptor) {
    float[] data = tangents;
    descriptor.reset();
    descriptor.label = "flixel3d mesh tangents";
    descriptor.usage = GpuBufferUsage.VERTEX | GpuBufferUsage.COPY_DST;
    descriptor.size = (long) data.length * 4L;
    tangentBuffer = device.createBuffer(descriptor);
    if (tangentBuffer == null) {
      return false;
    }
    queue.writeBuffer(tangentBuffer, 0L, data, 0, data.length);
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
    if (tangentBuffer != null) {
      tangentBuffer.release();
      tangentBuffer = null;
    }
    if (jointBuffer != null) {
      jointBuffer.release();
      jointBuffer = null;
    }
    if (weightBuffer != null) {
      weightBuffer.release();
      weightBuffer = null;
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
   * Returns whether the mesh carries a tangent per vertex, for normal maps.
   *
   * @return {@code true} when it was created with tangents or {@link #generateTangents()} was called.
   */
  public boolean hasTangents() {
    return tangents != null;
  }

  /**
   * Returns whether the mesh carries joints and weights, so it can bend with a skeleton.
   *
   * @return {@code true} when it was created with joints and weights.
   */
  public boolean isSkinned() {
    return joints != null;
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

  @Nullable
  GpuBuffer getTangentBuffer() {
    return tangentBuffer;
  }

  @Nullable
  GpuBuffer getJointBuffer() {
    return jointBuffer;
  }

  @Nullable
  GpuBuffer getWeightBuffer() {
    return weightBuffer;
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

  /**
   * Returns the tangent data. The array belongs to the mesh; read it, but do not change it.
   *
   * @return The tangents, {@value #FLOATS_PER_TANGENT} floats per vertex, or {@code null} when the mesh has none.
   */
  public float @Nullable [] getTangents() {
    return tangents;
  }

  /**
   * Returns the joints of a skinned mesh. The array belongs to the mesh; read it, but do not change it.
   *
   * @return {@value #INFLUENCES} joint indices per vertex, as unsigned 16-bit values ({@code joint & 0xFFFF}), or
   *     {@code null} when the mesh is not skinned.
   */
  public short @Nullable [] getJoints() {
    return joints;
  }

  /**
   * Returns the weights of a skinned mesh. The array belongs to the mesh; read it, but do not change it.
   *
   * @return {@value #INFLUENCES} weights per vertex, or {@code null} when the mesh is not skinned.
   */
  public float @Nullable [] getWeights() {
    return weights;
  }

  public int getVertexCount() {
    return vertexCount;
  }

  public boolean isDestroyed() {
    return destroyed;
  }

}
