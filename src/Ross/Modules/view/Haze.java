package Ross.Modules.view;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.world.World;

/**
 * The haze of a world as it is seen from some height. From sea level it thickens evenly from where the world says. Haze lies low,
 * so the higher up one is, the less of it there is over the land below. There it is only a breath at first and thickens ever
 * faster, so that it still hides where the land ends.
 *
 * <p>It hides {@code 1 - exp(-((distance - start) * density) ^ bend)} of what is behind it.
 *
 * @param start   metres from the camera at which it begins
 * @param density how quickly it thickens beyond that
 * @param bend    1 if it does so evenly, more if hardly at first and then ever faster
 */
public record Haze(float start, float density, float bend) {

    /** Metres above the sea from which on it begins at the camera, as a breath, and not where the world says. */
    private static final float HIGH_UP = 1200;

    /** How much more bent it is for each {@link #HIGH_UP}: more leaves the land below clearer. */
    private static final float CLEARS_WITH_HEIGHT = 2.7f;

    /** Metres above the sea from which on it bends no more where the land goes on beyond the rings, or it would end in a wall. */
    private static final float BENDS_UP_TO = 6000;

    /** Metres above the sea over which it gives way to land beyond the rings, where a world has any. Further down it is as it is everywhere. */
    private static final float OPENS_FROM = 250, OPENS_TO = 2500;

    /** Metres to the side of the camera at which the land ends, unless the world says that it goes on. */
    static final float LAND_ENDS = World.RING_QUADS * World.LOD_STEP[World.LOD_COUNT - 1] / 2f;

    /** @param height of the camera, in metres above the sea */
    public static Haze from(float height, SceneConfig config) {
        if (height <= 0 || config.hazeStart() >= LAND_ENDS) return new Haze(config.hazeStart(), config.hazeDensity(), 1);
        float up    = height / HIGH_UP;
        float start = config.hazeStart() * Math.max(1 - up, 0);
        float bent  = config.landEnds() > LAND_ENDS ? Math.min(up, BENDS_UP_TO / HIGH_UP) : up;
        float bend  = 1 + CLEARS_WITH_HEIGHT * bent;
        // As thick at the end of the land as it is there from sea level
        double thick = config.hazeDensity() * (LAND_ENDS - config.hazeStart());
        float  opens = Math.max(0, Math.min(1, (height - OPENS_FROM) / (OPENS_TO - OPENS_FROM)));
        double ends  = LAND_ENDS + Math.max(0, config.landEnds() - LAND_ENDS) * opens * opens * (3 - 2 * opens);
        double end   = Math.hypot(ends, height);
        return new Haze(start, (float) (Math.pow(thick, 1 / bend) / (end - start)), bend);
    }
}
