/**
 * Arcade physics for FlixelGDX 3D: hitbox sides, overlap and collide, and raycasts.
 *
 * <p>This package mirrors the framework's {@code org.flixelgdx.physics} package for 3D:
 *
 * <ul>
 *   <li>{@link org.flixelgdx.g3d.physics.FlixelDirectionFlags3d FlixelDirectionFlags3d}: bit flags for the six
 *       sides of a hitbox.</li>
 *   <li>{@link org.flixelgdx.g3d.physics.FlixelPhysics3d FlixelPhysics3d}: overlap and collide checks between
 *       objects and groups, with a broad phase that creates no garbage, and raycasts.</li>
 *   <li>{@link org.flixelgdx.g3d.physics.FlixelRaycastHit FlixelRaycastHit}: the reusable result of a raycast.</li>
 * </ul>
 *
 * <p>Hitboxes are axis-aligned boxes in world space, set on every
 * {@link org.flixelgdx.g3d.FlixelObject3d FlixelObject3d}. They do not turn with the object, so collisions stay
 * cheap and predictable, like in 2D. There is no world gravity: an object falls when the game gives it an
 * acceleration, exactly like a 2D object.
 */
package org.flixelgdx.g3d.physics;
