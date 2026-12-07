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
import org.flixelgdx.backend.gpu.FlixelGpuBlend;
import org.flixelgdx.backend.gpu.FlixelGpuGraphics;
import org.flixelgdx.backend.gpu.FlixelGpuTexture;
import org.flixelgdx.backend.gpu.FlixelRingAllocator;
import org.flixelgdx.collections.FlixelArray;
import org.flixelgdx.collections.FlixelLongMap;
import org.flixelgdx.g3d.math.FlixelBox3;
import org.flixelgdx.g3d.math.FlixelFrustum;
import org.flixelgdx.g3d.math.FlixelMatrix3d;
import org.flixelgdx.g3d.math.FlixelVector3;
import org.flixelgdx.graphics.FlixelImage;
import org.flixelgdx.graphics.FlixelTexture;
import org.flixelgdx.graphics.FlixelUniformBuffer;
import org.flixelgdx.math.FlixelMatrix;
import org.flixelgdx.util.FlixelColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import io.github.stringdotjar.jwebgpu.GpuAddressMode;
import io.github.stringdotjar.jwebgpu.GpuBindGroup;
import io.github.stringdotjar.jwebgpu.GpuBindGroupDescriptor;
import io.github.stringdotjar.jwebgpu.GpuBindGroupEntry;
import io.github.stringdotjar.jwebgpu.GpuBindGroupLayout;
import io.github.stringdotjar.jwebgpu.GpuBindGroupLayoutDescriptor;
import io.github.stringdotjar.jwebgpu.GpuBindGroupLayoutEntry;
import io.github.stringdotjar.jwebgpu.GpuBlendState;
import io.github.stringdotjar.jwebgpu.GpuBuffer;
import io.github.stringdotjar.jwebgpu.GpuBufferBindingType;
import io.github.stringdotjar.jwebgpu.GpuBufferDescriptor;
import io.github.stringdotjar.jwebgpu.GpuBufferUsage;
import io.github.stringdotjar.jwebgpu.GpuCallbackMode;
import io.github.stringdotjar.jwebgpu.GpuColorWriteMask;
import io.github.stringdotjar.jwebgpu.GpuCommandEncoder;
import io.github.stringdotjar.jwebgpu.GpuCompareFunction;
import io.github.stringdotjar.jwebgpu.GpuCullMode;
import io.github.stringdotjar.jwebgpu.GpuDepthStencilState;
import io.github.stringdotjar.jwebgpu.GpuDevice;
import io.github.stringdotjar.jwebgpu.GpuErrorFilter;
import io.github.stringdotjar.jwebgpu.GpuErrorType;
import io.github.stringdotjar.jwebgpu.GpuFilterMode;
import io.github.stringdotjar.jwebgpu.GpuFragmentState;
import io.github.stringdotjar.jwebgpu.GpuFrontFace;
import io.github.stringdotjar.jwebgpu.GpuIndexFormat;
import io.github.stringdotjar.jwebgpu.GpuLimits;
import io.github.stringdotjar.jwebgpu.GpuLoadOp;
import io.github.stringdotjar.jwebgpu.GpuMipmapFilterMode;
import io.github.stringdotjar.jwebgpu.GpuOptionalBool;
import io.github.stringdotjar.jwebgpu.GpuPipelineLayout;
import io.github.stringdotjar.jwebgpu.GpuPipelineLayoutDescriptor;
import io.github.stringdotjar.jwebgpu.GpuPopErrorScopeStatus;
import io.github.stringdotjar.jwebgpu.GpuPrimitiveTopology;
import io.github.stringdotjar.jwebgpu.GpuQueue;
import io.github.stringdotjar.jwebgpu.GpuRenderPassColorAttachment;
import io.github.stringdotjar.jwebgpu.GpuRenderPassDepthStencilAttachment;
import io.github.stringdotjar.jwebgpu.GpuRenderPassDescriptor;
import io.github.stringdotjar.jwebgpu.GpuRenderPassEncoder;
import io.github.stringdotjar.jwebgpu.GpuRenderPipeline;
import io.github.stringdotjar.jwebgpu.GpuRenderPipelineDescriptor;
import io.github.stringdotjar.jwebgpu.GpuSampler;
import io.github.stringdotjar.jwebgpu.GpuSamplerBindingType;
import io.github.stringdotjar.jwebgpu.GpuSamplerDescriptor;
import io.github.stringdotjar.jwebgpu.GpuShaderModule;
import io.github.stringdotjar.jwebgpu.GpuShaderModuleDescriptor;
import io.github.stringdotjar.jwebgpu.GpuShaderSourceWGSL;
import io.github.stringdotjar.jwebgpu.GpuShaderStage;
import io.github.stringdotjar.jwebgpu.GpuStoreOp;
import io.github.stringdotjar.jwebgpu.GpuTexture;
import io.github.stringdotjar.jwebgpu.GpuTextureDescriptor;
import io.github.stringdotjar.jwebgpu.GpuTextureDimension;
import io.github.stringdotjar.jwebgpu.GpuTextureFormat;
import io.github.stringdotjar.jwebgpu.GpuTextureSampleType;
import io.github.stringdotjar.jwebgpu.GpuTextureUsage;
import io.github.stringdotjar.jwebgpu.GpuTextureView;
import io.github.stringdotjar.jwebgpu.GpuTextureViewDimension;
import io.github.stringdotjar.jwebgpu.GpuVertexAttribute;
import io.github.stringdotjar.jwebgpu.GpuVertexBufferLayout;
import io.github.stringdotjar.jwebgpu.GpuVertexFormat;
import io.github.stringdotjar.jwebgpu.GpuVertexStepMode;

import java.util.Arrays;

/**
 * Draws meshes into a 3D scene; the object a 3D object receives in {@link IFlixelBasic3d#draw3d(FlixelRenderer3d)}.
 *
 * <p>Think of it as the 3D version of the 2D batch: a 2D object hands pictures to the batch, and a 3D object hands
 * meshes to the renderer with {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix)}. There is one renderer for
 * the whole game. Once per frame, before any 2D camera draws, it renders every visible {@link FlixelScene3d} into
 * the scene's own color and depth targets; the scene then shows the result through the 2D batch.
 *
 * <h2>How a frame is recorded</h2>
 *
 * <p>The renderer borrows the frame's command encoder from the framework's WebGPU renderer for a moment (an
 * <em>external pass</em>) and records one render pass per scene. Everything a draw needs is prepared so that drawing
 * creates no objects:
 *
 * <ul>
 *   <li><b>Uniforms</b> (the camera and lights of each scene, and the matrices of each object) are copied into one
 *       ring buffer, each at its own aligned offset, and bound with dynamic offsets. The ring is rewound every frame
 *       and grows (once, between frames) when a frame did not fit.</li>
 *   <li><b>Pipelines</b> are built once per combination of shader, vertex layout, color and depth format, culling
 *       and alpha mode, then looked up by a number.</li>
 *   <li><b>Bind groups</b> are built once per material and rebuilt only when its texture (or the ring) changes.</li>
 *   <li><b>Meshes</b> are uploaded once, and a material's own values only when they change.</li>
 * </ul>
 *
 * <p>When the active graphics backend is not the WebGPU renderer (for example in tests or a headless run), nothing is
 * recorded: {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix)} only counts the request.
 */
public final class FlixelRenderer3d {

  /** The color format of a scene's color target, the same as every framework render target. */
  static final GpuTextureFormat COLOR_FORMAT = GpuTextureFormat.RGBA8_UNORM;

  /** The format of a scene's depth target. */
  static final GpuTextureFormat DEPTH_FORMAT = GpuTextureFormat.DEPTH24_PLUS;

  /**
   * The format of the shadow map. 32-bit floating point depth keeps the comparison precise over the whole range a
   * directional light's map covers.
   */
  static final GpuTextureFormat SHADOW_FORMAT = GpuTextureFormat.DEPTH32_FLOAT;

  /** The per-draw extras: a tint (red, green, blue, alpha), then the two rows of the texture coordinate transform. */
  static final int EXTRA_FLOATS = 10;

  /** The vertex layout of a plain mesh: one interleaved buffer of position, normal and texture coordinate. */
  static final int LAYOUT_PLAIN = 0;

  /** The vertex layout of a mesh with tangents: the plain buffer, and a second buffer with one tangent per vertex. */
  static final int LAYOUT_TANGENT = 1;

  /** The vertex layout of a skinned mesh: the plain buffer, then a buffer of joints and a buffer of weights. */
  static final int LAYOUT_SKINNED = 2;

  /** The vertex layout of a skinned mesh with tangents: the plain, tangent, joint and weight buffers. */
  static final int LAYOUT_SKINNED_TANGENT = 3;

  /** The vertex layout of an instanced draw: the plain buffer, then the instance buffer, which steps per instance. */
  static final int LAYOUT_INSTANCED = 4;

  /** The vertex layout of an instanced draw of a mesh with tangents: the plain, tangent and instance buffers. */
  static final int LAYOUT_INSTANCED_TANGENT = 5;

  /** The vertex layout of a sprite batch: the shared quad's plain buffer, then one sprite per instance. */
  static final int LAYOUT_SPRITES = 6;

  /** Culls back faces, the usual case: only the outside of a closed mesh is drawn. */
  static final int CULL_BACK = 0;

  /** Culls nothing, for double-sided materials. */
  static final int CULL_NONE = 1;

  /** Culls front faces, for the inverted hull of an outline. */
  static final int CULL_FRONT = 2;

  /** The depth pass vertex kind of a plain mesh: only its vertices. */
  static final int SHADOW_PLAIN = 0;

  /** The depth pass vertex kind of a skinned mesh: its vertices, joints and weights. */
  static final int SHADOW_SKINNED = 1;

  /** The depth pass vertex kind of an instanced draw: the mesh's vertices and the instance rows. */
  static final int SHADOW_INSTANCED = 2;

  /** The depth pass vertex kind of a sprite batch: the shared quad's vertices and the sprites. */
  static final int SHADOW_SPRITES = 3;

  /** An outline that is always off, for draws that never get one, such as 3D sprites. */
  static final FlixelOutline NO_OUTLINE = new FlixelOutline();

  /** The extras of a draw that shows a whole texture untinted (see {@link #EXTRA_FLOATS}). Never change them. */
  static final float[] PLAIN_EXTRAS = { 1f, 1f, 1f, 1f, 1f, 0f, 0f, 0f, 1f, 0f };

  private static final long INITIAL_RING_BYTES = 256L << 10;
  private static final long MAX_RING_BYTES = 64L << 20;
  private static final int FRAME_INTS = FlixelWgsl3d.FRAME_SIZE / 4;
  private static final int OBJECT_INTS = FlixelWgsl3d.OBJECT_SIZE / 4;
  private static final int LIGHT_INTS = FlixelWgsl3d.LIGHT_SIZE / 4;
  private static final int LIGHTS_START = FlixelWgsl3d.LIGHTS_OFFSET / 4;
  private static final int FOG_START = FlixelWgsl3d.FOG_OFFSET / 4;
  private static final int RESOLUTION_START = FlixelWgsl3d.RESOLUTION_OFFSET / 4;
  private static final int OUTLINE_START = FlixelWgsl3d.OUTLINE_OFFSET / 4;
  private static final int SHADOW_FRAME_INTS = FlixelShadow.FRAME_SIZE / 4;
  private static final int RECEIVE_START = FlixelWgsl3d.RECEIVE_SHADOWS_OFFSET / 4;
  private static final int SHADOW_START = FlixelWgsl3d.SHADOW_OFFSET / 4;
  private static final int CULL_MODES = 3;
  private static final int LAYOUTS = 7;
  private static final int SHADOW_KINDS = 4;
  private static final int LIGHT_DIRECTIONAL = 0;
  private static final int LIGHT_POINT = 1;
  private static final int LIGHT_SPOT = 2;
  private static final int WRAP_MODES = 3;
  private static final FlixelMaterial.AlphaMode[] ALPHA_MODES = FlixelMaterial.AlphaMode.values();
  private static final int INITIAL_BLENDED = 16;

  private long ringBytes = INITIAL_RING_BYTES;
  private long frameOffset;
  private long shadowFrameOffset;

  // Only set by tests: every draw that reaches the recording step, in the order it is recorded.
  @Nullable
  FlixelArray<FlixelMaterial> drawLog;
  // Only set by tests: every draw that reaches the recording step of a shadow pass.
  @Nullable
  FlixelArray<FlixelMaterial> shadowLog;

  private final FlixelLongMap<GpuRenderPipeline> pipelines = new FlixelLongMap<>();
  private final FlixelArray<FlixelShader3d> builtShaders = new FlixelArray<>(FlixelShader3d[]::new);
  private final FlixelMatrix inverse = new FlixelMatrix();
  private final FlixelBox3 worldBox = new FlixelBox3();
  private final int[] frameData = new int[FRAME_INTS];
  private final int[] objectData = new int[OBJECT_INTS];
  private final float[] materialData = new float[FlixelWgsl3d.MATERIAL_SIZE / 4];
  private final int[] dynamicOffsets = new int[3];
  private final float[] outlineExtras = new float[EXTRA_FLOATS];
  // The lights picked for the scene being written, and their scores (see pickLights(...)).
  private final int[] lightOrder = new int[FlixelWgsl3d.MAX_LIGHTS];
  private final float[] lightScores = new float[FlixelWgsl3d.MAX_LIGHTS];
  private final FlixelVector3 lightVector = new FlixelVector3();
  // One sampler per filter (nearest, linear) and wrap mode on each axis, created the first time a material needs it.
  private final GpuSampler[] samplers = new GpuSampler[2 * WRAP_MODES * WRAP_MODES];
  private final GpuLimits limits = new GpuLimits();
  private final GpuBufferDescriptor bufferDescriptor = new GpuBufferDescriptor();
  private final GpuTextureDescriptor textureDescriptor = new GpuTextureDescriptor();
  private final GpuSamplerDescriptor samplerDescriptor = new GpuSamplerDescriptor();
  private final GpuBindGroupLayoutDescriptor layoutDescriptor =
      new GpuBindGroupLayoutDescriptor(FlixelWgsl3d.FRAMEWORK_BINDINGS);
  private final GpuPipelineLayoutDescriptor pipelineLayoutDescriptor = new GpuPipelineLayoutDescriptor(2);
  private final GpuBindGroupDescriptor groupDescriptor = new GpuBindGroupDescriptor(FlixelWgsl3d.FRAMEWORK_BINDINGS);
  private final GpuShaderModuleDescriptor moduleDescriptor = new GpuShaderModuleDescriptor();
  private final GpuShaderSourceWGSL wgsl = new GpuShaderSourceWGSL();
  private final GpuRenderPipelineDescriptor pipelineDescriptor = new GpuRenderPipelineDescriptor();
  private final GpuFragmentState fragment = new GpuFragmentState(1, 1);
  private final GpuBlendState blendState = new GpuBlendState();
  private final GpuDepthStencilState depthState = new GpuDepthStencilState();
  private final GpuVertexBufferLayout vertexLayout = new GpuVertexBufferLayout(3);
  private final GpuVertexBufferLayout tangentLayout = new GpuVertexBufferLayout(1);
  private final GpuVertexBufferLayout jointLayout = new GpuVertexBufferLayout(1);
  private final GpuVertexBufferLayout weightLayout = new GpuVertexBufferLayout(1);
  private final GpuVertexBufferLayout instanceLayout = new GpuVertexBufferLayout(4);
  private final GpuVertexBufferLayout spriteLayout = new GpuVertexBufferLayout(5);
  // The vertex buffers of each layout, in slot order (see the LAYOUT_ values).
  private final GpuVertexBufferLayout[] plainBuffers = { vertexLayout, tangentLayout };
  private final GpuVertexBufferLayout[] skinnedBuffers = { vertexLayout, jointLayout, weightLayout };
  private final GpuVertexBufferLayout[] skinnedTangentBuffers = {
      vertexLayout, tangentLayout, jointLayout, weightLayout,
  };
  private final GpuVertexBufferLayout[] instancedBuffers = { vertexLayout, instanceLayout };
  private final GpuVertexBufferLayout[] instancedTangentBuffers = { vertexLayout, tangentLayout, instanceLayout };
  private final GpuVertexBufferLayout[] spriteBuffers = { vertexLayout, spriteLayout };
  private final GpuRenderPassDescriptor passDescriptor = new GpuRenderPassDescriptor(1);
  private final GpuRenderPassDepthStencilAttachment depthAttachment = new GpuRenderPassDepthStencilAttachment();
  private final FlixelShadow shadow = new FlixelShadow();
  private final FlixelMatrix shadowSample = new FlixelMatrix();
  private final int[] shadowData = new int[SHADOW_FRAME_INTS];
  // The depth pass pipelines, by vertex kind, cut-out or solid, culling mode and winding (see getShadowPipeline(...)).
  private final GpuRenderPipeline[] shadowPipelines = new GpuRenderPipeline[SHADOW_KINDS * 2 * CULL_MODES * 2];
  // The vertex buffers of the depth pass: only the plain buffer, or the plain, joint and weight buffers.
  private final GpuVertexBufferLayout[] shadowBuffers = { vertexLayout };
  private final GpuVertexBufferLayout[] shadowSkinnedBuffers = { vertexLayout, jointLayout, weightLayout };
  private final GpuVertexBufferLayout[] shadowInstancedBuffers = { vertexLayout, instanceLayout };
  private final GpuVertexBufferLayout[] shadowSpriteBuffers = { vertexLayout, spriteLayout };
  private final GpuRenderPipelineDescriptor shadowPipelineDescriptor = new GpuRenderPipelineDescriptor();
  private final GpuFragmentState shadowFragment = new GpuFragmentState(0, 0);
  private final GpuDepthStencilState shadowDepthState = new GpuDepthStencilState();
  private final GpuRenderPassDescriptor shadowPassDescriptor = new GpuRenderPassDescriptor(0);
  private final GpuRenderPassDepthStencilAttachment shadowAttachment = new GpuRenderPassDepthStencilAttachment();

  @Nullable
  private GpuDevice device;
  @Nullable
  private GpuQueue queue;
  @Nullable
  private GpuBuffer ring;
  @Nullable
  private FlixelRingAllocator allocator;
  @Nullable
  private GpuBindGroupLayout frameworkLayout;
  @Nullable
  private FlixelTexture white;
  // A normal map pixel that does not bend the surface, for materials without a normal map.
  @Nullable
  private FlixelTexture flatNormal;
  @Nullable
  private GpuRenderPassEncoder pass;
  @Nullable
  private GpuRenderPipeline lastPipeline;
  // The framework bind group of the last draw recorded, which its outline draw reuses.
  @Nullable
  private GpuBindGroup lastGroup;
  @Nullable
  private FlixelScene3d scene;
  @Nullable
  private GpuShaderModule shadowModule;
  // The depth pass layouts: solid meshes only read the frame and object uniforms, cut-out meshes also read the
  // material uniform, the base color texture and the sampler.
  @Nullable
  private GpuBindGroupLayout shadowSolidLayout;
  @Nullable
  private GpuBindGroupLayout shadowMaskLayout;
  @Nullable
  private GpuPipelineLayout shadowSolidPipelineLayout;
  @Nullable
  private GpuPipelineLayout shadowMaskPipelineLayout;
  // The one bind group every solid caster shares, and the ring it was built with.
  @Nullable
  private GpuBindGroup shadowSolidGroup;
  @Nullable
  private GpuBuffer shadowSolidRing;
  // The shadow map every scene draws into in turn. It is as large as the largest map a scene asked for.
  @Nullable
  private GpuTexture shadowTexture;
  @Nullable
  private GpuTextureView shadowView;
  @Nullable
  private GpuSampler shadowSampler;
  @Nullable
  private FlixelFrustum frustum;
  // The blended draws of the scene being drawn, kept until every solid draw is recorded. The arrays only grow.
  private long[] blendJoints = new long[INITIAL_BLENDED];
  private FlixelMesh[] blendMeshes = new FlixelMesh[INITIAL_BLENDED];
  private FlixelMaterial[] blendMaterials = new FlixelMaterial[INITIAL_BLENDED];
  private FlixelInstanceBuffer[] blendInstances = new FlixelInstanceBuffer[INITIAL_BLENDED];
  private FlixelMatrix[] blendWorlds = newMatrices(new FlixelMatrix[INITIAL_BLENDED], 0);
  private float[] blendDistances = new float[INITIAL_BLENDED];
  private float[] blendExtras = new float[INITIAL_BLENDED * EXTRA_FLOATS];
  private int[] blendOrder = new int[INITIAL_BLENDED];
  private boolean[] blendMirrored = new boolean[INITIAL_BLENDED];
  private boolean[] blendReceives = new boolean[INITIAL_BLENDED];
  private float eyeX;
  private float eyeY;
  private float eyeZ;
  private int blendCount;
  private int generation;
  private int uniformAlignment = 256;
  private int drawCount;
  private int culledCount;
  private int outlineCount;
  private int frameDraws;
  private int shadowTextureSize;
  // The largest shadow map a scene asked for this frame; the next frame shrinks the texture to it.
  private int shadowRequest;
  private int shadowDrawCount;
  private int shadowCulledCount;
  private int shadowFrameDraws;
  // Counts frames (and scenes counted without a GPU), so a model uploads its joint matrices once per frame.
  private int frameId;

  private boolean recording;
  private boolean ringFull;
  private boolean ringWarned;
  private boolean shadowPass;

  /** Creates the renderer. The game has one, owned by the 3D scene manager. */
  FlixelRenderer3d() {
    vertexLayout.arrayStride = FlixelWgsl3d.VERTEX_STRIDE;
    vertexLayout.stepMode = GpuVertexStepMode.VERTEX;
    vertexLayout.attributeCount = 3;
    setAttribute(vertexLayout.attributes[0], GpuVertexFormat.FLOAT32X3, 0L, 0);
    setAttribute(vertexLayout.attributes[1], GpuVertexFormat.FLOAT32X3, 12L, 1);
    setAttribute(vertexLayout.attributes[2], GpuVertexFormat.FLOAT32X2, 24L, 2);
    tangentLayout.arrayStride = FlixelWgsl3d.TANGENT_STRIDE;
    tangentLayout.stepMode = GpuVertexStepMode.VERTEX;
    tangentLayout.attributeCount = 1;
    setAttribute(tangentLayout.attributes[0], GpuVertexFormat.FLOAT32X4, 0L, FlixelWgsl3d.TANGENT_LOCATION);
    jointLayout.arrayStride = FlixelWgsl3d.JOINTS_STRIDE;
    jointLayout.stepMode = GpuVertexStepMode.VERTEX;
    jointLayout.attributeCount = 1;
    setAttribute(jointLayout.attributes[0], GpuVertexFormat.UINT16X4, 0L, FlixelWgsl3d.JOINTS_LOCATION);
    weightLayout.arrayStride = FlixelWgsl3d.WEIGHTS_STRIDE;
    weightLayout.stepMode = GpuVertexStepMode.VERTEX;
    weightLayout.attributeCount = 1;
    setAttribute(weightLayout.attributes[0], GpuVertexFormat.FLOAT32X4, 0L, FlixelWgsl3d.WEIGHTS_LOCATION);
    // Three matrix rows and a tint per instance, at locations 6 to 9.
    instanceLayout.arrayStride = FlixelWgsl3d.INSTANCE_STRIDE;
    instanceLayout.stepMode = GpuVertexStepMode.INSTANCE;
    instanceLayout.attributeCount = 4;
    for (int i = 0; i < 4; i++) {
      setAttribute(instanceLayout.attributes[i], GpuVertexFormat.FLOAT32X4, i * 16L,
          FlixelWgsl3d.INSTANCE_LOCATION + i);
    }
    // An anchor, a rectangle, two texture coordinate rows and a tint per sprite, at locations 6 to 10.
    spriteLayout.arrayStride = FlixelWgsl3d.SPRITE_INSTANCE_STRIDE;
    spriteLayout.stepMode = GpuVertexStepMode.INSTANCE;
    spriteLayout.attributeCount = 5;
    int at = FlixelWgsl3d.INSTANCE_LOCATION;
    setAttribute(spriteLayout.attributes[0], GpuVertexFormat.FLOAT32X3, 0L, at);
    setAttribute(spriteLayout.attributes[1], GpuVertexFormat.FLOAT32X4, 12L, at + 1);
    setAttribute(spriteLayout.attributes[2], GpuVertexFormat.FLOAT32X3, 28L, at + 2);
    setAttribute(spriteLayout.attributes[3], GpuVertexFormat.FLOAT32X3, 40L, at + 3);
    setAttribute(spriteLayout.attributes[4], GpuVertexFormat.FLOAT32X4, 52L, at + 4);
    depthState.format = DEPTH_FORMAT;
    depthState.depthWriteEnabled = GpuOptionalBool.TRUE;
    depthState.depthCompare = GpuCompareFunction.LESS;
    pipelineDescriptor.vertex.bufferCount = 1;
    pipelineDescriptor.vertex.buffers = plainBuffers;
    pipelineDescriptor.primitive.topology = GpuPrimitiveTopology.TRIANGLE_LIST;
    pipelineDescriptor.primitive.frontFace = GpuFrontFace.CCW;
    pipelineDescriptor.depthStencil = depthState;
    pipelineDescriptor.fragment = fragment;
    fragment.constants[0].key = FlixelWgsl3d.ALPHA_MODE_CONSTANT;
    fragment.targetCount = 1;
    fragment.targets[0].format = COLOR_FORMAT;
    fragment.targets[0].writeMask = GpuColorWriteMask.ALL;
    fragment.targets[0].blend = null;
    depthAttachment.depthLoadOp = GpuLoadOp.CLEAR;
    depthAttachment.depthStoreOp = GpuStoreOp.DISCARD;
    depthAttachment.depthClearValue = 1f;
    passDescriptor.colorAttachmentCount = 1;
    passDescriptor.depthStencilAttachment = depthAttachment;
    shadowDepthState.format = SHADOW_FORMAT;
    shadowDepthState.depthWriteEnabled = GpuOptionalBool.TRUE;
    shadowDepthState.depthCompare = GpuCompareFunction.LESS;
    shadowPipelineDescriptor.vertex.bufferCount = 1;
    shadowPipelineDescriptor.vertex.buffers = shadowBuffers;
    shadowPipelineDescriptor.vertex.entryPoint = FlixelShadow.VERTEX_ENTRY;
    shadowPipelineDescriptor.primitive.topology = GpuPrimitiveTopology.TRIANGLE_LIST;
    shadowPipelineDescriptor.depthStencil = shadowDepthState;
    shadowFragment.entryPoint = FlixelShadow.FRAGMENT_ENTRY;
    shadowFragment.targetCount = 0;
    shadowAttachment.depthLoadOp = GpuLoadOp.CLEAR;
    shadowAttachment.depthStoreOp = GpuStoreOp.STORE;
    shadowAttachment.depthClearValue = 1f;
    shadowPassDescriptor.colorAttachmentCount = 0;
    shadowPassDescriptor.depthStencilAttachment = shadowAttachment;
  }

  /**
   * Draws a mesh with a material, placed in the world by a matrix.
   *
   * <p>Call it only from {@link IFlixelBasic3d#draw3d(FlixelRenderer3d)}. Nothing is drawn (but the request still
   * counts in {@link #getDrawCount()}) when the mesh or material was destroyed, the material's shader cannot be used,
   * or no GPU renderer is active.
   *
   * <p>When the scene culls ({@link FlixelScene3d#isFrustumCulling()}), the mesh's bounds are moved into the world
   * with {@code world} first, and a mesh whose box lies entirely outside the camera's view is skipped and counted in
   * {@link #getCulledCount()}.
   *
   * <p>A mesh whose material blends ({@link FlixelMaterial.AlphaMode#BLEND}) is not drawn right away: it is kept
   * until every child of the scene has drawn, then all of them are drawn from the farthest to the nearest (measured
   * from the camera to the center of their box in the world), so each one blends with what is behind it.
   *
   * <p>This version works out from {@code world} whether it mirrors the mesh (see
   * {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean)}), which costs a few multiplications per call.
   * An object that caches its world matrix should pass the answer it cached instead, as {@link FlixelModel} does.
   *
   * @param mesh The shape to draw.
   * @param material How its surface looks.
   * @param world The matrix that places the mesh in the world. It is copied, so it may be changed right after this
   *     call.
   */
  public void drawMesh(@NotNull FlixelMesh mesh, @NotNull FlixelMaterial material, @NotNull FlixelMatrix world) {
    drawMesh(mesh, material, world, isMirrored(world));
  }

  /**
   * Draws a mesh with a material, placed in the world by a matrix that is already known to mirror it or not.
   *
   * <p>A matrix that flips the mesh inside out, like a scale of -1 on one axis (its determinant is negative), turns
   * the counterclockwise front faces of the mesh clockwise, as a mirror image does. The renderer then treats
   * clockwise faces as the front, so the outside of the mesh is still the side that is drawn.
   * {@link FlixelObject3d#isWorldMirrored()} gives the answer for an object's world matrix, worked out only when that
   * matrix is rebuilt. Everything else works like {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix)}.
   *
   * <pre>{@code
   * renderer.drawMesh(mesh, paint, getWorldMatrix(), isWorldMirrored());
   * }</pre>
   *
   * @param mesh The shape to draw.
   * @param material How its surface looks.
   * @param world The matrix that places the mesh in the world, usually {@link FlixelObject3d#getWorldMatrix()}. It is
   *     copied, so it may be changed right after this call.
   * @param mirrored {@code true} when {@code world} has a negative determinant.
   */
  public void drawMesh(@NotNull FlixelMesh mesh, @NotNull FlixelMaterial material, @NotNull FlixelMatrix world,
      boolean mirrored) {
    submit(mesh, material, world, mirrored, PLAIN_EXTRAS, null, true);
  }

  /**
   * Draws a mesh like {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean)}, with an outline that
   * replaces the material's own.
   *
   * <p>When the outline is on (and the material does not blend), the mesh is drawn a second time right after itself
   * as an inverted hull (see {@link FlixelOutline}): with the built-in outline shader, front faces culled instead of
   * back faces (swapped for mirrored meshes), and the material's alpha mode, texture and bind group. With frustum
   * culling, an outline in meters grows the mesh's box by its thickness before the test, so an outline that peeks
   * into view is not cut off. {@link FlixelModel} passes its own outline here.
   *
   * @param mesh The shape to draw.
   * @param material How its surface looks.
   * @param world The matrix that places the mesh in the world. It is copied, so it may be changed right after this
   *     call.
   * @param mirrored {@code true} when {@code world} has a negative determinant.
   * @param outline The outline to draw, or {@code null} to draw the material's ({@link FlixelMaterial#getOutline()}).
   *     An outline that is off draws none, even when the material has one.
   */
  public void drawMesh(@NotNull FlixelMesh mesh, @NotNull FlixelMaterial material, @NotNull FlixelMatrix world,
      boolean mirrored, @Nullable FlixelOutline outline) {
    submit(mesh, material, world, mirrored, PLAIN_EXTRAS, outline, true);
  }

  /**
   * Draws a mesh like {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean, FlixelOutline)}, with a
   * tint and a texture coordinate transform for this draw only.
   *
   * @param extras {@value #EXTRA_FLOATS} floats: the tint (red, green, blue, alpha), then the rows {@code (a, b, c)}
   *     of {@code u = a * u + b * v + c} and of the same for {@code v}. They are copied.
   * @param outline The outline, or {@code null} for the material's own.
   * @param receives {@code false} to keep shadows off this draw ({@link FlixelObject3d#isReceiveShadows()}).
   */
  void submit(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored, float[] extras,
      @Nullable FlixelOutline outline, boolean receives) {
    submit(mesh, material, world, mirrored, extras, outline, receives, -1L, null);
  }

  /**
   * Draws a mesh like {@link #submit(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean, float[], FlixelOutline,
   * boolean)}, bent by joint matrices that were uploaded with {@link #uploadJoints(float[], int)}.
   *
   * @param joints The offset {@link #uploadJoints(float[], int)} returned, or -1 to draw the mesh unbent (a mesh that
   *     is not skinned is always drawn unbent).
   * @param bounds The box to cull and sort with, in the space {@code world} places, instead of the mesh's own bounds
   *     (a skinned mesh moves away from them), or {@code null} for the mesh's bounds.
   */
  void submit(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored, float[] extras,
      @Nullable FlixelOutline outline, boolean receives, long joints, @Nullable FlixelBox3 bounds) {
    submit(mesh, material, world, mirrored, extras, outline, receives, joints, bounds, null);
  }

  private void submit(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored, float[] extras,
      @Nullable FlixelOutline outline, boolean receives, long joints, @Nullable FlixelBox3 bounds,
      @Nullable FlixelInstanceBuffer instances) {
    if (shadowPass) {
      submitShadow(mesh, material, world, mirrored, extras, joints, bounds, instances);
      return;
    }
    drawCount++;
    if (scene == null || mesh.isDestroyed() || material.isDestroyed()) {
      return;
    }
    boolean blended = material.getAlphaMode() == FlixelMaterial.AlphaMode.BLEND;
    FlixelOutline line = outline != null ? outline : material.getOutline();
    // A blended surface would show its hull through itself, so it never gets an outline; instanced draws get none.
    boolean outlined = !blended && line.isEnabled() && instances == null;
    if (frustum != null || blended) {
      (bounds != null ? bounds : mesh.getBounds()).transform(world, worldBox);
      if (outlined && !line.isPixels() && !worldBox.isEmpty()) {
        float t = line.getThickness();
        worldBox.set(worldBox.getMinX() - t, worldBox.getMinY() - t, worldBox.getMinZ() - t, worldBox.getMaxX() + t,
            worldBox.getMaxY() + t, worldBox.getMaxZ() + t);
      }
      if (frustum != null && frustum.testBox(worldBox) == FlixelFrustum.Result.OUTSIDE) {
        culledCount++;
        return;
      }
    }
    if (blended) {
      keepBlended(mesh, material, world, mirrored, extras, receives, joints, instances);
      return;
    }
    boolean drawn = record(mesh, material, world, mirrored, extras, 0, receives, joints, instances);
    if (outlined) {
      outlineCount++;
      if (drawn) {
        recordOutline(mesh, material, world, mirrored, extras, line, receives, joints);
      }
    }
  }

  /**
   * Draws many copies of a mesh in one draw command, each placed and tinted by one row of an instance buffer (or, for
   * a sprite batch, each one sprite).
   *
   * <p>It works like {@link #submit(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean, float[], FlixelOutline,
   * boolean)} for the whole batch: the box around every copy is culled at once, a blended batch is sorted as one
   * mesh by the center of that box (the copies inside it are not sorted), and no outline is drawn. Only the instance
   * rows that changed since the last upload are copied to the GPU.
   *
   * @param world The matrix of the instanced object, applied outside each instance's own matrix.
   * @param instances The copies to draw. Nothing is drawn when it is empty.
   * @param bounds The box around every copy, in the space {@code world} places.
   */
  void submitInstances(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored,
      float[] extras, boolean receives, FlixelInstanceBuffer instances, FlixelBox3 bounds) {
    if (instances.getCount() == 0 || instances.isDestroyed()) {
      return;
    }
    submit(mesh, material, world, mirrored, extras, NO_OUTLINE, receives, -1L, bounds, instances);
  }

  /**
   * Copies the joint matrices of a skinned draw into the uniform ring, so every primitive of the skin (in the scene
   * and in its shadow pass) can be bent by them with one dynamic offset.
   *
   * @param palette The matrices, 16 floats each.
   * @param count The number of matrices, at most {@value FlixelWgsl3d#MAX_JOINTS}.
   * @return The offset to pass to {@link #submit(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean, float[],
   *     FlixelOutline, boolean, long, FlixelBox3)}: 0 when nothing is recorded (the draws are only counted), or -1
   *     when the ring is full this frame.
   */
  long uploadJoints(float[] palette, int count) {
    if (!recording) {
      return 0L;
    }
    long offset = allocator.allocate(count * 64L, uniformAlignment);
    // The binding always spans the whole window, so the window must fit in the ring too.
    if (offset < 0L || offset + FlixelWgsl3d.JOINTS_SIZE > ringBytes) {
      overflow();
      return -1L;
    }
    queue.writeBuffer(ring, offset, palette, 0, count * 16);
    return offset;
  }

  /**
   * Records one draw into the open pass, or only logs it when no pass is being recorded.
   *
   * @return {@code true} when a draw command was recorded.
   */
  private boolean record(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored,
      float[] extras, int extrasAt, boolean receives, long joints, @Nullable FlixelInstanceBuffer instances) {
    if (drawLog != null) {
      drawLog.add(material);
    }
    if (!recording) {
      return false;
    }
    FlixelShader3d shader = material.getShader();
    if (!shader.isValid() || !prepareShader(shader)) {
      return false;
    }
    if (!mesh.upload(device, queue, generation, bufferDescriptor)
        || instances != null && !instances.upload(device, queue, generation, bufferDescriptor)) {
      return false;
    }
    int cull = material.isDoubleSided() ? CULL_NONE : CULL_BACK;
    int layout = layoutOf(mesh, joints, instances);
    GpuRenderPipeline pipeline = getPipeline(shader, layout, cull, mirrored, material.getAlphaMode());
    GpuBindGroup group = pipeline != null ? prepareMaterial(material, shader) : null;
    if (group == null) {
      return false;
    }
    if (instances != null && vertexEntryFor(shader, layout).equals(FlixelWgsl3d.VERTEX_ENTRY)) {
      shader.warnNotInstanced();
    }
    writeObject(world, extras, extrasAt, 0f, 0f, receives);
    if (instances != null && layout == LAYOUT_SPRITES) {
      putAxes(instances.axes);
    }
    long objectOffset = allocator.allocate(FlixelWgsl3d.OBJECT_SIZE, uniformAlignment);
    if (objectOffset < 0L) {
      overflow();
      return false;
    }
    queue.writeBuffer(ring, objectOffset, objectData, 0, OBJECT_INTS);
    if (pipeline != lastPipeline) {
      pass.setPipeline(pipeline);
      lastPipeline = pipeline;
    }
    dynamicOffsets[0] = (int) frameOffset;
    dynamicOffsets[1] = (int) objectOffset;
    dynamicOffsets[2] = layout == LAYOUT_SKINNED || layout == LAYOUT_SKINNED_TANGENT ? (int) joints : 0;
    lastGroup = group;
    pass.setBindGroup(FlixelWgsl3d.FRAMEWORK_GROUP, lastGroup, dynamicOffsets, 3);
    if (material.shaderGroup != null) {
      pass.setBindGroup(FlixelWgsl3d.SHADER_GROUP, material.shaderGroup);
    }
    GpuBuffer vertices = mesh.getVertexBuffer();
    GpuBuffer indices = mesh.getIndexBuffer();
    pass.setVertexBuffer(0, vertices, 0L, vertices.getSize());
    int slot = 1;
    if (layout == LAYOUT_TANGENT || layout == LAYOUT_SKINNED_TANGENT || layout == LAYOUT_INSTANCED_TANGENT) {
      GpuBuffer tangents = mesh.getTangentBuffer();
      pass.setVertexBuffer(slot++, tangents, 0L, tangents.getSize());
    }
    if (layout == LAYOUT_SKINNED || layout == LAYOUT_SKINNED_TANGENT) {
      GpuBuffer jointBuffer = mesh.getJointBuffer();
      GpuBuffer weightBuffer = mesh.getWeightBuffer();
      pass.setVertexBuffer(slot, jointBuffer, 0L, jointBuffer.getSize());
      pass.setVertexBuffer(slot + 1, weightBuffer, 0L, weightBuffer.getSize());
    }
    int copies = 1;
    if (instances != null) {
      GpuBuffer rows = instances.getBuffer();
      pass.setVertexBuffer(slot, rows, 0L, rows.getSize());
      copies = instances.getCount();
    }
    pass.setIndexBuffer(indices, GpuIndexFormat.UINT32, 0L, indices.getSize());
    pass.drawIndexed(mesh.getIndexCount(), copies, 0, 0, 0);
    frameDraws++;
    return true;
  }

  /**
   * Records the outline of the draw that was just recorded: the same mesh, still bound, drawn again as an inverted
   * hull with the built-in outline shader, front faces culled, and the outline's color and thickness in its object
   * uniform.
   */
  private void recordOutline(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored,
      float[] extras, FlixelOutline line, boolean receives, long joints) {
    FlixelShader3d hull = FlixelShader3d.outline();
    if (!hull.isValid() || !prepareShader(hull)) {
      return;
    }
    int layout = layoutOf(mesh, joints);
    GpuRenderPipeline pipeline = getPipeline(hull, layout, CULL_FRONT, mirrored, material.getAlphaMode());
    if (pipeline == null) {
      return;
    }
    // The outline color takes the place of the tint; the texture coordinate transform stays, so cut-outs match.
    float[] lineExtras = outlineExtras;
    System.arraycopy(extras, 0, lineExtras, 0, EXTRA_FLOATS);
    FlixelColor color = line.getColor();
    lineExtras[0] = color.getRed();
    lineExtras[1] = color.getGreen();
    lineExtras[2] = color.getBlue();
    lineExtras[3] = color.getAlpha();
    float thickness = line.getThickness();
    boolean pixels = line.isPixels();
    writeObject(world, lineExtras, 0, pixels ? 0f : thickness, pixels ? thickness : 0f, receives);
    long objectOffset = allocator.allocate(FlixelWgsl3d.OBJECT_SIZE, uniformAlignment);
    if (objectOffset < 0L) {
      overflow();
      return;
    }
    queue.writeBuffer(ring, objectOffset, objectData, 0, OBJECT_INTS);
    if (pipeline != lastPipeline) {
      pass.setPipeline(pipeline);
      lastPipeline = pipeline;
    }
    dynamicOffsets[0] = (int) frameOffset;
    dynamicOffsets[1] = (int) objectOffset;
    dynamicOffsets[2] = layout >= LAYOUT_SKINNED ? (int) joints : 0;
    // The outline shader has no bind group 1 of its own, and the vertex and index buffers of the mesh are still
    // bound from the draw before, so only group 0 changes.
    pass.setBindGroup(FlixelWgsl3d.FRAMEWORK_GROUP, lastGroup, dynamicOffsets, 3);
    pass.drawIndexed(mesh.getIndexCount(), 1, 0, 0, 0);
    frameDraws++;
  }

  /**
   * Handles a draw of the shadow pass: a mesh that casts a shadow is drawn into the shadow map, unless its box lies
   * outside what the light's map covers. Blended meshes cast no shadow.
   */
  private void submitShadow(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored,
      float[] extras, long joints, @Nullable FlixelBox3 bounds, @Nullable FlixelInstanceBuffer instances) {
    shadowDrawCount++;
    if (scene == null || mesh.isDestroyed() || material.isDestroyed()
        || material.getAlphaMode() == FlixelMaterial.AlphaMode.BLEND || !material.getShader().isValid()) {
      return;
    }
    if (frustum != null) {
      (bounds != null ? bounds : mesh.getBounds()).transform(world, worldBox);
      if (frustum.testBox(worldBox) == FlixelFrustum.Result.OUTSIDE) {
        shadowCulledCount++;
        return;
      }
    }
    if (shadowLog != null) {
      shadowLog.add(material);
    }
    if (recording) {
      recordShadow(mesh, material, world, mirrored, extras, joints, instances);
    }
  }

  /**
   * Records one draw into the open shadow pass: only the depth of the mesh, or, for a cut-out material, its depth
   * where the base color's alpha passes the cutoff.
   */
  private void recordShadow(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored,
      float[] extras, long joints, @Nullable FlixelInstanceBuffer instances) {
    if (!mesh.upload(device, queue, generation, bufferDescriptor)
        || instances != null && !instances.upload(device, queue, generation, bufferDescriptor)) {
      return;
    }
    // A shader whose fs_main is not wrapped cannot cut out pixels in the scene either, so it casts a solid shadow.
    boolean mask = material.getAlphaMode() == FlixelMaterial.AlphaMode.MASK && material.getShader().handlesAlpha();
    int cull = material.isDoubleSided() ? CULL_NONE : CULL_BACK;
    int kind = shadowKindOf(mesh, joints, instances);
    boolean skinned = kind == SHADOW_SKINNED;
    GpuRenderPipeline pipeline = getShadowPipeline(kind, mask, cull, mirrored);
    GpuBindGroup group = pipeline == null ? null : mask ? prepareShadowMaterial(material) : prepareShadowSolidGroup();
    if (group == null) {
      return;
    }
    writeObject(world, extras, 0, 0f, 0f, false);
    if (kind == SHADOW_SPRITES) {
      putAxes(instances.axes);
    }
    long objectOffset = allocator.allocate(FlixelWgsl3d.OBJECT_SIZE, uniformAlignment);
    if (objectOffset < 0L) {
      overflow();
      return;
    }
    queue.writeBuffer(ring, objectOffset, objectData, 0, OBJECT_INTS);
    if (pipeline != lastPipeline) {
      pass.setPipeline(pipeline);
      lastPipeline = pipeline;
    }
    dynamicOffsets[0] = (int) shadowFrameOffset;
    dynamicOffsets[1] = (int) objectOffset;
    dynamicOffsets[2] = skinned ? (int) joints : 0;
    pass.setBindGroup(FlixelWgsl3d.FRAMEWORK_GROUP, group, dynamicOffsets, 3);
    GpuBuffer vertices = mesh.getVertexBuffer();
    GpuBuffer indices = mesh.getIndexBuffer();
    pass.setVertexBuffer(0, vertices, 0L, vertices.getSize());
    if (skinned) {
      GpuBuffer jointBuffer = mesh.getJointBuffer();
      GpuBuffer weightBuffer = mesh.getWeightBuffer();
      pass.setVertexBuffer(1, jointBuffer, 0L, jointBuffer.getSize());
      pass.setVertexBuffer(2, weightBuffer, 0L, weightBuffer.getSize());
    }
    int copies = 1;
    if (instances != null) {
      GpuBuffer rows = instances.getBuffer();
      pass.setVertexBuffer(1, rows, 0L, rows.getSize());
      copies = instances.getCount();
    }
    pass.setIndexBuffer(indices, GpuIndexFormat.UINT32, 0L, indices.getSize());
    pass.drawIndexed(mesh.getIndexCount(), copies, 0, 0, 0);
    shadowFrameDraws++;
  }

  /**
   * Prepares for a new frame on the given GPU renderer: rebuilds the shared GPU objects after a device change, grows
   * the uniform ring when the last frame did not fit, and rewinds it.
   *
   * @param gpu The framework's WebGPU renderer.
   * @return {@code false} when there is no device to draw with.
   */
  boolean beginFrame(@NotNull FlixelGpuGraphics gpu) {
    GpuDevice current = gpu.getDevice();
    if (current == null) {
      return false;
    }
    if (current != device) {
      createDeviceObjects(gpu, current);
    } else if (ringFull) {
      growRing();
    }
    ringFull = false;
    frameId++;
    frameDraws = 0;
    shadowFrameDraws = 0;
    // The shadow map shrinks back once no scene needs it as large, or to one pixel when no scene draws shadows.
    int wanted = Math.max(1, shadowRequest);
    if (wanted < shadowTextureSize) {
      createShadowTexture(wanted);
    }
    shadowRequest = 0;
    allocator.reset();
    return true;
  }

  /**
   * Records one scene: writes its frame uniform, opens a render pass on its color and depth targets, lets every
   * visible child draw, and always ends the pass again.
   *
   * @param target The scene to render.
   * @param encoder The frame's command encoder, borrowed through an external pass.
   */
  void renderScene(@NotNull FlixelScene3d target, @NotNull GpuCommandEncoder encoder) {
    if (!target.prepareTargets(this)) {
      return;
    }
    FlixelCamera3d camera = target.getCamera();
    camera.setAspect(target.getWidth() / target.getHeight());
    int lightCount = pickScene(target, camera);
    int shadowAt = chooseShadowLight(target.getLights(), lightCount);
    if (shadowAt >= 0 && !renderShadows(target, camera, target.getLights().get(lightOrder[shadowAt]), encoder)) {
      shadowAt = -1;
    }
    writeFrame(target, camera, lightCount, shadowAt);
    long offset = allocator.allocate(FlixelWgsl3d.FRAME_SIZE, uniformAlignment);
    if (offset < 0L) {
      overflow();
      return;
    }
    frameOffset = offset;
    queue.writeBuffer(ring, offset, frameData, 0, FRAME_INTS);

    GpuRenderPassColorAttachment color = passDescriptor.colorAttachments[0];
    color.view = target.getColorView();
    color.loadOp = GpuLoadOp.CLEAR;
    color.storeOp = GpuStoreOp.STORE;
    FlixelColor background = target.getBackgroundColor();
    color.clearValue.r = background.getRed();
    color.clearValue.g = background.getGreen();
    color.clearValue.b = background.getBlue();
    color.clearValue.a = background.getAlpha();
    depthAttachment.view = target.getDepthView();
    pass = pass == null ? encoder.beginRenderPass(passDescriptor) : encoder.beginRenderPass(passDescriptor, pass);
    lastPipeline = null;
    startScene(target, camera);
    recording = true;
    try {
      target.drawChildren(this);
      drawBlended();
    } finally {
      recording = false;
      endScene(target);
      pass.end();
      color.view = null;
      depthAttachment.view = null;
    }
  }

  /**
   * Runs the 3D draw of a scene's children without a GPU, so only {@link #getDrawCount()} changes. Used when no GPU
   * renderer is active, and by tests.
   *
   * @param target The scene whose children to walk.
   */
  void countScene(@NotNull FlixelScene3d target) {
    frameId++;
    FlixelCamera3d camera = target.getCamera();
    if (target.getHeight() > 0f) {
      camera.setAspect(target.getWidth() / target.getHeight());
    }
    int lightCount = pickScene(target, camera);
    int shadowAt = chooseShadowLight(target.getLights(), lightCount);
    if (shadowAt >= 0) {
      renderShadows(target, camera, target.getLights().get(lightOrder[shadowAt]), null);
    }
    startScene(target, camera);
    try {
      target.drawChildren(this);
      drawBlended();
    } finally {
      endScene(target);
    }
  }

  // Picks the lights a scene sends this frame, seen from its camera.
  private int pickScene(FlixelScene3d target, FlixelCamera3d camera) {
    float[] eye = camera.getWorldMatrix().val;
    return pickLights(target.getLights(), eye[FlixelMatrix.M03], eye[FlixelMatrix.M13], eye[FlixelMatrix.M23]);
  }

  /**
   * Returns which of the lights picked by the last {@link #pickLights(FlixelArray, float, float, float)} draws its
   * shadows: the first one (in the order they were picked, which keeps the order directional lights were added in)
   * that is a directional light and casts shadows, or else the first such spot light. Point lights cast none.
   *
   * @param lights The scene's lights.
   * @param count How many lights were picked.
   * @return The place of that light among the picked ones, or -1 when none casts shadows.
   */
  int chooseShadowLight(FlixelArray<FlixelLight> lights, int count) {
    for (int i = 0; i < count; i++) {
      FlixelLight light = lights.get(lightOrder[i]);
      if (light.isCastShadows() && light.getType() == FlixelLight.Type.DIRECTIONAL) {
        return i;
      }
    }
    for (int i = 0; i < count; i++) {
      FlixelLight light = lights.get(lightOrder[i]);
      if (light.isCastShadows() && light.getType() == FlixelLight.Type.SPOT) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Draws the shadow map of a scene: aims the light's shadow camera, then lets every child draw again into a depth-only
   * pass, where {@link #submit(FlixelMesh, FlixelMaterial, FlixelMatrix, boolean, float[], FlixelOutline, boolean)}
   * keeps the
   * meshes that cast shadows. Without an encoder the children are only walked, so the counts and the shadow log of
   * tests still change.
   *
   * @return {@code true} when the scene's shaders may read the map.
   */
  private boolean renderShadows(FlixelScene3d target, FlixelCamera3d camera, FlixelLight light,
      @Nullable GpuCommandEncoder encoder) {
    int size = light.getShadowMapSize();
    if (light.getType() == FlixelLight.Type.SPOT) {
      shadow.fitSpot(light, size);
    } else {
      shadow.fitDirectional(light, camera, size);
    }
    boolean record = encoder != null;
    if (record) {
      if (!prepareShadowObjects()) {
        return false;
      }
      shadowRequest = Math.max(shadowRequest, size);
      if (shadowTextureSize < size) {
        createShadowTexture(size);
      }
      putMatrix(shadowData, 0, shadow.viewProjection);
      shadowData[16] = shadow.perspective ? 0 : 1;
      long offset = allocator.allocate(FlixelShadow.FRAME_SIZE, uniformAlignment);
      if (offset < 0L) {
        overflow();
        return false;
      }
      shadowFrameOffset = offset;
      queue.writeBuffer(ring, offset, shadowData, 0, SHADOW_FRAME_INTS);
      shadowAttachment.view = shadowView;
      pass = pass == null ? encoder.beginRenderPass(shadowPassDescriptor)
          : encoder.beginRenderPass(shadowPassDescriptor, pass);
      // The texture may be larger than this scene's map, when another scene asked for more; this one uses its
      // top-left corner.
      pass.setViewport(0f, 0f, size, size, 0f, 1f);
      lastPipeline = null;
    }
    scene = target;
    frustum = target.isFrustumCulling() ? shadow.frustum : null;
    shadowDrawCount = 0;
    shadowCulledCount = 0;
    shadowPass = true;
    recording = record;
    try {
      target.drawChildren(this);
    } finally {
      recording = false;
      shadowPass = false;
      scene = null;
      frustum = null;
      if (record) {
        pass.end();
        shadowAttachment.view = null;
      }
    }
    return true;
  }

  private void startScene(FlixelScene3d target, FlixelCamera3d camera) {
    scene = target;
    frustum = target.isFrustumCulling() ? camera.getFrustum() : null;
    float[] eye = camera.getWorldMatrix().val;
    eyeX = eye[FlixelMatrix.M03];
    eyeY = eye[FlixelMatrix.M13];
    eyeZ = eye[FlixelMatrix.M23];
    drawCount = 0;
    culledCount = 0;
    outlineCount = 0;
    blendCount = 0;
  }

  private void endScene(FlixelScene3d target) {
    target.setStats(drawCount - culledCount, culledCount);
    // Forget the blended draws (all of them, when a child threw before they were drawn), so nothing is kept alive.
    for (int i = 0; i < blendCount; i++) {
      blendMeshes[i] = null;
      blendMaterials[i] = null;
      blendInstances[i] = null;
    }
    blendCount = 0;
    scene = null;
    frustum = null;
  }

  /**
   * Keeps a blended draw for {@link #drawBlended()}, with its world matrix copied and its distance to the camera
   * measured from the center of {@link #worldBox}, which holds the mesh's box in the world.
   */
  private void keepBlended(FlixelMesh mesh, FlixelMaterial material, FlixelMatrix world, boolean mirrored,
      float[] extras, boolean receives, long joints, @Nullable FlixelInstanceBuffer instances) {
    if (blendCount == blendMeshes.length) {
      int size = blendCount * 2;
      blendJoints = Arrays.copyOf(blendJoints, size);
      blendMeshes = Arrays.copyOf(blendMeshes, size);
      blendMaterials = Arrays.copyOf(blendMaterials, size);
      blendInstances = Arrays.copyOf(blendInstances, size);
      blendWorlds = newMatrices(Arrays.copyOf(blendWorlds, size), blendCount);
      blendDistances = Arrays.copyOf(blendDistances, size);
      blendExtras = Arrays.copyOf(blendExtras, size * EXTRA_FLOATS);
      blendOrder = Arrays.copyOf(blendOrder, size);
      blendMirrored = Arrays.copyOf(blendMirrored, size);
      blendReceives = Arrays.copyOf(blendReceives, size);
    }
    float distance = 0f;
    if (!worldBox.isEmpty()) {
      float dx = worldBox.getCenterX() - eyeX;
      float dy = worldBox.getCenterY() - eyeY;
      float dz = worldBox.getCenterZ() - eyeZ;
      distance = dx * dx + dy * dy + dz * dz;
    }
    int i = blendCount++;
    blendMeshes[i] = mesh;
    blendMaterials[i] = material;
    blendInstances[i] = instances;
    blendWorlds[i].set(world);
    blendDistances[i] = distance;
    blendMirrored[i] = mirrored;
    blendReceives[i] = receives;
    blendJoints[i] = joints;
    System.arraycopy(extras, 0, blendExtras, i * EXTRA_FLOATS, EXTRA_FLOATS);
  }

  /**
   * Draws the blended meshes kept during the scene, from the farthest to the nearest. Draws at the same distance keep
   * the order they were made in.
   */
  private void drawBlended() {
    int count = blendCount;
    int[] order = blendOrder;
    float[] distances = blendDistances;
    // An insertion sort: no garbage, stable, and fast for the few see-through meshes a scene usually has.
    for (int i = 0; i < count; i++) {
      float distance = distances[i];
      int j = i;
      while (j > 0 && distances[order[j - 1]] < distance) {
        order[j] = order[j - 1];
        j--;
      }
      order[j] = i;
    }
    for (int i = 0; i < count; i++) {
      int at = order[i];
      record(blendMeshes[at], blendMaterials[at], blendWorlds[at], blendMirrored[at], blendExtras,
          at * EXTRA_FLOATS, blendReceives[at], blendJoints[at], blendInstances[at]);
    }
  }

  // Fills every empty slot of an array, from index from on, with a new matrix. Only used when the array grows.
  @SuppressWarnings("jlint:hot-path-allocation")
  private static FlixelMatrix[] newMatrices(FlixelMatrix[] matrices, int from) {
    for (int i = from; i < matrices.length; i++) {
      matrices[i] = new FlixelMatrix();
    }
    return matrices;
  }

  /**
   * Creates a depth texture for a scene's targets.
   *
   * @param width The width in pixels.
   * @param height The height in pixels.
   * @return The new texture, owned by the caller.
   */
  @NotNull
  GpuTexture createDepthTexture(int width, int height) {
    textureDescriptor.reset();
    textureDescriptor.label = "flixel3d depth";
    textureDescriptor.usage = GpuTextureUsage.RENDER_ATTACHMENT;
    textureDescriptor.dimension = GpuTextureDimension.D2;
    textureDescriptor.size.width = width;
    textureDescriptor.size.height = height;
    textureDescriptor.size.depthOrArrayLayers = 1;
    textureDescriptor.format = DEPTH_FORMAT;
    textureDescriptor.mipLevelCount = 1;
    return device.createTexture(textureDescriptor);
  }

  /**
   * Releases every pipeline built for a shader, so a destroyed shader leaves nothing behind.
   *
   * @param shader The shader that is going away.
   */
  void forget(@NotNull FlixelShader3d shader) {
    for (int layout = 0; layout < LAYOUTS; layout++) {
      for (FlixelMaterial.AlphaMode mode : ALPHA_MODES) {
        for (int cull = 0; cull < CULL_MODES; cull++) {
          for (int mirrored = 0; mirrored < 2; mirrored++) {
            GpuRenderPipeline removed = pipelines.remove(pipelineKey(shader, layout, cull, mirrored == 1, mode));
            if (removed != null) {
              removed.release();
            }
          }
        }
      }
    }
    builtShaders.removeValue(shader, true);
  }

  /** Releases every GPU object the renderer created. The renderer can be used again afterward; it starts over. */
  void dispose() {
    releaseDeviceObjects();
    device = null;
    queue = null;
  }

  private void createDeviceObjects(FlixelGpuGraphics gpu, GpuDevice current) {
    releaseDeviceObjects();
    device = current;
    queue = gpu.getQueue();
    generation++;
    limits.reset();
    if (current.getLimits(limits) != null && limits.minUniformBufferOffsetAlignment > 0) {
      uniformAlignment = Math.max(limits.minUniformBufferOffsetAlignment, 16);
    }

    layoutDescriptor.reset();
    layoutDescriptor.label = "flixel3d framework";
    layoutDescriptor.entryCount = FlixelWgsl3d.FRAMEWORK_BINDINGS;
    GpuBindGroupLayoutEntry[] e = layoutDescriptor.entries;
    setUniformEntry(e[0], 0, FlixelWgsl3d.FRAME_SIZE, true);
    setUniformEntry(e[1], 1, FlixelWgsl3d.OBJECT_SIZE, true);
    setUniformEntry(e[2], 2, FlixelWgsl3d.MATERIAL_SIZE, false);
    setTextureEntry(e[3], FlixelWgsl3d.TEXTURE_BINDING);
    e[4].reset();
    e[4].binding = FlixelWgsl3d.SAMPLER_BINDING;
    e[4].visibility = GpuShaderStage.FRAGMENT;
    e[4].sampler.type = GpuSamplerBindingType.FILTERING;
    for (int i = 1; i < FlixelMaterial.SLOT_COUNT; i++) {
      setTextureEntry(e[4 + i], FlixelWgsl3d.EXTRA_TEXTURE_BINDING + i - 1);
    }
    GpuBindGroupLayoutEntry map = e[FlixelWgsl3d.SHADOW_MAP_BINDING];
    map.reset();
    map.binding = FlixelWgsl3d.SHADOW_MAP_BINDING;
    map.visibility = GpuShaderStage.FRAGMENT;
    map.texture.sampleType = GpuTextureSampleType.DEPTH;
    map.texture.viewDimension = GpuTextureViewDimension.D2;
    GpuBindGroupLayoutEntry compare = e[FlixelWgsl3d.SHADOW_SAMPLER_BINDING];
    compare.reset();
    compare.binding = FlixelWgsl3d.SHADOW_SAMPLER_BINDING;
    compare.visibility = GpuShaderStage.FRAGMENT;
    compare.sampler.type = GpuSamplerBindingType.COMPARISON;
    setJointsEntry(e[FlixelWgsl3d.JOINTS_BINDING]);
    frameworkLayout = current.createBindGroupLayout(layoutDescriptor);
    // Linear filtering makes each comparison blend the results of 4 map pixels, which smooths the filter's steps.
    samplerDescriptor.reset();
    samplerDescriptor.label = "flixel3d shadow sampler";
    samplerDescriptor.addressModeU = GpuAddressMode.CLAMP_TO_EDGE;
    samplerDescriptor.addressModeV = GpuAddressMode.CLAMP_TO_EDGE;
    samplerDescriptor.addressModeW = GpuAddressMode.CLAMP_TO_EDGE;
    samplerDescriptor.magFilter = GpuFilterMode.LINEAR;
    samplerDescriptor.minFilter = GpuFilterMode.LINEAR;
    samplerDescriptor.mipmapFilter = GpuMipmapFilterMode.NEAREST;
    samplerDescriptor.compare = GpuCompareFunction.LESS_EQUAL;
    shadowSampler = current.createSampler(samplerDescriptor);

    FlixelImage pixel = new FlixelImage(1, 1);
    pixel.fill(0xFFFFFFFF);
    white = gpu.createTexture(pixel);
    // (0.5, 0.5, 1) is the normal that points straight out of the surface.
    pixel.fill(0x8080FFFF);
    flatNormal = gpu.createTexture(pixel);
    // A one-pixel map stands in until a scene draws shadows, so every bind group always has a shadow map.
    createShadowTexture(1);
    ringBytes = INITIAL_RING_BYTES;
    createRing();
  }

  private void releaseDeviceObjects() {
    for (GpuRenderPipeline pipeline : pipelines.values()) {
      pipeline.release();
    }
    pipelines.clear();
    for (int i = 0, n = builtShaders.getSize(); i < n; i++) {
      builtShaders.get(i).releaseGpu();
    }
    builtShaders.clear();
    if (pass != null) {
      pass.release();
      pass = null;
    }
    if (ring != null) {
      ring.release();
      ring = null;
    }
    if (frameworkLayout != null) {
      frameworkLayout.release();
      frameworkLayout = null;
    }
    for (int i = 0; i < samplers.length; i++) {
      if (samplers[i] != null) {
        samplers[i].release();
        samplers[i] = null;
      }
    }
    if (white != null) {
      white.destroy();
      white = null;
    }
    if (flatNormal != null) {
      flatNormal.destroy();
      flatNormal = null;
    }
    releaseShadowObjects();
    lastPipeline = null;
    lastGroup = null;
  }

  private void releaseShadowObjects() {
    for (int i = 0; i < shadowPipelines.length; i++) {
      if (shadowPipelines[i] != null) {
        shadowPipelines[i].release();
        shadowPipelines[i] = null;
      }
    }
    if (shadowSolidGroup != null) {
      shadowSolidGroup.release();
      shadowSolidGroup = null;
    }
    shadowSolidRing = null;
    if (shadowSolidPipelineLayout != null) {
      shadowSolidPipelineLayout.release();
      shadowSolidPipelineLayout = null;
    }
    if (shadowMaskPipelineLayout != null) {
      shadowMaskPipelineLayout.release();
      shadowMaskPipelineLayout = null;
    }
    if (shadowSolidLayout != null) {
      shadowSolidLayout.release();
      shadowSolidLayout = null;
    }
    if (shadowMaskLayout != null) {
      shadowMaskLayout.release();
      shadowMaskLayout = null;
    }
    if (shadowModule != null) {
      shadowModule.release();
      shadowModule = null;
    }
    releaseShadowTexture();
    if (shadowSampler != null) {
      shadowSampler.release();
      shadowSampler = null;
    }
  }

  /**
   * Creates the shadow map texture at a size, replacing the old one. The old one is only released, not destroyed,
   * because passes recorded earlier in this frame may still read it; the GPU frees it once they are done.
   */
  private void createShadowTexture(int size) {
    releaseShadowTexture();
    textureDescriptor.reset();
    textureDescriptor.label = "flixel3d shadow map";
    textureDescriptor.usage = GpuTextureUsage.RENDER_ATTACHMENT | GpuTextureUsage.TEXTURE_BINDING;
    textureDescriptor.dimension = GpuTextureDimension.D2;
    textureDescriptor.size.width = size;
    textureDescriptor.size.height = size;
    textureDescriptor.size.depthOrArrayLayers = 1;
    textureDescriptor.format = SHADOW_FORMAT;
    textureDescriptor.mipLevelCount = 1;
    shadowTexture = device.createTexture(textureDescriptor);
    shadowView = shadowTexture.createView(null);
    shadowTextureSize = size;
  }

  private void releaseShadowTexture() {
    if (shadowView != null) {
      shadowView.release();
      shadowView = null;
    }
    if (shadowTexture != null) {
      shadowTexture.release();
      shadowTexture = null;
    }
    shadowTextureSize = 0;
  }

  /** Builds the depth pass shader and its layouts on the current device, once. */
  private boolean prepareShadowObjects() {
    if (shadowModule != null) {
      return true;
    }
    wgsl.code = FlixelShadow.DEPTH_SOURCE;
    moduleDescriptor.reset();
    moduleDescriptor.label = "flixel3d shadow";
    moduleDescriptor.nextInChain = wgsl;
    shadowModule = device.createShaderModule(moduleDescriptor);
    layoutDescriptor.reset();
    layoutDescriptor.label = "flixel3d shadow solid";
    layoutDescriptor.entryCount = 3;
    GpuBindGroupLayoutEntry[] e = layoutDescriptor.entries;
    setUniformEntry(e[0], 0, FlixelShadow.FRAME_SIZE, true);
    setUniformEntry(e[1], 1, FlixelWgsl3d.OBJECT_SIZE, true);
    setJointsEntry(e[2]);
    shadowSolidLayout = device.createBindGroupLayout(layoutDescriptor);
    layoutDescriptor.reset();
    layoutDescriptor.label = "flixel3d shadow mask";
    layoutDescriptor.entryCount = 6;
    setUniformEntry(e[0], 0, FlixelShadow.FRAME_SIZE, true);
    setUniformEntry(e[1], 1, FlixelWgsl3d.OBJECT_SIZE, true);
    setUniformEntry(e[2], 2, FlixelWgsl3d.MATERIAL_SIZE, false);
    setTextureEntry(e[3], FlixelWgsl3d.TEXTURE_BINDING);
    e[4].reset();
    e[4].binding = FlixelWgsl3d.SAMPLER_BINDING;
    e[4].visibility = GpuShaderStage.FRAGMENT;
    e[4].sampler.type = GpuSamplerBindingType.FILTERING;
    setJointsEntry(e[5]);
    shadowMaskLayout = device.createBindGroupLayout(layoutDescriptor);
    shadowSolidPipelineLayout = createPipelineLayout(shadowSolidLayout, "flixel3d shadow solid");
    shadowMaskPipelineLayout = createPipelineLayout(shadowMaskLayout, "flixel3d shadow mask");
    return shadowModule != null;
  }

  private GpuPipelineLayout createPipelineLayout(GpuBindGroupLayout group, String label) {
    pipelineLayoutDescriptor.reset();
    pipelineLayoutDescriptor.label = label;
    pipelineLayoutDescriptor.bindGroupLayouts[0] = group;
    pipelineLayoutDescriptor.bindGroupLayoutCount = 1;
    return device.createPipelineLayout(pipelineLayoutDescriptor);
  }

  /**
   * Returns the depth pass vertex kind a mesh is drawn with: {@link #SHADOW_SPRITES} or {@link #SHADOW_INSTANCED} for
   * an instance buffer, {@link #SHADOW_SKINNED} for a skinned mesh whose joint matrices were uploaded, and
   * {@link #SHADOW_PLAIN} otherwise.
   */
  static int shadowKindOf(FlixelMesh mesh, long joints, @Nullable FlixelInstanceBuffer instances) {
    return switch (layoutOf(mesh, joints, instances)) {
      case LAYOUT_SPRITES -> SHADOW_SPRITES;
      case LAYOUT_INSTANCED, LAYOUT_INSTANCED_TANGENT -> SHADOW_INSTANCED;
      case LAYOUT_SKINNED, LAYOUT_SKINNED_TANGENT -> SHADOW_SKINNED;
      default -> SHADOW_PLAIN;
    };
  }

  /**
   * Returns the depth pass pipeline for a vertex kind, a solid or cut-out mesh, a culling mode and a winding, building
   * it the first time. Solid meshes get no fragment stage at all, which is the cheapest way to write depth.
   */
  @Nullable
  private GpuRenderPipeline getShadowPipeline(int kind, boolean mask, int cull, boolean mirrored) {
    int index = shadowPipelineIndex(kind, mask, cull, mirrored);
    GpuRenderPipeline found = shadowPipelines[index];
    if (found != null) {
      return found;
    }
    shadowPipelineDescriptor.label = mask ? "flixel3d shadow mask" : "flixel3d shadow solid";
    GpuVertexBufferLayout[] buffers = switch (kind) {
      case SHADOW_SKINNED -> shadowSkinnedBuffers;
      case SHADOW_INSTANCED -> shadowInstancedBuffers;
      case SHADOW_SPRITES -> shadowSpriteBuffers;
      default -> shadowBuffers;
    };
    shadowPipelineDescriptor.vertex.entryPoint = switch (kind) {
      case SHADOW_SKINNED -> FlixelShadow.SKINNED_VERTEX_ENTRY;
      case SHADOW_INSTANCED -> FlixelShadow.INSTANCED_VERTEX_ENTRY;
      case SHADOW_SPRITES -> FlixelShadow.SPRITE_BATCH_VERTEX_ENTRY;
      default -> FlixelShadow.VERTEX_ENTRY;
    };
    shadowPipelineDescriptor.vertex.buffers = buffers;
    shadowPipelineDescriptor.vertex.bufferCount = buffers.length;
    shadowPipelineDescriptor.layout = mask ? shadowMaskPipelineLayout : shadowSolidPipelineLayout;
    shadowPipelineDescriptor.vertex.module = shadowModule;
    shadowPipelineDescriptor.primitive.cullMode = cullMode(cull);
    shadowPipelineDescriptor.primitive.frontFace = mirrored ? GpuFrontFace.CW : GpuFrontFace.CCW;
    shadowFragment.module = shadowModule;
    shadowPipelineDescriptor.fragment = mask ? shadowFragment : null;
    found = device.createRenderPipeline(shadowPipelineDescriptor);
    shadowPipelines[index] = found;
    return found;
  }

  private static int shadowPipelineIndex(int kind, boolean mask, int cull, boolean mirrored) {
    return ((kind * 2 + (mask ? 1 : 0)) * CULL_MODES + cull) * 2 + (mirrored ? 1 : 0);
  }

  /**
   * Returns whether the depth pass pipeline for a plain solid or cut-out mesh, a culling mode and a winding was built.
   *
   * @return {@code true} when it is in the cache.
   */
  boolean hasShadowPipeline(boolean mask, int cull, boolean mirrored) {
    return hasShadowPipeline(false, mask, cull, mirrored);
  }

  /**
   * Returns whether the depth pass pipeline for a skinned or plain, solid or cut-out mesh, a culling mode and a winding
   * was built.
   *
   * @return {@code true} when it is in the cache.
   */
  boolean hasShadowPipeline(boolean skinned, boolean mask, int cull, boolean mirrored) {
    return hasShadowPipeline(skinned ? SHADOW_SKINNED : SHADOW_PLAIN, mask, cull, mirrored);
  }

  /**
   * Returns whether the depth pass pipeline for a vertex kind (one of the {@code SHADOW_} values), a solid or cut-out
   * mesh, a culling mode and a winding was built.
   *
   * @return {@code true} when it is in the cache.
   */
  boolean hasShadowPipeline(int kind, boolean mask, int cull, boolean mirrored) {
    return shadowPipelines[shadowPipelineIndex(kind, mask, cull, mirrored)] != null;
  }

  // Returns the bind group every solid caster shares, rebuilding it after the ring grew.
  @Nullable
  private GpuBindGroup prepareShadowSolidGroup() {
    if (shadowSolidGroup != null && shadowSolidRing == ring) {
      return shadowSolidGroup;
    }
    if (shadowSolidGroup != null) {
      shadowSolidGroup.release();
    }
    groupDescriptor.reset();
    groupDescriptor.label = "flixel3d shadow solid";
    groupDescriptor.layout = shadowSolidLayout;
    groupDescriptor.entryCount = 3;
    setRingEntries(groupDescriptor.entries, FlixelShadow.FRAME_SIZE);
    setJointsGroupEntry(groupDescriptor.entries[2]);
    shadowSolidGroup = device.createBindGroup(groupDescriptor);
    shadowSolidRing = ring;
    return shadowSolidGroup;
  }

  // Returns the depth pass bind group of a cut-out material, rebuilding it when its texture, sampler or the ring changed.
  @Nullable
  private GpuBindGroup prepareShadowMaterial(FlixelMaterial material) {
    if (!prepareMaterialBuffer(material)) {
      return null;
    }
    uploadColor(material);
    FlixelGpuTexture base = gpuTextureOf(material, 0);
    GpuTextureView view = (base != null ? base : (FlixelGpuTexture) white).getView();
    GpuSampler sampler = getSampler(isLinear(material), material.getWrapU(), material.getWrapV());
    GpuBindGroup group = material.shadowGroup;
    if (group != null && material.shadowBoundView == view && material.shadowBoundSampler == sampler
        && material.shadowBoundRing == ring) {
      return group;
    }
    if (group != null) {
      group.release();
    }
    groupDescriptor.reset();
    groupDescriptor.label = "flixel3d shadow material";
    groupDescriptor.layout = shadowMaskLayout;
    groupDescriptor.entryCount = 6;
    GpuBindGroupEntry[] entries = groupDescriptor.entries;
    setRingEntries(entries, FlixelShadow.FRAME_SIZE);
    setJointsGroupEntry(entries[5]);
    entries[2].binding = 2;
    entries[2].buffer = material.materialBuffer;
    entries[2].offset = 0L;
    entries[2].size = FlixelWgsl3d.MATERIAL_SIZE;
    entries[3].binding = FlixelWgsl3d.TEXTURE_BINDING;
    entries[3].textureView = view;
    entries[4].binding = FlixelWgsl3d.SAMPLER_BINDING;
    entries[4].sampler = sampler;
    group = device.createBindGroup(groupDescriptor);
    material.shadowGroup = group;
    material.shadowBoundView = view;
    material.shadowBoundSampler = sampler;
    material.shadowBoundRing = ring;
    return group;
  }

  // Fills the first two entries of a bind group with the ring: the frame uniform (of the given size) and the object.
  private void setRingEntries(GpuBindGroupEntry[] entries, int frameSize) {
    entries[0].binding = 0;
    entries[0].buffer = ring;
    entries[0].offset = 0L;
    entries[0].size = frameSize;
    entries[1].binding = 1;
    entries[1].buffer = ring;
    entries[1].offset = 0L;
    entries[1].size = FlixelWgsl3d.OBJECT_SIZE;
  }

  // Fills a bind group entry with the joint matrices' window of the ring.
  private void setJointsGroupEntry(GpuBindGroupEntry entry) {
    entry.binding = FlixelWgsl3d.JOINTS_BINDING;
    entry.buffer = ring;
    entry.offset = 0L;
    entry.size = FlixelWgsl3d.JOINTS_SIZE;
  }

  private void growRing() {
    if (ringBytes >= MAX_RING_BYTES) {
      return;
    }
    ringBytes = Math.min(ringBytes * 2L, MAX_RING_BYTES);
    // The commands that used the old ring were submitted with the last frame; the GPU frees it once they are done.
    ring.release();
    createRing();
  }

  private void createRing() {
    bufferDescriptor.reset();
    bufferDescriptor.label = "flixel3d uniforms";
    bufferDescriptor.usage = GpuBufferUsage.UNIFORM | GpuBufferUsage.COPY_DST;
    bufferDescriptor.size = ringBytes;
    ring = device.createBuffer(bufferDescriptor);
    allocator = new FlixelRingAllocator(ringBytes);
  }

  private void overflow() {
    ringFull = true;
    if (!ringWarned && ringBytes >= MAX_RING_BYTES) {
      ringWarned = true;
      Flixel.warn("A 3D frame needs more than {} bytes of uniforms; the objects past that were not drawn.",
          MAX_RING_BYTES);
    }
  }

  /** Returns the shared sampler for a filter and two wrap modes, creating it the first time it is needed. */
  private GpuSampler getSampler(boolean linear, FlixelMaterial.TextureWrap wrapU, FlixelMaterial.TextureWrap wrapV) {
    int index = (linear ? WRAP_MODES * WRAP_MODES : 0) + wrapU.ordinal() * WRAP_MODES + wrapV.ordinal();
    GpuSampler sampler = samplers[index];
    if (sampler == null) {
      GpuFilterMode filter = linear ? GpuFilterMode.LINEAR : GpuFilterMode.NEAREST;
      samplerDescriptor.reset();
      samplerDescriptor.label = "flixel3d sampler";
      samplerDescriptor.addressModeU = addressMode(wrapU);
      samplerDescriptor.addressModeV = addressMode(wrapV);
      samplerDescriptor.addressModeW = GpuAddressMode.REPEAT;
      samplerDescriptor.magFilter = filter;
      samplerDescriptor.minFilter = filter;
      samplerDescriptor.mipmapFilter = GpuMipmapFilterMode.NEAREST;
      sampler = device.createSampler(samplerDescriptor);
      samplers[index] = sampler;
    }
    return sampler;
  }

  private static GpuAddressMode addressMode(FlixelMaterial.TextureWrap wrap) {
    return switch (wrap) {
      case REPEAT -> GpuAddressMode.REPEAT;
      case CLAMP -> GpuAddressMode.CLAMP_TO_EDGE;
      case MIRROR -> GpuAddressMode.MIRROR_REPEAT;
    };
  }

  /**
   * Builds the shader module and layouts of a shader on the current device, once. The first pipeline is built inside
   * a validation error scope, so a shader the GPU rejects is reported and stops drawing.
   */
  private boolean prepareShader(FlixelShader3d shader) {
    if (shader.module != null && shader.generation == generation) {
      return true;
    }
    shader.releaseGpu();
    device.pushErrorScope(GpuErrorFilter.VALIDATION);
    wgsl.code = FlixelWgsl3d.assemble(shader.getSource());
    moduleDescriptor.reset();
    moduleDescriptor.label = shader.getLabel();
    moduleDescriptor.nextInChain = wgsl;
    shader.module = device.createShaderModule(moduleDescriptor);
    pipelineLayoutDescriptor.reset();
    pipelineLayoutDescriptor.label = shader.getLabel();
    pipelineLayoutDescriptor.bindGroupLayouts[0] = frameworkLayout;
    pipelineLayoutDescriptor.bindGroupLayoutCount = 1;
    if (shader.hasUniforms()) {
      layoutDescriptor.reset();
      layoutDescriptor.label = shader.getLabel() + " uniforms";
      layoutDescriptor.entryCount = 1;
      setUniformEntry(layoutDescriptor.entries[0], FlixelWgsl3d.SHADER_BINDING, shader.getLayout().getSize(), false);
      shader.shaderGroupLayout = device.createBindGroupLayout(layoutDescriptor);
      pipelineLayoutDescriptor.bindGroupLayouts[1] = shader.shaderGroupLayout;
      pipelineLayoutDescriptor.bindGroupLayoutCount = 2;
    }
    shader.pipelineLayout = device.createPipelineLayout(pipelineLayoutDescriptor);
    shader.generation = generation;
    builtShaders.add(shader);
    GpuRenderPipeline first = getPipeline(shader, LAYOUT_PLAIN, CULL_BACK, false, FlixelMaterial.AlphaMode.OPAQUE);
    device.popErrorScope(GpuCallbackMode.ALLOW_SPONTANEOUS, (status, type, message) -> {
      if (status == GpuPopErrorScopeStatus.SUCCESS && type != null && type != GpuErrorType.NO_ERROR) {
        shader.fail("the GPU rejected it: " + message);
      }
    });
    return first != null && shader.isValid();
  }

  @Nullable
  private GpuRenderPipeline getPipeline(FlixelShader3d shader, int layout, int cull, boolean mirrored,
      FlixelMaterial.AlphaMode mode) {
    long key = pipelineKey(shader, layout, cull, mirrored, mode);
    GpuRenderPipeline found = pipelines.get(key);
    if (found != null) {
      return found;
    }
    if (shader.module == null || shader.pipelineLayout == null) {
      return null;
    }
    // The descriptor is filled once in the constructor and never reset, because resetting it would also wipe the
    // shared vertex layout it points to. Only what differs between pipelines is set here.
    pipelineDescriptor.label = shader.getLabel();
    pipelineDescriptor.layout = shader.pipelineLayout;
    pipelineDescriptor.vertex.module = shader.module;
    pipelineDescriptor.vertex.entryPoint = vertexEntryFor(shader, layout);
    GpuVertexBufferLayout[] buffers = switch (layout) {
      case LAYOUT_SKINNED -> skinnedBuffers;
      case LAYOUT_SKINNED_TANGENT -> skinnedTangentBuffers;
      case LAYOUT_INSTANCED -> instancedBuffers;
      case LAYOUT_INSTANCED_TANGENT -> instancedTangentBuffers;
      case LAYOUT_SPRITES -> spriteBuffers;
      default -> plainBuffers;
    };
    pipelineDescriptor.vertex.buffers = buffers;
    pipelineDescriptor.vertex.bufferCount = layout == LAYOUT_PLAIN ? 1 : buffers.length;
    pipelineDescriptor.primitive.cullMode = cullMode(cull);
    pipelineDescriptor.primitive.frontFace = mirrored ? GpuFrontFace.CW : GpuFrontFace.CCW;
    boolean blend = mode == FlixelMaterial.AlphaMode.BLEND;
    depthState.depthWriteEnabled = writesDepth(mode) ? GpuOptionalBool.TRUE : GpuOptionalBool.FALSE;
    fragment.module = shader.module;
    fragment.entryPoint = shader.getFragmentEntry();
    boolean wrapped = shader.handlesAlpha();
    // The alpha mode constant only exists in the entry point the renderer adds.
    fragment.constantCount = wrapped ? 1 : 0;
    fragment.constants[0].value = mode.ordinal();
    fragment.targets[0].blend = blend && FlixelGpuBlend.fill(FlixelGpuBlend.NORMAL, wrapped, blendState) ? blendState
        : null;
    GpuRenderPipeline pipeline = device.createRenderPipeline(pipelineDescriptor);
    if (pipeline != null) {
      pipelines.put(key, pipeline);
    }
    return pipeline;
  }

  /**
   * Returns the vertex entry point a pipeline for a shader and a vertex layout runs. A shader without its own vertex
   * entry gets the preamble's entry for the layout (which also reads the tangent, bends the vertex, or places an
   * instance); a custom {@code vs_main} ignores the extra buffers, and a custom {@code vs_skinned},
   * {@code vs_instanced} or {@code vs_sprite_batch} is used for its layouts.
   *
   * @param shader The shader.
   * @param layout One of the {@code LAYOUT_} values.
   * @return The entry point's name.
   */
  static String vertexEntryFor(FlixelShader3d shader, int layout) {
    boolean tangents = layout == LAYOUT_TANGENT || layout == LAYOUT_SKINNED_TANGENT
        || layout == LAYOUT_INSTANCED_TANGENT;
    String entry = switch (layout) {
      case LAYOUT_SKINNED, LAYOUT_SKINNED_TANGENT -> shader.getSkinnedVertexEntry();
      case LAYOUT_INSTANCED, LAYOUT_INSTANCED_TANGENT -> shader.getInstancedVertexEntry();
      case LAYOUT_SPRITES -> shader.getSpriteBatchVertexEntry();
      default -> shader.getVertexEntry();
    };
    if (tangents && FlixelWgsl3d.DEFAULT_VERTEX_ENTRY.equals(entry)) {
      return FlixelWgsl3d.TANGENT_VERTEX_ENTRY;
    }
    if (tangents && FlixelWgsl3d.DEFAULT_SKINNED_VERTEX_ENTRY.equals(entry)) {
      return FlixelWgsl3d.SKINNED_TANGENT_VERTEX_ENTRY;
    }
    if (tangents && FlixelWgsl3d.DEFAULT_INSTANCED_VERTEX_ENTRY.equals(entry)) {
      return FlixelWgsl3d.INSTANCED_TANGENT_VERTEX_ENTRY;
    }
    return entry;
  }

  /**
   * Returns the vertex layout a mesh is drawn with: skinned only when it carries joints and weights and its joint
   * matrices were uploaded, with tangents when it carries them.
   *
   * @param mesh The mesh.
   * @param joints The offset of its joint matrices, or -1.
   * @return One of the {@code LAYOUT_} values.
   */
  static int layoutOf(FlixelMesh mesh, long joints) {
    return layoutOf(mesh, joints, null);
  }

  /**
   * Returns the vertex layout a mesh is drawn with, like {@link #layoutOf(FlixelMesh, long)}, or the instanced layout
   * of an instance buffer: the sprite layout for a sprite batch, and otherwise instanced, with tangents when the mesh
   * carries them. Instanced draws are never skinned.
   *
   * @param mesh The mesh.
   * @param joints The offset of its joint matrices, or -1.
   * @param instances The instance buffer of an instanced draw, or {@code null}.
   * @return One of the {@code LAYOUT_} values.
   */
  static int layoutOf(FlixelMesh mesh, long joints, @Nullable FlixelInstanceBuffer instances) {
    if (instances != null) {
      if (instances.getKind() == FlixelInstanceBuffer.KIND_SPRITE) {
        return LAYOUT_SPRITES;
      }
      return mesh.hasTangents() ? LAYOUT_INSTANCED_TANGENT : LAYOUT_INSTANCED;
    }
    boolean skinned = joints >= 0L && mesh.isSkinned();
    if (mesh.hasTangents()) {
      return skinned ? LAYOUT_SKINNED_TANGENT : LAYOUT_TANGENT;
    }
    return skinned ? LAYOUT_SKINNED : LAYOUT_PLAIN;
  }

  /**
   * Returns whether pipelines for an alpha mode write depth. Blended surfaces are tested against the depth of solid
   * ones but do not write it, so a surface behind glass that is drawn later still shows through it.
   */
  static boolean writesDepth(FlixelMaterial.AlphaMode mode) {
    return mode != FlixelMaterial.AlphaMode.BLEND;
  }

  /**
   * Returns the GPU culling mode of one of the {@code CULL_} values.
   *
   * @param cull {@link #CULL_BACK}, {@link #CULL_NONE} or {@link #CULL_FRONT}.
   * @return The matching culling mode.
   */
  static GpuCullMode cullMode(int cull) {
    return switch (cull) {
      case CULL_NONE -> GpuCullMode.NONE;
      case CULL_FRONT -> GpuCullMode.FRONT;
      default -> GpuCullMode.BACK;
    };
  }

  /**
   * Builds the number a pipeline of an ordinary draw is cached under, culling back faces unless the material is
   * double-sided.
   */
  static long pipelineKey(FlixelShader3d shader, boolean doubleSided, boolean mirrored, FlixelMaterial.AlphaMode mode) {
    return pipelineKey(shader, doubleSided ? CULL_NONE : CULL_BACK, mirrored, mode);
  }

  /**
   * Builds the number a pipeline is cached under: the shader, the vertex layout, the color and depth formats, the
   * culling mode (back, none, or front for outlines), the winding of front faces (clockwise for mirrored meshes) and
   * the alpha mode (which decides the blend state and the depth write), each in its own bits.
   */
  static long pipelineKey(FlixelShader3d shader, int cull, boolean mirrored, FlixelMaterial.AlphaMode mode) {
    return pipelineKey(shader, LAYOUT_PLAIN, cull, mirrored, mode);
  }

  /**
   * Builds the number a pipeline is cached under, like
   * {@link #pipelineKey(FlixelShader3d, int, boolean, FlixelMaterial.AlphaMode)}, for a vertex layout:
   * {@link #LAYOUT_PLAIN}, {@link #LAYOUT_TANGENT}, {@link #LAYOUT_SKINNED}, {@link #LAYOUT_SKINNED_TANGENT},
   * {@link #LAYOUT_INSTANCED}, {@link #LAYOUT_INSTANCED_TANGENT} or {@link #LAYOUT_SPRITES}.
   */
  static long pipelineKey(FlixelShader3d shader, int layout, int cull, boolean mirrored,
      FlixelMaterial.AlphaMode mode) {
    long key = shader.getId();
    key = (key << 8) | layout;
    key = (key << 8) | COLOR_FORMAT.ordinal();
    key = (key << 8) | DEPTH_FORMAT.ordinal();
    key = (key << 2) | cull;
    key = (key << 1) | (mirrored ? 1L : 0L);
    return (key << 2) | mode.ordinal();
  }

  /**
   * Returns whether a pipeline was built for a key.
   *
   * @param key A key from {@link #pipelineKey(FlixelShader3d, int, boolean, FlixelMaterial.AlphaMode)}.
   * @return {@code true} when the pipeline is in the cache.
   */
  boolean hasPipeline(long key) {
    return pipelines.containsKey(key);
  }

  /**
   * Returns whether a matrix mirrors what it places, which is when the determinant of its rotation and scale part is
   * negative. The translation does not change that, so only the upper-left 3x3 part is measured.
   */
  static boolean isMirrored(FlixelMatrix matrix) {
    float[] m = matrix.val;
    float determinant = m[0] * (m[5] * m[10] - m[9] * m[6]) - m[4] * (m[1] * m[10] - m[9] * m[2])
        + m[8] * (m[1] * m[6] - m[5] * m[2]);
    return determinant < 0f;
  }

  /**
   * Makes sure a material's buffers and bind groups exist on this device and match its texture, and uploads the
   * values that changed.
   */
  @Nullable
  private GpuBindGroup prepareMaterial(FlixelMaterial material, FlixelShader3d shader) {
    prepareMaterialBuffer(material);
    FlixelUniformBuffer uniforms = material.getUniforms();
    if (uniforms != null && shader.shaderGroupLayout != null && material.uniformBuffer == null) {
      material.uniformBuffer = createUniformBuffer(uniforms.getSize(), "flixel3d material uniforms");
      groupDescriptor.reset();
      groupDescriptor.label = "flixel3d material uniforms";
      groupDescriptor.layout = shader.shaderGroupLayout;
      groupDescriptor.entryCount = 1;
      groupDescriptor.entries[0].binding = FlixelWgsl3d.SHADER_BINDING;
      groupDescriptor.entries[0].buffer = material.uniformBuffer;
      groupDescriptor.entries[0].offset = 0L;
      groupDescriptor.entries[0].size = uniforms.getSize();
      material.shaderGroup = device.createBindGroup(groupDescriptor);
      material.colorUploaded = false;
      uploadUniforms(material, uniforms, true);
    } else if (uniforms != null && material.uniformBuffer != null) {
      uploadUniforms(material, uniforms, false);
    }
    if (material.materialBuffer == null) {
      return null;
    }
    uploadColor(material);
    boolean linear = isLinear(material);
    GpuSampler sampler = getSampler(linear, material.getWrapU(), material.getWrapV());
    int slot = linear ? 1 : 0;
    GpuBindGroup group = material.frameworkGroups[slot];
    GpuTextureView[] views = material.boundViews;
    int first = slot * FlixelMaterial.SLOT_COUNT;
    boolean changed = group == null || material.boundSamplers[slot] != sampler || material.boundRings[slot] != ring
        || material.boundShadowMaps[slot] != shadowView;
    for (int i = 0; i < FlixelMaterial.SLOT_COUNT; i++) {
      FlixelGpuTexture texture = gpuTextureOf(material, i);
      if (texture == null) {
        texture = (FlixelGpuTexture) (i == FlixelMaterial.TextureSlot.NORMAL.ordinal() ? flatNormal : white);
      }
      GpuTextureView view = texture.getView();
      if (views[first + i] != view) {
        views[first + i] = view;
        changed = true;
      }
    }
    if (changed) {
      if (group != null) {
        group.release();
      }
      groupDescriptor.reset();
      groupDescriptor.label = "flixel3d material";
      groupDescriptor.layout = frameworkLayout;
      groupDescriptor.entryCount = FlixelWgsl3d.FRAMEWORK_BINDINGS;
      GpuBindGroupEntry[] entries = groupDescriptor.entries;
      entries[0].binding = 0;
      entries[0].buffer = ring;
      entries[0].offset = 0L;
      entries[0].size = FlixelWgsl3d.FRAME_SIZE;
      entries[1].binding = 1;
      entries[1].buffer = ring;
      entries[1].offset = 0L;
      entries[1].size = FlixelWgsl3d.OBJECT_SIZE;
      entries[2].binding = 2;
      entries[2].buffer = material.materialBuffer;
      entries[2].offset = 0L;
      entries[2].size = FlixelWgsl3d.MATERIAL_SIZE;
      entries[3].binding = FlixelWgsl3d.TEXTURE_BINDING;
      entries[3].textureView = views[first];
      entries[4].binding = FlixelWgsl3d.SAMPLER_BINDING;
      entries[4].sampler = sampler;
      for (int i = 1; i < FlixelMaterial.SLOT_COUNT; i++) {
        entries[4 + i].binding = FlixelWgsl3d.EXTRA_TEXTURE_BINDING + i - 1;
        entries[4 + i].textureView = views[first + i];
      }
      entries[FlixelWgsl3d.SHADOW_MAP_BINDING].binding = FlixelWgsl3d.SHADOW_MAP_BINDING;
      entries[FlixelWgsl3d.SHADOW_MAP_BINDING].textureView = shadowView;
      entries[FlixelWgsl3d.SHADOW_SAMPLER_BINDING].binding = FlixelWgsl3d.SHADOW_SAMPLER_BINDING;
      entries[FlixelWgsl3d.SHADOW_SAMPLER_BINDING].sampler = shadowSampler;
      setJointsGroupEntry(entries[FlixelWgsl3d.JOINTS_BINDING]);
      group = device.createBindGroup(groupDescriptor);
      material.frameworkGroups[slot] = group;
      material.boundSamplers[slot] = sampler;
      material.boundRings[slot] = ring;
      material.boundShadowMaps[slot] = shadowView;
    }
    return group;
  }

  /**
   * Makes sure a material's objects belong to the current device and that its material uniform buffer exists.
   *
   * @return {@code false} when the buffer could not be created.
   */
  private boolean prepareMaterialBuffer(FlixelMaterial material) {
    if (material.generation != generation) {
      material.releaseGpu();
      material.generation = generation;
    }
    if (material.materialBuffer == null) {
      material.materialBuffer = createUniformBuffer(FlixelWgsl3d.MATERIAL_SIZE, "flixel3d material");
    }
    return material.materialBuffer != null;
  }

  /**
   * Returns whether a material's textures are sampled with linear filtering in the scene being drawn. The default
   * filter follows the first texture the material has (usually the base color), like a sprite follows its texture's
   * smooth flag, and a scene that forces nearest filtering wins over everything.
   */
  private boolean isLinear(FlixelMaterial material) {
    FlixelGpuTexture primary = null;
    for (int i = 0; i < FlixelMaterial.SLOT_COUNT && primary == null; i++) {
      primary = gpuTextureOf(material, i);
    }
    FlixelMaterial.TextureFilter filter = material.getFilter();
    return (filter == FlixelMaterial.TextureFilter.LINEAR
        || filter == FlixelMaterial.TextureFilter.DEFAULT && primary != null && primary.isSmooth())
        && (scene == null || !scene.isNearestFiltering());
  }

  // Returns the GPU texture in a material's slot, or null when the slot is empty or its texture was destroyed.
  @Nullable
  private static FlixelGpuTexture gpuTextureOf(FlixelMaterial material, int slot) {
    FlixelTexture texture = material.getTextureAt(slot);
    return texture instanceof FlixelGpuTexture t && !t.isDestroyed() ? t : null;
  }

  // Writes the material uniform (base color, alpha cutoff, toon bands, rim light and physically based values) when
  // any of it changed.
  private void uploadColor(FlixelMaterial material) {
    float[] data = materialData;
    FlixelColor color = material.getColor();
    data[0] = color.getRed();
    data[1] = color.getGreen();
    data[2] = color.getBlue();
    data[3] = color.getAlpha();
    data[4] = material.getAlphaCutoff();
    data[5] = material.getBands();
    data[6] = material.getRimWidth();
    // Shaders skip the normal map when the scale is 0, so a material without one sends 0.
    data[7] = gpuTextureOf(material, FlixelMaterial.TextureSlot.NORMAL.ordinal()) != null ? material.getNormalScale()
        : 0f;
    FlixelColor rim = material.getRimColor();
    data[8] = rim.getRed();
    data[9] = rim.getGreen();
    data[10] = rim.getBlue();
    data[11] = material.getRimStrength();
    FlixelColor emissive = material.getEmissive();
    data[12] = emissive.getRed();
    data[13] = emissive.getGreen();
    data[14] = emissive.getBlue();
    data[15] = material.getEmissiveStrength();
    data[16] = material.getMetallic();
    data[17] = material.getRoughness();
    data[18] = material.getOcclusionStrength();
    data[19] = 0f;
    float[] last = material.uploadedValues;
    if (material.colorUploaded && Arrays.equals(data, last)) {
      return;
    }
    System.arraycopy(data, 0, last, 0, data.length);
    queue.writeBuffer(material.materialBuffer, 0L, data, 0, data.length);
    material.colorUploaded = true;
  }

  private void uploadUniforms(FlixelMaterial material, FlixelUniformBuffer uniforms, boolean force) {
    if (force || uniforms.isDirty()) {
      queue.writeBuffer(material.uniformBuffer, 0L, uniforms.getData(), 0, uniforms.getSize());
      uniforms.clearDirty();
    }
  }

  @Nullable
  private GpuBuffer createUniformBuffer(int size, String label) {
    bufferDescriptor.reset();
    bufferDescriptor.label = label;
    bufferDescriptor.usage = GpuBufferUsage.UNIFORM | GpuBufferUsage.COPY_DST;
    // Uniform bindings are read in 16 byte steps, so the buffer is rounded up to a whole step.
    bufferDescriptor.size = (size + 15L) & ~15L;
    return device.createBuffer(bufferDescriptor);
  }

  private void writeFrame(FlixelScene3d target, FlixelCamera3d camera, int count, int shadowAt) {
    putMatrix(frameData, 0, camera.getCombined());
    putMatrix(frameData, 16, camera.getView());
    putMatrix(frameData, 32, camera.getProjection());
    float[] w = camera.getWorldMatrix().val;
    frameData[48] = Float.floatToRawIntBits(w[FlixelMatrix.M03]);
    frameData[49] = Float.floatToRawIntBits(w[FlixelMatrix.M13]);
    frameData[50] = Float.floatToRawIntBits(w[FlixelMatrix.M23]);
    FlixelColor ambient = target.getAmbientColor();
    frameData[52] = Float.floatToRawIntBits(ambient.getRed());
    frameData[53] = Float.floatToRawIntBits(ambient.getGreen());
    frameData[54] = Float.floatToRawIntBits(ambient.getBlue());
    frameData[55] = Float.floatToRawIntBits(ambient.getAlpha());
    FlixelArray<FlixelLight> lights = target.getLights();
    for (int i = 0; i < count; i++) {
      FlixelLight light = lights.get(lightOrder[i]);
      int at = LIGHTS_START + i * LIGHT_INTS;
      FlixelVector3 direction = light.getWorldDirection(lightVector);
      frameData[at] = Float.floatToRawIntBits(direction.x);
      frameData[at + 1] = Float.floatToRawIntBits(direction.y);
      frameData[at + 2] = Float.floatToRawIntBits(direction.z);
      frameData[at + 3] = kindOf(light.getType());
      FlixelColor color = light.getColor();
      frameData[at + 4] = Float.floatToRawIntBits(color.getRed());
      frameData[at + 5] = Float.floatToRawIntBits(color.getGreen());
      frameData[at + 6] = Float.floatToRawIntBits(color.getBlue());
      frameData[at + 7] = Float.floatToRawIntBits(light.getIntensity());
      FlixelVector3 position = light.getWorldPosition(lightVector);
      frameData[at + 8] = Float.floatToRawIntBits(position.x);
      frameData[at + 9] = Float.floatToRawIntBits(position.y);
      frameData[at + 10] = Float.floatToRawIntBits(position.z);
      frameData[at + 11] = Float.floatToRawIntBits(light.getRange());
      frameData[at + 12] = Float.floatToRawIntBits(light.getCosInner());
      frameData[at + 13] = Float.floatToRawIntBits(light.getCosOuter());
      frameData[at + 14] = 0;
      frameData[at + 15] = 0;
    }
    frameData[51] = count;
    FlixelColor fog = target.getFogColor();
    frameData[FOG_START] = Float.floatToRawIntBits(fog.getRed());
    frameData[FOG_START + 1] = Float.floatToRawIntBits(fog.getGreen());
    frameData[FOG_START + 2] = Float.floatToRawIntBits(fog.getBlue());
    frameData[FOG_START + 3] = Float.floatToRawIntBits(fog.getAlpha());
    frameData[FOG_START + 4] = target.getFogMode().ordinal();
    frameData[FOG_START + 5] = Float.floatToRawIntBits(target.getFogStart());
    frameData[FOG_START + 6] = Float.floatToRawIntBits(target.getFogEnd());
    frameData[FOG_START + 7] = Float.floatToRawIntBits(target.getFogDensity());
    frameData[RESOLUTION_START] = Float.floatToRawIntBits(target.getTargetWidth());
    frameData[RESOLUTION_START + 1] = Float.floatToRawIntBits(target.getTargetHeight());
    frameData[RESOLUTION_START + 2] = target.getRetroFlags();
    frameData[RESOLUTION_START + 3] = Float.floatToRawIntBits(FlixelStyle.levels(target.getColorDepth()));
    writeShadow(lights, shadowAt);
  }

  /**
   * Writes the shadow settings of the frame uniform: how to find a point in the shadow map that was just drawn, and
   * the shadow-casting light's biases, or a light index of -1 when the scene has no shadows.
   */
  private void writeShadow(FlixelArray<FlixelLight> lights, int shadowAt) {
    int at = SHADOW_START;
    if (shadowAt < 0) {
      for (int i = 0; i < 24; i++) {
        frameData[at + i] = 0;
      }
      frameData[at + 16] = -1;
      return;
    }
    FlixelLight light = lights.get(lightOrder[shadowAt]);
    float extent = (float) shadow.size / shadowTextureSize;
    shadow.writeSampleMatrix(extent, shadowSample);
    putMatrix(frameData, at, shadowSample);
    frameData[at + 16] = shadowAt;
    frameData[at + 17] = shadow.perspective ? 1 : 0;
    frameData[at + 18] = Float.floatToRawIntBits(1f / shadowTextureSize);
    frameData[at + 19] = Float.floatToRawIntBits(extent);
    frameData[at + 20] = Float.floatToRawIntBits(shadow.texelSize);
    frameData[at + 21] = Float.floatToRawIntBits(light.getShadowBias());
    frameData[at + 22] = Float.floatToRawIntBits(light.getShadowSlopeBias());
    frameData[at + 23] = 0;
  }

  /**
   * Picks the enabled lights a scene sends to its shaders, at most {@value FlixelWgsl3d#MAX_LIGHTS}, and keeps their
   * indices in {@link #lightOrder}: directional lights first, in the order they were added, then point and spot lights
   * by the distance from the camera to the edge of their reach (their distance minus their range, or their distance
   * without a range). Lights with the same score keep their order. Nothing is allocated.
   *
   * @param lights The scene's lights.
   * @param eyeX The camera's x position in the world.
   * @param eyeY The camera's y position in the world.
   * @param eyeZ The camera's z position in the world.
   * @return How many lights were picked.
   */
  int pickLights(FlixelArray<FlixelLight> lights, float eyeX, float eyeY, float eyeZ) {
    int[] order = lightOrder;
    float[] scores = lightScores;
    int count = 0;
    for (int i = 0, n = lights.getSize(); i < n; i++) {
      FlixelLight light = lights.get(i);
      if (light == null || !light.isEnabled()) {
        continue;
      }
      float score = -1f;
      if (light.getType() != FlixelLight.Type.DIRECTIONAL) {
        FlixelVector3 position = light.getWorldPosition(lightVector);
        float dx = position.x - eyeX;
        float dy = position.y - eyeY;
        float dz = position.z - eyeZ;
        score = Math.max(0f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - light.getRange());
      }
      // An insertion into the sorted list of the best lights so far; a full list drops its last one.
      int at = count;
      while (at > 0 && scores[at - 1] > score) {
        at--;
      }
      if (at >= order.length) {
        continue;
      }
      int last = Math.min(count, order.length - 1);
      for (int j = last; j > at; j--) {
        order[j] = order[j - 1];
        scores[j] = scores[j - 1];
      }
      order[at] = i;
      scores[at] = score;
      count = Math.min(count + 1, order.length);
    }
    return count;
  }

  /**
   * Returns the index of the light picked in place {@code i} by the last
   * {@link #pickLights(FlixelArray, float, float, float)}.
   */
  int getPickedLight(int i) {
    return lightOrder[i];
  }

  private static int kindOf(FlixelLight.Type type) {
    return switch (type) {
      case DIRECTIONAL -> LIGHT_DIRECTIONAL;
      case POINT -> LIGHT_POINT;
      case SPOT -> LIGHT_SPOT;
    };
  }

  private void writeObject(FlixelMatrix world, float[] extras, int at, float outlineMeters, float outlinePixels,
      boolean receives) {
    putMatrix(objectData, 0, world);
    // The normal matrix is the inverse transpose of the model matrix, so normals stay at right angles to surfaces
    // that were stretched. Each of its three columns takes four slots in a uniform.
    float[] m = FlixelMatrix3d.invert(world, inverse) ? inverse.val : world.val;
    boolean inverted = m == inverse.val;
    for (int column = 0; column < 3; column++) {
      for (int row = 0; row < 3; row++) {
        float value = inverted ? m[row * 4 + column] : m[column * 4 + row];
        objectData[16 + column * 4 + row] = Float.floatToRawIntBits(value);
      }
      objectData[16 + column * 4 + 3] = 0;
    }
    // The tint, then the two rows of the texture coordinate transform, each row padded to four slots.
    for (int i = 0; i < 4; i++) {
      objectData[28 + i] = Float.floatToRawIntBits(extras[at + i]);
    }
    for (int row = 0; row < 2; row++) {
      for (int i = 0; i < 3; i++) {
        objectData[32 + row * 4 + i] = Float.floatToRawIntBits(extras[at + 4 + row * 3 + i]);
      }
      objectData[32 + row * 4 + 3] = 0;
    }
    objectData[OUTLINE_START] = Float.floatToRawIntBits(outlineMeters);
    objectData[OUTLINE_START + 1] = Float.floatToRawIntBits(outlinePixels);
    objectData[OUTLINE_START + 2] = 0;
    objectData[OUTLINE_START + 3] = 0;
    objectData[RECEIVE_START] = receives ? 1 : 0;
    objectData[RECEIVE_START + 1] = 0;
    objectData[RECEIVE_START + 2] = 0;
    objectData[RECEIVE_START + 3] = 0;
  }

  // Replaces the normal matrix of the object uniform last written with the billboard axes of a sprite batch: its
  // right and up axes, then the picture's normal, each a column of three floats.
  private void putAxes(float[] axes) {
    for (int column = 0; column < 3; column++) {
      for (int row = 0; row < 3; row++) {
        objectData[16 + column * 4 + row] = Float.floatToRawIntBits(axes[column * 3 + row]);
      }
    }
  }

  private static void putMatrix(int[] out, int at, FlixelMatrix matrix) {
    float[] m = matrix.val;
    for (int i = 0; i < 16; i++) {
      out[at + i] = Float.floatToRawIntBits(m[i]);
    }
  }

  private static void setAttribute(GpuVertexAttribute attribute, GpuVertexFormat format, long offset, int location) {
    attribute.format = format;
    attribute.offset = offset;
    attribute.shaderLocation = location;
  }

  private static void setTextureEntry(GpuBindGroupLayoutEntry entry, int binding) {
    entry.reset();
    entry.binding = binding;
    entry.visibility = GpuShaderStage.FRAGMENT;
    entry.texture.sampleType = GpuTextureSampleType.FLOAT;
    entry.texture.viewDimension = GpuTextureViewDimension.D2;
  }

  // The joint matrices are a window of the ring with a dynamic offset, read only by the vertex stage.
  private static void setJointsEntry(GpuBindGroupLayoutEntry entry) {
    setUniformEntry(entry, FlixelWgsl3d.JOINTS_BINDING, FlixelWgsl3d.JOINTS_SIZE, true);
    entry.visibility = GpuShaderStage.VERTEX;
  }

  private static void setUniformEntry(GpuBindGroupLayoutEntry entry, int binding, int size, boolean dynamic) {
    entry.reset();
    entry.binding = binding;
    entry.visibility = GpuShaderStage.VERTEX | GpuShaderStage.FRAGMENT;
    entry.buffer.type = GpuBufferBindingType.UNIFORM;
    entry.buffer.hasDynamicOffset = dynamic;
    entry.buffer.minBindingSize = size;
  }

  /**
   * Returns the number of pipelines built so far.
   *
   * @return The size of the pipeline cache.
   */
  public int getPipelineCount() {
    return pipelines.getSize();
  }

  /**
   * Returns the 4 bytes at a byte offset of the frame uniform last written, as the bits of an int. Used by tests.
   */
  int getFrameWord(int offset) {
    return frameData[offset / 4];
  }

  /**
   * Returns the 4 bytes at a byte offset of the object uniform last written, as the bits of an int. Used by tests.
   */
  int getObjectWord(int offset) {
    return objectData[offset / 4];
  }

  /**
   * Returns whether the renderer is drawing a shadow map right now, rather than the scene itself.
   *
   * <p>When a light of the scene casts shadows, every child of the scene is asked to draw twice per frame: first into
   * the shadow map, then into the scene. A custom 3D object whose {@link IFlixelBasic3d#draw3d(FlixelRenderer3d)} has
   * side effects, or that should cast no shadow, can tell the two apart with this method.
   *
   * @return {@code true} during the shadow pass.
   */
  public boolean isShadowPass() {
    return shadowPass;
  }

  /**
   * Returns the scene being drawn right now.
   *
   * @return The scene whose children are drawing, or {@code null} outside of a scene.
   */
  public @Nullable FlixelScene3d getScene() {
    return scene;
  }

  /**
   * Returns how many meshes were asked to draw in the scene being drawn (or the last one).
   *
   * @return The number of {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix)} calls.
   */
  public int getDrawCount() {
    return drawCount;
  }

  /**
   * Returns how many meshes of the scene being drawn (or the last one) were skipped because they were out of view.
   *
   * @return The number of culled {@link #drawMesh(FlixelMesh, FlixelMaterial, FlixelMatrix)} calls.
   */
  public int getCulledCount() {
    return culledCount;
  }

  /**
   * Returns how many outlines the scene being drawn (or the last one) asked for, drawn or not.
   *
   * @return The number of meshes that were outlined.
   */
  int getOutlineCount() {
    return outlineCount;
  }

  /**
   * Returns how many meshes reached the GPU this frame, over every scene.
   *
   * @return The number of draw commands recorded since the frame began.
   */
  public int getFrameDraws() {
    return frameDraws;
  }

  int getGeneration() {
    return generation;
  }

  /** Returns a number that changes every frame, so draws can tell whether they already did something this frame. */
  int getFrameId() {
    return frameId;
  }

  /** Returns how many meshes were asked to draw in the shadow pass of the last scene that had one. */
  int getShadowDrawCount() {
    return shadowDrawCount;
  }

  /** Returns how many meshes the last shadow pass skipped because they were outside the light's map. */
  int getShadowCulledCount() {
    return shadowCulledCount;
  }

  /** Returns how many meshes reached the shadow maps this frame, over every scene. */
  int getShadowFrameDraws() {
    return shadowFrameDraws;
  }

  /** Returns the number of pixels on each side of the shadow map texture, or 0 before a device exists. */
  int getShadowTextureSize() {
    return shadowTextureSize;
  }

  @Nullable
  GpuTexture getShadowTexture() {
    return shadowTexture;
  }

  @NotNull
  FlixelShadow getShadow() {
    return shadow;
  }

  long getRingBytes() {
    return ringBytes;
  }

  @Nullable
  GpuBuffer getRing() {
    return ring;
  }
}
