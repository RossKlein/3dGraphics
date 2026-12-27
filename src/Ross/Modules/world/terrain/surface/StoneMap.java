package Ross.Modules.world.terrain.surface;

import Ross.Modules.stone.WorldStones;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.Curves;

/**
 * Which of a world's stones the rock is of at a place. Asked for the ground and for the rocks on it alike, so that a
 * cliff, what has fallen from it and the bare ground between are one stone.
 */
public final class StoneMap {

    /** How much of a mountain the ground must be, and how near the sea in metres, to have the stone of it. */
    private static final double MOUNTAIN = 0.1, COAST = 150;
    /** Dampness from which a place counts as humid. */
    private static final double HUMID = 0.475;
    /**
     * Metres over which red and white stone take turns. It is one pattern for all kinds of places, so that a red
     * mountain stands among red hills.
     */
    private static final double TURNS = 1000;
    /** Up to how far from 0 that pattern is a mixture of both colours: some tens of metres on the ground. */
    private static final double MIXED = 0.07;
    /** Metres over which the border between them wanders, and how far, in the same measure. */
    private static final double WANDERS = 45, WANDER = 0.06;

    /** The slot is in the lowest bits of a stone, and how white it is above them, 0 to {@link #WHITEST}. */
    private static final int SLOT_BITS = 3;
    public static final int WHITEST = 31;

    private final long seed;

    public StoneMap(long seed) {
        this.seed = seed * 0xD6E8FEB86659FD93L + 77;
    }

    /** The stone at a point that all layers have worked on: which one, and how white, see {@link #slot} and {@link #white}. */
    int at(SurfacePoint point) {
        double turn = HashNoise.at(seed + 1, point.x / TURNS, point.z / TURNS);
        if (Math.abs(turn) < MIXED + WANDER * 2) {
            turn += WANDER * HashNoise.at(seed + 2, point.x / WANDERS, point.z / WANDERS);
        }
        double white = Curves.smoothstep(-MIXED, MIXED, turn);
        int slot = place(point) + (turn > 0 ? WorldStones.WHITE : WorldStones.RED);
        return (int) Math.round(white * WHITEST) << SLOT_BITS | slot;
    }

    /** The slot in {@link WorldStones} of a stone. */
    public static int slot(int stone) { return stone & (1 << SLOT_BITS) - 1; }

    /** How white it is: 0 for red, {@link #WHITEST} for white. */
    public static int white(int stone) { return stone >> SLOT_BITS; }

    private static int place(SurfacePoint point) {
        if (point.mountain > MOUNTAIN) return WorldStones.MOUNTAIN;
        if (point.damp > HUMID) return WorldStones.DAMP;
        return Math.abs(point.shore) < COAST ? WorldStones.COAST : WorldStones.HILL;
    }
}