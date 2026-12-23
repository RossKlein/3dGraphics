package Ross.Modules.config;

/**
 * How height, humidity and slope turn into biomes and ground colour. Terrain
 * shaders get these values as {@code #define}s, so this is their only home.
 * Heights are in world units.
 *
 * @param plainsHumidity    below this, low ground is plains
 * @param grasslandHumidity below this, low ground is grassland; above it, forest
 * @param snowFade          height over which snow fades in above {@code snowLine}
 * @param rockSlope         how quickly slopes turn to bare rock
 */
public record BiomeRules(
        float seaLevel,
        float beachLine,
        float hillLine,
        float mountainLine,
        float alpineLine,
        float snowLine,
        float plainsHumidity,
        float grasslandHumidity,
        float snowFade,
        float rockSlope) {

    public static final BiomeRules DEFAULT =
            new BiomeRules(0f, 20f, 250f, 600f, 900f, 800f, 0.30f, 0.60f, 30f, 1.8f);
}
