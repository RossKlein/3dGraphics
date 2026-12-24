package Ross.Modules.config;

/**
 * What a player would choose in a settings menu. Read at startup; the live window
 * size is {@link Ross.Modules.Window#getW()} and {@link Ross.Modules.Window#getH()}.
 *
 * @param fov       starting vertical field of view in degrees; scrolling changes it from there
 * @param mouseSensitivity degrees turned per pixel of mouse movement
 * @param wireframe draw geometry as lines
 * @param shadowResolution texels a side of each of the three layers of the shadow map
 * @param shadowDistance   metres from the camera to which the sun casts shadows
 */
public record UserSettings(
        int     windowWidth,
        int     windowHeight,
        float   fov,
        float   mouseSensitivity,
        boolean vsync,
        double  maxFps,
        boolean wireframe,
        int     shadowResolution,
        float   shadowDistance) {

    public static final UserSettings DEFAULT = new UserSettings(1720, 1000, 70f, 0.06f, true, 100, false, 2048, 1500f);
}
