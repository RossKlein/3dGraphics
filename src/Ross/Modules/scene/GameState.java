package Ross.Modules.scene;

import Ross.Modules.math.Vec3f;

/**
 * Planned values shared between features, such as the bird's speed for the HUD. Nothing uses it yet;
 * docs/v4/flight-physics.md builds on it.
 *
 * Features do not call each other, so this is the one agreed place for data that crosses between them. All fields are
 * {@code volatile} because the update thread writes and the render thread reads.
 */
public class GameState {

    // ---- Bird ---------------------------------------------------------------
    // Written by the flight feature, read by the HUD, sky and particles.

    public volatile Vec3f birdPosition = new Vec3f(0, 100, 0);
    public volatile Vec3f birdVelocity = new Vec3f(0, 0, 0);
    public volatile float birdSpeed    = 0f;     // m/s, magnitude of velocity
    public volatile float birdAltitude = 100f;   // metres above terrain
    public volatile float birdHeading  = 0f;     // degrees, 0 = north, clockwise

    // ---- Environment --------------------------------------------------------
    // Read by the sky, haze and foliage shaders.

    public volatile String currentBiome = "grasslands"; // biome tag for ambient sound / tint
    public volatile float  windStrength = 0.3f;        // 0–1, drives foliage vertex shader
    public volatile float  windAngle    = 0f;          // degrees
}
