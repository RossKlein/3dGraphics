package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Waters;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Cuts rivers with their valleys, and lakes, into the ground, and lays down the sand of deltas. */
public final class RiverLayer implements SurfaceLayer {

    /** The strip beside the water that is nearly level: how much it rises to a metre, and how broad it is by half the river's width. */
    private static final double PLAIN_RISE = .07, PLAIN = .6;
    /** What the valley's side rises by to a metre beyond that, and by how much more that is with the distance. */
    private static final double SIDE_RISE = .16, SIDE_STEEPER = .0034;
    /** The same of the flats of an estuary, and how broad they are. */
    private static final double FLAT_RISE = .018, FLATS = 45;
    /** Metres that they stand above the water at its edge: the sea breaks in white wherever it is shallower than about one. */
    private static final double FLAT_STEP = .35;
    /** Metres over which the upper edge of a valley is rounded. */
    private static final double ROUNDED = 6;
    /** Metres from the water from which on it cuts less, down to nothing at the end of its reach. */
    private static final double FADING = 95;
    /** Metres from the water up to which dry scrub turns to grass, and it and grass to light forest; and by how much that strays. */
    private static final double GREENER = 135, SCRUB_WOODED = 55, GRASS_WOODED = 78, STRAY = 14;

    /** Metres from the water up to which it makes things grow as well as it can, and to which it does at all. */
    private static final double WATERED = 14, WATERS = 140;

    /** The banks of a delta's channels, and metres from the water to which they are mud. */
    private static final double ARM_RISE = .16, ARM_STEEPER = .03, MUDDY = 1.6;

    /** What the outside of a sharp bend is deeper by and the inside shallower, and how much nearer to the bank it is deep, and further. */
    private static final double SCOURED = .45, SILTED = .5, STEEPER_BED = .6, GENTLER_BED = .9;
    /** Metres that its outer bank rises steeply, more by half the width; and the bar at the inside, by half the width, and its rise. */
    private static final double CUT_HIGH = 1.2, CUT_HIGHER = .055, CUT_MOST = 4.5, BAR = .95, BAR_RISE = .04;
    /** Where the land lies high above the river its outer bank is a wall: by this share of that and at most so many metres. */
    private static final double WALL = .75, WALL_MOST = 18;
    /** Metres that a steep bank is broad at least, and more by its height. */
    private static final double CUT = 2, CUT_BROADER = .5;
    /** How much of a bend it takes for its inside to be laid over with gravel and mud. */
    private static final double LAID = .22;
    /** The shelf along parts of the shore of a lake or an estuary: its size, metres of water over it, and how broad it is. */
    private static final double SHELVES = 115, SHELF_DEEP = 1.3, SHELF = 26;

    /** How much of its speed an estuary loses, which is as broad as a lake; and metres from the open sea over which it begins to. */
    private static final double SLACK = .9, SEAWARD = 12, SHELTERED = 50;

    private final RockNoise noise;

    public RiverLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        fan(point);
        river(point);
        if (point.fan.share > 0) arm(point);
    }

    private void river(SurfacePoint point) {
        Waters.At water = point.river;
        point.region.river(point.x, point.z, water);
        if (water.edge == Double.POSITIVE_INFINITY) return;

        double spacing = point.detail.spacing, half = water.half;
        double bend = noise.smooth(RockNoise.WATER_BENDS, 27, point.x, point.z, point.detail);
        // no narrower than the points can show
        double edge = water.edge - Math.max(0, .8 * spacing - half)
                + Math.min(3, .12 * half) * bend + water.still * 9 * noise.smooth(RockNoise.RIVER_SHORES, 70, point.x, point.z, point.detail);
        water.edge = edge;

        double slack = water.tidal * smoothstep(SEAWARD, SHELTERED, point.shore), calm = Math.max(water.still, slack);
        water.flowX *= 1 - SLACK * slack;
        water.flowZ *= 1 - SLACK * slack;

        double level = water.level, natural = point.height, turn = water.turn *= 1 - water.tidal;
        if (edge < 0) {
            double fast = Math.max(0, turn), slow = Math.max(0, -turn);
            double in   = Math.min(1, -edge / (Math.min(half, 24) * (1 - STEEPER_BED * fast) * (1 + GENTLER_BED * slow)));
            double deep = water.deep * (1 + SCOURED * fast - SILTED * slow) * in * (2 - in);
            if (calm > 0) {
                double shelf = calm * smoothstep(-.12, .22, noise.smooth(RockNoise.RIVER_SHORES, SHELVES, point.x, point.z, point.detail));
                deep += shelf * (Math.min(deep, SHELF_DEEP * Math.min(1, -edge / 6) + .3 * Math.max(0, -edge - SHELF)) - deep);
            }
            double bed = level - Math.max(deep, WaterLayer.shaft(water));
            point.height = point.shore < 0 || water.still > .5 ? Math.min(natural, bed) : bed;
        } else {
            double bar   = BAR * half * Math.max(0, -turn);
            double high  = Math.max(Math.min(CUT_MOST, CUT_HIGH + CUT_HIGHER * half), Math.min(WALL_MOST, WALL * (natural - level)));
            double bank  = level + BAR_RISE * Math.min(edge, bar) + rise(Math.max(0, edge - bar), half, water.tidal)
                    + Math.max(0, turn) * high * smoothstep(0, CUT + CUT_BROADER * high, edge);
            // no more than flat ground can lose, or it would come to lie under water
            double round = Math.min(ROUNDED * Math.min(1, edge / 14), 1.2 * (bank - level)), near = Math.max(0, round - Math.abs(natural - bank));
            double cut   = Math.min(natural, bank) - (round > 0 ? near * near / (4 * round) : 0);
            cut += (natural - cut) * smoothstep(FADING, Waters.VALLEY, edge);
            // where the ground beside it is lower than the water, a rim holds it in; there is none at the sea
            double held = level > .3 ? Math.max(cut, level + Math.min(.07 * edge, .3) - 2 * smoothstep(10, 26, edge) * Math.max(0, level - natural + .3)) : cut;
            point.height = WaterLayer.rim(water, natural, edge, point.shore < 0 ? cut : held);
        }
        if (edge > 1.5) water.level = Math.min(level, point.height - .3 * (edge - 1.5));
        WaterLayer.runOut(water, natural, 0);

        double bare = smoothstep(0, 9, edge);
        point.rock         *= bare;
        point.mountainRock = Math.max(point.mountainRock * bare, WaterLayer.walled(water, edge));
        soil(point, edge + STRAY * bend * (1 - water.welling), edge, bend);
        point.fresh = (1 - water.tidal) * (1 - smoothstep(WATERED, WATERS, edge));
        if (edge > Waters.BANK) water.edge = Double.POSITIVE_INFINITY;
    }

    private static double rise(double edge, double half, double tidal) {
        double plain = PLAIN * half, beyond = Math.max(0, edge - plain);
        double rise  = PLAIN_RISE * Math.min(edge, plain) + SIDE_RISE * beyond + SIDE_STEEPER * beyond * beyond;
        if (tidal == 0) return rise;
        double off = Math.max(0, edge - FLATS);
        return rise + tidal * (FLAT_STEP * smoothstep(0, 3, edge) + FLAT_RISE * Math.min(edge, FLATS) + SIDE_RISE * off + SIDE_STEEPER * off * off - rise);
    }

    /** What grows is greener near the water, and at it there are gravel and mud. */
    private void soil(SurfacePoint point, double edge, double exactly, double bend) {
        Waters.At  water = point.river;
        GroundType type  = point.type;
        if (type == GroundType.DRY_SCRUB)      type = edge < SCRUB_WOODED ? GroundType.LIGHT_CANOPY : edge < GREENER ? GroundType.GRASSLAND : type;
        else if (type == GroundType.GRASSLAND) type = edge < GRASS_WOODED ? GroundType.LIGHT_CANOPY : type;
        if (water.tidal > .3 && point.height < 1.3 && edge < FLATS) type = GroundType.MUD;
        else if (point.shore > 0 && type != GroundType.SAND && type != GroundType.DUNES) {
            // a bar of gravel lies at the inside of a bend, with mud in the slow water before it and in places all over it
            double slow = Math.max(0, -water.turn);
            if (slow > LAID && exactly < .9 * BAR * water.half * slow) type = exactly < .4 || bend > .15 ? GroundType.MUD : GroundType.ROCKY_BEACH;
            else if (edge < 1.5 - 4 * Math.max(0, water.turn)) type = water.still > .5 ? GroundType.MUD : GroundType.ROCKY_BEACH;
        }
        if (type == point.type) return;
        point.type = type;
        point.soil = type.mean(point.damp, 1);
    }

    /** Low land of sand and grass, on what was sea before as well. */
    private void fan(SurfacePoint point) {
        Waters.Fan fan = point.fan;
        double stray = 11 * noise.smooth(RockNoise.RIVER_SHORES, 70, point.x, point.z, point.detail)
                + 9 * noise.smooth(RockNoise.WATER_BENDS, 27, point.x, point.z, point.detail);
        point.region.fan(point.x, point.z, stray, fan);
        if (fan.share == 0) return;
        double uneven = .2 * noise.smooth(RockNoise.WATER_BENDS, 27, point.x, point.z, point.detail);
        point.height += (fan.height + uneven - point.height) * fan.share;
        point.rock         *= 1 - fan.share;
        point.mountainRock *= 1 - fan.share;
        if (fan.share < .5 || point.height < .1) return;
        point.type = point.height > .62 ? GroundType.COAST_GRASS : GroundType.SAND;
        point.soil = point.type.mean(point.damp, 1);
    }

    /** Cuts the channel of a delta, which leaves low islands between it and the next. */
    private void arm(SurfacePoint point) {
        Waters.At arm = point.arm, water = point.river;
        point.region.arm(point.x, point.z, point.detail.spacing, arm);
        if (arm.edge == Double.POSITIVE_INFINITY) return;
        double edge = arm.edge + Math.min(1.2, .3 * arm.half) * noise.smooth(RockNoise.WATER_EDGE, 8, point.x, point.z, point.detail);
        double natural = point.height, level = arm.level;
        if (edge < 0) {
            double in = Math.min(1, -edge / Math.max(1, arm.half));
            point.height = Math.min(natural, level - arm.deep * in * (2 - in));
        } else {
            point.height = Math.min(natural, level + ARM_RISE * edge + ARM_STEEPER * edge * edge);
            if (edge > 1.5) level = Math.min(level, point.height - .3 * (edge - 1.5));
        }
        // between points far apart it would colour the islands as well
        if (edge < MUDDY - .9 * (point.detail.spacing - 1) && point.height > -1 && point.fan.share > .5) {
            point.type = GroundType.MUD;
            point.soil = point.type.mean(point.damp, 1);
        }
        if (edge >= water.edge) return;
        double held = water.edge < 0 ? water.held : 0;
        water.edge  = edge;
        water.level = level;
        water.half  = arm.half;
        water.flowX = arm.flowX;
        water.flowZ = arm.flowZ;
        water.still = 0;
        water.spring = water.welling = water.pit = 0;
        WaterLayer.runOut(water, natural, held);
    }
}