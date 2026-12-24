package Ross.Modules.texture;

/**
 * Cracks as they are seen on broken stone: thin, wandering, branching lines that begin and end, widest in the middle.
 * They are collected first and cut in one go, so that where two cross the stone is not cut twice.
 */
public final class Cracks {

    private final Canvas    canvas;
    private final float[] cut;
    /** Of the flakes that stand proud of their cracks. */
    private final float[] rise;

    public Cracks(Canvas canvas) {
        this.canvas = canvas;
        this.cut  = new float[canvas.height.length];
        this.rise = new float[canvas.height.length];
    }

    /**
     * Branching cracks, run at random over the canvas.
     *
     * @param count  of them
     * @param length metres, about
     * @param width  metres at the widest
     * @param depth  metres at the widest
     * @param angle  general direction, radians
     * @param spread how far a crack's direction may be from it
     */
    public void branching(int count, float length, float width, float depth, float angle, float spread) {
        for (int i = 0; i < count; i++) {
            float x = canvas.range(0, canvas.metres), y = canvas.range(0, canvas.metres);
            walk(x, y, angle + canvas.range(-spread, spread), length * canvas.range(.5f, 1.5f), width, depth, 2);
        }
    }

    private void walk(float x, float y, float heading, float length, float width, float depth, int branches) {
        float step = canvas.metres / canvas.texels * 1.5f;
        float turn = 0, kink = 0;
        int   steps = Math.max(2, (int) (length / step));
        for (int i = 0; i < steps; i++) {
            float along = (i + .5f) / steps;
            float wide  = (float) Math.sqrt(Math.max(0, 4 * along * (1 - along)));
            // a slow wander, a direction held for some centimetres, and a jag at every step
            turn = turn * .93f + canvas.range(-.06f, .06f);
            if (canvas.random.nextInt(14) == 0) kink = canvas.range(-.6f, .6f);
            float a  = heading + turn + kink + canvas.range(-.3f, .3f);
            float nx = x + (float) StrictMath.cos(a) * step, ny = y + (float) StrictMath.sin(a) * step;
            float w = width * wide * canvas.range(.6f, 1.4f), d = depth * wide;
            stroke(x, y, nx, ny, w, d);
            x = nx;
            y = ny;
            if (branches > 0 && canvas.random.nextDouble() < 1.6 * step / length) {
                float side = canvas.random.nextBoolean() ? 1 : -1;
                walk(x, y, a + side * canvas.range(.6f, 1.3f), length * canvas.range(.2f, .45f),
                        width * .65f, depth * .65f, branches - 1);
            }
        }
    }

    /** Short curved cracks, where a shallow flake has begun to lift: one side stands proud of the other. */
    public void crescents(int count, float radius, float width, float depth, float lift) {
        float step = canvas.metres / canvas.texels;
        for (int i = 0; i < count; i++) {
            float cx = canvas.range(0, canvas.metres), cy = canvas.range(0, canvas.metres);
            float r = radius * canvas.range(.5f, 1.6f);
            // mostly open downwards, as flakes break away under their own weight
            float from = canvas.range(.2f, 1.6f), sweep = canvas.range(.9f, 2.4f);
            float wobble = canvas.range(0, 6.28f);
            int   steps = (int) (r * sweep / step) + 2;
            for (int k = 0; k <= steps; k++) {
                float along = k / (float) steps, a = from + sweep * along;
                float rr = r * (1 + .12f * (float) StrictMath.sin(a * 3.7f + wobble) + canvas.range(-.03f, .03f));
                float x = cx + rr * (float) StrictMath.cos(a), y = cy + rr * (float) StrictMath.sin(a);
                float wide = (float) Math.sqrt(Math.max(0, 4 * along * (1 - along)));
                stroke(x, y, x, y, width * wide, depth * wide);
                if (lift > 0) proud(x, y, (float) StrictMath.cos(a), (float) StrictMath.sin(a), r * .35f, lift * wide);
            }
        }
    }

    /** Raises what lies inward of a point of an arc, most at the arc; {@code ox} and {@code oy} point outward. */
    private void proud(float x, float y, float ox, float oy, float reach, float lift) {
        canvas.around(x, y, reach, (i, dx, dy) -> {
            float inward = -(dx * ox + dy * oy);
            if (inward <= 0) return;
            float d = (float) Math.sqrt(dx * dx + dy * dy) / reach;
            rise[i] = Math.max(rise[i], lift * (1 - d) * (1 - d));
        });
    }

    /** A V-shaped groove along a short straight piece; never thinner than a texel, or it would break into dots. */
    private void stroke(float x, float y, float toX, float toY, float width, float depth) {
        if (width <= 0) return;
        float texel = canvas.metres / canvas.texels;
        float reach = Math.max(width, texel);
        // a groove thinner than that is made shallower instead
        float full = depth * Math.min(1, .35f + .65f * width / texel);
        float ex = toX - x, ey = toY - y;
        float length = ex * ex + ey * ey;
        float half = (float) Math.sqrt(length) / 2;
        float mx = x + ex / 2, my = y + ey / 2;
        canvas.around(mx, my, reach + half, (i, dx, dy) -> {
            float px = dx + ex / 2, py = dy + ey / 2;
            float t = length > 0 ? Math.max(0, Math.min(1, (px * ex + py * ey) / length)) : 0;
            float ox = px - t * ex, oy = py - t * ey;
            float d = (float) Math.sqrt(ox * ox + oy * oy) / reach;
            if (d < 1) cut[i] = Math.max(cut[i], full * (1 - d * (.5f + .5f * d)));
        });
    }

    /** Cuts all collected cracks into the canvas, and darkens the material in them by {@code stain}. */
    public void apply(float stain) {
        float deepest = 1e-9f;
        for (float c : cut) deepest = Math.max(deepest, c);
        for (int i = 0; i < cut.length; i++) {
            canvas.height[i] += rise[i] - cut[i];
            if (cut[i] > 0) canvas.tone[i] -= stain * cut[i] / deepest;
        }
    }
}
