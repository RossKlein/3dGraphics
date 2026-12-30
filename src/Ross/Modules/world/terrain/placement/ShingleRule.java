package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Rocks on beaches of gravel and in the shallows before them: heaps of boulders with smaller ones around, and single ones
 * strewn between and a little way out onto the sand.
 */
public final class ShingleRule implements RockRule {

    /** Metres above and below sea level within which they lie, and from the water. */
    private static final double HIGHEST = 6, DEEPEST = -4.5, FROM_WATER = 75, FADES = 25;
    /** How much of what is around has to be such a beach for any to lie there, and for as many as there can be. */
    private static final double SOME = .22, ALL = .6;
    /** Metres over which heaps come and go. */
    private static final double HEAPS = 38;
    /** Share of the spots in the middle of a heap that get a rock, by size, and between heaps. */
    private static final double LARGE = .10, MEDIUM = .17, SMALL = .20;
    private static final double LARGE_BETWEEN = .004, MEDIUM_BETWEEN = .018, SMALL_BETWEEN = .04;
    /** Degrees of slope that they do not rest on. */
    private static final double SLIDES = 28;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {4, 1, 0, 1.5, .5, 0};
    private static final double SMALLEST = .28, LARGEST = .95;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.shingle < SOME || spot.height > HIGHEST || spot.height < DEEPEST || spot.slope > SLIDES) return;
        if (spot.water < 0) return;     // a river keeps its mouth clear
        double heap, between;
        switch (spot.size) {
            case LARGE  -> { heap = LARGE;  between = LARGE_BETWEEN; }
            case MEDIUM -> { heap = MEDIUM; between = MEDIUM_BETWEEN; }
            case SMALL  -> { heap = SMALL;  between = SMALL_BETWEEN; }
            default     -> { return; }
        }
        // one noise for all sizes, so that the small ones lie around the large, and further out than those
        double from = spot.size == RockSize.LARGE ? .62 : spot.size == RockSize.MEDIUM ? .57 : .52;
        double gathered = smoothstep(from, from + .16, Hash.noise(spot.seed, 160, spot.x, spot.z, HEAPS));
        double share = (between + (heap - between) * gathered) * smoothstep(SOME, ALL, spot.shingle)
                * (1 - smoothstep(FROM_WATER - FADES, FROM_WATER, Math.abs(spot.shore)));
        if (spot.random(160) >= share) return;

        // most are among the smaller of their size
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(161) * spot.random(162);
        Laying.lay(spot, Laying.pick(spot, WEIGHTS, 163), Laying.fallen(spot, .35, 164), scale, .24 + .2 * spot.random(167), out);
    }
}
