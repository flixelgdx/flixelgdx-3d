/**
 * The root package of FlixelGDX 3D, the extension that adds 3D scenes, models and cameras to FlixelGDX.
 *
 * <p>This package holds the 3D object hierarchy, which mirrors the framework's 2D one:
 *
 * <ul>
 *   <li>{@link org.flixelgdx.g3d.IFlixelBasic3d IFlixelBasic3d}: the contract every 3D object implements.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelBasic3d FlixelBasic3d}: the default implementation, with lifecycle flags
 *       only.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelObject3d FlixelObject3d}: adds a position, a quaternion rotation, a scale,
 *       arcade motion, cached matrices and parent/child transforms.</li>
 *   <li>{@link org.flixelgdx.g3d.FlixelGroup3d FlixelGroup3d}: a group of 3D objects.</li>
 * </ul>
 *
 * <p>3D space is y-up and right-handed, and 1 unit is 1 meter. Nothing is drawn yet: the planned entry point is a 3D
 * scene, a normal 2D object that is added to a state, draws its 3D children into its own color and depth targets,
 * and shows the result through the 2D batch, so it works with cameras, shaders, substates and 2D HUDs like any
 * other object.
 */
package org.flixelgdx.g3d;
