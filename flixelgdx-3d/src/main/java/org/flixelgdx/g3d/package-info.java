/**
 * The root package of FlixelGDX 3D, the extension that adds 3D scenes, models and cameras to FlixelGDX.
 *
 * <p>This package holds the 3D object hierarchy, which mirrors the framework's 2D one:
 *
 * <ul>
 *   <li>{@link org.flixelgdx.g3d.IFlixelBasic3d IFlixelBasic3d}: the contract every 3D object implements, including
 *       the 3D draw call.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelBasic3d FlixelBasic3d}: the default implementation, with lifecycle flags
 *       only.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelObject3d FlixelObject3d}: adds a position, a quaternion rotation, a scale,
 *       arcade motion, cached matrices and parent/child transforms.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelGroup3d FlixelGroup3d}: a group of 3D objects.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelModel FlixelModel}: a 3D object drawn from a mesh with a material.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelCamera3d FlixelCamera3d}: the eye a scene is seen through.</li>
 * </ul>
 *
 * <p>It also holds what draws them. The entry point is {@link org.flixelgdx.g3d.FlixelScene3d FlixelScene3d}, a
 * normal 2D object that is added to a state, renders its 3D children once per frame into its own color and depth
 * targets, and shows the result through the 2D batch, so it works with cameras, substates and 2D HUDs like any
 * other object. {@link org.flixelgdx.g3d.FlixelMesh FlixelMesh} is a shape,
 * {@link org.flixelgdx.g3d.FlixelMaterial FlixelMaterial} how its surface looks (with a
 * {@link org.flixelgdx.g3d.FlixelShader3d FlixelShader3d}), {@link org.flixelgdx.g3d.FlixelLight FlixelLight} a
 * light, and {@link org.flixelgdx.g3d.FlixelRenderer3d FlixelRenderer3d} the object 3D objects draw with.
 *
 * <p>3D space is y-up and right-handed, and 1 unit is 1 meter.
 */
package org.flixelgdx.g3d;
