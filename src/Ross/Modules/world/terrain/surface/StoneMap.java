package Ross.Modules.world.terrain.surface;

import Ross.Modules.stone.WorldStones;
import Ross.Modules.world.terrain.noise.HashNoise;

/**
 * Which of a world's stones the rock is of at a place. Asked for the ground and for the rocks on it alike, so that a
 * cliff, what has fallen from it and the bare ground between are one stone.
 */
public final class StoneMap {

    /** How much of a mountain the ground must be, and how near the sea in metres, to have the stone of it. */
    private static final double MOUNTAIN = 0.1, COAST = 150;
    /** Dampness from which the stone is a slate: the middle of where its colour changes. */
    private static final double SLATE = 0.475;
    /** Metres over which the two stones of mountains, and those of coasts, take turns. */
    private static final double MASSIF = 1800, STRETCH = 900;

    private final long seed;

    public StoneMap(long seed) {
        this.seed = seed * 0xD6E8FEB86659FD93L + 77;
    }

    /** The slot in {@link WorldStones} of the stone at a point that all layers have worked on. */
    int at(SurfacePoint point) {
        boolean mountain = point.mountain > MOUNTAIN;
        if (point.damp > SLATE) return mountain ? WorldStones.DAMP_MOUNTAIN : WorldStones.DAMP;
        if (mountain) return WorldStones.MOUNTAIN + other(1, point, MASSIF);
        if (Math.abs(point.shore) < COAST) return WorldStones.COAST + other(2, point, STRETCH);
        return WorldStones.HILL;
    }

    private int other(int layer, SurfacePoint point, double size) {
        return HashNoise.at(seed + layer, point.x / size, point.z / size) > 0 ? 1 : 0;
    }
}
