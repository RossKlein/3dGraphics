package Ross.Modules.config;

import Ross.Modules.math.Vec3f;

/**
 * Everything that makes one world different from another.
 *
 * @param seed        terrain is fully determined by this
 * @param timeOfDay   at the start: 0 = midnight, 0.25 = dawn, 0.5 = noon, 0.75 = dusk
 * @param hazeStart   distance in world units where haze begins, seen from sea level; further off from higher up
 * @param hazeDensity how quickly haze thickens beyond {@code hazeStart}
 * @param nearPlane   closest visible distance. Depth precision far away is proportional to it, so keep it as large
 *                    as the world allows
 * @param startPosition where the camera starts
 * @param flySpeed    camera speed in world units per second
 * @param landEnds    metres to the side of the camera at which the land ends for one who is high up, if that is further than its rings reach
 */
public record SceneConfig(
        long       seed,
        float      timeOfDay,
        float      hazeStart,
        float      hazeDensity,
        float      nearPlane,
        Vec3f      startPosition,
        float      flySpeed,
        float      landEnds) {

    /** With land as far as its rings reach. */
    public SceneConfig(long seed, float timeOfDay, float hazeStart, float hazeDensity, float nearPlane, Vec3f startPosition, float flySpeed) {
        this(seed, timeOfDay, hazeStart, hazeDensity, nearPlane, startPosition, flySpeed, 0);
    }

    /** The same world made from another seed. */
    public SceneConfig withSeed(long seed) {
        return new SceneConfig(seed, timeOfDay, hazeStart, hazeDensity, nearPlane, startPosition, flySpeed, landEnds);
    }

    /** The same world, entered somewhere else. */
    public SceneConfig withStartPosition(Vec3f startPosition) {
        return new SceneConfig(seed, timeOfDay, hazeStart, hazeDensity, nearPlane, startPosition, flySpeed, landEnds);
    }

    /** The same world with land that goes on for so many metres. */
    public SceneConfig withLandEnds(float landEnds) {
        return new SceneConfig(seed, timeOfDay, hazeStart, hazeDensity, nearPlane, startPosition, flySpeed, landEnds);
    }

    /** Starts over a bay, facing a beach, cliffs of several kinds and mountains. */
    public static final SceneConfig OVERWORLD =
            new SceneConfig(0xDEADBEEF_CAFEBABEL, 0.42f, 1000f, 0.00085f, 1f,
                    new Vec3f(-2048f, 90f, -9092f), 50f);

    /** No haze. {@code flySpeed} is unused: this world is viewed by orbiting. */
    public static final SceneConfig TEAPOT =
            new SceneConfig(0xDEADBEEF_CAFEBABEL, 0.45f, 1500f, 0f, 1f,
                    new Vec3f(0f, 0f, 30f), 50f);

    /** No haze. Starts a little above and before the small rocks of the first row, looking along -z over them all. */
    public static final SceneConfig GALLERY =
            new SceneConfig(0xDEADBEEF_CAFEBABEL, 0.42f, 1500f, 0f, 0.3f,
                    new Vec3f(0f, 7f, 18f), 25f);

    /** The stone gallery, lit as the other one, starting before its first stones. */
    public static final SceneConfig STONES =
            new SceneConfig(0L, 0.42f, 1500f, 0f, 0.3f, new Vec3f(-84f, 6f, 34f), 12f);

    /** The tree gallery, lit as the others, starting before the row of poles with the trees behind them. */
    public static final SceneConfig TREES =
            new SceneConfig(0L, 0.42f, 1500f, 0f, 0.2f, new Vec3f(0f, 9f, 22f), 12f);

    /** The grass gallery, lit as the others, starting before the row of beds. */
    public static final SceneConfig GRASSES =
            new SceneConfig(0L, 0.42f, 1500f, 0f, 0.1f, new Vec3f(0f, 9f, 34f), 8f);

    /** The gallery of bushes, moss and dead wood, lit as the others, starting above its avenue and looking at the dry grassland. */
    public static final SceneConfig ACCENTS =
            new SceneConfig(0L, 0.42f, 1500f, 0f, 0.2f, new Vec3f(-48f, 24f, 42f), 25f);

    /** Space, in the opening. At midnight, so that the eye does not open wide for so much black; the light is the scene's own. Nothing comes nearer than 60 metres. */
    public static final SceneConfig OPENING =
            new SceneConfig(0L, 0f, 1500f, 0f, 8f, new Vec3f(0f, 0f, 0f), 0f);

    /** The test forest, lit as the galleries, starting before its edge at the height of its crowns. */
    public static final SceneConfig FOREST =
            new SceneConfig(0L, 0.42f, 1500f, 0f, 0.2f, new Vec3f(0f, 40f, 570f), 25f);
}
