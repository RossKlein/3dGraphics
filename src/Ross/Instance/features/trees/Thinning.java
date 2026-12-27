package Ross.Instance.features.trees;

import Ross.Modules.tree.Crown;

import java.util.Arrays;

/**
 * Keeps the leaves of one picture below a number of triangles: when there are more, trees lose some of theirs, though never
 * their level of detail. Those that are hidden most behind the crowns of others go first, and of those the furthest.
 *
 * <p>How hidden a tree is gets guessed: whatever looks at the trees, the camera or the sun, has a grid of all that it may see,
 * and each crown, nearest first, takes some of the light in its cells. What little gets to a crown says how much of it shows.
 * Edges of crowns count by the share of a cell, so that nothing jumps as the camera moves.
 *
 * <p>Each frame: {@link #begin}, a tree at a time, {@link #settle}, and then {@link #step}.
 */
final class Thinning {

    /** How many amounts of leaves there are, of which the first is all. */
    static final int STEPS = 8;
    /** Share of its leaves that a tree always keeps. */
    private static final float LEAST = .15f;

    /** Cells round and up. For the camera round the horizon and from straight down to straight up; for the sun {@link #CELL} metres each. */
    private static final int   ROUND = 160, UP = 80;
    private static final float CELL  = 3;
    /** Share of the light that a crown keeps from what is behind it. */
    private static final float SOLID = .6f;

    /** Of what decides who goes first, the part that is distance, and metres at which that is full. */
    private static final float FAR_PART = .25f, FAR = 250;
    /** How gradually leaves go, from those trees that lose none to those that lose the most: a share of the whole range. */
    private static final float GRADUAL = .3f;
    /** Of the whole range, how fast the line may move in a second. Else a turn of the head would be seen in the trees. */
    private static final float SPEED = 1.5f;
    private static final float LONGEST_STEP = .1f;

    private final float[] light = new float[ROUND * UP];

    // Of each tree: triangles that can be thinned, its place in the grid in cells, how solid it is, how far away, who goes first.
    private float[] triangles = new float[512], left = new float[512], right = new float[512], low = new float[512], high = new float[512];
    private float[] solid = new float[512], away = new float[512], first = new float[512];
    private long[]  order = new long[512];
    private int     trees;
    private double  fixed;

    /** Trees with a higher {@link #first} lose leaves. */
    private float line = 1;
    private long  time;

    /** What share of the leaves is there at a step. */
    static float share(int step) { return 1 - (1 - LEAST) * step / (STEPS - 1); }

    void begin() {
        trees = 0;
        fixed = 0;
    }

    /** Triangles that are drawn in any case. */
    void add(int more) { fixed += more; }

    /**
     * A tree as the camera sees it.
     *
     * @param x    of its foot from the camera, as are {@code y} and {@code z}
     * @param tall times its height, and {@code wide} times its width
     * @return its number
     */
    int seen(Crown crown, float x, float y, float z, float tall, float wide, int leaves) {
        double level = Math.hypot(x, z), out = crown.out() * wide, bottom = y + crown.low() * tall, top = y + crown.high() * tall;
        double near = Math.max(.5, level - out), beyond = level + out;
        double from = Math.min(Math.atan2(bottom, near), Math.atan2(bottom, beyond)), to = Math.max(Math.atan2(top, near), Math.atan2(top, beyond));
        double middle = Math.atan2(z, x), half = Math.PI;
        boolean under = level <= out;
        if (under) {
            if (bottom > 0) to = Math.PI / 2;
            if (top < 0) from = -Math.PI / 2;
        } else {
            half = Math.asin(out / level);
        }
        double cell = ROUND / (2 * Math.PI);
        // one looks out between the leaves that are all round
        return add(leaves, (middle - half) * cell, (middle + half) * cell, (from / Math.PI + .5) * UP, (to / Math.PI + .5) * UP,
                under ? .5f * SOLID : SOLID, (float) Math.hypot(near, Math.max(0, Math.max(bottom, -top))));
    }

    /**
     * A tree as the sun sees it.
     *
     * @param sunX  the way to the sun, as are {@code sunY} and {@code sunZ}, of length 1
     * @param reach metres from the camera up to which it matters
     */
    int lit(Crown crown, float x, float y, float z, float tall, float wide, int leaves, float sunX, float sunY, float sunZ, float reach) {
        float level = Math.max(1e-3f, (float) Math.hypot(sunX, sunZ)), out = crown.out() * wide;
        float middle = y + .5f * (crown.low() + crown.high()) * tall, half = .5f * (crown.high() - crown.low()) * tall;
        // across, and up as the sun has it
        float across = (x * sunZ - z * sunX) / level, up = middle * level - (x * sunX + z * sunZ) / level * sunY, size = half * level + out * sunY;
        float cell = Math.max(CELL, 2 * reach / UP);
        return add(leaves, (across - out) / cell, (across + out) / cell, (up - size) / cell + UP / 2f, (up + size) / cell + UP / 2f, SOLID,
                10_000 - (x * sunX + middle * sunY + z * sunZ));
    }

    /** A tree of which nothing is known: it keeps its leaves the longest and hides nothing. */
    int unknown(int leaves) { return add(leaves, 0, 0, 0, 0, 0, 0); }

    private int add(int leaves, double left, double right, double low, double high, float solid, float away) {
        if (trees == order.length) {
            int more = 2 * trees;
            triangles  = Arrays.copyOf(triangles, more);
            this.left  = Arrays.copyOf(this.left, more);
            this.right = Arrays.copyOf(this.right, more);
            this.low   = Arrays.copyOf(this.low, more);
            this.high  = Arrays.copyOf(this.high, more);
            this.solid = Arrays.copyOf(this.solid, more);
            this.away  = Arrays.copyOf(this.away, more);
            first      = Arrays.copyOf(first, more);
            order      = Arrays.copyOf(order, more);
        }
        triangles[trees]  = leaves;
        this.left[trees]  = (float) left;
        this.right[trees] = (float) Math.min(right, left + ROUND);
        this.low[trees]   = (float) Math.max(low, 0);
        this.high[trees]  = (float) Math.min(high, UP);
        this.solid[trees] = solid;
        this.away[trees]  = away;
        return trees++;
    }

    /**
     * Decides how many leaves each tree keeps.
     *
     * @param most    triangles
     * @param byRange whether the distance of a tree matters too
     */
    void settle(double most, boolean byRange) {
        long  now  = System.nanoTime();
        float step = Math.min(LONGEST_STEP, (now - time) * 1e-9f) * SPEED * (1 + GRADUAL);
        time = now;
        double all = fixed;
        for (int i = 0; i < trees; i++) all += triangles[i];
        if (all <= most && line >= 1) return;

        hide(byRange);
        float target = 1;
        if (all > most) {
            float from = -GRADUAL, to = 1;
            for (int i = 0; i < 12; i++) {
                float half = .5f * (from + to);
                if (total(half) > most) to = half;
                else                    from = half;
            }
            target = from;
        }
        line = Math.max(line - step, Math.min(line + step, target));
    }

    private double total(float line) {
        double sum = fixed;
        for (int i = 0; i < trees; i++) sum += triangles[i] * (1 - (1 - LEAST) * lost(first[i], line));
        return sum;
    }

    /** Of what it can lose, how much a tree does: 0 to 1. */
    private static float lost(float first, float line) { return Math.max(0, Math.min(1, (first - line) / GRADUAL)); }

    /** @param chance 0 to 1, always the same for a tree, so that not all change at once */
    int step(int tree, float chance) {
        if (line >= 1) return 0;
        return Math.min(STEPS - 1, (int) (lost(first[tree], line) * (STEPS - 1) + Math.min(.999f, chance)));
    }

    private void hide(boolean byRange) {
        Arrays.fill(light, 1);
        for (int i = 0; i < trees; i++) order[i] = (long) (away[i] * 64) << 32 | i;
        Arrays.sort(order, 0, trees);
        for (int n = 0; n < trees; n++) {
            int   i    = (int) order[n];
            float seen = pass(i);
            first[i] = byRange ? (1 - FAR_PART) * (1 - seen) + FAR_PART * Math.min(1, away[i] / FAR) : 1 - seen;
        }
    }

    /** The share of the light that gets to a crown, which then takes its part of it. */
    private float pass(int i) {
        float sum = 0, area = 0;
        int   x1 = (int) Math.ceil(right[i]), y1 = (int) Math.ceil(high[i]);
        for (int y = (int) low[i]; y < y1; y++) {
            float tall = Math.min(y + 1, high[i]) - Math.max(y, low[i]);
            for (int x = (int) Math.floor(left[i]); x < x1; x++) {
                float share = tall * (Math.min(x + 1, right[i]) - Math.max(x, left[i]));
                int   cell  = y * ROUND + Math.floorMod(x, ROUND);
                sum  += share * light[cell];
                area += share;
                light[cell] *= 1 - solid[i] * share;
            }
        }
        return area <= 0 ? 1 : sum / area;
    }
}