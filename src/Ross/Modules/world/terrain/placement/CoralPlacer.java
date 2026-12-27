package Ross.Modules.world.terrain.placement;

import Ross.Modules.coral.CoralKind;
import Ross.Modules.coral.CoralShape;
import Ross.Modules.coral.CoralSize;
import Ross.Modules.coral.CoralSquare;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Decides where the corals of a world stand. Every size has a grid of spots of its own, moved off it at random. The largest
 * stand on the bed where the regions say that there is a reef; the others stand on those or between them, so that a reef is
 * stacked up of many. Whether there is a coral on a spot, and which, follows from the spot alone, so squares can be made in
 * any order. Holds nothing that changes, so any number of threads may use one at once.
 */
public final class CoralPlacer implements Scatter {

    private static final double MARGIN = Surface.MARGIN + 96;

    /** Metres of water that are left over every coral, and of water where they begin and are most, become fewer and end. */
    private static final double OVER = 1.4, SHALLOWEST = 2.5, FROM = 5, TO = 26, DEEPEST = 40;
    /** Metres over which they stand close and leave the sand bare, and the noise at which they begin and are most. */
    private static final double GROUPS = 75, GROUP_FROM = .30, GROUP_FULL = .52;
    /** Share of the spots in the middle of a group that have one, by size. */
    private static final double[] SHARE = {.85, .75, .50, .55};
    /** How large a copy is, times its kind, and below what it is left out where the water is too shallow for more. */
    private static final double SMALLEST = .7, LARGEST = 1.35, TOO_SMALL = .45;
    /** How often another kind is drawn where one is too high for the water. */
    private static final int DRAWS = 4;
    /** Share of its height that a coral is sunk, and how far it leans the way that what it stands on faces, by size. */
    private static final double [] SUNK = {.12, .24, .10, .10};
    private static final double[] LEANS = {.35, .35, .6, .8};
    /** Of what a coral stands on, how far it has to face up. */
    private static final double FACING_UP = .2;
    /** Metres of a part of the reef where one form and one colour of each is found most, and the share that it has there. */
    private static final double PART = 40, OWN_FORM = .6, OWN_COLOUR = .7, OWN_ROCK = .5;
    /** How much lighter or darker one is than the next. */
    private static final double TONE = .14;

    private static final Map<CoralSize, List<List<CoralKind>>> FORMS = new EnumMap<>(CoralSize.class);

    static {
        for (CoralSize size : CoralSize.values()) {
            Map<CoralKind.Form, List<CoralKind>> forms = new EnumMap<>(CoralKind.Form.class);
            for (CoralKind kind : CoralKind.ALL) {
                if (kind.size() == size) forms.computeIfAbsent(kind.form(), form -> new ArrayList<>()).add(kind);
            }
            FORMS.put(size, List.copyOf(forms.values()));
        }
    }

    private final long    seed;
    private final Surface surface;

    public CoralPlacer(long seed, Surface surface) {
        this.seed    = seed;
        this.surface = surface;
    }

    @Override public String      name()   { return "corals"; }
    @Override public List<Layer> layers() { return List.of(CoralSize.values()); }
    @Override public double      margin() { return MARGIN; }

    /** @param x of its foot, as are {@code y} and {@code z} */
    private record Coral(CoralKind kind, double x, double y, double z, double[] turn, double scale, int body, int tips) {

        /** Metres to a unit of its shape. */
        double unit() { return kind.unit() * scale; }

        double[] middle() {
            double[] up = Laying.rotate(turn, 0, kind.shape().height() * .5 * unit(), 0);
            return new double[] {x + up[0], y + up[1], z + up[2]};
        }

        double reach() { return unit() * Math.hypot(1.35, kind.shape().height() * .6); }
    }

    /** What a coral stands on: metres above sea level, and which way it faces. */
    private record Seat(double y, double nx, double ny, double nz) { }

    @Override
    public Square place(SquareKey which, Regions near, BooleanSupplier cancelled) {
        CoralSize size = (CoralSize) which.layer();
        double minX = which.minX(), minZ = which.minZ(), maxX = minX + size.tile(), maxZ = minZ + size.tile();
        List<Coral> corals = new ArrayList<>();
        if (reefIn(near, minX - 16, minZ - 16, maxX + 16, maxZ + 16)) {
            double aside = 2 * (CoralSize.REEF.spacing + CoralSize.HEAD.spacing) + 4;
            Work work = new Work(surface.probe(near, minX - aside, minZ - aside, maxX + aside, maxZ + aside));
            double spacing = size.spacing;
            for (long j = (long) Math.floor(minZ / spacing); j * spacing < maxZ; j++) {
                if (cancelled.getAsBoolean()) return null;
                for (long i = (long) Math.floor(minX / spacing); i * spacing < maxX; i++) {
                    double x = work.x(size, i, j), z = work.z(size, i, j);
                    if (x < minX || x >= maxX || z < minZ || z >= maxZ) continue;
                    Coral coral = size.rock() ? work.rock(size, i, j) : work.coral(size, i, j);
                    if (coral != null) corals.add(coral);
                }
            }
        }
        return square(which, corals);
    }

    /** Whether any cell of the regions there has coral, which is quickly said. */
    private static boolean reefIn(Regions near, double minX, double minZ, double maxX, double maxZ) {
        int cell = RegionCoord.CELL_SIZE;
        for (int z = (int) Math.floor(minZ / cell); z <= maxZ / cell; z++) {
            for (int x = (int) Math.floor(minX / cell); x <= maxX / cell; x++) {
                Region region = near.at(new RegionCoord(Math.floorDiv(x, RegionCoord.CELLS), Math.floorDiv(z, RegionCoord.CELLS)));
                if (region != null && (region.flags(Math.floorMod(x, RegionCoord.CELLS), Math.floorMod(z, RegionCoord.CELLS)) & Region.CORAL) != 0) return true;
            }
        }
        return false;
    }

    // ---- One square ---------------------------------------------------------

    private final class Work {

        private final SurfaceProbe probe;
        private record Cell(CoralSize size, long i, long j) { }
        /** The rocks that were asked for, and null for the spots that have none. */
        private final Map<Cell, Coral> rocks = new HashMap<>();

        Work(SurfaceProbe probe) { this.probe = probe; }

        private long key(CoralSize size, long i, long j) { return Hash.of(seed, 7100 + size.ordinal(), i, j); }

        double x(CoralSize size, long i, long j) { return (i + .1 + .8 * Hash.unit(Hash.mix(key(size, i, j) + 1))) * size.spacing; }
        double z(CoralSize size, long i, long j) { return (j + .1 + .8 * Hash.unit(Hash.mix(key(size, i, j) + 2))) * size.spacing; }

        Coral rock(CoralSize size, long i, long j) {
            Cell cell = new Cell(size, i, j);
            if (!rocks.containsKey(cell)) rocks.put(cell, coral(size, i, j));
            return rocks.get(cell);
        }

        Coral coral(CoralSize size, long i, long j) {
            long   key = key(size, i, j);
            double x = x(size, i, j), z = z(size, i, j);
            probe.moveTo(x, z);
            double reef = probe.coral(), bed = probe.height(), deep = -bed;
            double share = reef * smoothstep(SHALLOWEST, FROM, deep) * (1 - smoothstep(TO, DEEPEST, deep))
                    * smoothstep(GROUP_FROM, GROUP_FULL, Hash.noise(seed, 71, x, z, GROUPS));
            if (Hash.unit(Hash.mix(key + 3)) >= SHARE[size.ordinal()] * share) return null;

            Seat seat = onRocks(size, x, z, bed);
            if (seat == null) seat = onBed(x, z, bed);
            if (seat.ny < FACING_UP) return null;

            long   part = part(x, z);
            List<List<CoralKind>> forms = FORMS.get(size);
            double lean = LEANS[size.ordinal()], ux = lean * seat.nx, uy = 1 - lean + lean * seat.ny, uz = lean * seat.nz;
            // a side of it comes up as it leans
            double     side  = .6 * Math.hypot(ux, uz) / Math.sqrt(ux * ux + uy * uy + uz * uz);
            CoralKind  kind  = null;
            CoralShape shape = null;
            double scale = 0, sunk = SUNK[size.ordinal()];
            for (int n = 0; n < DRAWS && scale < SMALLEST; n++) {
                long draw = Hash.mix(key + 4 + 1000L * n);
                List<CoralKind> kinds = form(forms, Hash.unit(draw) < OWN_FORM && n == 0 ? Hash.mix(part + size.ordinal()) : Hash.mix(draw));
                CoralKind one = kinds.get((int) Math.floorMod(Hash.mix(draw + 1), (long) kinds.size()));
                double fits = Math.min(SMALLEST + (LARGEST - SMALLEST) * Hash.unit(Hash.mix(key + 5)),
                        (-OVER - seat.y) / ((one.shape().height() * (1 - sunk) + side) * one.unit()));
                if (kind != null && fits <= scale) continue;
                kind  = one;
                shape = one.shape();
                scale = fits;
            }
            if (scale < TOO_SMALL) return null;
            double high = shape.height() * kind.unit();
            double[] turn = Laying.turn(2 * Math.PI * Hash.unit(Hash.mix(key + 6)), ux / uy, uz / uy);

            int choices = kind.form().choices();
            long colours = Hash.mix(key + 7);
            int choice = (int) Math.floorMod(Hash.unit(colours) < (size.rock() ? OWN_ROCK : OWN_COLOUR) ? Hash.mix(part + 50 + (size.rock() ? 0 : kind.form().ordinal())) : Hash.mix(colours), (long) choices);
            double tone = 1 + TONE * (2 * Hash.unit(Hash.mix(colours + 1)) - 1);
            // rocks of one colour are of one type, and are knobbed alike
            int own = (int) (Hash.mix(size.rock() ? kind.form().body(choice) : colours + 2) & 0xFF);
            return new Coral(kind, x, seat.y - sunk * high * scale, z, turn, scale,
                    packed(kind.form().body(choice), tone) | kind.form().skin.ordinal() << 24, packed(kind.form().tips(choice), tone) | own << 24);
        }

        /** The number of the part of the reef around, whose borders are ragged. */
        private long part(double x, double z) {
            double bentX = x + 26 * (Hash.noise(seed, 72, x, z, 17) - .5), bentZ = z + 26 * (Hash.noise(seed, 73, x, z, 17) - .5);
            return Hash.of(seed, 74, (long) Math.floor(bentX / PART), (long) Math.floor(bentZ / PART));
        }

        private Seat onBed(double x, double z, double bed) {
            probe.moveTo(x + 2, z);
            double riseX = (probe.height() - bed) / 2;
            probe.moveTo(x, z + 2);
            double riseZ = (probe.height() - bed) / 2, l = Math.sqrt(1 + riseX * riseX + riseZ * riseZ);
            return new Seat(bed, -riseX / l, 1 / l, -riseZ / l);
        }

        /** The highest that any larger rock has there, or null if none is higher than the bed. */
        private Seat onRocks(CoralSize size, double x, double z, double bed) {
            Seat best = null;
            for (CoralSize larger : CoralSize.values()) {
                if (larger == size || !larger.rock()) break;
                double spacing = larger.spacing;
                long   ci = (long) Math.floor(x / spacing), cj = (long) Math.floor(z / spacing);
                for (long j = cj - 2; j <= cj + 2; j++) {
                    for (long i = ci - 2; i <= ci + 2; i++) {
                        // no other is wide enough
                        if (Math.hypot(x(larger, i, j) - x, z(larger, i, j) - z) > larger.metres) continue;
                        Coral rock = rock(larger, i, j);
                        if (rock == null) continue;
                        double[] middle = rock.middle();
                        if (Math.hypot(x - middle[0], z - middle[2]) > rock.reach()) continue;
                        Seat seat = down(rock, x, z, middle[1] + rock.reach(), best == null ? bed : best.y);
                        if (seat != null) best = seat;
                    }
                }
            }
            return best;
        }
    }
    /** One of them, those of more kinds more often. */
    private static List<CoralKind> form(List<List<CoralKind>> forms, long draw) {
        int kinds = 0;
        for (List<CoralKind> form : forms) kinds += form.size();
        int left = (int) Math.floorMod(draw, (long) kinds);
        for (List<CoralKind> form : forms) {
            left -= form.size();
            if (left < 0) return form;
        }
        throw new IllegalStateException();
    }

    /** Where one that falls from {@code from} metres comes to lie on a coral, or null if not above {@code least}. */
    private static Seat down(Coral coral, double x, double z, double from, double least) {
        double[]   q     = coral.turn, back = {-q[0], -q[1], -q[2], q[3]};
        CoralShape shape = coral.kind.shape();
        double     unit  = coral.unit();
        double[] at = Laying.rotate(back, x - coral.x, from - coral.y, z - coral.z), way = Laying.rotate(back, 0, -1, 0);
        double fallen = 0, most = (from - least) / unit;
        while (fallen < most) {
            double px = at[0] / unit + way[0] * fallen, py = at[1] / unit + way[1] * fallen, pz = at[2] / unit + way[2] * fallen;
            double off = shape.outside(px, py, pz);
            if (off < .012) {
                double[] n = shape.normal(px, py, pz, .06);
                double[] w = Laying.rotate(q, n[0], n[1], n[2]);
                return new Seat(from - fallen * unit, w[0], w[1], w[2]);
            }
            fallen += Math.max(.01, .75 * off);
        }
        return null;
    }

    /** Red in the lowest byte, from 0xRRGGBB. */
    private static int packed(int rgb, double tone) {
        int out = 0;
        for (int i = 0; i < 3; i++) out |= (int) Math.min(255, Math.round((rgb >> 16 - 8 * i & 0xFF) * tone)) << 8 * i;
        return out;
    }

    private static CoralSquare square(SquareKey key, List<Coral> corals) {
        int count = corals.size();
        short[] kind = new short[count];
        float[] place = new float[count * Square.PLACE], radius = new float[count];
        int[] look = new int[count * CoralSquare.LOOK];
        float minY = count == 0 ? 0 : Float.MAX_VALUE, maxY = count == 0 ? 0 : -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            Coral c = corals.get(i);
            kind[i] = (short) c.kind.id();
            int at = i * Square.PLACE, to = i * CoralSquare.LOOK;
            place[at]     = (float) (c.x - key.minX());
            place[at + 1] = (float) c.y;
            place[at + 2] = (float) (c.z - key.minZ());
            place[at + 3] = (float) c.unit();
            look[to]      = RockPacking.pair(c.turn[0], c.turn[1]);
            look[to + 1]  = RockPacking.pair(c.turn[2], c.turn[3]);
            look[to + 2]  = c.body;
            look[to + 3]  = c.tips;
            radius[i]     = (float) c.reach();
            minY = Math.min(minY, (float) (c.middle()[1] - c.reach()));
            maxY = Math.max(maxY, (float) (c.middle()[1] + c.reach()));
        }
        return new CoralSquare(key, kind, place, look, radius, minY, maxY);
    }
}
