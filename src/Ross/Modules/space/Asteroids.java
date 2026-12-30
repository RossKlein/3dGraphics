package Ross.Modules.space;

import Ross.Modules.tree.V;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/** The belts of rocks that the opening flies through, between the planets, and the dust between them. In metres, as {@link SpacePath}. */
public final class Asteroids {

    // ---- To tune ----
    /** How many there are in each belt. */
    private static final int    ROCKS = 1000;
    /** Metres that they reach to each side of its way, and above and below it. */
    private static final double WIDE = 2300, HIGH = 1100;
    /** Metres that stay clear between its way and the nearest of them, and between them and a planet. */
    private static final double CLEAR = 60;
    /** How many times larger they are than the rocks in a world, or they could not be seen beside planets. */
    public static final double LARGER = 14;
    /** One in so many is a small one. */
    private static final double SMALL = 0.55;
    /** Times that size: the least and the most, and how rare large ones are. */
    private static final double LEAST = 0.6, MOST_SMALL = 1.6, MOST_MEDIUM = 2.6, RARE = 2.2;
    /** Radians a second that one tumbles by at most. */
    private static final double TUMBLES = 0.5;

    /** Metres from the middle of a cloud of dust to where it is about a third as thick, the least and the most. */
    private static final double DUST_LEAST = 350, DUST_MOST = 1500;
    /** How many clouds there are in each belt, and in all. The shader has to know. */
    private static final int DUST_EACH = 20;
    public static final int DUST = DUST_EACH * SpacePath.BELT_COUNT;

    /**
     * One rock.
     *
     * @param place of its middle
     * @param scale times the size that it was made in
     * @param small of the small ones, or else of those of medium size
     * @param which 0 to 1: which of them
     * @param axis  that it tumbles round, as a unit vector
     * @param turn  radians that it is turned round that at the start
     * @param spin  and that this grows by in a second
     * @param shade 0 to 1: how dark it is
     */
    public record Rock(V place, double scale, boolean small, double which, V axis, double turn, double spin, double shade) { }

    /** A round cloud of dust, thinner and thinner outwards. */
    public record Cloud(V place, double radius) { }

    /**
     * All rocks, the same ones every time.
     *
     * @param small  metres across that a small one was made in
     * @param medium and one of medium size
     */
    public static List<Rock> rocks(double small, double medium) {
        List<Rock> all = new ArrayList<>();
        for (int belt = 0; belt < SpacePath.BELT_COUNT; belt++) addRocks(belt, small, medium, all);
        return List.copyOf(all);
    }

    private static void addRocks(int belt, double small, double medium, List<Rock> all) {
        SplittableRandom random = new SplittableRandom(41 + belt);
        List<V>          way    = new ArrayList<>();
        for (double at = SpacePath.inBelt(belt, 0) - 1; at <= SpacePath.inBelt(belt, 1) + 1; at += 0.005) way.add(SpacePath.eye(at));
        for (int i = 0; i < ROCKS; i++) {
            // One that finds no room is left out.
            for (int tries = 0; tries < 20; tries++) {
                Rock   rock   = rock(random, belt);
                // Of a ball that surely has all of it.
                double radius = 0.8 * rock.scale * (rock.small ? small : medium);
                if (!fits(rock.place, radius, way)) continue;
                all.add(rock);
                break;
            }
        }
    }

    private static Rock rock(SplittableRandom random, int belt) {
        boolean isSmall = random.nextDouble() < SMALL;
        double  scale   = LARGER * (LEAST + ((isSmall ? MOST_SMALL : MOST_MEDIUM) - LEAST) * Math.pow(random.nextDouble(), RARE));
        V       place   = somewhere(random, belt, 1);
        V       axis    = V.towards(random.nextDouble() * 2 * Math.PI, Math.asin(random.nextDouble() * 2 - 1));
        return new Rock(place, scale, isSmall, random.nextDouble(), axis, random.nextDouble() * 2 * Math.PI, (random.nextDouble() * 2 - 1) * TUMBLES,
                random.nextDouble());
    }

    /** A place in a belt, which is thinner towards its ends and its sides. @param reach share of its width that it may be from the way */
    private static V somewhere(SplittableRandom random, int belt, double reach) {
        double at    = SpacePath.inBelt(belt, 0.65 * random.nextDouble() + 0.35 * random.nextDouble());
        V      from  = SpacePath.eye(at), ahead = SpacePath.eye(at + 0.01).minus(from).unit(), right = ahead.cross(V.UP).unit(), up = right.cross(ahead);
        double round = random.nextDouble() * 2 * Math.PI, off = reach * Math.pow(random.nextDouble(), 0.6);
        return from.plus(right, off * WIDE * Math.cos(round)).plus(up, off * HIGH * Math.sin(round));
    }

    private static boolean fits(V place, double radius, List<V> way) {
        for (Body body : Body.values()) if (body.place().to(place) < body.radius * 1.15 + radius + CLEAR) return false;
        for (V at : way) if (at.to(place) < radius + CLEAR) return false;
        return true;
    }

    /** All dust, the same every time: {@link #DUST} clouds. */
    public static List<Cloud> dust() {
        SplittableRandom random = new SplittableRandom(7);
        List<Cloud>      all    = new ArrayList<>();
        for (int i = 0; i < DUST; i++) all.add(new Cloud(somewhere(random, i / DUST_EACH, 0.8), DUST_LEAST + (DUST_MOST - DUST_LEAST) * random.nextDouble()));
        return List.copyOf(all);
    }

    private Asteroids() { }
}