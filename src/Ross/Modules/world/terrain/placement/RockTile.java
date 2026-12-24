package Ross.Modules.world.terrain.placement;

/**
 * The rocks whose middles lie in one square. Never changed once made, so any thread may read it.
 *
 * <p>Laid out for copying to the GPU: tens of thousands of rocks are looked at every frame.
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
public record RockTile(RockKey key, short[] kind, float[] place, int[] look, float[] radius, float minY, float maxY,
                       int[] lies) {

    public static final int PLACE = 4;
    public static final int LOOK  = 6;

    public int count() { return kind.length; }
}
