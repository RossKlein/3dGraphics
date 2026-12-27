package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * How well things grow at a point: poorly in dry climates and in the wind and salt near the sea, well beside fresh water. The
 * grasses of green ground get shorter and thinner by it, and the ground under them turns to straw.
 */
public final class LushLayer implements SurfaceLayer {

    /** Dampness of the climate up to which growth is poorest, from which on it is best, and how good the poorest is. */
    private static final double DRY = .28, DAMP = .62, POOREST = .35;
    /** Metres from the sea up to which all of its wind is felt, and from which on none is; and what that takes away. */
    private static final double WINDY = 80, CALM = 400, WIND = .82;
    /** How much of the wind is felt where the ground beside is sand, however far the sea. */
    private static final double BESIDE_SAND = .85;
    /** Metres from streams and ponds up to which they do all they can, and to which they do anything; and how much that is, by a river's. */
    private static final double BANK = 3, STREAM = .7;
    /** How much of what is wanting to the best growth a river makes up for at its bank, and how much of the wind it does not let in. */
    private static final double WATERED = .9, SHELTER = .4;
    /** By how much it varies for no reason, and over how many metres. */
    private static final double STRAY = .13, STRAYS = 85;

    private final RockNoise noise;

    public LushLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        if (point.shore <= 0) return;
        double fresh = point.fresh;
        if (point.water.edge < point.region.streamReach()) {
            fresh = Math.max(fresh, STREAM * (1 - point.water.tidal) * (1 - smoothstep(BANK, point.region.streamReach(), point.water.edge)));
        }
        double windy = Math.max(1 - smoothstep(WINDY, CALM, point.shore), BESIDE_SAND * smoothstep(0, .5, point.region.sandy()));

        double lush = POOREST + (1 - POOREST) * smoothstep(DRY, DAMP, point.damp);
        lush += (1 - lush) * WATERED * fresh;
        lush *= 1 - WIND * windy * (1 - SHELTER * fresh);
        lush += STRAY * noise.smooth(RockNoise.LUSH, STRAYS, point.x, point.z, point.detail);
        point.lush = Math.max(0, Math.min(1, lush));
        point.soil = point.type.mean(point.damp, point.lush);
    }
}