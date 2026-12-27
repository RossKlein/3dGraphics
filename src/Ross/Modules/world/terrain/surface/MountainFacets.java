package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;

import java.util.Arrays;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/**
 * The faces of rock a mountain is made of: its smooth mass is read only at the scattered corners of a lattice and is
 * flat between them, and a finer lattice breaks up the steep faces. The edges are rounded by laying a spline over
 * samples a few metres apart, which leaves flat faces exactly as they are.
 *
 * <p>Everything is for a mountain of amount 1. What it keeps between points only saves work and never changes what a
 * point gets. One thread only.
 */
final class MountainFacets {

    /** The smooth mountain under the faces, in metres above its foot. */
    interface Mass {
        double at(double x, double z);
    }

    /** Metres between the corners of the large faces and of the small ones. */
    private static final double LARGE = 120, SMALL = 46;
    /** How far a corner can lie from its place in the lattice, in spacings. Below 0.5, or cells could overlap. */
    private static final double JITTER = 0.35;
    /** Metres a large corner is moved up or down by chance, so that no two summits of a crest are alike. */
    private static final double UNEVEN = 30;
    /** Metres a small corner stands out of or back from level ground, and how much further from a steep face. */
    private static final double RELIEF = 1.5, STEEP_RELIEF = 6.5;
    /** The most a small corner is raised for every metre it is to stand out. */
    private static final double MOST_LIFT = 2.4;
    /**
     * The most that large corners rise per metre towards each other. Faces come out somewhat steeper than the lines
     * between their corners, and the small faces add to that; a height grid holds up to about 3.3.
     */
    private static final double STEEPEST = 1.9;
    /** Cells to either side whose corners can hold a large corner up or down. */
    private static final int NEAR = 2;
    /** Metres that edges and faces are bent sideways, so that they are not ruled lines. */
    private static final double BEND = 7;
    /** Metres between the samples of the spline, which rounds an edge over about twice as much. */
    private static final double KNOT = 3.3;
    /** From this spacing of the points on, the edges are left as they are: no rounding would be seen. */
    private static final double COARSE = 8;
    /** The share of the small faces in the steepness, little so that a large face reads as one piece. */
    private static final double SMALL_SHARE = 0.3;

    /** Slots of the sample cache: enough in a row for a row of points, and rows for the spline and some more. */
    private static final int ACROSS = 128, DOWN = 32;

    /** Metres between the samples of the steepness of the ground around, which reaches about twice as far as that. */
    private static final double WIDE = 14;
    /** Rise per metre from which a face counts no steeper there, or one wall would outweigh all the level ground by it. */
    private static final double WIDE_MOST = 1.2;
    private static final int WIDE_ACROSS = 64, WIDE_DOWN = 16;

    private static final int SUMMITS_SIDE = 32;

    private final Corner[] summits = new Corner[SUMMITS_SIDE * SUMMITS_SIDE];
    private final long[] summitKeys = new long[SUMMITS_SIDE * SUMMITS_SIDE];

    private final RockNoise noise;
    private final Detail detail;
    private final Lattice large, small;
    /** Metres between samples, or 0 if the points are taken as they are. */
    private final double knot;

    private final long[] sampled = new long[ACROSS * DOWN];
    private final double[] heights = new double[ACROSS * DOWN], slopes = new double[ACROSS * DOWN];
    private final long[] wideKeys = new long[WIDE_ACROSS * WIDE_DOWN];
    private final double[] wideSlopes = new double[WIDE_ACROSS * WIDE_DOWN];

    /** What {@link #moveTo} found: metres above the foot, and the rise per metre of the faces there. */
    double height, steepness;

    MountainFacets(RockNoise noise, Mass mass, Detail detail) {
        this.noise = noise;
        this.detail = detail;
        this.knot = detail.spacing < COARSE ? Math.max(KNOT, detail.spacing) : 0;
        this.large = new Lattice(LARGE, MOUNTAIN_CORNERS) {
            @Override
            Corner corner(long i, long j) {
                return limited(mass, this, i, j);
            }
        };
        this.small = new Lattice(SMALL, MOUNTAIN_FACES) {
            @Override
            Corner corner(long i, long j) {
                return chip(this, i, j);
            }
        };
        Arrays.fill(sampled, Long.MIN_VALUE);
        Arrays.fill(wideKeys, Long.MIN_VALUE);
    }

    void moveTo(double x, double z) {
        if (knot == 0) {
            sample(x, z);
            return;
        }
        double gx = x / knot, gz = z / knot;
        long i = (long) Math.floor(gx), j = (long) Math.floor(gz);
        double fx = gx - i, fz = gz - j;
        double sum = 0, steep = 0;
        for (int b = 0; b < 4; b++) {
            double across = weight(b, fz);
            for (int a = 0; a < 4; a++) {
                int slot = slot(i + a - 1, j + b - 1);
                double share = across * weight(a, fx);
                sum += share * heights[slot];
                steep += share * slopes[slot];
            }
        }
        height = sum;
        steepness = steep;
    }

    /** The mean rise per metre of the faces within some 25 m, the near ones counting most. Leaves what was found alone. */
    double steepnessAround(double x, double z) {
        double gx = x / WIDE, gz = z / WIDE;
        long i = (long) Math.floor(gx), j = (long) Math.floor(gz);
        double fx = gx - i, fz = gz - j, sum = 0;
        for (int b = 0; b < 4; b++) {
            double across = weight(b, fz);
            for (int a = 0; a < 4; a++) sum += across * weight(a, fx) * wideSlope(i + a - 1, j + b - 1);
        }
        return sum;
    }

    private double wideSlope(long i, long j) {
        int slot = (int) (i & WIDE_ACROSS - 1) + WIDE_ACROSS * (int) (j & WIDE_DOWN - 1);
        long key = key(i, j);
        if (wideKeys[slot] != key) {
            double keptHeight = height, keptSteepness = steepness;
            sample(i * WIDE, j * WIDE);
            wideSlopes[slot] = Math.min(steepness, WIDE_MOST);
            wideKeys[slot] = key;
            height = keptHeight;
            steepness = keptSteepness;
        }
        return wideSlopes[slot];
    }

    /** The share of sample {@code k} of a cubic spline, {@code t} of the way from sample 1 to sample 2. */
    static double weight(int k, double t) {
        double s = 1 - t;
        return switch (k) {
            case 0 -> s * s * s / 6;
            case 1 -> (3 * t * t * t - 6 * t * t + 4) / 6;
            case 2 -> (3 * s * s * s - 6 * s * s + 4) / 6;
            default -> t * t * t / 6;
        };
    }

    // ---- The faces --------------------------------------------------------

    /** Where the sample at column i and row j of the spline's grid is kept, worked out first if need be. */
    private int slot(long i, long j) {
        int slot = (int) (i & ACROSS - 1) + ACROSS * (int) (j & DOWN - 1);
        long key = key(i, j);
        if (sampled[slot] != key) {
            sample(i * knot, j * knot);
            heights[slot] = height;
            slopes[slot] = steepness;
            sampled[slot] = key;
        }
        return slot;
    }

    /** The faces themselves, edges and all. */
    private void sample(double x, double z) {
        double wx = x + BEND * noise.smooth(FACET_X, 90, x, z, detail);
        double wz = z + BEND * noise.smooth(FACET_Z, 90, x, z, detail);
        large.find(wx, wz);
        double sum = large.height, east = large.east, south = large.south;
        double shown = detail.shown(SMALL);
        if (shown > 0) {
            small.find(wx, wz);
            sum += shown * small.height;
            east += SMALL_SHARE * shown * small.east;
            south += SMALL_SHARE * shown * small.south;
        }
        height = sum;
        steepness = Math.hypot(east, south);
    }

    /**
     * A corner of the large faces, no more than {@link #STEEPEST} above or below those around it: halfway between the
     * highest ground that would keep to that and the lowest, so that summits and feet give way alike.
     */
    private Corner limited(Mass mass, Lattice lattice, long i, long j) {
        Corner own = summit(mass, lattice, i, j);
        double low = own.height, high = own.height;
        for (long b = j - NEAR; b <= j + NEAR; b++) {
            for (long a = i - NEAR; a <= i + NEAR; a++) {
                Corner other = summit(mass, lattice, a, b);
                double allowed = STEEPEST * Math.hypot(other.x - own.x, other.z - own.z);
                low = Math.min(low, other.height + allowed);
                high = Math.max(high, other.height - allowed);
            }
        }
        return new Corner(own.x, own.z, (low + high) / 2);
    }

    /** A corner before it is held to the others, kept as each is asked about many times. */
    private Corner summit(Mass mass, Lattice lattice, long i, long j) {
        int slot = (int) (i & SUMMITS_SIDE - 1) + SUMMITS_SIDE * (int) (j & SUMMITS_SIDE - 1);
        long key = key(i, j);
        if (summits[slot] == null || summitKeys[slot] != key) {
            summits[slot] = climb(mass, lattice, i, j);
            summitKeys[slot] = key;
        }
        return summits[slot];
    }

    /**
     * A corner of the large faces: moved uphill as far as its place allows, which brings it onto ridges and summits, so
     * that crests keep their height and become edges.
     */
    private Corner climb(Mass mass, Lattice lattice, long i, long j) {
        double reach = JITTER * lattice.spacing, step = reach / 2;
        double left = i * lattice.spacing - reach, top = j * lattice.spacing - reach;
        double fromX = lattice.placeX(i, j), fromZ = lattice.placeZ(i, j);
        double bestX = fromX, bestZ = fromZ, best = mass.at(fromX, fromZ);
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) {
                if (a == 0 && b == 0) continue;
                double x = Math.max(left, Math.min(left + 2 * reach, fromX + a * step));
                double z = Math.max(top, Math.min(top + 2 * reach, fromZ + b * step));
                double here = mass.at(x, z);
                if (here > best) {
                    best = here;
                    bestX = x;
                    bestZ = z;
                }
            }
        }
        double chance = 2 * noise.chance(MOUNTAIN_CORNERS_HEIGHT, i, j) - 1;
        return new Corner(bestX, bestZ, best + UNEVEN * chance);
    }

    /** A corner of the small faces, which stand out the more the steeper the large face under them is. */
    private Corner chip(Lattice lattice, long i, long j) {
        double x = lattice.placeX(i, j), z = lattice.placeZ(i, j);
        large.find(x, z);
        double steep = Math.hypot(large.east, large.south);
        double out = RELIEF + STEEP_RELIEF * smoothstep(0.6, 1.5, steep);
        double chance = 2 * noise.chance(MOUNTAIN_FACES_HEIGHT, i, j) - 1;
        // Mostly well out or well back, which makes clear edges. On a steep face it takes far more height to stand out
        // as far as on level ground
        chance = Math.copySign(Math.sqrt(Math.abs(chance)), chance);
        return new Corner(x, z, out * chance * Math.min(MOST_LIFT, Math.sqrt(1 + steep * steep)));
    }

    private static long key(long i, long j) {
        return i << 32 ^ j & 0xFFFFFFFFL;
    }

    private record Corner(double x, double z, double height) { }

    /** Four corners, and which of the two diagonals cuts them into triangles. */
    private record Cell(Corner a, Corner b, Corner c, Corner d, boolean fromB) { }

    /**
     * A square lattice with its corners pushed about, and each cell cut into two triangles. The cells cover the plane
     * without overlapping, so every point lies in one triangle.
     */
    private abstract class Lattice {

        private static final int SIDE = 32;

        final double spacing;
        private final int layer;
        private final Corner[] corners = new Corner[SIDE * SIDE];
        private final long[] cornerKeys = new long[SIDE * SIDE];
        private final Cell[] cells = new Cell[SIDE * SIDE];
        private final long[] cellKeys = new long[SIDE * SIDE];
        /** The triangle of the last point, which the next one is likely to be in as well. */
        private Corner first, second, third;

        /** What {@link #find} found: the height there and its rise per metre eastwards and southwards. */
        double height, east, south;

        Lattice(double spacing, int layer) {
            this.spacing = spacing;
            this.layer = layer;
        }

        abstract Corner corner(long i, long j);

        /** Where corner (i, j) lies before anything else moves it. Each way has its own layer. */
        double placeX(long i, long j) {
            return (i + JITTER * (2 * noise.chance(layer, i, j) - 1)) * spacing;
        }

        double placeZ(long i, long j) {
            return (j + JITTER * (2 * noise.chance(layer + 1, i, j) - 1)) * spacing;
        }

        void find(double x, double z) {
            // Strictly inside only: a point on an edge must not depend on which point came before it
            if (first != null && inside(first, second, third, x, z, 1e-6)) {
                plane(x, z);
                return;
            }
            long i = (long) Math.floor(x / spacing), j = (long) Math.floor(z / spacing);
            // The sides are not straight along the lattice, so the point may be in a neighbour of its square
            for (int k = 0; k < 9; k++) {
                Cell cell = cell(i + (k + 1) % 3 - 1, j + (k / 3 + 1) % 3 - 1);
                if (cell.fromB ? take(cell.a, cell.b, cell.d, x, z) || take(cell.b, cell.c, cell.d, x, z)
                               : take(cell.a, cell.b, cell.c, x, z) || take(cell.a, cell.c, cell.d, x, z)) {
                    return;
                }
            }
            throw new IllegalStateException("no face at " + x + ", " + z);
        }

        private boolean take(Corner a, Corner b, Corner c, double x, double z) {
            if (!inside(a, b, c, x, z, -1e-6)) return false;
            first = a;
            second = b;
            third = c;
            plane(x, z);
            return true;
        }

        private void plane(double x, double z) {
            double bx = second.x - first.x, bz = second.z - first.z, bh = second.height - first.height;
            double cx = third.x - first.x, cz = third.z - first.z, ch = third.height - first.height;
            double area = bx * cz - bz * cx;
            east = (bh * cz - bz * ch) / area;
            south = (bx * ch - bh * cx) / area;
            height = first.height + east * (x - first.x) + south * (z - first.z);
        }

        private Cell cell(long i, long j) {
            int slot = (int) (i & SIDE - 1) + SIDE * (int) (j & SIDE - 1);
            long key = key(i, j);
            if (cells[slot] == null || cellKeys[slot] != key) {
                Corner a = kept(i, j), b = kept(i + 1, j), c = kept(i + 1, j + 1), d = kept(i, j + 1);
                cells[slot] = new Cell(a, b, c, d, fromB(a, b, c, d));
                cellKeys[slot] = key;
            }
            return cells[slot];
        }

        private Corner kept(long i, long j) {
            int slot = (int) (i & SIDE - 1) + SIDE * (int) (j & SIDE - 1);
            long key = key(i, j);
            Corner corner = corners[slot];
            if (corner == null || cornerKeys[slot] != key) {
                // Worked out before it is stored: it may ask another lattice
                corner = corner(i, j);
                corners[slot] = corner;
                cornerKeys[slot] = key;
            }
            return corner;
        }

        /**
         * Whether to cut from b to d rather than from a to c. The bolder of the two is the one along the higher line,
         * which keeps a ridge running across the cell; a cut that would make a sliver or leave the cell is not taken.
         */
        private boolean fromB(Corner a, Corner b, Corner c, Corner d) {
            double least = 0.15 * spacing * spacing;
            double alongAc = Math.min(area(a, b, c), area(a, c, d));
            double alongBd = Math.min(area(a, b, d), area(b, c, d));
            if (alongAc < least || alongBd < least) return alongBd > alongAc;
            double steepAc = Math.max(gradient(a, b, c), gradient(a, c, d));
            double steepBd = Math.max(gradient(a, b, d), gradient(b, c, d));
            if (Math.max(steepAc, steepBd) > STEEPEST * 1.2) return steepBd < steepAc;
            return b.height + d.height > a.height + c.height;
        }
    }

    /** Twice the area of a triangle, negative if its corners go round the wrong way. */
    private static double area(Corner a, Corner b, Corner c) {
        return (b.x - a.x) * (c.z - a.z) - (b.z - a.z) * (c.x - a.x);
    }

    private static double gradient(Corner a, Corner b, Corner c) {
        double bx = b.x - a.x, bz = b.z - a.z, bh = b.height - a.height;
        double cx = c.x - a.x, cz = c.z - a.z, ch = c.height - a.height;
        return Math.hypot(bh * cz - bz * ch, bx * ch - bh * cx) / Math.abs(bx * cz - bz * cx);
    }

    private static boolean inside(Corner a, Corner b, Corner c, double x, double z, double margin) {
        return side(a, b, x, z) >= margin && side(b, c, x, z) >= margin && side(c, a, x, z) >= margin;
    }

    private static double side(Corner from, Corner to, double x, double z) {
        return (to.x - from.x) * (z - from.z) - (to.z - from.z) * (x - from.x);
    }
}
