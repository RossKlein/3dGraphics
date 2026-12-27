package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Rocks at the bends of rivers: large ones that the fast water has laid bare lie along the outer bank and at its foot, and
 * small ones are left on the bar at the inside, where it is slow.
 */
public final class RiverRule implements RockRule {

    /** How much of a bend it takes, of 1. */
    static final double BENDS = .25;
    /** Share of the spots along the outside that get a rock at a sharp bend, and on the bar at the inside. */
    private static final double LARGE = .30, MEDIUM = .34, SMALL = .20, BAR_MEDIUM = .035, BAR_SMALL = .34;
    /** Half the width in metres of a river with large rocks. */
    private static final double BROAD = 16;
    /** Metres over which there are many and few. */
    private static final double HEAPS = 26;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] WEIGHTS = {4, 1, 0, 1, 0, 0};

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        double sharp = Math.abs(spot.turn);
        if (sharp < BENDS || spot.shore < 0 || spot.size.metres > RockSize.LARGE.metres) return;
        double share, scale, sunk;
        if (spot.turn > 0) {
            if (spot.water < -2 - .12 * spot.broad || spot.water > 5) return;
            if (spot.size == RockSize.LARGE && spot.broad < BROAD) return;
            share = spot.size == RockSize.LARGE ? LARGE : spot.size == RockSize.MEDIUM ? MEDIUM : SMALL;
            scale = .45 + .55 * spot.random(151);
            sunk  = .32 + .15 * spot.random(152);
        } else {
            if (spot.size == RockSize.LARGE || spot.water < -.4 * spot.broad || spot.water > .85 * spot.broad * sharp) return;
            share = spot.size == RockSize.MEDIUM ? BAR_MEDIUM : BAR_SMALL;
            scale = .3 + .45 * spot.random(151);
            sunk  = .25 + .15 * spot.random(152);
        }
        share *= smoothstep(BENDS, .7, sharp) * (.25 + 1.2 * smoothstep(.35, .65, Hash.noise(spot.seed, 150, spot.x, spot.z, HEAPS)));
        if (spot.random(153) >= share) return;
        Laying.lay(spot, Laying.pick(spot, WEIGHTS, 154), Laying.fallen(spot, .3, 155), scale, sunk, out);
    }
}
