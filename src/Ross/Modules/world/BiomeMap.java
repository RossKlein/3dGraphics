package Ross.Modules.world;

import Ross.Modules.config.BiomeRules;

/**
 * Maps (height, humidity) pairs to biomes, and provides the vertex color
 * palette used by {@link ChunkMesh} when building terrain geometry.
 *
 * <h3>Biome assignment</h3>
 * Height and humidity limits come from {@link BiomeRules}. Humidity [0,1]
 * breaks ties between vegetation types at the same altitude band.
 *
 * <pre>
 * height < seaLevel                                → OCEAN
 * height < beachLine                               → BEACH
 * height >= alpineLine                             → ALPINE
 * height >= mountainLine                           → MOUNTAINS
 * height >= hillLine                               → HILLS
 * otherwise, humidity < plainsHumidity             → PLAINS
 * otherwise, humidity < grasslandHumidity          → GRASSLAND
 * otherwise                                        → FOREST
 * </pre>
 *
 * <h3>Vertex colors</h3>
 * Each biome has a low-color and a high-color. {@link ChunkMesh} blends
 * between them using a per-vertex noise value to break up flat-looking areas.
 * Slope darkening and snow blending are applied on top in the terrain shader.
 */
public final class BiomeMap {

    // ---- Biome enum -------------------------------------------------------

    /**
     * The declaration order is the biome index: it orders the colour tables
     * here and in the terrain fragment shader, whose {@code biomeIndex} returns
     * these ordinals as literals.
     */
    public enum Biome {
        OCEAN,
        BEACH,
        PLAINS,
        GRASSLAND,
        FOREST,
        HILLS,
        MOUNTAINS,
        ALPINE
    }

    // ---- Static color tables (indexed by Biome.ordinal()) -----------------
    // Stored as flat float[] rather than per-call new float[]{...} to avoid
    // allocating a fresh array every time a vertex color is queried.
    // Previously colorLow()/colorHigh() each returned new float[4], causing
    // ~8 allocations + 3 lerp4() allocations per vertex — thousands of short-
    // lived objects per chunk build and the primary driver of GC pauses.

    private static final float[][] COLOR_LO = {
        { 0.10f, 0.25f, 0.55f, 1f }, // OCEAN
        { 0.82f, 0.76f, 0.55f, 1f }, // BEACH
        { 0.60f, 0.70f, 0.30f, 1f }, // PLAINS
        { 0.25f, 0.55f, 0.18f, 1f }, // GRASSLAND
        { 0.12f, 0.38f, 0.12f, 1f }, // FOREST
        { 0.45f, 0.50f, 0.25f, 1f }, // HILLS
        { 0.50f, 0.45f, 0.38f, 1f }, // MOUNTAINS
        { 0.85f, 0.87f, 0.90f, 1f }, // ALPINE
    };

    private static final float[][] COLOR_HI = {
        { 0.08f, 0.18f, 0.45f, 1f }, // OCEAN
        { 0.90f, 0.85f, 0.65f, 1f }, // BEACH
        { 0.70f, 0.75f, 0.35f, 1f }, // PLAINS
        { 0.30f, 0.62f, 0.22f, 1f }, // GRASSLAND
        { 0.08f, 0.28f, 0.10f, 1f }, // FOREST
        { 0.52f, 0.56f, 0.30f, 1f }, // HILLS
        { 0.58f, 0.52f, 0.44f, 1f }, // MOUNTAINS
        { 0.95f, 0.96f, 0.98f, 1f }, // ALPINE
    };

    private static final float[] ROCK_COLOR = { 0.42f, 0.40f, 0.36f, 1f };
    private static final float[] SNOW_COLOR = { 0.95f, 0.96f, 0.98f, 1f };

    private BiomeMap() { }

    // ---- Colors for the terrain shader ------------------------------------

    /** Low colour of every biome as RGBA rows, in {@link Biome} order. */
    public static float[][] colorsLow() {
        return copy(COLOR_LO);
    }

    /** High colour of every biome as RGBA rows, in {@link Biome} order. */
    public static float[][] colorsHigh() {
        return copy(COLOR_HI);
    }

    /** RGBA colour of the rock exposed on slopes. */
    public static float[] rockColor() {
        return ROCK_COLOR.clone();
    }

    /** RGBA colour of snow. */
    public static float[] snowColor() {
        return SNOW_COLOR.clone();
    }

    // ---- Assignment -------------------------------------------------------

    /**
     * Returns the biome for a vertex with the given height and humidity.
     *
     * @param height   terrain height in world units (from HeightmapGenerator)
     * @param humidity [0, 1] from HeightmapGenerator.humidityAt()
     * @param rules    height and humidity limits
     */
    public static Biome biomeAt(float height, float humidity, BiomeRules rules) {
        if (height < rules.seaLevel())      return Biome.OCEAN;
        if (height < rules.beachLine())     return Biome.BEACH;
        if (height >= rules.alpineLine())   return Biome.ALPINE;
        if (height >= rules.mountainLine()) return Biome.MOUNTAINS;
        if (height >= rules.hillLine())     return Biome.HILLS;

        if (humidity < rules.plainsHumidity())    return Biome.PLAINS;
        if (humidity < rules.grasslandHumidity()) return Biome.GRASSLAND;
        return Biome.FOREST;
    }

    /**
     * Writes the final blended RGBA vertex color for one terrain vertex
     * directly into {@code out[off..off+3]}.  No intermediate arrays are
     * allocated — all blending is done with local float variables.
     *
     * @param biome  biome assigned to this vertex
     * @param height vertex height (for snow blending)
     * @param slope  surface slope [0,1] — 0 = flat, 1 = vertical cliff
     * @param noise  per-vertex noise [0,1] — breaks up uniform areas
     * @param rules  rock slope and snow limits
     * @param out    destination array (must have length >= off+4)
     * @param off    write offset into {@code out}
     */
    public static void vertexColor(Biome biome, float height, float slope,
                                   float noise, BiomeRules rules,
                                   float[] out, int off) {
        float[] lo = COLOR_LO[biome.ordinal()];
        float[] hi = COLOR_HI[biome.ordinal()];

        // Blend lo→hi using per-vertex noise for natural variation
        float r = lo[0] + noise * (hi[0] - lo[0]);
        float g = lo[1] + noise * (hi[1] - lo[1]);
        float b = lo[2] + noise * (hi[2] - lo[2]);

        // Slope darkening: steep faces reveal rocky material
        float sf = clamp(slope * rules.rockSlope(), 0f, 1f);
        r = r + sf * (ROCK_COLOR[0] - r);
        g = g + sf * (ROCK_COLOR[1] - g);
        b = b + sf * (ROCK_COLOR[2] - b);

        // Snow blending above snow line
        if (height > rules.snowLine()) {
            float snowT = clamp((height - rules.snowLine()) / rules.snowFade(), 0f, 1f);
            r = r + snowT * (SNOW_COLOR[0] - r);
            g = g + snowT * (SNOW_COLOR[1] - g);
            b = b + snowT * (SNOW_COLOR[2] - b);
        }

        out[off    ] = r;
        out[off + 1] = g;
        out[off + 2] = b;
        out[off + 3] = 1f;
    }

    // ---- Utilities --------------------------------------------------------

    private static float[][] copy(float[][] rows) {
        float[][] out = new float[rows.length][];
        for (int i = 0; i < rows.length; i++) out[i] = rows[i].clone();
        return out;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
