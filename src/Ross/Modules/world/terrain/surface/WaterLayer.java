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
            // the sea goes on over its own floor, and a river over its bed
            point.height = point.shore < 0 || fromRiver < 0 ? Math.min(natural, bed) : bed;
        } else {
            double rise = RISE * (1 + 2.5 * fast - .65 * slow) * edge + STEEPER * (1 - .7 * slow) * edge * edge, bank = level + rise;
            double round = ROUNDED * Math.min(1, edge / 2), near = Math.max(0, round - Math.abs(natural - bank));
            double lower = Math.min(natural, bank) - (round > 0 ? near * near / (4 * round) : 0);
            // where the ground beside it is lower than the water, a rim holds it in
            point.height = point.shore < 0 || fromRiver < 6 ? lower : Math.max(lower, level + Math.min(rise, .12) - 2 * smoothstep(3, 9, edge) * Math.max(0, level - natural + .12));
        }
        // ... and beyond the rim no water shows over what lies lower
        if (edge > 1.5) water.level = Math.min(level, point.height - .3 * (edge - 1.5));
        double bare = smoothstep(0, 3, edge);
        point.rock         *= bare;
        point.mountainRock *= bare;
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
    }
}