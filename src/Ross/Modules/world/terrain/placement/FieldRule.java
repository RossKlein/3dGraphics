package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Stones out on hills and meadows: here and there a small group, or a boulder mostly sunk into the ground, with long
 * empty stretches between.
 */
public final class FieldRule implements RockRule {

    /** Share of the spots in such a place that get a stone: large, medium, small. */
    private static final double LARGE = 0.012, MEDIUM = 0.03, SMALL = 0.025;
    /** Metres over which such places come and go. */
    private static final double PLACE = 130;
    /** Degrees of slope that stones no longer rest on, and the least height above the sea. */
    private static final double SLIDES = 35, LOWEST = 3;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {3, 1, 0.2, 1, 0.3, 0};
    private static final double SMALLEST = 0.4, LARGEST = 1.1;

    @Override
    public double quiet(RockSize size) {
        return switch (size) {
            case LARGE  -> LARGE;
            case MEDIUM -> MEDIUM;
            case SMALL  -> SMALL;
            default     -> 0;
        };
    }

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        double share = quiet(spot.size);
        if (spot.random(0) >= share || spot.mountain > SteepRule.MOUNTAIN) return;
        if (spot.slope > SLIDES || spot.height < LOWEST || spot.sandy) return;
        double place = smoothstep(0.7, 0.76, Hash.noise(spot.seed, 63, spot.x, spot.z, PLACE));
        if (spot.random(0) >= share * place) return;

        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(51) * spot.random(52);
        Laying.lay(spot, Laying.pick(spot, WEIGHTS, 53), Laying.fallen(spot, 0.3, 54), scale,
                (spot.size == RockSize.LARGE ? 0.55 : 0.3) + 0.15 * spot.random(57), out);
    }
}
