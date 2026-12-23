package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Rocks in the shallows and on beaches: boulders alone or in small groups with long empty stretches between them, many
 * near cliffs, which they have fallen from, and few elsewhere.
 */
public final class ShoreRule implements RockRule {

    /** Metres above and below sea level, and from the coastline, within which boulders lie. */
    private static final double HIGHEST = 3, DEEPEST = -4, FROM_COAST = 90;
    /** Metres over which groups come and go, and how much of the noise is empty. */
    private static final double GROUP = 45, EMPTY = 0.62;
    /** Share of the spots in the middle of a group that get a rock: large, medium, small. */
    private static final double LARGE = 0.1, MEDIUM = 0.14, SMALL = 0.07;
    /** The share of all that away from cliffs. */
    private static final double ELSEWHERE = 0.08;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {2.5, 1.5, 0.3, 2.5, 0.7, 0};
    private static final double SMALLEST = 0.5, LARGEST = 1.2;
    private static final double HIDDEN_LEAST = 0.22, HIDDEN_MOST = 0.45;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.height > HIGHEST || Math.abs(spot.shore) > FROM_COAST) return;
        double most = spot.size == RockSize.LARGE ? LARGE : spot.size == RockSize.MEDIUM ? MEDIUM
                : spot.size == RockSize.SMALL ? SMALL : 0;
        if (most == 0 || spot.height < DEEPEST) return;
        // one noise for all sizes, so that the small ones lie around the large
        double group = smoothstep(EMPTY, EMPTY + 0.18, Hash.noise(spot.seed, 41, spot.x, spot.z, GROUP));
        if (spot.random(41) >= most * group) return;
        boolean cliff = spot.coastCliff > 0.05 || spot.footDistance() < Spot.FOOT_REACH;
        if (!cliff && spot.random(42) >= ELSEWHERE) return;

        RockKind kind = Laying.pick(spot, WEIGHTS, 43);
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(44);
        double hidden = HIDDEN_LEAST + (HIDDEN_MOST - HIDDEN_LEAST) * spot.random(45);
        Laying.lay(spot, kind, Laying.fallen(spot, 0.4, 46), scale, hidden, out);
    }
}
