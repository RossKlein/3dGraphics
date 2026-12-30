package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Waters;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Cuts the beds of streams and ponds into the ground, with banks, and says how high the water stands in them. */
public final class WaterLayer implements SurfaceLayer {

    /** What a bank rises by to a metre from the water, and by how much more that is with the distance. */
    private static final double RISE = .35, STEEPER = .06;
    /** Metres over which the upper edge of a bank is rounded. */
    private static final double ROUNDED = 1.2;
    /** Half the width of the narrowest stream that shows, by the metres between points: the coarsest ground is a mile away. */
    private static final double SHOWN = .25;

    /** How sheer the shaft of a spring is: the share of the way from its edge to its middle at which it is as deep as it gets. */
    private static final double SHAFT_WALL = .22;
    /** Metres that the ground around a spring stands above the water at least, and the most that is left of it if it is higher. */
    private static final double RIM_LEAST = 1.7, RIM_MOST = 4.5;
    /** Metres from the water over which it rises to that, and between which it goes over into what lies around. */
    private static final double RIM_WALL = 1.4, RIM_BROAD = 3.5, RIM_ENDS = 15;
    /** How much of the water has to be such a pool for that, so that the stream has a way out. */
    private static final double RIM_FROM = .62, RIM_WHOLE = .80;
    /** Metres above the sea of the ground that water lies in: from the first on it runs out over the sea floor, by the second none is left of it. */
    private static final double LANDS_END = -.2, RUN_OUT = -2.4;

    private final RockNoise noise;

    public WaterLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        Waters.At water = point.water;
        point.region.water(point.x, point.z, water);
        double fromRiver = point.river.edge;
        if (water.edge == Double.POSITIVE_INFINITY) {
            keepRiver(point);
            return;
        }
        double spacing = point.detail.spacing, half = water.half;
        if (half < SHOWN * spacing) {
            keepRiver(point);
            return;
        }

        // edges that wind, and no narrower than the points can show
        double edge = water.edge - Math.max(0, .8 * spacing - half)
                + Math.min(1.1, .22 * half) * noise.smooth(RockNoise.WATER_EDGE, 8, point.x, point.z, point.detail)
                + water.still * .16 * half * noise.smooth(RockNoise.WATER_BENDS, 27, point.x, point.z, point.detail);
        water.edge = edge;
        // far off few points lie in a stream, and those not in its middle: they are as deep as that, or it would hardly show
        double coarse = smoothstep(1.5, 5, spacing);

        double level = water.level, natural = point.height;
        // the outside of a bend is steep and deep, the inside shallow
        double fast = Math.max(0, water.turn), slow = Math.max(0, -water.turn);
        if (edge < 0) {
            double in  = Math.max(coarse, Math.min(1, -edge / (half * (1 - .5 * fast) * (1 + .9 * slow))));
            double bed = level - Math.max(water.deep * (1 + .4 * fast - .5 * slow), 1.5 * coarse) * in * (2 - in);
            bed = Math.min(bed, level - shaft(water));
            // the sea goes on over its own floor, and a river over its bed
            point.height = point.shore < 0 || fromRiver < 0 ? Math.min(natural, bed) : bed;
        } else {
            double rise = RISE * (1 + 2.5 * fast - .65 * slow) * edge + STEEPER * (1 - .7 * slow) * edge * edge, bank = level + rise;
            double round = ROUNDED * Math.min(1, edge / 2), near = Math.max(0, round - Math.abs(natural - bank));
            double lower = Math.min(natural, bank) - (round > 0 ? near * near / (4 * round) : 0);
            // where the ground beside it is lower than the water, a rim holds it in
            point.height = point.shore < 0 || fromRiver < 6 ? lower : Math.max(lower, level + Math.min(rise, .12) - 2 * smoothstep(3, 9, edge) * Math.max(0, level - natural + .12));
            point.height = rim(water, natural, edge, point.height);
        }
        // ... and beyond the rim no water shows over what lies lower
        if (edge > 1.5) water.level = Math.min(level, point.height - .3 * (edge - 1.5));
        runOut(water, natural, 0);
        double bare = smoothstep(0, 3, edge);
        point.rock         *= bare;
        point.mountainRock = Math.max(point.mountainRock * bare, walled(water, edge));
        // nor is there gravel, which would be all that is seen of it
        if (edge < .5 + .6 * slow * half && coarse < .5 && point.type != GroundType.SAND && point.type != GroundType.DUNES && point.shore > 0) {
            point.type = water.still > .5 || slow > .25 && edge < .2 ? GroundType.MUD : GroundType.ROCKY_BEACH;
            point.soil = point.type.mean(point.damp, 1);
        }
        if (fromRiver <= edge) keepRiver(point);
    }

    /** Of the two, the water to be drawn is the river. */
    private static void keepRiver(SurfacePoint point) {
        Waters.At river = point.river, water = point.water;
        water.edge  = river.edge;
        water.level = river.level;
        water.flowX = river.flowX;
        water.flowZ = river.flowZ;
        water.half  = river.half;
        water.turn  = river.turn;
        water.spring  = river.spring;
        water.welling = river.welling;
        water.pit     = river.pit;
        water.held    = river.held;
    }

    /** Metres of water that the shaft of a spring makes here. */
    static double shaft(Waters.At water) { return water.spring <= 0 ? 0 : water.pit * smoothstep(0, SHAFT_WALL, water.spring); }

    /** The height of the ground beside a spring, which rises around it as a wall. Elsewhere it stays {@code height}. */
    static double rim(Waters.At water, double natural, double edge, double height) {
        double share = smoothstep(RIM_FROM, RIM_WHOLE, water.welling) * (1 - smoothstep(RIM_BROAD, RIM_ENDS, edge));
        if (share == 0) return height;
        double top = Math.max(Math.min(natural - water.level, RIM_MOST), RIM_LEAST);
        return height + share * Math.max(0, water.level + top * smoothstep(0, RIM_WALL, edge) - height);
    }

    /** 0 to 1: how much of the ground by a spring is the bare rock of its walls. */
    static double walled(Waters.At water, double edge) {
        return smoothstep(.45, .6, water.welling) * (1 - smoothstep(RIM_WALL, RIM_WALL + 1.2, edge));
    }

    /**
     * Where a river runs out into the sea its water lies ever thinner on the sea floor. Without it nothing would be left in its mouth whenever the sea
     * draws back between two waves.
     *
     * @param natural the height of the ground without its bed
     * @param least   how much it is held in any case, 0 to 1
     */
    static void runOut(Waters.At water, double natural, double least) {
        water.held = Math.max(least, smoothstep(RUN_OUT, LANDS_END, natural));
        if (water.held < 1 && natural < water.level) water.level = natural + water.held * (water.level - natural);
    }
}