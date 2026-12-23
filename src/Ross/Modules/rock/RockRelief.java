package Ross.Modules.rock;

/**
 * The rock noise: how far to push the surface of a {@link RockShape} outward at a point, for bulges, layers, fractures,
 * blocks and grain. Also the hashing and gradient noise it is made of, which the shapes use too.
 *
 * <p>Waves and exponentials here and in the shapes use {@link StrictMath}, so that a seed gives the same rock on every
 * machine.
 *
 * <p>{@link #offset} keeps scratch and leaves its by-products in the instance, so one instance serves one thread.
 */
final class RockRelief {

    /** The sixteen directions of the gradient noise, three numbers each. Never written to. */
    private static final double[] GRADIENTS = {
             1,  1,  0,  -1,  1,  0,   1, -1,  0,  -1, -1,  0,
             1,  0,  1,  -1,  0,  1,   1,  0, -1,  -1,  0, -1,
             0,  1,  1,   0, -1,  1,   0,  1, -1,   0, -1, -1,
             1,  1,  0,  -1,  1,  0,   0, -1,  1,   0, -1, -1};

    private final int    seed;
    private final double bulge;
    private final double bulgeSize;
    private final double layer;
    private final double layerSize;
    private final double block;
    private final double blockSize;
    private final double crackWidth;
    private final double crackDepth;
    private final double grain;
    private final double grainSize;
    private final double tiltCos;
    private final double tiltSin;
    private final boolean jointed;
    private final boolean far;
    /** A single boulder much higher than wide, which must not be cut back below its own top. */
    private final boolean pillar;
    /** The number of the bed that lies at the middle of a pillar. */
    private final double  middleBed;

    // the block that the last call of cells() found
    private int    cellId;
    private double cellEdge;
    private double cellOpen;
    /** From the middle of that block to the point, in blocks. */
    private double cellX;
    private double cellZ;

    // by-products of the last call of offset(), for colouring
    private double tone  = .5;
    private double crack = 0;

    /** Single boulders higher than this share of their width are pillars. */
    private static final double PILLAR = 1.2;

    /**
     * @param crackWidth in place of the one in the settings, as a grid cannot show cracks thinner than its cells
     * @param far        for the coarse sample behind the far levels, which keeps only the clefts that show from there
     */
    RockRelief(RockSettings settings, double crackWidth, boolean far) {
        RockSettings.Relief r = settings.relief();
        this.seed       = settings.seed();
        this.bulge      = r.bulge();
        this.bulgeSize  = r.bulgeSize();
        this.layer      = r.layer();
        this.layerSize  = r.layerSize();
        this.block      = r.block();
        this.blockSize  = r.blockSize();
        this.crackWidth = crackWidth;
        this.crackDepth = r.crackDepth();
        this.grain      = r.grain();
        this.grainSize  = r.grainSize();
        this.jointed    = r.jointed();

        double tilt = r.tilt() * Math.PI / 180;
        this.tiltCos = StrictMath.cos(tilt);
        this.tiltSin = StrictMath.sin(tilt);

        double tall = settings.body().tall();
        this.far       = far;
        this.pillar    = settings.shape() == RockSettings.Shape.BOULDER && tall > PILLAR;
        this.middleBed = settings.size() * tall * .35 * tiltCos / layerSize;
    }

    /** No point farther than this from the surface of the shape can be moved across it. */
    static double reach(RockSettings settings) {
        RockSettings.Relief r = settings.relief();
        double blocks = r.jointed() ? 3 : 1.8;
        return r.bulge() + r.layer() + r.block() * blocks + r.crackDepth() * 1.2 + r.grain() * 2;
    }

    /** Of the point of the last {@link #offset}: 0 for soft dark layers to 1 for hard light ones. */
    double tone() { return tone; }

    /** Of the point of the last {@link #offset}: 0 on open faces to 1 deep in a crack. */
    double crack() { return crack; }

    // ---------- the rock noise ----------

    /** Metres to push the surface outward at a point. */
    double offset(double x, double y, double z) {
        if (jointed) return jointedOffset(x, y, z);
        int s = seed;

        // 0. bend space a little, so layers and cracks are never perfectly straight
        double bend = bulgeSize, amount = bend * .12;
        double bendX = x / bend * 1.7, bendY = y / bend * 1.7, bendZ = z / bend * 1.7;
        double wx = x + amount * noise3(bendX, bendY, bendZ, s + 11);
        double wy = y + amount * .7 * noise3(bendX, bendY, bendZ, s + 12);
        double wz = z + amount * noise3(bendX, bendY, bendZ, s + 13);

        // 1. big shapes: bulges and gullies (stretched upward)
        double out = bulge * noise3(x / bulgeSize, y / bulgeSize * .55, z / bulgeSize, s + 1);

        // 2. layers: tilted bands, each with its own hardness and thickness
        double up = wy * tiltCos + wx * tiltSin * .8 + wz * tiltSin * .6, u = (wx * tiltCos - wy * tiltSin), v = wz;
        double b = up / layerSize;
        b += .3 * StrictMath.sin(b * 1.9 + s) + .15 * StrictMath.sin(b * 4.3 + s * 2);
        int k = (int) Math.floor(b);
        double fr = b - k, bed = Math.min(fr, 1 - fr) * layerSize;
        // thick packs of layers share some hardness
        double hard = mix(hash(k, 3, 0, s + 2), hash(Math.floorDiv(k, 4), 3, 1, s + 2), .4);
        // some layer lines are tight, some gape
        double bedOpen = smooth(.25, .8, hash(fr < .5 ? k : k + 1, 8, 0, s + 2));

        // 3a. big fractures: whole buttresses stand forward or fall back
        double size = blockSize;
        cells(u / (size * 3.3) + 7, v / (size * 3.3), s + 80 + Math.floorDiv(k, 11));
        double w = crackWidth, bigEdge = cellEdge * size * 3.3;
        double big = (hash(cellId, 6, 0, s) - .5) * smooth(0, w * 2.5, bigEdge);

        // 3b. blocks: cracks split each layer; two layers in a row share the same cracks
        cells(u / size, v / size, s + 40 + (k >> 1));
        double joint = cellEdge * size;
        double r = hash(cellId, k, 5, s + 3) * 2 - 1, step = r * Math.abs(r);   // most blocks sit nearly flush, a few stick out
        double face = layer * (hard - .5) * 2 + block * (step + big * 1.6);
        double besideBed = smooth(0, w, bed), besideJoint = smooth(0, w, joint), besideBig = smooth(0, w * 2.5, bigEdge);
        double cut = Math.max(Math.max((1 - besideBed) * bedOpen, (1 - besideJoint) * smooth(.3, .9, cellOpen)),
                (1 - besideBig) * 1.2);
        out += mix(layer * (hard - .5) * 2 + block * big * 1.6, face, Math.min(besideBed, besideJoint))
                - crackDepth * cut;

        // 4. grain: small lumps, stronger on soft layers
        double g = grainSize;
        out += grain * (1.3 - .6 * hard) * (noise3(x / g, y / g, z / g, s + 6)
                + .5 * noise3(x / g * 2.1, y / g * 2.1, z / g * 2.1, s + 7));

        tone  = clamp01(hard * .6 + step * .2 + .2);
        crack = clamp01(cut * .8 + .5 * clamp01(-face / (layer + block + 1e-6)));
        return out;
    }

    // ---------- broken rock ----------

    /**
     * Rock that has come apart along its joints. Tilted beds, each harder or softer than the next, meet in sharp ledges;
     * every bed is split into blocks that stand forward or fall back, each with a flat face at its own slant; the joints
     * between them are narrow grooves. Nothing is blended, as it is the jumps that make the edges.
     */
    private double jointedOffset(double x, double y, double z) {
        int s = seed;
        // only a slight bend: joints are close to straight
        double bend = bulgeSize, amount = blockSize * .05;
        double wx = x + amount * noise3(x / bend * 2, y / bend * 2, z / bend * 2, s + 11);
        double wy = y + amount * .5 * noise3(x / bend * 2, y / bend * 2, z / bend * 2, s + 12);
        double wz = z + amount * noise3(x / bend * 2, y / bend * 2, z / bend * 2, s + 13);
        double up = wy * tiltCos + wx * tiltSin * .8 + wz * tiltSin * .6, u = wx * tiltCos - wy * tiltSin, v = wz;

        double b = up / layerSize;
        b += .3 * StrictMath.sin(b * 1.9 + s) + .15 * StrictMath.sin(b * 4.3 + s * 2);
        int k = (int) Math.floor(b);
        double fr = b - k, bed = Math.min(fr, 1 - fr) * layerSize;
        double hard = hash(k, 3, 0, s + 2);
        // few joints gape: clefts read as clefts only with quiet rock between them
        double bedOpen = smooth(.3, .6, hash(fr < .5 ? k : k + 1, 8, 0, s + 2));

        // joints run obliquely to the axes, so that they cross every side of the rock
        double p = u * .83 + v * .56, q = v * .83 - u * .56;

        // whole buttresses, across several beds
        double wide = blockSize * 2.6;
        cells(p / wide + 7, q / wide, s + 80 + (pillar ? 0 : Math.floorDiv(k, 4)));
        double big = hash(cellId, 6, 0, s) - .5, bigEdge = cellEdge * wide;

        // the joints of a pillar run all the way up it: blocks that differed from bed to bed would neck it
        int course = pillar ? 0 : k;
        cells(p / blockSize, q / blockSize, s + 40 + course);
        double joint = cellEdge * blockSize;
        double stand = hash(cellId, course, 5, s + 3) * 2 - 1;
        // the flat face of this block: a plane through the middle of it, at a slant of its own
        double slantP = hash(cellId, course, 6, s + 3) - .5, slantQ = hash(cellId, course, 7, s + 3) - .5;
        double slantUp = pillar ? 0 : hash(cellId, k, 8, s + 3) - .5;
        double face = block * (stand + 1.2 * (slantP * cellX + slantQ * cellZ) + .6 * slantUp * (fr - .5));
        // bounded, so that no bed is left far behind the one above it
        // a column of a pillar only ever falls back: standing forward, it would rise out of the top as a knob on a neck
        face = block * Math.max(-1.2, Math.min(pillar ? 0 : 1.2, face / block));

        double w = crackWidth;
        // from far off only the bed lines and the edges of the buttresses show, as wide shallow grooves
        double cut = far
                ? Math.max((1 - smooth(w * .3, w * 1.5, bed)) * bedOpen, 1 - smooth(w * .5, w * 1.8, bigEdge))
                : Math.max(Math.max((1 - smooth(w * .5, w, bed)) * bedOpen,
                                    (1 - smooth(w * .5, w, joint)) * smooth(.45, .7, cellOpen)),
                           (1 - smooth(w * .7, w * 1.6, bigEdge)) * .9);
        // each bed stands out or back a little, a step at every bed line; a pillar instead steps in bed by bed, as
        // beds taking turns would give it a waist
        double ledge = pillar
                ? layer * .6 * Math.max(-1.2, Math.min(1.2, middleBed - k - .4 * hard))
                : layer * (hard - .5);

        double out = bulge * noise3(x / bulgeSize, y / bulgeSize * .55, z / bulgeSize, s + 1)
                + ledge + face + block * (pillar ? Math.min(0, big) : big) * 1.6 - crackDepth * cut;
        // Here the grain is not lumps: near their edges pieces that size have come away, leaving a step each, without
        // which the face of a very large block looks like soap. This moves the cells on, so it comes last
        double near = grain > 0 ? 1 - smooth(grainSize * .6, grainSize * 1.2, Math.min(joint, bed)) : 0;
        if (near > 0) {
            cells(p / grainSize, q / grainSize, s + 60 + (int) Math.floor(up / grainSize));
            out -= grain * near * hash(cellId, 9, 0, s);
        }

        tone  = clamp01(.2 + hard * .55 + stand * .18);
        crack = clamp01(far ? cut * .7 : cut);
        return out;
    }

    /** 2D cells: which block is this point in, how far is the nearest crack, and how open is that crack? */
    private void cells(double x, double z, int s) {
        int i = (int) Math.floor(x), k = (int) Math.floor(z);
        double bx = 0, bz = 0, best = 99;
        int bi = 0, bk = 0;
        for (int a = -1; a < 2; a++) {
            for (int c = -1; c < 2; c++) {
                double px = i + a + .04 + .92 * hash(i + a, k + c, 1, s) - x;
                double pz = k + c + .04 + .92 * hash(i + a, k + c, 2, s) - z;
                double d = px * px + pz * pz;
                if (d < best) { best = d; bx = px; bz = pz; bi = i + a; bk = k + c; }
            }
        }
        double edge = 99;
        int neighbour = 0;
        for (int a = -2; a < 3; a++) {
            for (int c = -2; c < 3; c++) {
                if ((a == 0 && c == 0) || (a * a + c * c == 8)) continue;
                double px = bi + a + .04 + .92 * hash(bi + a, bk + c, 1, s) - x;
                double pz = bk + c + .04 + .92 * hash(bi + a, bk + c, 2, s) - z;
                double dx = px - bx, dz = pz - bz;
                double d = ((px + bx) * dx + (pz + bz) * dz) / (2 * Math.sqrt(dx * dx + dz * dz));
                if (d < edge) { edge = d; neighbour = idOfCell(bi + a, bk + c); }
            }
        }
        cellX    = -bx;
        cellZ    = -bz;
        cellId   = idOfCell(bi, bk);
        cellEdge = edge;
        cellOpen = hash(cellId ^ neighbour, 4, 4, s);
    }

    private static int idOfCell(int i, int k) {
        return (i * 7919) ^ (k * 104729);
    }

    // ---------- hashing and basic noise ----------

    /** Integers in, 0 to 1 out. */
    static double hash(int a, int b, int c, int s) {
        int h = (a * 374761393) ^ (b * 668265263) ^ (c * 1440662683) ^ (s * 1274126177);
        h = (h ^ (h >>> 13)) * 1274126177;
        h = (h ^ (h >>> 16)) * (int) 2246822519L;
        return Integer.toUnsignedLong(h ^ (h >>> 13)) / 4294967296.0;
    }

    static double clamp01(double t) {
        return t < 0 ? 0 : t > 1 ? 1 : t;
    }

    static double smooth(double a, double b, double x) {
        double t = clamp01((x - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Smooth 3D gradient noise, about -1 to 1. */
    static double noise3(double x, double y, double z, int s) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        x -= i;
        y -= j;
        z -= k;
        double u = fade5(x), v = fade5(y), w = fade5(z);
        int i1 = i + 1, j1 = j + 1, k1 = k + 1;
        double x1 = x - 1, y1 = y - 1, z1 = z - 1;
        return mix(mix(mix(corner(i, j, k, x, y, z, s), corner(i1, j, k, x1, y, z, s), u),
                       mix(corner(i, j1, k, x, y1, z, s), corner(i1, j1, k, x1, y1, z, s), u), v),
                   mix(mix(corner(i, j, k1, x, y, z1, s), corner(i1, j, k1, x1, y, z1, s), u),
                       mix(corner(i, j1, k1, x, y1, z1, s), corner(i1, j1, k1, x1, y1, z1, s), u), v), w);
    }

    /** Picks one of sixteen directions at a lattice corner. */
    private static double corner(int i, int j, int k, double x, double y, double z, int s) {
        int g = (int) (hash(i, j, k, s) * 16) * 3;
        return GRADIENTS[g] * x + GRADIENTS[g + 1] * y + GRADIENTS[g + 2] * z;
    }

    private static double fade5(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }
}
