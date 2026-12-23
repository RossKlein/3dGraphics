package Ross.Modules.config;

/**
 * Everything that makes one world different from another.
 *
 * @param seed        terrain is fully determined by this
 * @param timeOfDay   at the start: 0 = midnight, 0.25 = dawn, 0.5 = noon, 0.75 = dusk
 * @param hazeStart   distance in world units where haze begins
 * @param hazeDensity how quickly haze thickens beyond {@code hazeStart}
 * @param nearPlane   closest visible distance. Depth precision far away is proportional to it, so keep it as large
 *                    as the world allows
 */
public record SceneConfig(
        long       seed,
        float      timeOfDay,
        float      hazeStart,
        float      hazeDensity,
        float      nearPlane,
        BiomeRules biomes) {

    public static final SceneConfig OVERWORLD =
            new SceneConfig(0xDEADBEEF_CAFEBABEL, 0.45f, 1500f, 0.005f, 0.01f, BiomeRules.DEFAULT);
}
