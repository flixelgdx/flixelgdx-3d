/**
 * 3D math types and helpers for FlixelGDX 3D.
 *
 * <p>This package mirrors the framework's {@code org.flixelgdx.math} package for 3D:
 *
 * <ul>
 *   <li>{@link org.flixelgdx.g3d.math.FlixelVector3 FlixelVector3}: a mutable 3D vector for positions,
 *       directions and scales.</li>
 *   <li>{@link org.flixelgdx.g3d.math.FlixelQuaternion FlixelQuaternion}: a mutable rotation that can be
 *       combined and blended without gimbal lock.</li>
 *   <li>{@link org.flixelgdx.g3d.math.FlixelMatrix3d FlixelMatrix3d}: static helpers that build model, view and
 *       projection matrices inside the framework's {@link org.flixelgdx.math.FlixelMatrix FlixelMatrix}, so there
 *       is only one 4x4 matrix type.</li>
 *   <li>{@link org.flixelgdx.g3d.math.FlixelBox3 FlixelBox3}: an axis-aligned box, the cheap stand-in for a shape
 *       when asking whether it can be seen.</li>
 *   <li>{@link org.flixelgdx.g3d.math.FlixelFrustum FlixelFrustum}: the six planes around what a camera sees, used
 *       to skip objects that are out of view.</li>
 *   <li>{@link org.flixelgdx.g3d.math.FlixelRay FlixelRay}: a starting point and a direction, with ray against box,
 *       sphere and triangle tests for picking and line of sight.</li>
 * </ul>
 *
 * <p>3D space is y-up and right-handed, and 1 unit is 1 meter, which matches glTF. Methods that take angles in
 * degrees use the plain name, and methods that take radians add a {@code Rad} suffix. Nothing in this package
 * allocates while you use it: every operation changes an object in place or writes into an {@code out} parameter.
 */
package org.flixelgdx.g3d.math;
