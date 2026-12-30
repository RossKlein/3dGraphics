package Ross.Modules.nest;

import Ross.Modules.tree.V;

import java.util.ArrayList;
import java.util.List;

/**
 * An egg that lies in the nest.
 *
 * @param middle metres from the place on the limb that the nest is on
 * @param along  unit vector to its blunt end
 */
public record Egg(V middle, V along) {

    // ---- To tune, metres ----
    /** Half of its length, and of its width. */
    public static final double LONG = .115, WIDE = .085;
    /** How much wider it is towards its blunt end, as a share. */
    private static final double BLUNT = .14;
    /** From the middle of the nest to that of an egg, and how high that is. */
    private static final double OUT = .135, HIGH = .165;
    /** Radians that the outer end is up. */
    private static final double TILTED = .22;

    /** All that are in the nest, with their narrow ends together. */
    public static final List<Egg> ALL = clutch(3);

    private static List<Egg> clutch(int count) {
        List<Egg> eggs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double round = .5 + 2 * Math.PI * i / count + .12 * i, out = OUT * (1 + .08 * i);
            eggs.add(new Egg(new V(out * Math.cos(round), HIGH, out * Math.sin(round)), V.towards(round + .25 * (i - 1), TILTED)));
        }
        return List.copyOf(eggs);
    }

    /**
     * A point of its shell, from its middle.
     *
     * @param down  radians from the blunt end, 0 to pi
     * @param round radians about its length
     */
    V shell(double down, double round) {
        V      side = V.UP.square(along), other = along.cross(side);
        double wide = WIDE * Math.sin(down) * (1 + BLUNT * Math.cos(down));
        return along.times(LONG * Math.cos(down)).plus(side, wide * Math.cos(round)).plus(other, wide * Math.sin(round));
    }

    /** Metres from its middle to its shell along a unit vector. */
    public double reach(V way) {
        double in = 0, out = 2 * LONG;
        for (int i = 0; i < 40; i++) {
            double r = (in + out) / 2, x = r * way.dot(along) / LONG, wide = way.plus(along, -way.dot(along)).length() * r / WIDE / (1 + BLUNT * x);
            if (x * x + wide * wide < 1) in = r; else out = r;
        }
        return in;
    }
}