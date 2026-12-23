package Ross.Modules.rock;

import static Ross.Modules.rock.RockRelief.hash;
import static Ross.Modules.rock.RockRelief.mix;
import static Ross.Modules.rock.RockRelief.noise3;
import static Ross.Modules.rock.RockRelief.smooth;

/**
 * The big form of a rock, before any relief: how many metres a point is inside it, positive inside. Also says which box
 * to sample, where the relief should die out, and how far the layers are moved.
 *
 * <p>{@link #inside} leaves the layer shift in the instance, so one instance serves one thread.
 */
abstract class RockShape {

    /** Rounding of the edges of the box that closes a wall, per metre of its size. */
    private static final double HULL_ROUNDING = .16;
    /** Width of the fillet between a wall and that box, per metre of size. */
    private static final double HULL_FILLET = .1;
    /** Room the box around a wall leaves beyond the reach of the relief, per metre of size. */
    private static final double WALL_MARGIN = .06;

    // the box that holds the whole rock, relief included
    final double minX, minY, minZ;
    final double maxX, maxY, maxZ;

    private RockShape(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    static RockShape of(RockSettings settings) {
        return switch (settings.shape()) {
            case STACK   -> Stack.of(settings);
            case BOULDER -> Boulder.of(settings);
            case OUTCROP -> Outcrop.of(settings);
            case CLIFF   -> Cliff.of(settings);
        };
    }

    /** Metres inside the shape at a point, negative outside. */
    abstract double inside(double x, double y, double z);

    /** How much of the relief remains at a point, 1 for all of it. */
    double fade(double x, double y) {
        return 1;
    }

    /** How far up or down the layers lie at the point of the last {@link #inside}. */
    double shift() {
        return 0;
    }

    /** Relief fading out towards the sides and foot of a wall of the given width. */
    private static double borderFade(double fade, double width, double x, double y) {
        return fade < .01 ? 1 : smooth(0, fade, Math.min(width / 2 - Math.abs(x), y + fade * .3));
    }

    /** Joins two shapes with a soft fillet k metres wide. */
    private static double blendMax(double a, double b, double k) {
        double t = Math.max(k - Math.abs(a - b), 0) / k;
        return Math.max(a, b) + t * t * k / 4;
    }

    // ---------- closing a wall ----------

    /**
     * Trims a wall to a box with rounded edges, so that it is solid stone with a back, sides and a foot rather than a
     * front alone. The box is open towards +z, where the wall's own form is the surface.
     *
     * @param form metres inside the wall
     * @param back z of the back of the box
     */
    private static double closed(double form, double x, double y, double z, double width, double back, double size) {
        // far above the rock: the top is cut separately, with an uneven rim
        double top = size * 2;
        double hull = insideRoundedBox(x, y, z, width / 2, top, back, size * HULL_ROUNDING);
        return blendMin(form, hull, size * HULL_FILLET);
    }

    /** Metres inside the box from -halfWidth to halfWidth, from 0 to top and from back to endlessly far in z. */
    private static double insideRoundedBox(double x, double y, double z, double halfWidth, double top, double back,
                                           double radius) {
        // how far beyond each side of the box that is smaller by the radius all round
        double a = Math.abs(x) - halfWidth + radius, b = Math.max(-y, y - top) + radius, c = back - z + radius;
        double outA = Math.max(a, 0), outB = Math.max(b, 0), outC = Math.max(c, 0);
        double nearest = Math.max(Math.max(a, b), c);
        return radius - Math.sqrt(outA * outA + outB * outB + outC * outC) - Math.min(nearest, 0);
    }

    /** Keeps what two shapes share, with a soft edge k metres wide. */
    private static double blendMin(double a, double b, double k) {
        return -blendMax(-a, -b, k);
    }

    // ---------- one boulder ----------

    /** A ball, stretched to its three half widths, with flat faces cut into it. */
    private static final class Chunk {

        private static final int FACES = 15;

        final double ax, ay, az;
        private final double smallest;
        private final double sharpness;
        /** Direction and distance of each flat face, four numbers per face. */
        private final double[] faces = new double[FACES * 4];

        Chunk(double ax, double ay, double az, int seed, double round) {
            this.ax        = ax;
            this.ay        = ay;
            this.az        = az;
            this.smallest  = Math.min(Math.min(ax, ay), az);
            this.sharpness = mix(34, 5, round);
            for (int i = 0; i < FACES; i++) {
                double v = 1 - 2 * (i + .5) / FACES;
                double a = i * 2.39996 + hash(i, 1, 0, seed) * 1.6;
                double r = Math.sqrt(1 - v * v);
                faces[i * 4]     = StrictMath.cos(a) * r;
                faces[i * 4 + 1] = v;
                faces[i * 4 + 2] = StrictMath.sin(a) * r;
                faces[i * 4 + 3] = .72 + .26 * hash(i, 2, 0, seed);
            }
        }

        /**
         * Metres inside, for a point measured from the centre.
         *
         * @param floor values below this do not matter to the caller, so a rough one will do
         */
        double inside(double px, double py, double pz, double floor) {
            double x = px / ax, y = py / ay, z = pz / az, q = Math.sqrt(x * x + y * y + z * z);
            if (q > 2) return (1 - q) * smallest;

            double[] c = faces;
            double top = -9, sum = 0;
            for (int i = 0; i < FACES * 4; i += 4) {
                double d = c[i] * x + c[i + 1] * y + c[i + 2] * z - c[i + 3];
                if (d > top) top = d;
            }
            if (-top * smallest < floor) return -top * smallest;   // too deep behind other rock to matter

            for (int i = 0; i < FACES * 4; i += 4) {
                double d = sharpness * (c[i] * x + c[i + 1] * y + c[i + 2] * z - c[i + 3] - top);
                if (d > -12) sum += StrictMath.exp(d);
            }
            return -(top + StrictMath.log(sum) / sharpness) * smallest;
        }
    }

    // ---------- stack ----------

    /** Rows of overlapping outcrops, bigger and further forward at the bottom, on a sloping back wall. */
    private static final class Stack extends RockShape {

        /** How far behind the back wall the stone ends, per metre of size. */
        private static final double BACK_THICKNESS = .15;

        /** One boulder of the stack: where it is, how it is turned and how far its layers are moved. */
        private record Part(double x, double y, double z, Chunk chunk, double cos, double sin, double shift) { }

        private final Part[] parts;
        private final double width;
        private final double size;
        private final double back;
        private final double deep;
        private final double hullBack;
        private final double merge;
        private final double fadeWidth;
        private double shift;

        private Stack(RockSettings settings, Part[] parts, double width, double deep, double merge,
                      double front, double hullBack, double reach, double margin) {
            super(-width / 2 - margin, -margin, hullBack - margin,
                    width / 2 + margin, settings.size() + reach * .5 + .5, front + reach + merge * .3);
            this.parts     = parts;
            this.width     = width;
            this.size      = settings.size();
            this.back      = settings.back();
            this.deep      = deep;
            this.hullBack  = hullBack;
            this.merge     = merge;
            this.fadeWidth = settings.fade();
        }

        static Stack of(RockSettings settings) {
            double size = settings.size(), width = size * 1.45;
            int rows = (int) Math.max(2, Math.round(Math.sqrt(settings.count() / 1.5)));
            Part[] parts = new Part[settings.count()];
            int seed = settings.seed(), left = settings.count();

            for (int row = 0, i = 0; row < rows; row++) {
                int columns = (int) Math.round((double) left / (rows - row));
                left -= columns;
                double cellWidth = width / columns, cellHeight = size / rows;
                for (int column = 0; column < columns; column++, i++) {
                    double grow = .62 + .3 * random(i, 1, seed);
                    double ax = cellWidth * grow * 1.02;
                    double ay = cellHeight * (.62 + .34 * random(i, 2, seed));
                    double az = Math.min(ax, ay * 1.3) * (.75 + .5 * random(i, 3, seed));
                    double turn = (random(i, 4, seed) - .5) * .5;
                    double y = (row + .45 + .3 * (random(i, 5, seed) - .5)) * cellHeight;
                    double x = (column + .5 + (row % 2 != 0 ? .25 : -.25) + .35 * (random(i, 6, seed) - .5))
                            * cellWidth - width / 2;
                    double z = -settings.back() * y / size + az * .5 * (random(i, 7, seed) - .75);
                    parts[i] = new Part(x, y, z, new Chunk(ax, ay, az, seed * 13 + i, settings.round()),
                            StrictMath.cos(turn), StrictMath.sin(turn),
                            (random(i, 8, seed) - .5) * 2 * settings.shift());
                }
            }

            double front = Double.NEGATIVE_INFINITY, thickest = Double.NEGATIVE_INFINITY;
            for (Part p : parts) {
                front    = Math.max(front, p.z() + p.chunk().az * 1.1);
                thickest = Math.max(thickest, p.chunk().az);
            }
            double deep = thickest * .35, reach = RockRelief.reach(settings);
            return new Stack(settings, parts, width, deep, Math.max(.02, settings.merge()), front,
                    -settings.back() - deep - size * BACK_THICKNESS, reach, reach + WALL_MARGIN * size);
        }

        private static double random(int i, int j, int seed) {
            return hash(i, j, 21, seed);
        }

        @Override
        double inside(double x, double y, double z) {
            double b = -back * y / size - deep - z, layerShift = 0, k = merge;
            for (Part p : parts) {
                double dx = x - p.x, dy = y - p.y;
                if (Math.abs(dx) > p.chunk.ax * 2.2 || Math.abs(dy) > p.chunk.ay * 2.4) continue;
                double d = p.chunk.inside(dx * p.cos + dy * p.sin, dy * p.cos - dx * p.sin, z - p.z, b - k * 3);
                if (d < b - k * 3) continue;
                double e = StrictMath.exp(Math.min(30, (d - b) / k * 3));
                layerShift = (layerShift + p.shift * e) / (1 + e);
                b = blendMax(b, d, k);
            }
            shift = layerShift;
            return closed(b, x, y, z, width, hullBack, size);
        }

        @Override
        double fade(double x, double y) {
            return borderFade(fadeWidth, width, x, y);
        }

        @Override
        double shift() {
            return shift;
        }
    }

    // ---------- cliff ----------

    /** One upright wall, slightly uneven, that may lean. */
    private static final class Cliff extends RockShape {

        private final int    seed;
        private final double width;
        private final double size;
        private final double depth;
        private final double lean;
        private final double fadeWidth;

        private Cliff(RockSettings settings, double width, double depth, double reach, double margin) {
            super(-width / 2 - margin, -margin, -depth - margin,
                    width / 2 + margin, settings.size() + reach * .5 + .5,
                    reach + settings.size() * .06 + Math.max(0, settings.lean()) * settings.size() * .35);
            this.seed      = settings.seed();
            this.width     = width;
            this.size      = settings.size();
            this.depth     = depth;
            this.lean      = settings.lean();
            this.fadeWidth = settings.fade();
        }

        static Cliff of(RockSettings settings) {
            double size = settings.size(), reach = RockRelief.reach(settings);
            return new Cliff(settings, size * 1.35, size * .5, reach, reach + WALL_MARGIN * size);
        }

        @Override
        double inside(double x, double y, double z) {
            double face = lean * y * .35 - z + size * .05 * noise3(x / size * 2.2, 3, y / size * .8, seed + 90);
            return closed(face, x, y, z, width, -depth, size);
        }

        @Override
        double fade(double x, double y) {
            return borderFade(fadeWidth, width, x, y);
        }
    }

    // ---------- boulder ----------

    private static final class Boulder extends RockShape {

        private final Chunk chunk;

        private Boulder(Chunk chunk, double margin) {
            super(-chunk.ax - margin, -chunk.ay * .3 - margin, -chunk.az - margin,
                    chunk.ax + margin, chunk.ay * 1.7 + margin, chunk.az + margin);
            this.chunk = chunk;
        }

        static Boulder of(RockSettings settings) {
            int seed = settings.seed();
            double a = settings.size() / 2;
            double ay = a * (.68 + .2 * hash(1, 1, 1, seed)), az = a * (.75 + .2 * hash(2, 1, 1, seed));
            return new Boulder(new Chunk(a, ay, az, seed, settings.round()),
                    RockRelief.reach(settings) + .05 * settings.size());
        }

        @Override
        double inside(double x, double y, double z) {
            return chunk.inside(x, y - chunk.ay * .7, z, -1e9);
        }
    }

    // ---------- outcrop ----------

    /** A large boulder with smaller ones around it. */
    private static final class Outcrop extends RockShape {

        private static final int PARTS = 6;
        /** How far below the ground the flat foot lies, per metre of size. */
        private static final double FOOT_DEPTH = .12;

        private record Part(double x, double y, double z, Chunk chunk) { }

        private final Part[] parts;
        private final double foot;

        private Outcrop(Part[] parts, double size, double margin) {
            super(-size * .62 - margin, -FOOT_DEPTH * size - margin, -size * .45 - margin,
                    size * .62 + margin, size * .68 + margin, size * .45 + margin);
            this.parts = parts;
            this.foot  = FOOT_DEPTH * size;
        }

        static Outcrop of(RockSettings settings) {
            int seed = settings.seed();
            double size = settings.size();
            Part[] parts = new Part[PARTS];
            for (int i = 0; i < PARTS; i++) {
                double f = i != 0 ? .28 + .3 * random(i, 1, seed) : .5;
                double a = i * 1.05 + random(i, 2, seed);
                double x = i != 0 ? StrictMath.cos(a) * size * .34 : 0;
                double z = i != 0 ? StrictMath.sin(a) * size * .22 : 0;
                Chunk chunk = new Chunk(size * f * (.6 + .3 * random(i, 3, seed)),
                        size * f * (.6 + .4 * random(i, 4, seed)),
                        size * f * (.5 + .25 * random(i, 5, seed)),
                        seed * 7 + i, settings.round());
                parts[i] = new Part(x, size * f * .28, z, chunk);
            }
            return new Outcrop(parts, size, RockRelief.reach(settings) + .06 * size);
        }

        private static double random(int i, int j, int seed) {
            return hash(i, j, 9, seed);
        }

        @Override
        double inside(double x, double y, double z) {
            double b = -1e9;
            for (Part p : parts) {
                double d = p.chunk.inside(x - p.x, y - p.y, z - p.z, b);
                if (d > b) b = d;
            }
            return Math.min(b, y + foot);
        }
    }
}
