package Ross.Modules.texture;

/**
 * Breaks a canvas as rock is broken: hundreds of straight cuts, each raising one side of itself a little and the other
 * sinking, long ones few and short ones many. A cut fades out towards its ends and away from itself.
 */
public final class Faults {

    private Faults() { }

    /**
     * @param longest metres, half the length of the longest cut
     * @param step    height of a step for each metre of half length
     * @param ragged  how far the lines stray, metres
     */
    public static void cut(Canvas canvas, int count, float longest, float shortest, float step, float ragged) {
        Fractal strayX = canvas.fractal(.18f, .62), strayY = canvas.fractal(.18f, .62);
        int     n = canvas.texels;
        float[] ox = new float[n * n], oy = new float[n * n];
        for (int y = 0, i = 0; y < n; y++) {
            for (int x = 0; x < n; x++, i++) {
                ox[i] = ragged * 3 * strayX.fbm((x + .5f) / n, (y + .5f) / n);
                oy[i] = ragged * 3 * strayY.fbm((x + .5f) / n, (y + .5f) / n);
            }
        }
        float[] rise = new float[n * n];
        float   main = canvas.range(0, 3.14f);
        for (int k = 0; k < count; k++) {
            float cx = canvas.range(0, canvas.metres), cy = canvas.range(0, canvas.metres);
            // a power law of lengths: as many times more cuts as they are shorter
            float r = 1 / (float) (1 / longest + canvas.random.nextDouble() * (1 / shortest - 1 / longest));
            float a = main + (canvas.random.nextBoolean() ? 0 : 1.9f) + canvas.range(-.7f, .7f);
            float nx = (float) StrictMath.cos(a), ny = (float) StrictMath.sin(a);
            float high = step * r * canvas.range(.4f, 1.3f) * (canvas.random.nextBoolean() ? 1 : -1);
            canvas.around(cx, cy, r, (i, dx, dy) -> {
                float across = (dx + ox[i]) * nx + (dy + oy[i]) * ny;
                float far = (dx * dx + dy * dy) / (r * r);
                float side = across > 0 ? 1 : -1;
                float away = Math.abs(across) / r;
                rise[i] += high * side * (1 - far) * (1 - far) * Math.max(0, 1 - away * 1.6f);
            });
        }
        for (int i = 0; i < rise.length; i++) canvas.height[i] += rise[i];
    }
}
