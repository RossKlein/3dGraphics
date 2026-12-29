package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/**
 * Raises dunes on sand and on the coast grass behind it, from some way off the water. Broad noise says which stretches of
 * the coast have them and which lie flat.
 *
 * <p>Two shapes are mixed: ridges that run along the shore, broken by gaps, and hills with crests that run anywhere. Which
 * way the wind blows has no part in it yet. They only ever add to the ground, so that no hollow comes to lie under water.
 */
public final class DuneLayer implements SurfaceLayer {

    /** Metres from the sea over which dunes begin. */
    private static final double FROM = 22, FULL = 62;
    /** Metres that the highest stand over the ground between them. */
    private static final double HIGH = 11;
    /** Metres along the coast over which it changes between flat and dunes, and the noise from which on there are some, and all. */
    private static final double STRETCH = 380, SOME = -.30, ALL = .30;
    /** Metres from one ridge along the shore to the next, and across the hills and the small unevenness on them. */
    private static final double RIDGES = 74, HILLS = 105, HUMMOCKS = 24;
    /** Metres high the small unevenness is, and how much of it is left where it is flat. */
    private static final double HUMMOCK = .8, FLAT = .25;
    /** The share of sandy cells around from which on dunes rise, and are whole: they end before other ground begins. */
    private static final double EDGE = .45, INSIDE = .95;
    /** How strong a coastal cliff may be until there are none before it. */
    private static final double CLIFF = .3;
    /** Metres of a tableland at the coast from which on there are none, on it or before it. */
    private static final double TABLELAND = 12;

    private final RockNoise noise;

    public DuneLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        if (point.shore <= FROM) return;
        double here = smoothstep(EDGE, INSIDE, point.region.sandy());
        if (here == 0) return;
        here *= smoothstep(FROM, FULL, point.shore) * (1 - smoothstep(0, CLIFF, point.region.coastCliff())) * (1 - point.mountain)
                * (1 - smoothstep(0, TABLELAND, point.table));
        if (here == 0) return;

        double x = point.x, z = point.z;
        double duny = smoothstep(SOME, ALL, noise.smooth(DUNES, STRETCH, x, z, point.detail));
        double rise = HUMMOCK * (1 + noise.smooth(DUNE_HUMMOCKS, HUMMOCKS, x, z, point.detail)) * (FLAT + (1 - FLAT) * duny);
        if (duny > 0) {
            double bend  = noise.smooth(DUNE_BENDS, 130, x, z, point.detail);
            // the ridges wind, and the crests are narrower than the hollows
            double wave  = .5 - .5 * Math.cos(2 * Math.PI * (point.shore / RIDGES + .5 * bend));
            double ridge = point.detail.fade(wave * Math.sqrt(wave), .42, RIDGES);
            double gaps  = smoothstep(-.55, .25, noise.smooth(DUNE_GAPS, 90, x, z, point.detail));
            double hills = smoothstep(.1, 1, noise.crease(DUNE_HILLS, HILLS, 1, x, z, 12, point.detail));
            rise += HIGH * duny * (.55 * ridge * (.25 + .75 * gaps) + .45 * hills);
        }
        point.height += here * rise;
    }
}