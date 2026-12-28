package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

import java.util.SplittableRandom;

/** A palm: stems without branches, each with a head of fronds that are upright while young and hang when old. All of it follows from the seed. */
public final class PalmTree {

    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
    /** A tint that stands for withered, see {@link TreeMesh}. */
    private static final double WITHERED = 2;

    /** Stems with the palm's own bark; and fronds with their stalks and the nuts. */
    public final TreeMesh wood = new TreeMesh(), leaves = new TreeMesh();

    private final SplittableRandom random;
    private final Palm kind;
    private final int  layer;

    /** What it is made for. The dice fall the same in all versions, so everything stays in its place. */
    private final Detail detail;
    /** Which way a coconut palm leans, radians, or null for any. */
    private final Double leansTo;
    /** The upper end of a trunk that leans, from which the wind has to count, or null. */
    private V   head;
    private int fronds;

    /** One to be seen from close up. */
    public PalmTree(Palm kind, long seed) { this(kind, seed, null, Detail.NEAR); }

    PalmTree(Palm kind, long seed, Double leansTo, Detail detail) {
        this.detail  = detail;
        this.leansTo = leansTo;
        this.random = new SplittableRandom(seed);
        this.kind   = kind;
        this.layer  = LeafRecipe.layer(kind.frond, LeafRecipe.Sort.SPRAY);
        switch (kind) {
            case COCONUT -> coconut();
            case CANE    -> cane();
        }
    }

    private double range(double from, double to) { return random.nextDouble(from, to); }

    // ---- The kinds --------------------------------------------------------

    private void coconut() {
        double   length = range(30, 45), any = range(0, 2 * Math.PI), towards = leansTo == null ? any : leansTo, wanders = range(-.22, .22);
        // two in five sweep up from nearly level, the others only lean
        boolean  sweeps = random.nextInt(5) < 2;
        double   from = sweeps ? range(.22, .55) : range(.90, 1.32), to = range(1.36, 1.52), until = sweeps ? range(.55, .80) : range(.7, 1);
        int      n  = 48;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        at[0] = V.UP.times(-1.2);
        for (int i = 0; i <= n; i++) {
            double s = i / (double) n;
            radius[i] = .62 - .20 * s + .60 * Math.exp(-length * s / 2.4) + .10 * Math.max(0, (s - .95) / .05);
            // out of the ground it always comes steeply, or the end of its foot would show
            double steep = from + (to - from) * Noise.smooth(0, (float) until, (float) s), root = 1 - Noise.smooth(0, .09f, (float) s);
            if (i < n) at[i + 1] = at[i].plus(V.towards(towards + wanders * Math.sin(5 * s), steep + (1.5 - steep) * root), length / n);
        }
        Limb trunk = new Limb(at, radius);
        double offset = range(0, 4);
        int    uneven = random.nextInt();
        switch (detail) {
            case NEAR     -> trunk.mesh(wood, 16, offset, 0, .07, uneven);
            case MIDDLE   -> trunk.coarse(3).mesh(wood, 8, offset, 0, 0, 0);
            case FAR      -> trunk.coarse(5).mesh(wood, 5, offset, 0, 0, 0);
            case DISTANT  -> trunk.coarse(8).mesh(wood, 3, offset, 0, 0, 0);
            case FURTHEST -> trunk.coarse(12).mesh(wood, 3, offset, 0, 0, 0);
        }
        wood.stiffen();
        leaves.stiffen();

        V      top = head = trunk.point(1);
        double first = range(0, 2 * Math.PI), size = range(12.5, 15.5), tint = range(-.25, .20);
        int    count = 30 + random.nextInt(6);
        // still closed, straight up
        frond(new Frond(top, first, 1.45, .15, .62 * size, 1.25, 0, 0, .13, 1, tint + .4), 6, 2);
        for (int k = 0; k < count; k++) {
            double age = (k + .5) / count, a = first + GOLDEN * k + range(-.2, .2);
            V      foot = top.plus(V.towards(a, 0), .30).plus(V.UP, .7 - 1.6 * age);
            frond(new Frond(foot, a, 1.38 - 1.80 * Math.pow(age, 1.1) + range(-.14, .14), range(1.25, 2.0), size * (.80 + .20 * Math.min(1, 4 * age)) * range(.86, 1.08),
                    .40 - .40 * age, .7 + 1.0 * age, range(-.9, .9), .15, 1 - .35 * age, tint + range(-.15, .15) - .15 * age), 9, 4);
        }
        // dead ones against the trunk, and the dry sheaths of those that have fallen
        for (int k = 0; k < 1 + random.nextInt(3); k++) {
            double a = range(0, 2 * Math.PI);
            frond(new Frond(top.plus(V.towards(a, 0), .34).plus(V.UP, -1.1), a, range(-1.0, -.6), range(.4, .7), size * range(.65, .9), .1, 1.9, range(-.8, .8), .12, .7, WITHERED), 6, 4);
        }
        for (int k = 0; k < 7; k++) {
            double a = first + .5 + GOLDEN * k;
            Frond sheath = new Frond(top.plus(V.towards(a, 0), .36).plus(V.UP, range(-1.3, -.3)), a, range(.1, .9), range(.4, 1.2), range(1.8, 3.2), 1.1, 0, range(-.6, .6), .16, .8, WITHERED);
            if (detail.ordinal() <= Detail.MIDDLE.ordinal()) frond(sheath, 2, 2);
        }
        int bunches = 2 + random.nextInt(2);
        for (int b = 0; b < bunches; b++) {
            double a = first + 2 * Math.PI * b / bunches + range(-.4, .4);
            for (int k = 0; k < 7 + random.nextInt(5); k++) {
                nut(top.plus(V.towards(a + range(-.55, .55), 0), range(.65, 1.15)).plus(V.UP, -range(.8, 2.1)), range(.25, .32));
            }
        }
    }

    /** A thicket that has spread for years: some bunches of stems of all ages, and no two alike in size. */
    private void cane() {
        double grand = range(.65, 1.45), tint = range(-.2, .25), first = range(0, 2 * Math.PI);
        int    bunches = 3 + random.nextInt(3);
        for (int b = 0; b < bunches; b++) {
            V      middle = V.towards(first + 2 * Math.PI * b / bunches + range(-.6, .6), 0).times(b == 0 ? 0 : range(1.1, 3.0) * grand);
            double tall   = grand * (b == 0 ? 1 : range(.45, 1));
            int    stems  = 5 + random.nextInt(b == 0 ? 7 : 5);
            for (int k = 0; k < stems; k++) {
                double a = range(0, 2 * Math.PI), out = Math.sqrt(range(0, 1)), height = 10 * tall * (k == 0 ? 1 : .2 + .8 * Math.pow(range(0, 1), 1.4)) * range(.88, 1.1);
                // most stand nearly upright, and a few have been pushed far aside
                double lean = .05 + .16 * out + .55 * Math.pow(range(0, 1), 5);
                V      foot = middle.plus(V.towards(a, 0), .75 * grand * out), outward = foot.plus(V.towards(a, 0), .8);
                stem(foot, outward.unit(), height, lean, (.034 + .0048 * height) * range(.85, 1.15), tint);
            }
        }
        // shoots strewn about, some of them well outside
        for (int k = 0; k < 9 + random.nextInt(8); k++) {
            V at = V.towards(range(0, 2 * Math.PI), 0).times(3.9 * grand * Math.sqrt(range(.02, 1)));
            head(at.plus(V.UP, -.05), 3 + random.nextInt(4), range(1.1, 3.9) * Math.sqrt(grand), at.unit(), range(0, .35), tint + .12);
        }
    }

    /** One cane and its head. @param way it leans to, by {@code lean} metres to a metre of its height */
    private void stem(V foot, V way, double height, double lean, double thick, double tint) {
        int      n  = 10;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        V        side = way.cross(V.UP);
        double   bow = range(-.05, .05) * height;
        for (int i = 0; i <= n; i++) {
            double s = i / (double) n;
            at[i]     = foot.plus(V.UP, height * s - .15).plus(way, lean * height * s * (1.35 - .35 * s)).plus(side, bow * Math.sin(Math.PI * s));
            // stout at its foot, and the sheaths round the next leaves make its upper end thick again
            radius[i] = thick * (1.10 - .30 * s + .45 * Math.exp(-7 * s) + .50 * Math.max(0, 1 - Math.abs(s - .88) / .12));
        }
        Limb stem = new Limb(at, radius);
        double offset = range(0, 4);
        switch (detail) {
            case NEAR     -> stem.mesh(wood, 7, offset, .8, 0, 0);
            case MIDDLE   -> stem.coarse(2).mesh(wood, 4, offset, .8, 0, 0);
            case FAR      -> stem.coarse(4).mesh(wood, 3, offset, .8, 0, 0);
            case DISTANT  -> stem.coarse(5).mesh(wood, 3, offset, .8, 0, 0);
            // thinner than a pixel
            case FURTHEST -> { }
        }
        head(stem.point(1), 6 + random.nextInt(4), Math.min(6.2, 1.9 + .33 * height) * range(.85, 1.15), way, .6 * lean, tint + range(-.12, .12));
    }
    /** The fronds at the end of a stem that leans. */
    private void head(V top, int count, double size, V way, double lean, double tint) {
        double first = range(0, 2 * Math.PI), leans = Math.atan2(way.z(), way.x());
        for (int k = 0; k < count; k++) {
            double age = (k + .5) / count, a = first + GOLDEN * k + range(-.2, .2);
            double up  = 1.42 - .95 * age + range(-.08, .08) - .7 * lean * Math.cos(a - leans);
            boolean dead = age > .8 && random.nextInt(9) == 0;
            frond(new Frond(top.plus(V.UP, -.35 * age * Math.min(1, size / 3)), a, up, range(1.1, 1.65), size * (.75 + .25 * Math.min(1, 3 * age)) * range(.9, 1.08), .60 - .30 * age, 1.1,
                    range(-.6, .6), .0135 * size, 1 - .35 * age, dead ? WITHERED : tint + range(-.15, .15)), 5, 4);
        }
    }

    // ---- Their parts ------------------------------------------------------

    /**
     * One frond.
     *
     * @param up    radians up from level that it sets out at
     * @param droop radians that it bends down to its tip
     * @param size  metres, its stalk included
     * @param fold  radians that its two sides are raised at the rib: much for a young one that is still closed
     * @param hang  radians that they bend down from there to their ends
     * @param twist radians that it turns about its rib to its tip
     * @param thick radius of the stalk at its foot, metres
     * @param open  to the sky, 0 to 1
     */
    private record Frond(V foot, double azimuth, double up, double droop, double size, double fold, double hang, double twist, double thick, double open, double tint) { }

    /**
     * Where a frond is at a share of its length.
     *
     * @param right to its side, and {@code face} the way that its upper side shows
     */
    private record Place(V at, V right, V face) { }

    /** Bare stalks are this share of a frond, as in its picture. */
    private static final double STALK = PalmFrond.BLADE;
    /** The rib stands out from the underside up to here. */
    private static final double RIB = .62;

    /**
     * Adds one, as fine as is asked for. Further off a cane palm, which has hundreds, has fewer and broader ones.
     *
     * @param steps  along its blade close up, and {@code across} how many pieces that has from side to side, an even number
     */
    private void frond(Frond f, int steps, int across) {
        boolean stalk = detail.ordinal() <= Detail.MIDDLE.ordinal();
        int     ribs = 3;
        double  ribTo = RIB, broader = 1;
        if (detail != Detail.NEAR) {
            int fewer = kind != Palm.CANE ? 1 : detail == Detail.DISTANT ? 2 : detail == Detail.FURTHEST ? 4 : 1;
            if (fronds++ % fewer != 0) return;
            broader = fewer == 1 ? 1 : fewer == 2 ? 1.45 : 2.1;
            steps   = detail == Detail.MIDDLE ? (steps + 1) / 2 : 2;
            across  = detail.ordinal() <= Detail.FAR.ordinal() ? 2 : 1;
            // only what the blade does not cover
            ribs    = stalk ? 1 : 0;
            ribTo   = STALK + .04;
        }
        // without a stalk the blade begins where that would
        double  from = stalk ? STALK : .04;
        Place[] places = new Place[steps + 1];
        for (int j = 0; j <= steps; j++) places[j] = place(f, from + (1 - from) * j / steps);
        int sides = 3, rib = leaves.vertexCount();
        for (int j = 0; stalk && j <= ribs; j++) {
            double t = ribTo * j / ribs, r = f.thick * (1 - .8 * t / RIB);
            Place  p = place(f, t);
            for (int i = 0; i <= sides; i++) {
                double a   = 2 * Math.PI * i / sides + Math.PI / 6;
                V      out = p.right.times(Math.cos(a)).plus(p.face, Math.sin(a));
                // within the patch, clear of its rims
                leaves.vertex(p.at.plus(p.face, -.6 * r).plus(out, r), out, .06 + .36 * i / sides, .015 + .09 * j / ribs, picture(p.at), f.open, f.tint);
            }
        }
        int    blade = leaves.vertexCount(), row = across + 1;
        double half  = broader * f.size / PalmFrond.look(kind.frond).slim() / 2, hang = Math.max(1e-3, f.hang);
        for (int j = 0; j <= steps; j++) {
            double s = j / (double) steps;
            Place  p = places[j];
            for (int i = 0; i <= across; i++) {
                double x = 2.0 * i / across - 1, side = Math.signum(x), rises = f.fold - hang * Math.abs(x);
                // an arc from the rib outward, as long however far it hangs
                V at  = p.at.plus(p.right, side * half * (Math.sin(f.fold) - Math.sin(rises)) / hang).plus(p.face, half * (Math.cos(rises) - Math.cos(f.fold)) / hang);
                V own = p.face.times(Math.cos(rises)).plus(p.right, -side * Math.sin(rises)).unit();
                // partly lit as the round head that it is of
                V round = p.at.minus(f.foot).unit().plus(V.UP, .6).unit();
                leaves.vertex(at, own.plus(round, .45).unit(), i / (double) across, STALK + (.996 - STALK) * s, picture(p.at), f.open * (.62 + .38 * Math.min(1, 1.6 * s)), f.tint);
            }
        }
        // The blade first, whose vertices are the last: so TreeMesh.strew takes it and its rib for one piece.
        for (int j = 0; j < steps; j++) for (int i = 0; i < across; i++) leaves.quad(blade + j * row + i, row);
        for (int j = 0; j < ribs; j++)  for (int i = 0; i < sides; i++)  leaves.quad(rib + j * (sides + 1) + i, sides + 1);
    }

    /** The number of the picture, and with it how far this is from a trunk that leans, see {@link TreeMesh#stiffen}. */
    private double picture(V at) { return head == null ? layer : layer + Math.min(.45, at.to(head) / TreeMesh.REACH); }

    private Place place(Frond f, double t) {
        // summed up in small steps, so that it is as long however it bends
        int    n  = 12;
        V      at = f.foot;
        for (int k = 0; k < n; k++) at = at.plus(V.towards(f.azimuth, steep(f, t * (k + .5) / n)), f.size * t / n);
        V      way = V.towards(f.azimuth, steep(f, t)), right = V.towards(f.azimuth, 0).cross(V.UP), face = right.cross(way);
        double turn = f.twist * Math.pow(t, 1.5);
        return new Place(at, right.times(Math.cos(turn)).plus(face, Math.sin(turn)), face.times(Math.cos(turn)).plus(right, -Math.sin(turn)));
    }

    /** Radians up from level at a share of its length. Nothing hangs further than nearly straight down. */
    private static double steep(Frond f, double t) { return Math.max(-1.5, f.up - f.droop * Math.pow(t, 1.35)); }

    private void nut(V middle, double radius) {
        double turned = range(0, 6), u0 = range(.54, .62);
        if (detail.ordinal() > Detail.MIDDLE.ordinal()) return;
        int first = leaves.vertexCount(), sides = detail == Detail.NEAR ? 7 : 4, rings = detail == Detail.NEAR ? 5 : 3;
        for (int j = 0; j <= rings; j++) {
            double up = Math.PI * (j / (double) rings - .5);
            for (int i = 0; i <= sides; i++) {
                V out = V.towards(turned + 2 * Math.PI * i / sides, up);
                leaves.vertex(middle.plus(out, radius).plus(V.UP, .22 * radius * out.y()), out, u0 + .30 * i / sides, .015 + .09 * j / rings, picture(middle), .6, 0);
            }
        }
        for (int j = 0; j < rings; j++) for (int i = 0; i < sides; i++) leaves.quad(first + j * (sides + 1) + i, sides + 1);
    }
}
