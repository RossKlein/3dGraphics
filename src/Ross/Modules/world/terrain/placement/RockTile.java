package Ross.Modules.world.terrain.placement;

import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;

/**
 * The rocks whose middles lie in one square.
 *
 * @param kind   per rock, {@link Ross.Modules.rock.RockKind#id}
 * @param place  {@link #PLACE} numbers per rock: x and z of the mesh's origin from the corner of the square, with y
 *               above sea level between them, then the scale
 * @param look   {@link #LOOK} words per rock, see {@link RockPacking}
 * @param radius per rock, metres from its middle that hold all of it, scaled
 * @param minY   lowest point of any rock, metres above sea level
 * @param maxY   highest point of any rock
 * @param lies   {@link PlateLie#WORDS} for each plate; which of them is a plate's is the third word of its look
 */
public record RockTile(SquareKey key, short[] kind, float[] place, int[] look, float[] radius, float minY, float maxY,
                       int[] lies) implements Square {

    /** Words per rock in {@link #look}. */
    public static final int LOOK = 6;

    @Override public int words() { return LOOK; }
}
