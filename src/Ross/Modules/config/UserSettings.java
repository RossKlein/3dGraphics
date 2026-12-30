package Ross.Modules.config;

/**
 * What a player chooses in the settings menu. {@link LiveSettings} holds the ones that apply now and saves them. The
 * live window size is {@link Ross.Modules.Window#getW()} and {@link Ross.Modules.Window#getH()}.
 *
 * @param windowWidth  of the window while it is not maximized
 * @param windowHeight of the window while it is not maximized
 * @param maximized whether the window opens maximized
 * @param fov       vertical field of view in degrees; scrolling changes it from there
 * @param mouseSensitivity degrees turned per pixel of mouse movement
 * @param flightSensitivity how many times as much the mouse turns and banks the bird in flight, and how many times as
 *                  quickly A and D bank it
 * @param flySpeed  metres a second at which the camera flies in the overworld; the brackets change it from there. The
 *                  other worlds have speeds of their own, which go up and down with this one
 * @param maxFps    most frames drawn in a second, or 0 for no limit
 * @param pictureScale share of the window's pixels, across and up, that the world is drawn with; the UI has them all
 * @param toneMapped   whether AgX maps light brighter than white to the screen, or it is cut off
 * @param colourCorrected  whether greens are calmer, shadows cooler and highlights warmer than they come out of that
 * @param ambientOcclusion whether things that stand close together darken each other
 * @param lightShafts whether the sun lights the air in shafts between trees
 * @param glossyLeaves whether leaves mirror the sun and the sky
 * @param bloom     whether what is brighter than white glows
 * @param wireframe draw geometry as lines
 * @param shadowResolution texels a side of each of the three layers of the shadow map
 * @param shadowDistance   metres from the camera to which the sun casts shadows
 */
public record UserSettings(
        int     windowWidth,
        int     windowHeight,
        boolean maximized,
        float   fov,
        float   mouseSensitivity,
        float   flightSensitivity,
        float   flySpeed,
        boolean vsync,
        double  maxFps,
        float   pictureScale,
        boolean toneMapped,
        boolean colourCorrected,
        boolean ambientOcclusion,
        boolean lightShafts,
        boolean glossyLeaves,
        boolean bloom,
        boolean wireframe,
        int     shadowResolution,
        float   shadowDistance) {

    public static final UserSettings DEFAULT =
            new UserSettings(1720, 1000, true, 70f, 0.06f, 1f, 50f, true, 100, 1f, true, true, true, true, true, true, false, 2048, 1500f);

    public UserSettings withMaximized(boolean maximized) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withFov(float fov) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withMouseSensitivity(float mouseSensitivity) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withFlightSensitivity(float flightSensitivity) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withFlySpeed(float flySpeed) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withVsync(boolean vsync) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withMaxFps(double maxFps) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withPictureScale(float pictureScale) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withColourCorrected(boolean colourCorrected) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withAmbientOcclusion(boolean ambientOcclusion) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withLightShafts(boolean lightShafts) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withGlossyLeaves(boolean glossyLeaves) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withBloom(boolean bloom) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }

    public UserSettings withToneMapped(boolean toneMapped) {
        return new UserSettings(windowWidth, windowHeight, maximized, fov, mouseSensitivity, flightSensitivity, flySpeed, vsync, maxFps,
                pictureScale, toneMapped, colourCorrected, ambientOcclusion, lightShafts, glossyLeaves, bloom, wireframe,
                shadowResolution, shadowDistance);
    }
}
