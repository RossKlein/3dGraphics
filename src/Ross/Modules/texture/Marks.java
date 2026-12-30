package Ross.Modules.texture;

/** Things stamped into a canvas one by one: spalls, pits, pebbles. */
public final class Marks {

    private Marks() { }

    /**
     * Where a curved flake has come away: a shallow bowl that runs out smoothly on one side and ends in a sharp ragged
     * edge on the other.
     */
    public static void spalls(Canvas canvas, int count, float radius, float depth, float ragged) {
        Fractal edge = canvas.fractal(radius, .65);
        for (int n = 0; n < count; n++) {
            float cx = canvas.range(0, canvas.metres), cy = canvas.range(0, canvas.metres);
            float r = radius * canvas.range(.45f, 1.55f);
            // the sharp side mostly upward, as the overhang of the flake that stayed
            float a = canvas.range(.5f, 2.6f);
            float ax = (float) StrictMath.cos(a), ay = (float) StrictMath.sin(a);
            float deep = depth * r / radius;
            canvas.around(cx, cy, r * 1.35f, (i, dx, dy) -> {
                float u = (cx + dx) / canvas.metres, v = (cy + dy) / canvas.metres;
                float d = (float) Math.sqrt(dx * dx + dy * dy) / r + ragged * edge.fbm(u, v);
                if (d >= 1) return;
                float t = Math.max(0, Math.min(1, ((dx * ax + dy * ay) / r + 1) / 2));
                canvas.height[i] -= deep * t * t * Noise.smooth(1, .96f, d);
            });
        }
    }

    /** Small holes, many of them little and few of them large. */
    public static void pits(Canvas canvas, int count, float smallest, float largest, float deep) {
        for (int n = 0; n < count; n++) {
            float cx = canvas.range(0, canvas.metres), cy = canvas.range(0, canvas.metres);
            float k = (float) canvas.random.nextDouble();
            float r = smallest + (largest - smallest) * k * k * k * k;
            float lean = canvas.range(-.4f, .4f);
            canvas.around(cx, cy, r * 1.3f, (i, dx, dy) -> {
                float d = (float) Math.sqrt(dx * dx + dy * dy * (1.4f + lean)) / r;
                d += 1.4f * (Noise.unit(i & 1023, i >>> 10, 71) - .5f) * .3f;
                if (d < 1) canvas.height[i] -= deep * r * (1 - d * d);
            });
        }
    }

    /**
     * Rounded pebbles bedded in a matrix, the larger first and the smaller between them. Each is a lopsided dome with a
     * tone of its own and a flattened or broken top.
     */
    public static void pebbles(Canvas canvas, int count, float smallest, float largest, float stand) {
        float[] top = canvas.height.clone();
        for (int n = 0; n < count; n++) {
            float cx = canvas.range(0, canvas.metres), cy = canvas.range(0, canvas.metres);
            float k = 1 - n / (float) count;
            float r = smallest + (largest - smallest) * k * k * k * k;
            float a = canvas.range(-.5f, .5f), long1 = canvas.range(1f, 1.6f);
            float cos = (float) StrictMath.cos(a), sin = (float) StrictMath.sin(a);
            float two = canvas.range(0, 6.28f), three = canvas.range(0, 6.28f);
            float base = canvas.sample(canvas.height, cx, cy) + canvas.range(-.35f, .2f) * r * stand;
            float cap = canvas.range(.55f, 1.3f), tiltX = canvas.range(-.3f, .3f), tiltY = canvas.range(-.3f, .3f);
            float own = canvas.range(-.5f, .5f);
            canvas.around(cx, cy, r * long1 * 1.3f, (i, dx, dy) -> {
                float x = (dx * cos + dy * sin) / long1, y = dy * cos - dx * sin;
                float length = (float) Math.sqrt(x * x + y * y);
                float round = (float) StrictMath.atan2(y, x);
                float rim = r * (1 + .13f * (float) StrictMath.sin(2 * round + two)
                        + .09f * (float) StrictMath.sin(3 * round + three));
                float d = length / rim;
                if (d >= 1) return;
                float dome = Math.min((float) Math.sqrt(1 - d * d), cap + (tiltX * x + tiltY * y) / r);
                float z = base + stand * r * dome;
                if (z > top[i]) {
                    top[i] = z;
                    canvas.tone[i] = own * Noise.smooth(1, .9f, d);
                }
            });
        }
        System.arraycopy(top, 0, canvas.height, 0, top.length);
    }
}
