package Ross.Modules.grass;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Where a grass that stands in patches has them, for what is to stand among it. The same sums as {@code patchField} in
 * {@code res/shaders/grass/noise.glsl}, by which the graphics card places the clumps: change both together.
 */
public final class GrassPatches {

    /** How much more of the coast grass stands on crests than between them, and the metres that a crest stands over the land this far to each side. */
    private static final double CRESTS = .14, CRESTED = 2.7;
    public static final double CREST_REACH = 16;

    private GrassPatches() { }

    /**
     * Whether there is a patch of coast grass at a place of the world.
     *
     * @param above metres that the ground there lies over the mean of that {@link #CREST_REACH} metres to each side
     */
    public static boolean ofCoast(double x, double z, double above) {
        double wide  = Grass.COAST.patch, share = Grass.COAST.patched;
        double field = .65 * noise(x / wide, z / wide, 911) + .35 * noise(x / (.4 * wide), z / (.4 * wide), 912) + .16 * (noise(x / 70, z / 70, 913) - .5);
        double lift  = CRESTS * Math.max(-1, Math.min(1, above / CRESTED));
        return field + lift - .5 - .09 * Math.log((1 - share) / share) > 0;
    }

    private static double noise(double x, double z, int which) {
        int    i = (int) Math.floor(x), j = (int) Math.floor(z);
        double f = smoothstep(0, 1, x - i), g = smoothstep(0, 1, z - j);
        double low  = random(i, j, which)     + f * (random(i + 1, j, which)     - random(i, j, which));
        double high = random(i, j + 1, which) + f * (random(i + 1, j + 1, which) - random(i, j + 1, which));
        return low + g * (high - low);
    }

    private static double random(int x, int z, int which) { return (pcg(x + pcg(z + pcg(which))) >>> 8) / 16777216.0; }

    /** As the shader has it, whose numbers have no sign. */
    private static int pcg(int v) {
        int s = v * 747796405 + (int) 2891336453L;
        int w = ((s >>> ((s >>> 28) + 4)) ^ s) * 277803737;
        return (w >>> 22) ^ w;
    }
}
