package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;

/**
 * One copy of a rock in the world.
 *
 * @param x      world position of the mesh's origin in metres, as are {@code y} and {@code z}
 * @param turn   from the mesh to the world, a unit quaternion x, y, z, w
 * @param soil   as {@link RockPacking#soil} packs it
 */
public record PlacedRock(RockKind kind, double x, double y, double z, double[] turn, double scale, int soil) { }
