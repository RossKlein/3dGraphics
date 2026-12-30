package Ross.Modules.world.terrain.region;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * The streams and ponds of one region: pieces of streams, each straight, and round pieces of ponds. All of them keep so far from the
 * region's border that a point need only ask its own region. Immutable, so any thread may read it.
 */
public final class Waters {

    /** Metres beyond the edge of the water that it shapes the ground, and is found by {@link #at}. */
    public static final double BANK = 18;

    /** The same for rivers, which lie in valleys. */
    public static final double VALLEY = 150;

    /** The current of a spring runs outwards from its middle: how fast at the most, and at which share of the way to its edge that is. */
    private static final double WELLS_UP = .55, FASTEST_AT = .3;
    /** How much more a spring's pool counts than the stream that begins in it. */
    private static final double SPRING_COUNTS = 2;

    /** Metres over which waters that meet run into each other, streams and rivers. */
    private static final double MEETING = 1.5, RIVERS_MEETING = 7;

    private static final int    BUCKETS = 128;
    private static final double SIDE    = RegionCoord.CELLS * (double) RegionCoord.CELL_SIZE, BUCKET = SIDE / BUCKETS;

    /**
     * Numbers of a piece: both ends, half the width at each, the level at each, how deep it is, how much flats lie beside it, how it bends at each.
     * A round one has no length, and in place of the bends 1 if it is a spring, and how deep its shaft is.
     */
    private static final int PIECE = 12, BEND = 10;

    /**
     * How a bend is told: from 0 on a straight to 1 or -1 by which way it turns, nearly that where its radius is some six times
     * half the width. It is the mean over so many half widths and metres each way, taken from a little further up, as water swings on.
     */
    private static final double SHARP = 9, BEND_OVER = 1.2, BEND_METRES = 12, SWINGS_ON = .6;
    /** By how much the outside of a sharp bend runs faster than the middle and the inside slower, and water by the bank of a straight. */
    private static final double FASTER = .9, SLOWER = .85, BY_BANK = .45;

    /** Numbers of a fan: where it begins, the way it opens in radians, how far it goes, half its angle, its height there. */
    private static final int FAN = 6;

    public static final Waters NONE = streams(0, 0).build();

    /** What there is around a point. */
    public static final class At {
        /** Metres to the edge of the water, negative in it; infinite if none is within {@link #BANK}. */
        public double edge;
        /** Metres above the sea of its surface, half its width, and how deep it is in the middle. */
        public double level, half, deep;
        /** Metres a second. None in ponds. */
        public double flowX, flowZ;
        /** 0 for a stream to 1 for a pond. */
        public double still;
        /** 0 to 1: how much of it lies between flats that the tide floods. */
        public double tidal;
        /** -1 at the inside of a sharp bend, where the water is slow, to 1 at its outside, where it is fast. 0 in the middle and on straights. */
        public double turn;
        /** Of a spring's pool, 0 at its edge to 1 in the middle, where water wells up; and 0 to 1 how much the water around is such a pool, also beside it. */
        public double spring, welling;
        /** Metres that the shaft of such a pool goes down. */
        public double pit;
        /** 0 to 1: how much this water lies in the land and not over the sea floor, where it runs out. Set by the layers that cut its bed. */
        public double held;
    }

    private final double originX, originZ;
    /** Relative to the origin. */
    private final float[] pieces;
    /** By bucket, which pieces reach into it: those from {@code first[b]} to {@code first[b + 1]} in {@code which}. */
    private final int[] first, which;

    private final double   bank, meeting;
    private final double[] fans;

    /** The channels of the deltas. They lie too close together for the valleys that rivers have. Null if there are none. */
    private final Waters arms;

    private Waters(double originX, double originZ, double bank, float[] pieces, double[] fans, Waters arms) {
        this.arms    = arms;
        this.bank    = bank;
        this.meeting = bank == BANK ? MEETING : RIVERS_MEETING;
        this.fans    = fans;
        this.originX = originX;
        this.originZ = originZ;
        this.pieces  = pieces;
        int[] count = new int[BUCKETS * BUCKETS + 1];
        eachBucket((bucket, piece) -> count[bucket + 1]++);
        for (int b = 0; b < BUCKETS * BUCKETS; b++) count[b + 1] += count[b];
        first = count.clone();
        which = new int[count[BUCKETS * BUCKETS]];
        eachBucket((bucket, piece) -> which[count[bucket]++] = piece);
    }

    private interface Pair { void of(int bucket, int piece); }

    private void eachBucket(Pair pair) {
        for (int p = 0; p < pieces.length; p += PIECE) {
            double out = Math.max(pieces[p + 4], pieces[p + 5]) + bank;
            // rivers of the regions around reach in, but not all do
            if (Math.max(pieces[p], pieces[p + 2]) + out < 0 || Math.max(pieces[p + 1], pieces[p + 3]) + out < 0
                    || Math.min(pieces[p], pieces[p + 2]) - out > SIDE || Math.min(pieces[p + 1], pieces[p + 3]) - out > SIDE) continue;
            int x0 = bucket(Math.min(pieces[p], pieces[p + 2]) - out), x1 = bucket(Math.max(pieces[p], pieces[p + 2]) + out);
            int z0 = bucket(Math.min(pieces[p + 1], pieces[p + 3]) - out), z1 = bucket(Math.max(pieces[p + 1], pieces[p + 3]) + out);
            for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) pair.of(z * BUCKETS + x, p);
        }
    }

    private static int bucket(double at) { return (int) Math.max(0, Math.min(BUCKETS - 1, Math.floor(at / BUCKET))); }

    /** Looks up what is around a world position in this region. */
    public void at(double worldX, double worldZ, At out) { at(worldX, worldZ, 0, out); }

    /** The same of the channels of deltas alone. Those much narrower than {@code spacing} are left out, and others made to show at it. */
    public void arm(double worldX, double worldZ, double spacing, At out) {
        if (arms == null) out.edge = Double.POSITIVE_INFINITY;
        else arms.at(worldX, worldZ, spacing, out);
    }

    private void at(double worldX, double worldZ, double spacing, At out) {
        double x = worldX - originX, z = worldZ - originZ;
        int    b = bucket(z) * BUCKETS + bucket(x);
        out.edge   = Double.POSITIVE_INFINITY;
        out.spring = out.welling = out.pit = 0;
        out.held   = 1;
        if (first[b] == first[b + 1]) return;

        double all = 0, level = 0, half = 0, deep = 0, flowX = 0, flowZ = 0, still = 0, tidal = 0, turn = 0, welling = 0;
        for (int i = first[b]; i < first[b + 1]; i++) {
            int    p = which[i];
            double t = along(p, x, z), wide = pieces[p + 4] + t * (pieces[p + 5] - pieces[p + 4]);
            if (wide < .45 * spacing) continue;
            double edge = apart(p, t, x, z) - Math.max(wide, .8 * spacing);
            if (edge >= bank) continue;
            out.edge = Math.min(out.edge, edge);
            boolean spring = pieces[p] == pieces[p + 2] && pieces[p + 1] == pieces[p + 3] && pieces[p + BEND] > 0;
            double weight = Math.exp(-edge / meeting) * (spring ? SPRING_COUNTS : 1);
            all   += weight;
            level += weight * (pieces[p + 6] + t * (pieces[p + 7] - pieces[p + 6]));
            half  += weight * wide;
            deep  += weight * pieces[p + 8];
            tidal += weight * pieces[p + 9];
            double dx = pieces[p + 2] - pieces[p], dz = pieces[p + 3] - pieces[p + 1], length = Math.hypot(dx, dz);
            if (length > 0) {
                // common to res/shaders/water/fragment.glsl, which tells the fall from it
                double fast = Math.min(2, .35 + 6 * (pieces[p + 6] - pieces[p + 7]) / length) / length;
                // how far to one side it is, -1 to 1, and whether that is the outside
                double side = (dx * (z - pieces[p + 1]) - dz * (x - pieces[p])) / (length * Math.max(wide, .1));
                side = Math.max(-1, Math.min(1, side));
                double outside = -side * (pieces[p + BEND] + t * (pieces[p + BEND + 1] - pieces[p + BEND]));
                turn += weight * outside;
                fast *= (1 + (outside > 0 ? FASTER : SLOWER) * outside) * (1 - BY_BANK * side * side * (1 - Math.max(0, outside)));
                flowX += weight * fast * dx;
                flowZ += weight * fast * dz;
            } else if (spring) {
                double outX = x - pieces[p], outZ = z - pieces[p + 1], away = Math.hypot(outX, outZ), share = away / wide / FASTEST_AT;
                double fast = away < 1e-6 ? 0 : WELLS_UP * share * Math.exp(1 - share) / away;
                flowX   += weight * fast * outX;
                flowZ   += weight * fast * outZ;
                welling += weight;
                out.spring = Math.max(out.spring, 1 - away / wide);
                out.pit    = Math.max(out.pit, pieces[p + BEND + 1]);
            } else {
                still += weight;
            }
        }
        if (all == 0) return;
        out.level = level / all;
        out.half  = half / all;
        out.deep  = deep / all;
        out.flowX = flowX / all;
        out.flowZ = flowZ / all;
        out.still = still / all;
        out.tidal = tidal / all;
        out.turn  = turn / all;
        out.welling = welling / all;
    }

    /** What the sand that a river has laid down at its mouth does to a place. */
    public static final class Fan {
        /** 0 to 1: how much it is part of the fan. */
        public double share;
        /** Metres above the sea of its top, and 0 to 1 how far out it is. */
        public double height, out;
    }

    /** @param stray metres, by which noise moves the edge */
    public void fan(double worldX, double worldZ, double stray, Fan out) {
        out.share = 0;
        for (int f = 0; f < fans.length; f += FAN) {
            double dx = worldX - fans[f], dz = worldZ - fans[f + 1], away = Math.hypot(dx, dz), far = fans[f + 3];
            if (away > far + 60) continue;
            double turn  = Math.abs(Math.IEEEremainder(Math.atan2(dz, dx) - fans[f + 2], 2 * Math.PI));
            // metres inside its round end and its two sides
            double inside = Math.min(far - away, (fans[f + 4] - turn) * away) + stray;
            double share  = smoothstep(-9, 9, inside) * smoothstep(5, 40, away);
            if (share <= out.share) continue;
            double t = Math.min(1, away / far);
            out.share  = share;
            out.out    = t;
            out.height = fans[f + 5] * (1 - t) * (1 - t) + 1.1 * (1 - t * t) + .75;
        }
    }

    /** Fills {@code to} with the point of the nearest water's middle line. */
    public void middle(double worldX, double worldZ, double most, double[] to) {
        double x = worldX - originX, z = worldZ - originZ, least = most;
        int    b = bucket(z) * BUCKETS + bucket(x);
        for (int k = first[b]; k < first[b + 1]; k++) {
            int    p = which[k];
            double t = along(p, x, z), away = apart(p, t, x, z);
            if (away >= least) continue;
            least = away;
            to[0] = originX + pieces[p] + t * (pieces[p + 2] - pieces[p]);
            to[1] = originZ + pieces[p + 1] + t * (pieces[p + 3] - pieces[p + 1]);
        }
    }

    /**
     * A spring whose middle lies in a square of the world, or false if there is none.
     *
     * @param to takes the position of its middle, half its width, its level and how deep it is
     */
    public boolean spring(double fromX, double fromZ, double side, double[] to) {
        double x = fromX - originX, z = fromZ - originZ;
        for (int j = bucket(z); j <= bucket(z + side); j++) {
            for (int i = bucket(x); i <= bucket(x + side); i++) {
                for (int k = first[j * BUCKETS + i]; k < first[j * BUCKETS + i + 1]; k++) {
                    int p = which[k];
                    if (pieces[p] != pieces[p + 2] || pieces[p + 1] != pieces[p + 3] || pieces[p + BEND] <= 0) continue;
                    if (pieces[p] < x || pieces[p] >= x + side || pieces[p + 1] < z || pieces[p + 1] >= z + side) continue;
                    to[0] = originX + pieces[p];
                    to[1] = originZ + pieces[p + 1];
                    to[2] = pieces[p + 4];
                    to[3] = pieces[p + 6];
                    to[4] = pieces[p + BEND + 1];
                    return true;
                }
            }
        }
        return false;
    }

    /** Metres from a world position to the edge of the nearest water, or {@code most} if none is as near. */
    public double distance(double worldX, double worldZ, double most) {
        double x = worldX - originX, z = worldZ - originZ, least = arms == null ? most : arms.distance(worldX, worldZ, most);
        for (int j = bucket(z - most); j <= bucket(z + most); j++) {
            for (int i = bucket(x - most); i <= bucket(x + most); i++) {
                for (int k = first[j * BUCKETS + i]; k < first[j * BUCKETS + i + 1]; k++) {
                    int    p = which[k];
                    double t = along(p, x, z);
                    least = Math.min(least, apart(p, t, x, z) - pieces[p + 4] - t * (pieces[p + 5] - pieces[p + 4]));
                }
            }
        }
        return least;
    }

    /** How far along a piece the point of it is that is nearest, 0 to 1. */
    private double along(int p, double x, double z) {
        double dx = pieces[p + 2] - pieces[p], dz = pieces[p + 3] - pieces[p + 1], squared = dx * dx + dz * dz;
        return squared == 0 ? 0 : Math.max(0, Math.min(1, ((x - pieces[p]) * dx + (z - pieces[p + 1]) * dz) / squared));
    }

    private double apart(int p, double t, double x, double z) {
        return Math.hypot(x - pieces[p] - t * (pieces[p + 2] - pieces[p]), z - pieces[p + 1] - t * (pieces[p + 3] - pieces[p + 1]));
    }

    /** For streams and ponds. {@code originX} is the least world position in the region, as is {@code originZ}. */
    public static Builder streams(double originX, double originZ) { return new Builder(originX, originZ, BANK); }

    /** For rivers and lakes. Those of the regions around are to be among them as far as they reach in. */
    public static Builder rivers(double originX, double originZ) { return new Builder(originX, originZ, VALLEY); }

    /** Collects the pieces of a region. */
    public static final class Builder {
        private final double originX, originZ;
        private float[] pieces = new float[256 * PIECE];
        private int     size;

        private final double bank;
        private double[]     fans = {};
        private Builder      arms;

        private Builder(double originX, double originZ, double bank) {
            this.bank    = bank;
            this.originX = originX;
            this.originZ = originZ;
        }

        /** A stretch of a stream, running from the first end to the second. */
        public void stream(double x0, double z0, double half0, double level0, double x1, double z1, double half1, double level1, double deep, double tidal) {
            if (size + PIECE > pieces.length) pieces = Arrays.copyOf(pieces, 2 * pieces.length);
            for (double value : new double[] {x0 - originX, z0 - originZ, x1 - originX, z1 - originZ, half0, half1, level0, level1, deep, tidal, 0, 0}) {
                pieces[size++] = (float) value;
            }
        }

        /** A round piece of a pond. */
        public void pond(double x, double z, double radius, double level, double deep) {
            stream(x, z, radius, level, x, z, radius, level, deep, 0);
        }

        /** The round pool of a spring, in which water wells up from below: a shaft that goes down {@code deep} metres. */
        public void spring(double x, double z, double radius, double level, double deep) {
            pond(x, z, radius, level, 1.6);
            pieces[size - PIECE + BEND] = 1;
            pieces[size - PIECE + BEND + 1] = (float) deep;
        }

        /** What there is so far; more may be added afterwards. */
        public Waters build() {
            bend();
            return new Waters(originX, originZ, bank, Arrays.copyOf(pieces, size), fans, arms == null ? null : arms.build());
        }

        private long end(int p) { return (long) Math.round(pieces[p] * 8) << 32 | Math.round(pieces[p + 1] * 8) & 0xFFFFFFFFL; }

        private double length(int p) { return Math.hypot(pieces[p + 2] - pieces[p], pieces[p + 3] - pieces[p + 1]); }

        /** Works out how every piece bends from those before and after it. */
        private void bend() {
            int count = size / PIECE;
            Map<Long, Integer> begins = new HashMap<>(), ends = new HashMap<>();
            for (int i = 0; i < count; i++) {
                int p = i * PIECE;
                if (length(p) == 0) continue;
                begins.putIfAbsent(end(p), i);
                // of those that meet, the widest goes on
                ends.merge(end(p + 2), i, (a, b) -> pieces[b * PIECE + 5] > pieces[a * PIECE + 5] ? b : a);
            }
            int[] before = new int[count], after = new int[count];
            Arrays.fill(before, -1);
            Arrays.fill(after, -1);
            // radians that it turns by where it begins
            double[] turned = new double[count];
            for (int i = 0; i < count; i++) {
                int p = i * PIECE;
                if (length(p) == 0) continue;
                after[i] = begins.getOrDefault(end(p + 2), -1);
                int from = before[i] = ends.getOrDefault(end(p), -1);
                if (from < 0) continue;
                int    q  = from * PIECE;
                double ax = pieces[q + 2] - pieces[q], az = pieces[q + 3] - pieces[q + 1], bx = pieces[p + 2] - pieces[p], bz = pieces[p + 3] - pieces[p + 1];
                turned[i] = Math.atan2(ax * bz - az * bx, ax * bx + az * bz);
            }
            for (int i = 0; i < count; i++) {
                int p = i * PIECE;
                if (length(p) == 0) continue;
                double half = pieces[p + 4], over = BEND_OVER * half + BEND_METRES, on = SWINGS_ON * half, sum = 0, all = 0, away = 0;
                for (int j = i; j >= 0 && away < on + 2 * over; ) {
                    double u = (away - on) / over, weight = Math.exp(-u * u);
                    sum += weight * turned[j];
                    j = before[j];
                    if (j < 0) break;
                    all  += weight * length(j * PIECE);
                    away += length(j * PIECE);
                }
                away = 0;
                for (int j = i; j >= 0 && away < 2 * over; ) {
                    double long_ = length(j * PIECE);
                    away += long_;
                    j = after[j];
                    if (j < 0) break;
                    double u = (away + on) / over, weight = Math.exp(-u * u);
                    sum += weight * turned[j];
                    all += weight * long_;
                }
                pieces[p + BEND] = (float) (all == 0 ? 0 : Math.tanh(SHARP * half * sum / all));
            }
            for (int i = 0; i < count; i++) {
                int next = after[i];
                if (length(i * PIECE) > 0) pieces[i * PIECE + BEND + 1] = pieces[(next < 0 ? i : next) * PIECE + BEND];
            }
        }

        /** For the channels of deltas. */
        public Builder arms() {
            if (arms == null) arms = streams(originX, originZ);
            return arms;
        }

        /** Sand that a river has laid down at its mouth: from a point, which way, how far, half its angle, and how high it begins. */
        public void fan(double x, double z, double way, double far, double open, double height) {
            fans = Arrays.copyOf(fans, fans.length + FAN);
            System.arraycopy(new double[] {x, z, way, far, open, height}, 0, fans, fans.length - FAN, FAN);
        }
    }
}