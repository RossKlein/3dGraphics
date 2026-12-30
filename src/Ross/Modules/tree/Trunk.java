package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

import java.util.SplittableRandom;

/**
 * The trunk of a jungle giant: a slightly bent and fluted column that spreads into buttresses. It is cut into as many
 * sectors as it has buttresses, each with its bark laid out from the ridge of its buttress, so that the grain follows
 * the spread and the seams lie in the hollows between.
 */
final class Trunk {

    private static final int    SECTORS = 7;
    private static final double BASE = 1.12, TOP = .30;
    /** Steps from the ridge of a buttress to the hollow beside it. */
    private static final int    HALF = 14;
    private final double[] ridge = new double[SECTORS], reach = new double[SECTORS], high = new double[SECTORS];
    /** The way it bends and leans, and the way it sways. */
    final double           lean;
    private final double   swing;
    private final int      seed;
    private final Growth   growth;
    /** Metres to where it goes over into the topmost limb. */
    final double height;

    Trunk(Growth growth, SplittableRandom random) {
        this.growth = growth;
        this.height = growth.height();
        double first = random.nextDouble(2 * Math.PI);
        for (int i = 0; i < SECTORS; i++) {
            ridge[i] = first + (i + random.nextDouble(-.24, .24)) * 2 * Math.PI / SECTORS;
            reach[i] = random.nextDouble(1.7, 3.8);
            high[i]  = 1.4 + .95 * reach[i] + random.nextDouble(-.3, .5);
            reach[i] *= growth.foot();
            high[i]  *= growth.foot();
        }
        lean  = random.nextDouble(2 * Math.PI);
        swing = random.nextDouble(2 * Math.PI);
        seed  = random.nextInt();
    }

    /** Its middle at a height. */
    V axis(double h) {
        double t = Math.max(0, h) / height, much = growth.size * growth.bend;
        double bow = 1.5 * much * Math.sin(Math.PI * t) * t, sway = .45 * much * Math.sin(2 * Math.PI * t);
        bow += growth.lean * height * t * (1 - .3 * t);
        return new V(bow * Math.cos(lean) + sway * Math.cos(swing), h, bow * Math.sin(lean) + sway * Math.sin(swing));
    }

    /** Its radius at a height, buttresses left out. */
    double core(double h) {
        return growth.girth() * (TOP * growth.top + (BASE - TOP * growth.top) * Math.pow(1 - Math.max(0, Math.min(1, h / height)), .9));
    }

    /** Where the ridge of each buttress runs out into the ground, and which way. */
    V[] roots(double h) {
        V[] out = new V[SECTORS];
        for (int i = 0; i < SECTORS; i++) out[i] = surface(i, 0, h);
        return out;
    }

    /** Its surface at a height, seen from its middle towards an azimuth. */
    V surface(double azimuth, double h) {
        for (int i = 0; i < SECTORS; i++) {
            double off = Math.IEEEremainder(azimuth - angle(i, 0, h), 2 * Math.PI);
            double wide = off < 0 ? -(angle(i, -1, h) - angle(i, 0, h)) : angle(i, 1, h) - angle(i, 0, h);
            if (Math.abs(off) <= wide + 1e-9) return surface(i, off / wide, h);
        }
        return surface(0, 0, h);
    }

    /** @param across -1 to 1: from the hollow on one side of a buttress over its ridge to that on the other */
    private double angle(int sector, double across, double h) {
        int    next = sector + (across < 0 ? -1 : 1), at = Math.floorMod(next, SECTORS);
        double beside = ridge[at] + (next < 0 ? -2 : next >= SECTORS ? 2 : 0) * Math.PI;
        return ridge[sector] + Math.abs(across) * (beside - ridge[sector]) / 2 + growth.twist * Math.max(0, h) / height;
    }

    private V surface(int sector, double across, double h) {
        double a = angle(sector, across, h), core = core(h), up = h / high[sector];
        double spread = Math.exp(-1.7 * Math.max(-.25, up)) * reach[sector];
        // a thin wall at the ground, that grows broad as it runs into the column
        double wall  = .20 + .34 * smooth(0, 1.5, up), square = across / wall;
        double fin   = spread * Math.exp(-square * square) * (1 - across * across) * (1 - across * across);
        double flute = core * (.13 * (1 - across * across) - .06) * (1 - .6 * h / height) * growth.furrows;
        double lumps = .10 * Math.min(1.3, .4 + .6 * growth.furrows) * core * Noise.fbm((float) (a / (2 * Math.PI)), (float) (h / 32), 5, 20, 4, .5f, seed);
        double r     = core + fin + flute + lumps;
        V      middle = axis(h);
        return new V(middle.x() + r * Math.cos(a), h, middle.z() + r * Math.sin(a));
    }

    void mesh(TreeMesh mesh) { mesh(mesh, HALF, 1); }

    /**
     * @param half   steps from the ridge of a buttress to the hollow beside it
     * @param higher how many times further apart its rings are than usual
     */
    void mesh(TreeMesh mesh, int half, double higher) {
        int      wide = 2 * half + 1, first = -1;
        double[] offset = new double[SECTORS];
        for (int i = 0; i < SECTORS; i++) offset[i] = 1.37 * i;
        for (double h = -.7; h < height + .01; h = next(h, higher)) {
            // metres of surface from each ridge to its hollows
            double[][] along = new double[SECTORS][wide];
            V[][]      at    = new V[SECTORS][wide];
            for (int i = 0; i < SECTORS; i++) {
                for (int k = 0; k < wide; k++) at[i][k] = surface(i, across(k, half), h);
                for (int k = half + 1; k < wide; k++) along[i][k] = along[i][k - 1] + at[i][k].to(at[i][k - 1]);
                for (int k = half - 1; k >= 0; k--)   along[i][k] = along[i][k + 1] - at[i][k].to(at[i][k + 1]);
            }
            int now = mesh.vertexCount();
            for (int i = 0; i < SECTORS; i++) {
                int before = Math.floorMod(i - 1, SECTORS), after = (i + 1) % SECTORS;
                for (int k = 0; k < wide; k++) {
                    double x = across(k, half), s = along[i][k];
                    double other = k > half ? offset[after] + along[after][0] - (along[i][wide - 1] - s)
                                            : offset[before] + along[before][wide - 1] + (s - along[i][0]);
                    int    edge  = Math.min(k, wide - 1 - k);
                    double blend = edge == 0 ? .5 : half < HALF ? 0 : edge == 1 ? .28 : edge == 2 ? .1 : 0;
                    double low   = Math.exp(-1.2 * Math.max(0, h) / high[i]);
                    double open  = 1 - .62 * low * smooth(.15, .95, Math.abs(x)) - .10 * smooth(.6, 1, Math.abs(x));
                    mesh.vertex(at[i][k], normal(i, x, h), offset[i] + s, h, other, blend, open);
                }
            }
            if (first >= 0) {
                for (int i = 0; i < SECTORS; i++) {
                    for (int k = 0; k < wide - 1; k++) mesh.quad(first + i * wide + k, now - first);
                }
            }
            first = now;
        }
    }

    private double next(double h, double higher) {
        double next = h + (h < 5 * growth.foot() ? .14 : .30 * Math.max(1, height / 45)) * higher;
        // wide steps would end well short of the top
        return higher > 1 && h < height - .02 ? Math.min(next, height) : next;
    }

    /** Steps are close together on the ridge, where the wall is thin. */
    private static double across(int k, int half) {
        double t = (k - half) / (double) half;
        return Math.signum(t) * Math.pow(Math.abs(t), 1.6);
    }

    private V normal(int sector, double across, double h) {
        double e = .015, a = Math.max(-1, across - e), b = Math.min(1, across + e);
        V round = surface(sector, b, h).minus(surface(sector, a, h));
        V up    = surface(sector, across, h + .03).minus(surface(sector, across, h - .03));
        V n     = up.cross(round).unit();
        V out   = surface(sector, across, h).minus(axis(h));
        return n.dot(out) < 0 ? n.times(-1) : n;
    }

    private static double smooth(double from, double to, double x) {
        double t = Math.max(0, Math.min(1, (x - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}