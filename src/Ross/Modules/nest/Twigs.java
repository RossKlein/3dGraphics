package Ross.Modules.nest;

import Ross.Modules.tree.V;

import java.util.SplittableRandom;

/** The real twigs of a nest: wound round the {@link Bowl}, over and under each other, with ends that stick out, and a lining of fine ones. */
final class Twigs {

    // ---- To tune ----
    /** How many are wound round the smallest nest, and how many line its floor. */
    private static final int WOUND = 720, LINING = 110;
    /** Metres that they are long, and half as thick as they are; the lining; and the sticks among them, with their share. */
    private static final double SHORTEST = .35, LONGEST = 1.0, THIN = .0038, THICK = .0078, FINE = .0024, STICK = .0125, STICKS = .05;
    /** Metres above the bowl. The lowest are half in it. */
    private static final double LOW = -.004, HIGH = .022;
    /** The share of them with an end that sticks out, metres that it does so at most, and the share of those that fork. */
    private static final double LOOSE = .16, OUT = .16, FORKS = .5;
    private static final int[]  COLOURS = {0x54443A, 0x483A32, 0x65533F, 0x78634C, 0x3E322C, 0x8C765C, 0x5C4A40};
    // -----------------

    private static final int PIECES = 11, SIDES = 5;

    private final Bowl             bowl;
    private final NestMesh.Builder to;
    private final SplittableRandom random = new SplittableRandom(77);

    private Twigs(Bowl bowl, NestMesh.Builder to) {
        this.bowl = bowl;
        this.to   = to;
    }

    static NestMesh around(Bowl bowl) {
        Twigs  twigs = new Twigs(bowl, new NestMesh.Builder());
        double area  = bowl.times() * bowl.times();
        for (int i = 0; i < LINING * area; i++) twigs.line();
        for (int i = 0; i < WOUND * area; i++) twigs.wind();
        return twigs.to.build();
    }

    private double range(double from, double to) { return from + random.nextDouble() * (to - from); }

    private boolean chance(double share) { return random.nextDouble() < share; }

    /** One round the wall or the rim. */
    private void wind() {
        double  where = random.nextDouble();
        boolean inside = where > .74, rim = !inside && where > .52;
        double  along = inside ? range(5.6, 7.9) : rim ? range(4, 5.6) : range(1.1, 4.1);
        double  from  = inside ? 5.2 : .9, to = inside ? 8.2 : 5.4;
        boolean stick = !inside && chance(STICKS), loose = !inside && chance(LOOSE);
        double  thick = stick ? range(THICK, STICK) : THIN + (THICK - THIN) * Math.pow(random.nextDouble(), 1.6);
        double  slope = rim ? range(-.10, .10) : chance(.2) ? range(-.75, .75) : range(-.28, .28), bend = range(-.35, .35);
        double  lift  = range(LOW, inside ? .7 * HIGH : HIGH), weaves = range(.002, .007), phase = range(0, 6.3), waves = range(4, 9);
        double  first = loose && chance(.5) ? range(.3, 1) * OUT : range(0, .012), last = loose ? range(.3, 1) * OUT : range(0, .012);
        double  step  = range(SHORTEST, LONGEST) * (stick ? .8 : 1) / PIECES * (chance(.5) ? 1 : -1), round = range(0, 2 * Math.PI);
        V[]     way   = new V[PIECES + 1];
        for (int i = 0; i <= PIECES; i++) {
            double t = i / (double) PIECES, start = Math.max(0, 1 - t / .4), end = Math.max(0, (t - .6) / .4);
            V      on = bowl.at(along, round);
            way[i] = on.plus(bowl.normal(along, round), lift + thick + weaves * Math.sin(phase + waves * t) + first * start * start + last * end * end)
                    .plus(V.UP, .35 * (first * start * start + last * end * end)).plus(crooked());
            double turned = slope + bend * (t - .5);
            round += step * Math.cos(turned) / Math.max(.15, Math.hypot(on.x(), on.z()));
            along  = Math.max(from, Math.min(to, along + step * Math.sin(turned) / bowl.stretch(along)));
        }
        // stiffer than the bowl is bent
        for (int pass = 0; pass < 2; pass++) {
            V[] was = way.clone();
            for (int i = 1; i < PIECES; i++) way[i] = was[i].times(.5).plus(was[i - 1], .25).plus(was[i + 1], .25);
        }
        int    colour = COLOURS[random.nextInt(COLOURS.length)];
        double light  = range(.85, 1.15) * (.6 + .4 * Math.min(1, (lift - LOW) / (HIGH - LOW) * 1.4));
        tube(way, thick, .55 * thick, colour, light);
        if (loose && chance(FORKS)) {
            int fork = PIECES - 1 - random.nextInt(3);
            V   ahead = way[fork + 1].minus(way[fork]).unit(), side = bowl.normal(along, round).plus(V.UP, range(-.8, .8)).square(ahead);
            shoot(way[fork], ahead.plus(side, range(.5, 1.1)).unit(), range(.06, .16), .5 * thick, colour, light);
        }
    }

    /** One that lies across the floor, or a little way up the wall. */
    private void line() {
        double middle = .27 * bowl.times() * Math.sqrt(random.nextDouble()), at = range(0, 2 * Math.PI), way = range(0, 2 * Math.PI), bend = range(-.9, .9);
        double step   = range(.14, .34) / PIECES, x = middle * Math.cos(at) - 5.5 * step * Math.cos(way), z = middle * Math.sin(at) - 5.5 * step * Math.sin(way);
        double thick  = range(.6, 1) * FINE, lift = range(0, .007);
        V[]    points = new V[PIECES + 1];
        for (int i = 0; i <= PIECES; i++) {
            double along = bowl.onFloor(Math.hypot(x, z)), round = Math.atan2(z, x), turned = way + bend * (i / (double) PIECES - .5);
            points[i] = new V(x, bowl.at(along, round).y(), z).plus(V.UP, thick + lift);
            x += step * Math.cos(turned);
            z += step * Math.sin(turned);
        }
        tube(points, thick, .6 * thick, COLOURS[random.nextInt(COLOURS.length)], range(.8, 1.1) * (.7 + .3 * lift / .007));
    }

    private void shoot(V from, V ahead, double length, double thick, int colour, double light) {
        V   aside = new V(range(-1, 1), range(-1, 1), range(-1, 1)).square(ahead);
        V[] way   = new V[5];
        for (int i = 0; i < way.length; i++) {
            double t = i / (way.length - 1.0);
            way[i] = from.plus(ahead, length * t).plus(aside, .2 * length * t * t);
        }
        tube(way, thick, .4 * thick, colour, light);
    }

    private V crooked() { return new V(range(-.004, .004), range(-.004, .004), range(-.004, .004)); }

    /** Closed at both ends. */
    private void tube(V[] way, double from, double to, int colour, double light) {
        int    count = way.length, first = -1;
        double done  = random.nextDouble(), turned = random.nextDouble();
        V      above = new V(range(-1, 1), range(.2, 1), range(-1, 1));
        for (int ring = -1; ring <= count; ring++) {
            int    i     = Math.max(0, Math.min(count - 1, ring));
            V      ahead = way[Math.min(count - 1, i + 1)].minus(way[Math.max(0, i - 1)]).unit(), up = above.square(ahead), side = ahead.cross(up);
            boolean end  = ring != i;
            double radius = end ? 0 : from + (to - from) * i / (count - 1);
            if (ring > 0 && !end) done += way[i].to(way[i - 1]) / NestTexture.BARK.metres;
            for (int k = 0; k <= SIDES; k++) {
                double angle = 2 * Math.PI * k / SIDES;
                V      out   = up.times(Math.cos(angle)).plus(side, Math.sin(angle));
                // broken ends are paler
                int corner = this.to.corner(way[i].plus(out, radius), end ? ahead.times(ring < 0 ? -1 : 1) : out, colour, light * (end ? 1.5 : 1),
                        NestMesh.TWIG, done, turned + .16 * k / SIDES);
                if (first < 0) first = corner;
            }
        }
        this.to.join(first, count + 2, SIDES + 1);
    }
}
