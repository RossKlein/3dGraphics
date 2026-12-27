package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;
import Ross.Modules.world.terrain.region.LandRules;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Waters;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * The rivers of a region with their lakes and mouths. It puts together those that spring in the region and in the eight
 * around it, by their {@link DrainageMap}s, so each region finds the same river where they meet. Any number of threads
 * may use one at once.
 */
public final class RiverCourses {

    /** How a river meets the sea. */
    public enum Mouth { PLAIN, ESTUARY, DELTA }

    /** What a river's end is, for whoever wants to know: where it reaches the sea and how wide it is before. */
    public record End(Mouth mouth, double x, double z, double width, double chanceOfDelta, double chanceOfEstuary) { }

    /** Metres that a river is long at least. */
    private static final double SHORTEST = 1300;
    /** Metres that one is wide: at its source, more by the root of the kilometres from there, and at most. */
    private static final double SOURCE_WIDTH = 14, WIDER = 22, WIDEST = 130;
    /** Metres from its source over which it grows from a trickle to that. */
    private static final double GROWN = 600;
    /** Half the width of the pool that a river springs from: at least and at most by chance, by the width of a river that is already broad, and at most. */
    private static final double POOL_LEAST = 8, POOL_MORE = 4, POOL_BY_WIDTH = .4, POOL_MOST = 15;
    /** How deep its shaft is, by half its width. */
    private static final double POOL_DEEP = 1.55;
    /** The power by which the number of rivers that have joined widens it. */
    private static final double JOINED = .45;
    /** Metres that the water lies below the ground. */
    private static final double SUNK = 2.5;
    /** Metres beside a river's edges up to which none of the ground is to be lower than its water, or it would stand above the land. */
    private static final double[] BESIDE = {0, 22, 45};
    /** Size of the bends and how far they go, metres. */
    private static final double BENDS = 430, BENT = 55;
    /** Pieces from one cell to the next. */
    private static final int PIECES = 4;
    /** Metres around the region up to which rivers are wanted: as far as the widest reaches with its banks. */
    private static final double AROUND = 420;

    private static final int MAPS_KEPT = 64;

    private final long      seed;
    private final LandRules rules;
    private final HashNoise land;
    private final HillLayer hills;

    /** The maps last asked for, each made once by whoever needs it first. */
    private final Map<RegionCoord, Lazy> maps = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<RegionCoord, Lazy> eldest) { return size() > MAPS_KEPT; }
    };

    private final class Lazy {
        private final RegionCoord where;
        private DrainageMap map;
        Lazy(RegionCoord where) { this.where = where; }
        synchronized DrainageMap get() {
            if (map == null) map = new DrainageMap(seed, rules, hills, where);
            return map;
        }
    }

    public RiverCourses(long seed, LandRules rules, HashNoise land, HillLayer hills) {
        this.seed  = seed;
        this.rules = rules;
        this.land  = land;
        this.hills = hills;
    }

    private DrainageMap map(int x, int z) {
        RegionCoord where = new RegionCoord(x, z);
        Lazy lazy;
        synchronized (maps) { lazy = maps.computeIfAbsent(where, Lazy::new); }
        return lazy.get();
    }

    public Waters find(RegionCoord region) { return new Network(region).pieces(); }

    /** The rivers that end in or near a region. */
    public List<End> ends(RegionCoord region) {
        Network network = new Network(region);
        network.pieces();
        return network.ends;
    }

    /** A cell that a river runs through. */
    private static final class Node {
        final long key;
        final int  cellX, cellZ;
        final DrainageMap map;
        Node    next;
        /** Of those that run into it the one with the longest way behind it. */
        Node    main;
        int     into;
        /** How many rivers have joined, and metres from the furthest source. */
        int     joined;
        double  way;
        double  ground, lake, hollow;
        boolean sea, mountain;
        // worked out once all are there
        double  x, z, width, level = Double.MAX_VALUE, floor;
        /** Replaced by the channels of a delta from here on. */
        boolean gone;
        /** 0 to 1: how much its shores are flats that the tide floods. */
        double  tidal;

        Node(DrainageMap map, int i) {
            this.map = map;
            cellX    = map.firstX + i % DrainageMap.SIDE;
            cellZ    = map.firstZ + i / DrainageMap.SIDE;
            key      = key(cellX, cellZ);
            ground   = map.ground[i];
            lake     = map.lake[i];
            hollow   = map.hollow[i];
            mountain = map.mountain[i];
            sea      = ground < 0;
        }
    }

    private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

    /** The rivers around one region. */
    private final class Network {
        private final double minX, minZ;
        private final Map<Long, Node> nodes = new HashMap<>();
        private final Map<Long, float[]> lakes = new HashMap<>();
        private final Waters.Builder  out;
        private final List<End>       ends = new ArrayList<>();
        /** Each after all that run into it. */
        private final List<Node> down;

        Network(RegionCoord region) {
            minX = region.firstCellX() * (double) RegionCoord.CELL_SIZE;
            minZ = region.firstCellZ() * (double) RegionCoord.CELL_SIZE;
            out  = Waters.rivers(minX, minZ);
            for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) follow(map(region.x() + x, region.z() + z));
            for (Node node : nodes.values()) {
                Node to = node.next;
                if (to == null) continue;
                to.into++;
                if (to.main == null || node.way > to.main.way || node.way == to.main.way && node.key > to.main.key) to.main = node;
            }
            down = sorted();
            // the furthest down first, as each is worked out from those that it runs to
            for (int i = down.size() - 1; i >= 0; i--) place(down.get(i));
            for (Node node : down) level(node);
        }

        /** Adds the rivers that spring in the region of a map. */
        private void follow(DrainageMap map) {
            for (int source : map.sources) {
                double way = 0;
                for (int i = source; map.next[i] >= 0; i = map.next[i]) way += step(map, i);
                if (way < SHORTEST) continue;
                way = 0;
                Node last = null;
                for (int i = source; i >= 0; i = map.next[i]) {
                    int  at   = i;
                    Node made = new Node(map, at), node = nodes.computeIfAbsent(made.key, key -> made);
                    node.joined++;
                    node.way = Math.max(node.way, way);
                    if (last != null) last.next = node;
                    last = node;
                    if (!Float.isNaN(map.hollow[i])) fill(map, i);
                    if (map.next[i] >= 0) way += step(map, i);
                }
            }
        }

        private double step(DrainageMap map, int i) {
            int to = map.next[i];
            return Math.hypot(map.x(i) - map.x(to), map.z(i) - map.z(to));
        }

        /** Adds the lake in the hollow that a cell is in. */
        private void fill(DrainageMap map, int from) {
            int[] open = new int[DrainageMap.SIDE * DrainageMap.SIDE];
            if (lakes.containsKey(key(map.firstX + from % DrainageMap.SIDE, map.firstZ + from / DrainageMap.SIDE))) return;
            int count = 0;
            open[count++] = from;
            java.util.BitSet seen = new java.util.BitSet();
            seen.set(from);
            for (int done = 0; done < count; done++) {
                int at = open[done];
                lakes.put(key(map.firstX + at % DrainageMap.SIDE, map.firstZ + at / DrainageMap.SIDE), new float[] {map.lake[at], map.ground[at]});
                for (int to : new int[] {at - 1, at + 1, at - DrainageMap.SIDE, at + DrainageMap.SIDE}) {
                    if (to < 0 || to >= map.hollow.length || seen.get(to) || map.hollow[to] != map.hollow[at]) continue;
                    seen.set(to);
                    open[count++] = to;
                }
            }
        }

        private List<Node> sorted() {
            Map<Node, Integer> left = new HashMap<>();
            List<Node> out = new ArrayList<>();
            for (Node node : nodes.values()) {
                left.put(node, node.into);
                if (node.into == 0) out.add(node);
            }
            out.sort(Comparator.comparingLong(node -> node.key));
            for (int i = 0; i < out.size(); i++) {
                Node to = out.get(i).next;
                if (to != null && left.merge(to, -1, Integer::sum) == 0) out.add(to);
            }
            return out;
        }

        /** Where it is, from the cells further down alone: so all that share a stretch have the same line. */
        private void place(Node node) {
            double x = 0, z = 0, all = 0;
            Node   at = node;
            for (double weight : new double[] {1, 1, .7, .4}) {
                x   += weight * at.cellX * DrainageMap.CELL;
                z   += weight * at.cellZ * DrainageMap.CELL;
                all += weight;
                if (at.next == null) break;
                at = at.next;
            }
            double cx = node.cellX * (double) DrainageMap.CELL, cz = node.cellZ * (double) DrainageMap.CELL;
            node.x = x / all + BENT * HashNoise.at(seed + 3010, cx / BENDS, cz / BENDS);
            node.z = z / all + BENT * HashNoise.at(seed + 3011, cx / BENDS, cz / BENDS);
            node.width = Math.min(WIDEST, SOURCE_WIDTH + WIDER * Math.sqrt(node.way / 1000) * Math.pow(node.joined, JOINED)) * Math.min(1, .2 + node.way / GROWN);
            node.floor = Math.max(node.next == null ? 0 : node.next.floor, Double.isNaN(node.hollow) ? 0 : node.hollow - SUNK);
        }

        /** Of the ground where its line really runs, and beside it, on the way to the next. */
        private double lowest(Node node) {
            Node to = node.next;
            if (to == null) return node.ground;
            double dx = to.x - node.x, dz = to.z - node.z, length = Math.max(1, Math.hypot(dx, dz)), least = Double.MAX_VALUE;
            for (double t = 0; t < 1; t += .5) {
                double x = node.x + t * dx, z = node.z + t * dz;
                least = Math.min(least, node.map.groundAt(x, z));
                for (double beside : BESIDE) {
                    double off = (node.width / 2 + beside) / length;
                    least = Math.min(least, Math.min(node.map.groundAt(x - off * dz, z + off * dx), node.map.groundAt(x + off * dz, z - off * dx)));
                }
            }
            return least;
        }

        /** Never higher than further up, nor lower than what it ends in. */
        private void level(Node node) {
            node.level = Math.max(node.floor, Math.min(node.level, node.sea ? 0 : lowest(node) - SUNK));
            if (node.sea) node.level = 0;
            if (node.next != null) node.next.level = Math.min(node.next.level, node.level);
        }

        // ---- Pieces ---------------------------------------------------------

        Waters pieces() {
            for (Node node : down) if (node.next == null && node.sea && node.main != null) end(node);
            for (Node node : down) if (!node.gone && !hidden(node)) run(node);
            lakes.forEach((key, lake) -> {
                double x = (int) (key >> 32) * (double) DrainageMap.CELL, z = (int) (long) key * (double) DrainageMap.CELL;
                if (Float.isNaN(lake[0]) || !near(x, z)) return;
                double depth = lake[0] - lake[1];
                out.pond(x, z, 38 + Math.min(18, 5 * depth), lake[0] - SUNK, Math.min(6, 1.5 + .5 * depth));
            });
            return out.build();
        }

        /** Rivers come out at the foot of mountains; above, there are only streams. */
        private boolean hidden(Node node) {
            if (!node.mountain) return false;
            for (Node up = node; up != null; up = up.main) if (!up.mountain) return false;
            return true;
        }

        private boolean near(double x, double z) {
            double side = RegionCoord.CELLS * (double) RegionCoord.CELL_SIZE;
            return x > minX - AROUND && z > minZ - AROUND && x < minX + side + AROUND && z < minZ + side + AROUND;
        }

        /** The stretch around a cell, from half way from each that runs into it to half way to the next. */
        private void run(Node node) {
            if (!near(node.x, node.z)) return;
            Node   to   = node.next;
            double toX  = to == null ? node.x : .5 * (node.x + to.x), toZ = to == null ? node.z : .5 * (node.z + to.z);
            double toLevel = to == null ? node.level : .5 * (node.level + to.level), toWidth = to == null ? node.width : .5 * (node.width + widthInto(node, to));
            boolean spring = true;
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    Node from = nodes.get(key(node.cellX + x, node.cellZ + z));
                    if (from == null || from.next != node || hidden(from)) continue;
                    spring = false;
                    curve(node, .5 * (from.x + node.x), .5 * (from.z + node.z), .5 * (from.width + widthInto(from, node)), .5 * (from.level + node.level),
                            from == node.main ? node.width : from.width, toX, toZ, from == node.main ? toWidth : from.width, toLevel);
                }
            }
            if (!spring) return;
            curve(node, node.x, node.z, .3 * node.width, node.level, node.width, toX, toZ, toWidth, toLevel);
            if (lakes.containsKey(node.key)) return;
            double radius = Math.min(POOL_MOST, Math.max(POOL_LEAST + POOL_MORE * DrainageMap.chance(seed, node.cellX, node.cellZ, 21), POOL_BY_WIDTH * node.width));
            out.spring(node.x, node.z, radius, node.level, POOL_DEEP * radius);
        }

        /** One that joins a larger river stays as wide as it is. */
        private double widthInto(Node from, Node to) { return from == to.main ? to.width : from.width; }

        private void curve(Node by, double x0, double z0, double width0, double level0, double width1, double x2, double z2, double width2, double level2) {
            double px = x0, pz = z0, pw = width0, pl = level0;
            for (int p = 1; p <= PIECES; p++) {
                double t = p / (double) PIECES, s = 1 - t;
                double x = s * s * x0 + 2 * s * t * by.x + t * t * x2, z = s * s * z0 + 2 * s * t * by.z + t * t * z2;
                double w = s * s * width0 + 2 * s * t * width1 + t * t * width2, l = s * s * level0 + 2 * s * t * by.level + t * t * level2;
                out.stream(px, pz, pw / 2, pl, x, z, w / 2, l, deep(w), by.tidal);
                px = x;
                pz = z;
                pw = w;
                pl = l;
            }
        }

        private static double deep(double width) { return Math.min(5, .8 + .045 * width); }

        // ---- Mouths ---------------------------------------------------------

        /**
         * Picks how a river ends, by chance and by the coast. A large river brings much sand, which a wide shelf and flat
         * land keep: a delta. A rocky or sheltered coast that drops away keeps its inlet open: an estuary.
         */
        private void end(Node sea) {
            Node last = sea.main;
            int  around = 0, dry = 0;
            for (int z = -10; z <= 10; z += 2) {
                for (int x = -10; x <= 10; x += 2) {
                    around++;
                    if (rules.isLand((sea.cellX + x) * (double) DrainageMap.CELL, (sea.cellZ + z) * (double) DrainageMap.CELL)) dry++;
                }
            }
            double x = sea.cellX * (double) DrainageMap.CELL, z = sea.cellZ * (double) DrainageMap.CELL;
            double large     = smoothstep(30, 95, last.width);
            double shelf     = smoothstep(-.5, .6, land.at(NoiseLayer.SHELF, x, z));
            double rocky     = smoothstep(-.1, .6, land.at(NoiseLayer.ROCK, x, z));
            double sheltered = smoothstep(.45, .75, dry / (double) around);
            double flat      = 1 - smoothstep(12, 45, up(last, 9).ground);

            double plain   = .55;
            double estuary = .05 + .40 * sheltered + .40 * rocky + .25 * (1 - shelf);
            double delta   = last.width < 24 ? 0 : (.7 + 1.4 * large + .9 * shelf) * (.25 + .75 * flat) * (1 - .7 * rocky) * (1 - .4 * sheltered);
            double all     = plain + estuary + delta, pick = all * DrainageMap.chance(seed, sea.cellX, sea.cellZ, 11);

            double before = last.width;
            Mouth mouth = pick < delta && delta(sea) ? Mouth.DELTA : pick < delta || pick > all - plain ? Mouth.PLAIN : Mouth.ESTUARY;
            if (mouth == Mouth.ESTUARY) estuary(sea);
            ends.add(new End(mouth, sea.x, sea.z, before, delta / all, estuary / all));
        }

        private Node up(Node from, int cells) {
            for (int i = 0; i < cells && from.main != null; i++) from = from.main;
            return from;
        }

        /** Opens like a funnel towards the sea, as high as the sea is, between flats. */
        private void estuary(Node sea) {
            double wide  = Math.min(260, sea.main.width * (2.6 + 1.6 * DrainageMap.chance(seed, sea.cellX, sea.cellZ, 12)));
            double along = Math.max(350, Math.min(1100, 11 * sea.main.width)), way = 0;
            for (Node node = sea; node != null && way < along; node = node.main) {
                double t = 1 - way / along;
                node.width += (wide - node.width) * t * t;
                node.level *= 1 - smoothstep(0, .45, t);
                node.tidal  = smoothstep(.1, .5, t);
                if (node.main != null) way += Math.hypot(node.x - node.main.x, node.z - node.main.z);
            }
            // out to where it is deep
            double dx = sea.x - sea.main.x, dz = sea.z - sea.main.z, length = Math.max(1, Math.hypot(dx, dz));
            out.stream(sea.x, sea.z, sea.width / 2, 0, sea.x + 140 * dx / length, sea.z + 140 * dz / length, .6 * sea.width, 0, 2.5, 1);
        }

        /**
         * Parts again and again into ever smaller channels, some of which meet again, on a small fan that it has built out
         * into the sea. False if there is no room.
         */
        private boolean delta(Node sea) {
            double want = Math.max(110, Math.min(190, 80 + 1.2 * sea.main.width)), way = 0;
            Node   apex = sea;
            // not past where another river joins, nor into the hills
            while (apex.main != null && way < want && apex.main.into <= 1 && apex.main.ground < 16) {
                way += Math.hypot(apex.x - apex.main.x, apex.z - apex.main.z);
                apex = apex.main;
            }
            if (way < 90 || apex.main == null) return false;
            double dx = sea.x - apex.x, dz = sea.z - apex.z, inland = Math.hypot(dx, dz);
            if (inland < 80) return false;

            SplittableRandom random = new SplittableRandom(seed ^ sea.key * 0x9E3779B97F4A7C15L);
            double axis = Math.atan2(dz, dx), reach = Math.min(MOST_REACH, inland + random.nextDouble(65, 115));
            // opens to either side as far as there is sea for its channels to run into
            double left = toLand(apex, axis, reach, -1), right = toLand(apex, axis, reach, 1), open = (left + right) / 2;
            if (open < .4) return false;
            axis += (right - left) / 2;

            // comes down to the fan and narrows before it parts
            double width = Math.min(apex.width, .17 * reach), level = Math.min(apex.level, 2), back = 0;
            for (Node node = apex; node != null && back < 500; node = node.main) {
                node.width = Math.min(node.width, width + .12 * back);
                node.level = Math.min(node.level, level + .02 * back);
                if (node.main != null) back += Math.hypot(node.x - node.main.x, node.z - node.main.z);
            }
            for (Node node = sea; node != apex; node = node.main) node.gone = true;
            out.fan(apex.x, apex.z, axis, reach, open + .1, level);

            // from where the stretch of the apex ends, in steps that get shorter towards the sea
            Fork  first = new Fork(.5 * (apex.x + apex.next.x), .5 * (apex.z + apex.next.z));
            first.way   = Math.atan2(apex.next.z - apex.z, apex.next.x - apex.x);
            first.level = .5 * (apex.level + apex.next.level);
            first.water = 1;
            double start = Math.hypot(first.x - apex.x, first.z - apex.z), steps = 0;
            for (int s = 0; s < STEPS; s++) steps += Math.pow(SHORTER, s);
            double step = (reach - start) / steps, away = start;
            Fork[] from = {first};
            for (int s = 1; s <= STEPS; s++, step *= SHORTER) {
                away += step;
                int    count = Math.max(from.length + 1, Math.min(2 * from.length + 1, (int) Math.round(2 * open * away / (.95 * step))));
                Fork[] to    = new Fork[count];
                for (int c = 0; c < count; c++) {
                    double angle = axis + .94 * open * (2 * (c + .5 + random.nextDouble(-.36, .36)) / count - 1);
                    // the last lie a little out in the sea
                    double far = s == STEPS ? reach + random.nextDouble(14, 32) : away + step * random.nextDouble(-.36, .36);
                    to[c] = new Fork(apex.x + far * Math.cos(angle), apex.z + far * Math.sin(angle));
                    to[c].way   = angle + random.nextDouble(-.6, .6) * (s == STEPS ? .4 : 1);
                    double t    = Math.max(0, Math.min(1, (away - start) / (reach - start)));
                    to[c].level = s == STEPS ? 0 : Math.min(first.level, ABOVE + Math.max(0, first.level - ABOVE) * (1 - t) * (1 - t));
                }
                join(from, to, width, random);
                from = to;
            }
            return true;
        }

        /** Radians from a direction to one side up to which there is sea so far from a point. */
        private double toLand(Node apex, double axis, double reach, int side) {
            double turn = 0;
            while (turn < WIDEST_OPEN && !rules.isLand(apex.x + reach * Math.cos(axis + side * turn), apex.z + reach * Math.sin(axis + side * turn))) turn += .05;
            return turn;
        }

        /** Runs channels from each fork to those further out, none across another. */
        private void join(Fork[] from, Fork[] to, double width, SplittableRandom random) {
            int[] main = new int[to.length];
            for (int c = 0; c < to.length; c++) {
                // each gets one at least, and which gets more is chance
                int least = Math.max(0, from.length - (to.length - c)), most = Math.min(from.length - 1, c);
                int near  = (int) ((c + random.nextDouble(.1, .9)) * from.length / to.length);
                main[c] = Math.max(Math.max(least, c == 0 ? 0 : main[c - 1]), Math.min(Math.min(most, near), c == 0 ? 0 : main[c - 1] + 1));
            }
            List<int[]>  runs   = new ArrayList<>();
            List<Double> shares = new ArrayList<>();
            double[]     all    = new double[from.length];
            for (int c = 0; c < to.length; c++) {
                runs.add(new int[] {main[c], c});
                shares.add(random.nextDouble(.15, 1));
                // some meet the arm next to them again
                if (c == 0 || main[c - 1] == main[c] || random.nextDouble() > MEETING_AGAIN) continue;
                runs.add(random.nextBoolean() ? new int[] {main[c - 1], c} : new int[] {main[c], c - 1});
                shares.add(random.nextDouble(.1, .5));
            }
            for (int i = 0; i < runs.size(); i++) all[runs.get(i)[0]] += shares.get(i);
            for (int i = 0; i < runs.size(); i++) {
                Fork   a = from[runs.get(i)[0]], b = to[runs.get(i)[1]];
                double water = a.water * shares.get(i) / all[runs.get(i)[0]];
                b.water += water;
                arm(a, b, Math.max(THINNEST, width * Math.pow(water, THINNER)), random.nextDouble(-.13, .13));
            }
        }

        /** One channel between two forks, which it leaves and reaches the way they point. */
        private void arm(Fork a, Fork b, double width, double sway) {
            double length = Math.hypot(b.x - a.x, b.z - a.z), px = a.x, pz = a.z, pl = a.level;
            for (int p = 1; p <= BENDS_OF_ARM; p++) {
                double t = p / (double) BENDS_OF_ARM, u = t * t * (3 - 2 * t), leave = t * (1 - t) * (1 - t) * length, reach = t * t * (t - 1) * length;
                double side = sway * Math.sin(2 * Math.PI * t);
                double x = a.x + u * (b.x - a.x) + leave * Math.cos(a.way) + reach * Math.cos(b.way) - side * (b.z - a.z);
                double z = a.z + u * (b.z - a.z) + leave * Math.sin(a.way) + reach * Math.sin(b.way) + side * (b.x - a.x);
                // down at the sea's level by where the land ends, or its sides would stand in the sea like walls
                double l = a.level + Math.min(1, b.level == 0 ? 1.9 * t : t) * (b.level - a.level);
                out.arms().stream(px, pz, width / 2, pl, x, z, width / 2, l, .5 + .05 * width, 1);
                px = x;
                pz = z;
                pl = l;
            }
        }
    }

    /** Metres that a delta reaches at most from where it begins to part, and radians that it opens to each side. */
    private static final double MOST_REACH = 270, WIDEST_OPEN = .95;
    /** How often in a row its channels part, and by how much shorter each stretch is than the last. */
    private static final int    STEPS = 6;
    private static final double SHORTER = .82;
    /** The chance that two channels beside each other meet again. */
    private static final double MEETING_AGAIN = .5;
    /** The power of its share of the water by which a channel is as wide, and metres of the narrowest. */
    private static final double THINNER = .58, THINNEST = 2;
    /** Metres that the water in it stands above the sea, so that the sea does not show, nor break, in the channels. */
    private static final double ABOVE = .2;
    private static final int    BENDS_OF_ARM = 6;

    /** Where channels of a delta part or meet. */
    private static final class Fork {
        final double x, z;
        /** The way the water runs, radians; metres above the sea; and its share of the river. */
        double way, level, water;
        Fork(double x, double z) { this.x = x; this.z = z; }
    }
}