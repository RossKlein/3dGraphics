package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Fallen rock: heaped at the foot of steep ground and thinning out away from it, and trailing over the broken ground
 * where a coastal wall runs out. It lies any way up.
 */
public final class RubbleRule implements RockRule {

    /** Metres from the steep ground over which the rubble thins out to nothing. */
    private static final double SPREAD = 25;
    /** Degrees of slope that fallen rock no longer rests on. */
    private static final double SLIDES = 40;
    /** Share of the spots that get a rock right at the foot: medium and small. */
    private static final double MEDIUM = 0.18, SMALL = 0.13;
    /** Metres of the patches the rubble is heaped in. */
    private static final double HEAP = 18;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {1.2, 1.5, 0.5, 3, 0.3, 0};
    private static final double SMALLEST = 0.45, LARGEST = 1.25;
    private static final double HIDDEN_LEAST = 0.2, HIDDEN_MOST = 0.4;

    /** How much of a coastal cliff the ground must be for a trail, and its least slope in degrees. */
    private static final double TRAIL_ROCK = 0.15, TRAIL_SLOPE = 20;
    /** Share of the spots in a patch of a trail that get a stone, medium and small, and the patches' size. */
    private static final double MEDIUM_TRAIL = 0.12, SMALL_TRAIL = 0.06, TRAIL_PATCH = 22;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.mountain > SteepRule.MOUNTAIN) return;
        trail(spot, out);
        double most = spot.size == RockSize.MEDIUM ? MEDIUM : spot.size == RockSize.SMALL ? SMALL : 0;
        if (most == 0 || spot.slope > SLIDES || spot.height < -4 || spot.prominence > 0.5) return;
        if (spot.random(21) >= most) return;
        double distance = spot.footDistance();
        if (distance >= SPREAD) return;
        double near = 1 - distance / SPREAD;
        double heap = smoothstep(0.25, 0.7, Hash.noise(spot.seed, 31, spot.x, spot.z, HEAP));
        if (spot.random(22) >= near * near * (0.3 + 0.7 * heap)) return;

        RockKind kind = Laying.pick(spot, WEIGHTS, 23);
        // the largest roll the least far
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(24) * spot.random(25);
        double hidden = HIDDEN_LEAST + (HIDDEN_MOST - HIDDEN_LEAST) * spot.random(26);
        double tip = kind.form() == RockKind.Form.TALL ? 1.5 : 0.7;
        Laying.lay(spot, kind, Laying.fallen(spot, tip, 27), scale, hidden, out);
    }

    /** Stones strewn over bare rock that is too gentle for walls, so that a wall does not end in a smooth ramp. */
    private void trail(Spot spot, List<PlacedRock> out) {
        double most = spot.size == RockSize.MEDIUM ? MEDIUM_TRAIL : spot.size == RockSize.SMALL ? SMALL_TRAIL : 0;
        if (most == 0 || spot.coastCliff < TRAIL_ROCK || spot.slope < TRAIL_SLOPE || spot.slope > SLIDES
                || spot.height < 0) {
            return;
        }
        double patch = smoothstep(0.4, 0.7, Hash.noise(spot.seed, 32, spot.x, spot.z, TRAIL_PATCH));
        if (spot.random(28) >= most * patch) return;

        RockKind kind = Laying.pick(spot, WEIGHTS, 29);
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(30) * spot.random(32);
        Laying.lay(spot, kind, Laying.fallen(spot, 0.4, 33), scale, 0.35 + 0.2 * spot.random(36), out);
    }
}
