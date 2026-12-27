package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

/**
 * Sea stacks: here and there off a headland with a sheer cliff, one or two stout rocks stand in the water, what is left of
 * where the cliff once reached. A few places of the world may have them; whether one does depends on the ground there.
 */
public final class StackRule implements RockRule {

    /** Metres a side of the squares of which each has one place for stacks, and the share that use it. */
    private static final double SITES = 80;
    private static final double USED = 0.75;
    /** Metres around that place within which its stacks stand. */
    private static final double AROUND = 30;
    /** Metres of water a stack stands in. */
    private static final double SHALLOWEST = 0.3, DEEPEST = 20;
    /**
     * Metres between a stack and the steep ground it once belonged to: the rocks of that cliff stand out some way, and a
     * stack has to be clear of them. Looked for in steps, a rise of {@link #RISE} over one being a cliff.
     */
    private static final double APART = 24, NEAR = 56, STEP = 6, RISE = 5;
    /** How far out the water is looked for, and how much of that ring has to be water for this to be off a headland. */
    private static final double RING = 48;
    private static final int RING_POINTS = 12, IN_WATER = 7;
    /** Share of the spots there that get a stack. */
    private static final double SHARE = 0.4;
    /** Metres a stack reaches above the sea. */
    private static final double LOWEST_TOP = 9, HIGHEST_TOP = 34;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {3, 0, 0, 1, 2, 0};
    /** The most that a stack is broader than it is thick. */
    private static final double FLATTEST = 2;
    /** Share of its height by which a stack is set into the sea bed. */
    private static final double FOOTED = 0.08;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.size != RockSize.HUGE || spot.height > -SHALLOWEST || spot.height < -DEEPEST) return;
        if (!nearSite(spot) || spot.random(91) >= SHARE) return;
        double cliff = cliffDistance(spot);
        if (cliff < APART || cliff > NEAR || !offHeadland(spot)) return;

        RockKind kind = Laying.pick(spot, WEIGHTS, 92);
        double[] sides = Laying.half(kind);
        if (Math.max(sides[0], sides[2]) > FLATTEST * Math.min(sides[0], sides[2])) return;
        double half = sides[1];
        double top = LOWEST_TOP + (HIGHEST_TOP - LOWEST_TOP) * spot.random(93);
        double scale = Math.max(0.45, Math.min(1.4, (top - spot.height) / (2 * half * (1 - FOOTED))));
        double[] turn = Laying.fallen(spot, 0.06, 95);
        Laying.set(spot, kind, turn, scale, spot.height + half * scale * (1 - 2 * FOOTED), Laying.soil(spot), out);
    }

    private static double cliffDistance(Spot spot) {
        double nearest = Double.POSITIVE_INFINITY;
        for (int direction = 0; direction < 8; direction++) {
            double angle = direction * Math.PI / 4, ux = Math.cos(angle), uz = Math.sin(angle);
            double last = spot.height;
            for (double d = STEP; d <= NEAR + STEP && d < nearest; d += STEP) {
                double here = spot.ground.height(spot.x + ux * d, spot.z + uz * d);
                if (here - last > RISE) nearest = d - STEP;
                last = here;
            }
        }
        return nearest;
    }

    private static boolean nearSite(Spot spot) {
        long i = (long) Math.floor(spot.x / SITES), j = (long) Math.floor(spot.z / SITES);
        for (long b = j - 1; b <= j + 1; b++) {
            for (long a = i - 1; a <= i + 1; a++) {
                long site = Hash.of(spot.seed, 90, a, b);
                if (Hash.unit(site) >= USED) continue;
                double x = (a + Hash.unit(Hash.mix(site + 1))) * SITES, z = (b + Hash.unit(Hash.mix(site + 2))) * SITES;
                if (Math.hypot(spot.x - x, spot.z - z) < AROUND) return true;
            }
        }
        return false;
    }

    /** Whether there is water nearly all round, as there is off a headland and not in a bay. */
    private static boolean offHeadland(Spot spot) {
        int water = 0;
        for (int i = 0; i < RING_POINTS; i++) {
            double angle = 2 * Math.PI * i / RING_POINTS;
            if (spot.ground.height(spot.x + RING * Math.cos(angle), spot.z + RING * Math.sin(angle)) < 0) water++;
        }
        return water >= IN_WATER;
    }
}
