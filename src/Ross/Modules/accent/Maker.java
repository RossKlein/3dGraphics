package Ross.Modules.accent;

import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.tree.Limb;
import Ross.Modules.tree.V;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * What an {@link Accent} is built with: its dice, wood that grows and forks, pictures on bent cards, and round, lumpy and flat
 * solids. All sizes are metres of life and are made larger on their way into the mesh. The ground is level at height 0 and
 * the middle of the thing at the origin.
 */
public final class Maker {

    public static final double TURN = 2 * Math.PI, GOLDEN = Math.PI * (3 - Math.sqrt(5));

    /** Where wood ends that leaves are to be put on. */
    public record Tip(V at, V way) { }

    /** From 0, one less than {@link Accent#VARIANTS}, for what is to differ by more than chance. */
    public final int variant;

    private final double           scale;
    private final SplittableRandom random;
    private final AccentMesh       mesh = new AccentMesh();

    // How what is added next is lit, see light and hollow.
    private double foot = .65, clear = .25;
    private V      middle = new V(0, -.5, 0);
    private double reach, inner = 1;

    Maker(double scale, int variant, long seed) {
        this.scale   = scale;
        this.variant = variant;
        this.random  = new SplittableRandom(seed);
    }

    ScatterModel model() { return mesh.model(.02 * scale); }

    public int vertexCount() { return mesh.vertexCount(); }

    // ---- Dice --------------------------------------------------------------

    public double range(double from, double to) { return from + random.nextDouble() * (to - from); }

    /** Both ends may come. */
    public int count(int from, int to) { return from + random.nextInt(to - from + 1); }

    public boolean chance(double share) { return random.nextDouble() < share; }

    public double angle() { return range(0, TURN); }

    public int pick(int... colours) { return colours[random.nextInt(colours.length)]; }

    /** The colour a little lighter or darker, and a little off in hue; both as shares. */
    public int vary(int colour, double light, double hue) {
        double l = 1 + range(-light, light);
        return Painting.rgb((float) ((colour >> 16 & 255) * (l + range(-hue, hue))), (float) ((colour >> 8 & 255) * l),
                (float) ((colour & 255) * (l + range(-hue, hue))));
    }

    /** A unit vector any way. */
    public V anyWay() { return V.towards(angle(), Math.asin(range(-1, 1))); }

    /** {@code way} turned by up to so many radians. */
    public V astray(V way, double by) { return way.unit().plus(anyWay(), Math.tan(Math.min(1.4, range(0, by)))).unit(); }

    // ---- Light -------------------------------------------------------------

    /** How much of the light reaches the ground below the thing, 0 to 1, and from how high up nothing is in its way. */
    public void light(double atGround, double clearFrom) {
        foot  = atGround;
        clear = clearFrom;
    }

    /**
     * That what follows is part of something round, such as a bush: its leaves are lit as those of a ball are, and it gets
     * darker inside.
     *
     * @param reach  metres from its middle to its outside, or 0 for something open that does not get darker
     * @param inside of the light, what is left in its middle
     */
    public void round(V middle, double reach, double inside) {
        this.middle = middle;
        this.reach  = reach;
        this.inner  = inside;
    }

    private double open(V at) {
        double low  = clear <= 0 ? 1 : foot + (1 - foot) * Noise.smooth(0, (float) clear, (float) at.y());
        double deep = reach <= 0 ? 1 : inner + (1 - inner) * Noise.smooth(.25f, 1, (float) (at.to(middle) / reach));
        return low * deep;
    }

    private int vertex(V at, V normal, double u, double v, Skin skin) { return mesh.vertex(at.times(scale), normal, u, v, open(at), skin); }

    // ---- Wood --------------------------------------------------------------

    /**
     * A piece of wood as it grows, not yet in the mesh. If it begins above the ground it does not go into it, but on along it.
     *
     * @param thick   its radius at its foot, and {@code thin} at its end
     * @param crooked radians, about, that it bends this way and that along its length
     * @param up      radians that it turns upward along its length, or down if negative
     */
    public Limb limb(V from, V way, double length, double thick, double thin, double crooked, double up) {
        int      n  = Math.max(thick > .1 ? 8 : thick > .02 ? 4 : 2, Math.min(12, (int) Math.round(length / (6 * thick))));
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        V        now = from, drift = anyWay();
        way = way.unit();
        for (int i = 0; i <= n; i++) {
            at[i]     = now;
            radius[i] = thick + (thin - thick) * i / n;
            now   = now.plus(way, length / n);
            if (from.y() >= 0 && now.y() < 0) now = new V(now.x(), 0, now.z());
            drift = drift.times(.55).plus(anyWay(), .8);
            way   = way.plus(drift, crooked / Math.sqrt(n)).plus(V.UP, up / n).unit();
        }
        return new Limb(at, radius);
    }

    /** Puts a piece of wood into the mesh, open at its ends. {@code sides} is a whole even number: 4 for twigs, 6 to 10 for what is thick. */
    public void wood(Limb limb, Skin skin, int sides) { tube(limb, skin, sides, 0, 1, false, 0); }

    /**
     * A log: wood with an end to be seen at both sides, broken off.
     *
     * @param uneven how far its surface strays from round, as a share of its radius
     * @param broken how ragged the ends are, as a share of its radius; 0 for cut ones
     */
    public void log(Limb limb, Skin bark, Skin end, int sides, double uneven, double broken) {
        int first = tube(limb, bark, sides, uneven, 1, false, broken), rings = limb.at().length;
        cap(limb, first, 0, end, sides, 0);
        cap(limb, first, rings - 1, end, sides, 0);
    }

    /** As {@link #log}, but hollow, its wall {@code wall} of its radius thick. */
    public void hollow(Limb limb, Skin bark, Skin end, Skin inside, int sides, double uneven, double broken, double wall) {
        int first = tube(limb, bark, sides, uneven, 1, false, broken), rings = limb.at().length;
        cap(limb, first, 0, end, sides, 1 - wall);
        cap(limb, first, rings - 1, end, sides, 1 - wall);
        double wasFoot = foot;
        foot *= .5;
        tube(limb, inside, sides, uneven, 1 - wall, true, broken);
        foot = wasFoot;
    }

    // The corners of the last tube, which its ends are fitted to.
    private V[] corners;

    /** @return the number of its first vertex */
    private int tube(Limb limb, Skin skin, int sides, double uneven, double share, boolean inward, double broken) {
        if (sides % 2 != 0) throw new IllegalArgumentException(sides + " sides are not even");
        V[]    at = limb.at();
        int    first = mesh.vertexCount(), seed = shape(limb);
        double along = 0, off = (seed & 255) / 64.0;
        V      top = null;
        corners = new V[at.length * (sides + 1)];
        for (int i = 0; i < at.length; i++) {
            V way = (i == 0 ? at[1].minus(at[0]) : i == at.length - 1 ? at[i].minus(at[i - 1]) : at[i + 1].minus(at[i - 1])).unit();
            if (i > 0) along += at[i].to(at[i - 1]);
            // carried on from ring to ring, so that the bark does not turn round it
            top = (top == null ? V.UP : top).square(way);
            V      side = way.cross(top);
            double r = limb.radius()[i] * share, end = i == 0 ? -1 : i == at.length - 1 ? 1 : 0;
            for (int k = 0; k <= sides; k++) {
                double turn = k / (double) sides - .5, angle = TURN * turn;
                V      out  = top.times(Math.cos(angle)).plus(side, Math.sin(angle));
                double lump = uneven == 0 ? 0 : uneven * Noise.fbm((float) (turn + .5), (float) (along / (16 * Math.max(.02, limb.radius()[0]))), 3, 24, 3, .5f, seed);
                double torn = end == 0 ? 0 : end * broken * r / share * (Noise.unit(k % sides, i, seed) - .3);
                V      p    = at[i].plus(out, r * (1 + lump)).plus(way, torn);
                corners[i * (sides + 1) + k] = p;
                // to its underside and back again, so that its two edges meet
                vertex(p, inward ? out.times(-1) : out, (off + Math.abs(turn) * TURN * r) * scale, (off * 1.7 + along) * scale, skin);
            }
        }
        mesh.grid(first, at.length, sides + 1);
        return first;
    }

    private static int shape(Limb limb) {
        V a = limb.at()[0], b = limb.at()[limb.at().length - 1];
        return Noise.hash((int) (1000 * (a.x() + 3 * b.x())), (int) (1000 * (a.z() - 5 * b.z() + b.y())), 77);
    }

    /** The end of the tube that was made last, with a hole of {@code hole} of its radius. */
    private void cap(Limb limb, int tube, int ring, Skin skin, int sides, double hole) {
        V   centre = limb.at()[ring], other = limb.at()[ring == 0 ? 1 : ring - 1], out = centre.minus(other).unit();
        V   right = V.UP.square(out), up = out.cross(right);
        int first = mesh.vertexCount(), row = sides + 1;
        for (int j = 0; j < 2; j++) {
            for (int k = 0; k < row; k++) {
                V p = corners[ring * row + k], q = j == 0 ? p : centre.plus(p.minus(centre), hole > 0 ? hole : .02);
                V flat = q.minus(centre);
                vertex(q, out, flat.dot(right) * scale, flat.dot(up) * scale, skin);
            }
        }
        mesh.grid(first, 2, row);
    }

    /**
     * How a shrub's wood forks.
     *
     * @param stems   from the ground
     * @param length  metres of each stem, about
     * @param spread  radians that the outer stems lean from upright
     * @param thick   metres of the radius of a stem at its foot
     * @param forks   twigs on each stem and on each branch
     * @param levels  how many times it forks, 1 to 3
     * @param shorter length of a branch as a share of what it grows from
     * @param wide    radians between a branch and what it grows from, about
     * @param crooked as for {@link #limb}, as is {@code up}
     */
    public record Growth(int stems, double length, double spread, double thick, int forks, int levels, double shorter, double wide,
                         double crooked, double up) { }

    /** Grows the wood of a shrub from a point on the ground, and tells where its twigs end. */
    public List<Tip> shrub(V from, Growth g, Skin skin) {
        List<Tip> tips = new ArrayList<>();
        double    begin = angle();
        for (int i = 0; i < g.stems; i++) {
            double lean = g.spread * Math.sqrt((i + range(.2, .8)) / g.stems), a = begin + GOLDEN * i;
            V      way  = V.towards(a, Math.PI / 2 - lean);
            branch(from.plus(V.towards(a, 0), g.thick * range(.5, 2)).plus(V.UP, -.02), way, g.length * range(.8, 1.15), g.thick * range(.75, 1.1), g, 0, skin, tips);
        }
        return tips;
    }

    private void branch(V from, V way, double length, double thick, Growth g, int level, Skin skin, List<Tip> tips) {
        boolean last = level == g.levels;
        Limb    limb = limb(from, way, length, thick, thick * (last ? .3 : .5), g.crooked, g.up);
        wood(limb, skin, level == 0 && thick > .015 ? 6 : 4);
        tips.add(new Tip(limb.point(1), limb.direction(1)));
        if (last) return;
        double turn = angle();
        for (int k = 0; k < g.forks; k++) {
            double t   = .35 + .6 * (k + range(.2, .8)) / g.forks;
            V      dir = limb.direction(t), side = V.towards(turn + GOLDEN * k, 0).square(dir);
            double off = g.wide * range(.75, 1.25);
            branch(limb.point(t), dir.times(Math.cos(off)).plus(side, Math.sin(off)), length * g.shorter * range(.8, 1.15),
                    limb.radius(t) * .75, g, level + 1, skin, tips);
        }
    }

    // ---- Pictures ----------------------------------------------------------

    /** A round bunch that bulges towards {@code facing}. {@code size} is metres across the picture. */
    public void dome(Skin picture, V at, V facing, double size) { dome(picture, at, facing, anyWay(), size, .17, 2); }

    /**
     * @param across  a direction that lies in it, for how it is turned
     * @param bulge   how far its rim hangs back, as a share of its size
     * @param squares across it
     */
    public void dome(Skin picture, V at, V facing, V across, double size, double bulge, int squares) {
        facing = facing.unit();
        V      right = across.square(facing), up = facing.cross(right);
        int    first = mesh.vertexCount(), row = squares + 1;
        double side = side(at, facing);
        for (int j = 0; j <= squares; j++) {
            for (int i = 0; i <= squares; i++) {
                double u = i / (double) squares, v = j / (double) squares, x = 2 * u - 1, y = 2 * v - 1;
                V p = at.plus(right, x * size / 2).plus(up, y * size / 2).plus(facing, -bulge * size * (x * x + y * y));
                V n = facing.plus(right, .5 * x).plus(up, .5 * y).unit();
                vertex(p, blended(p, n.times(side)), u, v, picture);
            }
        }
        mesh.grid(first, row, row);
    }

    /** A picture that grows from the middle of its lower edge along {@code way}, showing its face upward, and bends down by {@code droop} radians. */
    public void frond(Skin picture, V foot, V way, double size, double droop) { frond(picture, foot, way, V.UP, size, size, droop, .06, 4); }

    /**
     * @param facing the side it shows, about
     * @param long1  metres along it, and {@code wide} across
     * @param droop  radians that it bends away from the side it shows, to its tip
     * @param cup    how far its sides hang, as a share of its width; stand up if negative
     * @param steps  pieces along it
     */
    public void frond(Skin picture, V foot, V way, V facing, double long1, double wide, double droop, double cup, int steps) {
        way = way.unit();
        V      face = facing.square(way), right = way.cross(face), at = foot;
        int    first = mesh.vertexCount();
        double side = side(foot.plus(way, long1 / 2), face);
        for (int j = 0; j <= steps; j++) {
            double v = j / (double) steps, bent = droop * v;
            V      n = face.times(Math.cos(bent)).plus(way, Math.sin(bent));
            if (j > 0) {
                double half = droop * (v - .5 / steps);
                at = at.plus(way.times(Math.cos(half)).plus(face, -Math.sin(half)), long1 / steps);
            }
            for (int i = 0; i < 3; i++) {
                double x = i - 1;
                V p = at.plus(right, x * wide / 2).plus(n, -cup * wide * Math.abs(x));
                vertex(p, blended(p, n.plus(right, .5 * x * Math.signum(cup)).unit().times(side)), i / 2.0, .004 + .992 * v, picture);
            }
        }
        mesh.grid(first, steps + 1, 3);
    }

    /** The other side of the frond before it, in a colour of its own: just below it, and only there close by. */
    public void underside(Skin picture, V foot, V way, V facing, double long1, double wide, double droop, double cup, int steps) {
        frond(picture, foot.plus(facing.square(way.unit()), -.008), way, facing, long1, wide * .98, droop, cup, steps);
        mesh.underside();
    }

    /** Flat on the ground, or on whatever is there, turned by so many radians. */
    public void flat(Skin picture, V middle, double turn, double size) {
        V   way = V.towards(turn, 0), right = way.cross(V.UP);
        int first = mesh.vertexCount();
        for (int j = 0; j < 2; j++) {
            for (int i = 0; i < 2; i++) {
                vertex(middle.plus(right, (i - .5) * size).plus(way, (j - .5) * size), V.UP, i, .004 + .992 * j, picture);
            }
        }
        mesh.grid(first, 2, 2);
    }

    /**
     * Fronds from one point, the inner ones steeper.
     *
     * @param size  metres along the outer ones, about
     * @param slim  how wide they are, as a share of their length: 1 for the picture as it was painted
     * @param steep radians up from level of the innermost, {@code low} of the outermost
     * @param droop as for {@link #frond}, of all of them
     */
    public void rosette(Skin picture, V at, double size, double slim, int count, double steep, double low, double droop) {
        double begin = angle();
        for (int k = 0; k < count; k++) {
            double in = 1 - (k + .5) / count, up = low + (steep - low) * in + range(-.08, .08);
            double long1 = size * range(.8, 1.1);
            frond(picture.colour(vary(picture.colour(), .10, .03)), at, V.towards(begin + GOLDEN * k + range(-.2, .2), up), V.UP, long1, long1 * slim,
                    droop * range(.8, 1.2), .08, 5);
        }
    }

    /**
     * Leaves all over a lumpy round crown, laid as bunches that look outward. What is behind them has to be dark or full of
     * twigs, or one sees through it: a {@link #lump} of a dark plain colour of three quarters its size does it.
     *
     * @param radii  metres from its middle along x, y and z
     * @param size   metres across a bunch
     * @param count  of bunches; about 5 times the crown's surface over that of a bunch closes it
     * @param lumpy  how far its outside comes and goes, as a share
     * @param lowest from which height, as a share of the upper radius, -1 to 1, there are any
     */
    public void crown(Skin picture, V middle, V radii, double size, int count, double lumpy, double lowest) {
        int seed = random.nextInt(1 << 20);
        for (int k = 0; k < count; k++) {
            double y   = 1 - (1 - lowest) * (k + .5) / count, a = GOLDEN * k + range(-.3, .3), flat = Math.sqrt(1 - y * y);
            V      out = new V(flat * Math.cos(a), y, flat * Math.sin(a));
            double far = 1 + lumpy * lumps(out, seed) - range(0, .16);
            V      at  = middle.plus(new V(out.x() * radii.x(), out.y() * radii.y(), out.z() * radii.z()), far);
            V      facing = new V(out.x() / radii.x(), out.y() / radii.y(), out.z() / radii.z()).unit().plus(V.UP, .2).plus(anyWay(), .6).unit();
            // pieces that lean every way at the rim of the crown break up its outline
            if (k % 4 == 3) frond(picture.colour(vary(picture.colour(), .13, .04)), at.plus(facing, -.45 * size), astray(facing, .6), anyWay(), size, size, range(-.3, .5), .1, 2);
            else dome(picture.colour(vary(picture.colour(), .13, .04)), at, facing, anyWay(), size * range(.8, 1.2), .24, 2);
        }
    }

    /** -1 to 1, about, over the directions: some six hummocks round. */
    private static double lumps(V out, int seed) {
        float u = (float) (Math.atan2(out.z(), out.x()) / TURN + .5), v = (float) (Math.asin(Math.max(-1, Math.min(1, out.y()))) / Math.PI + .5);
        return 1.3 * Math.cos(Math.asin(Math.max(-1, Math.min(1, out.y())))) * Noise.fbm(u, v, 6, 3, 2, .5f, seed);
    }

    /** 1 if a piece shows its face to the outside, otherwise -1. One for all of it, or it would have creases. */
    private double side(V at, V facing) { return facing.dot(at.minus(middle)) < 0 ? -1 : 1; }

    /** The normal it is lit by: more that of the whole than its own, or every piece would show as a flat card. */
    private V blended(V at, V own) { return at.minus(middle).unit().plus(own, .5).unit(); }

    // ---- Solids ------------------------------------------------------------

    /**
     * A lumpy ball, or half of one if {@code lowest} is 0: a cushion, a mound, a dark heart for a crown.
     *
     * @param radii  metres along x, y and z
     * @param uneven how far it strays from smooth, as a share
     * @param bumps  round it
     * @param lowest from where, as a share of the upper radius, -1 to 1, it begins
     * @param around vertices round it; half as many from its rim to its top
     */
    public void lump(Skin skin, V centre, V radii, double uneven, int bumps, double lowest, int around) {
        int   rows = Math.max(3, around / 2), seed = random.nextInt(1 << 20);
        V[][] at = new V[rows + 1][around];
        for (int j = 0; j <= rows; j++) {
            double low = Math.asin(lowest), up = low + (Math.PI / 2 - low) * j / rows;
            for (int i = 0; i < around; i++) {
                double turn = i / (double) around, k = 1 + uneven * Math.cos(up) * Noise.fbm((float) turn, (float) (up / TURN + .5), bumps, bumps, 3, .5f, seed)
                        + uneven * .5 * Math.sin(up);
                at[j][i] = centre.plus(new V(radii.x() * k * Math.cos(up) * Math.cos(TURN * turn), radii.y() * k * Math.sin(up), radii.z() * k * Math.cos(up) * Math.sin(TURN * turn)));
            }
        }
        sheet(at, centre.plus(V.UP, -.3 * radii.y()), skin);
    }

    /**
     * A low mat with a winding edge that lies on the ground, as moss does.
     *
     * @param high   metres in its middle
     * @param ragged how far its edge comes and goes, as a share
     */
    public void mat(Skin skin, V middle, double radius, double high, double ragged, int bumps, int around) {
        int   rows = Math.max(4, around / 3), seed = random.nextInt(1 << 20);
        V[][] at = new V[rows + 1][around];
        for (int j = 0; j <= rows; j++) {
            double s = 1 - j / (double) rows;
            for (int i = 0; i < around; i++) {
                float  turn = i / (float) around;
                double edge = 1 + ragged * 1.6 * Noise.fbm(turn, .37f, bumps, 7, 2, .4f, seed);
                double hill = Noise.fbm((float) (.5 + .5 * s * Math.cos(TURN * turn)), (float) (.5 + .5 * s * Math.sin(TURN * turn)), 2 * bumps, 2 * bumps, 2, .5f, seed + 9);
                at[j][i] = middle.plus(new V(radius * edge * s * Math.cos(TURN * turn), high * Math.sqrt(Math.max(0, 1 - s * s * s)) * (1 + .7 * hill) - .012, radius * edge * s * Math.sin(TURN * turn)));
            }
        }
        sheet(at, middle.plus(V.UP, -3 * radius), skin);
    }

    /**
     * A surface through rows of points, each of which closes to a ring.
     *
     * @param inside a point that its normals look away from
     */
    public void sheet(V[][] at, V inside, Skin skin) {
        int rows = at.length, around = at[0].length, first = mesh.vertexCount();
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i <= around; i++) {
                int k = i % around;
                V   p = at[j][k], along = at[j][(k + 1) % around].minus(at[j][(k + around - 1) % around]);
                V   up = at[Math.min(rows - 1, j + 1)][k].minus(at[Math.max(0, j - 1)][k]), n = along.cross(up);
                n = n.length() < 1e-9 ? p.minus(inside).unit() : n.unit();
                if (n.dot(p.minus(inside)) < 0) n = n.times(-1);
                double turn = Math.abs(i / (double) around - .5);
                vertex(p, n, turn * 2 * Math.PI * Math.hypot(p.x() - inside.x(), p.z() - inside.z()) * scale, p.y() * scale, skin);
            }
        }
        mesh.grid(first, rows, around + 1);
    }

    /**
     * Something turned on a lathe, such as a mushroom: rings from its foot on, up its outside and over its top. Begin or end
     * with a radius of 0 to close it.
     *
     * @param radii   metres of each ring
     * @param heights metres along the axis of each
     */
    public void turned(Skin skin, V foot, V axis, double[] radii, double[] heights, int sides) {
        axis = axis.unit();
        V   right = new V(1, .01, .02).square(axis), ahead = axis.cross(right);
        int first = mesh.vertexCount(), rows = radii.length;
        double along = 0;
        for (int j = 0; j < rows; j++) {
            int    a = Math.max(0, j - 1), b = Math.min(rows - 1, j + 1);
            double dr = radii[b] - radii[a], dh = heights[b] - heights[a];
            if (j > 0) along += Math.hypot(radii[j] - radii[j - 1], heights[j] - heights[j - 1]);
            for (int i = 0; i <= sides; i++) {
                double turn = i / (double) sides - .5;
                V      out  = right.times(Math.cos(TURN * turn)).plus(ahead, Math.sin(TURN * turn));
                V      p    = foot.plus(out, radii[j]).plus(axis, heights[j]);
                boolean rings = skin.kind() == Skin.Kind.GRAIN;
                vertex(p, out.times(dh).plus(axis, -dr).unit(), scale * (rings ? radii[j] * Math.cos(TURN * turn) : Math.abs(turn) * TURN * radii[j]),
                        scale * (rings ? radii[j] * Math.sin(TURN * turn) : along), skin);
            }
        }
        mesh.grid(first, rows, sides + 1);
    }

    /**
     * A fungus that sticks out from wood like a shelf, half a disc.
     *
     * @param out  away from the wood, level
     * @param size metres that it sticks out
     */
    public void shelf(V at, V out, double size, double thick, Skin top, Skin under) {
        out = new V(out.x(), 0, out.z()).unit();
        V   side = out.cross(V.UP);
        int n = 8;
        for (int face = 0; face < 2; face++) {
            int first = mesh.vertexCount();
            V   up    = face == 0 ? V.UP : V.UP.times(-1);
            for (int j = 0; j < 3; j++) {
                double r = size * new double[] {0, .72, 1}[j], y = thick * (face == 0 ? new double[] {1, .75, 0}[j] : new double[] {-.6, -.25, 0}[j]);
                for (int i = 0; i <= n; i++) {
                    double a = Math.PI * (i / (double) n - .5);
                    V      o = out.times(Math.cos(a)).plus(side, 1.25 * Math.sin(a));
                    vertex(at.plus(o, r).plus(V.UP, y), up.plus(o, .25 * j).unit(), r * scale, a, face == 0 ? top : under);
                }
            }
            mesh.grid(first, 3, n + 1);
        }
    }
}
