package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Rocks in the shallows and on beaches: boulders alone or in small groups with long empty stretches between them, many
 * near cliffs, which they have fallen from, and few elsewhere. A low bank along the water, too low for a wall, has a
 * broken course of rock in it.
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

    /* Low banks. */
    /** Degrees of slope from which ground by the water is a bank, and metres above and below the sea it lies within. */
    private static final double BANK = 22, BANK_TOP = 6, BANK_FOOT = -1.5;
    /** Metres from the coastline within which banks count. */
    private static final double BY_WATER = 40;
    /** Metres to either side of a spot up and down the bank, and the rises over that which make it a low one. */
    private static final double ACROSS = 7, LOWEST_BANK = 1.5, HIGHEST_BANK = 9;
    /** Share of the spots on a bank that get a rock, large and medium, and the metres of its stretches and gaps. */
    private static final double LARGE_BANK = 0.55, MEDIUM_BANK = 0.4, STRETCH = 35;
    private static final double[] IN_BANK = {0, 3, 0, 2, 0, 2};

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        bank(spot, out);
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

    /** A course of bedded rock along a low bank, half inside it. */
    private static void bank(Spot spot, List<PlacedRock> out) {
        double share = spot.size == RockSize.LARGE ? LARGE_BANK : spot.size == RockSize.MEDIUM ? MEDIUM_BANK : 0;
        if (share == 0 || spot.slope < BANK || spot.height > BANK_TOP || spot.height < BANK_FOOT
                || Math.abs(spot.shore) > BY_WATER || spot.mountain > SteepRule.MOUNTAIN) {
            return;
        }
        double level = Math.sqrt(spot.nx * spot.nx + spot.nz * spot.nz);
        double upX = -spot.nx / level * ACROSS, upZ = -spot.nz / level * ACROSS;
        double rise = spot.ground.height(spot.x + upX, spot.z + upZ) - spot.ground.height(spot.x - upX, spot.z - upZ);
        if (rise < LOWEST_BANK || rise > HIGHEST_BANK) return;
        double stretch = smoothstep(0.3, 0.55, Hash.noise(spot.seed, 42, spot.x, spot.z, STRETCH));
        if (spot.random(47) >= share * stretch) return;

        // no taller than the bank is high, or it would be a wall of its own
        double scale = Math.min(1.1, 0.5 + rise / spot.size.metres) * (0.8 + 0.4 * spot.random(48));
        Laying.lay(spot, Laying.pick(spot, IN_BANK, 49), Laying.bedded(spot, 0.2, 0.3, 0, 50), scale,
                0.45 + 0.15 * spot.random(52), out);
    }
}
