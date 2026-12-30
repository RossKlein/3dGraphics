package Ross.Modules.shaders;

import Ross.Modules.space.Asteroids;
import org.lwjgl.opengl.GL20;

/**
 * Draws the rocks that the opening flies among, each by its number in the storage block at {@link #ROCKS}, see
 * {@code res/shaders/space/asteroid_vertex.glsl} for what that holds. The textures of their stone are an array bound to unit {@link #TEXTURES}.
 */
public final class AsteroidShader extends Shader {

    public static final int ROCKS      = 0;
    public static final int ROCK_BYTES = 64;
    public static final int TEXTURES   = 3;

    // Fixed by layout qualifiers in the GLSL.
    private static final int STONE = 8, SUN = 9;

    public AsteroidShader() {
        super("/shaders/space/asteroid_vertex.glsl", "/shaders/space/asteroid.glsl", StoneShader.sizes(new ShaderDefines()).put("LARGER", (float) Asteroids.LARGER));
    }

    /**
     * What is the same for all of them. The shader must be started.
     *
     * @param seconds since the opening began, by which they have tumbled
     * @param sunX    where the sun is from the camera, as are {@code sunY} and {@code sunZ}
     * @param detail  layer of the fine texture of their stone along its beds, as {@code across} and {@code large} are of the others
     */
    public void load(float seconds, float sunX, float sunY, float sunZ, int detail, int across, int large) {
        uniform1f("uSeconds", seconds);
        GL20.glUniform3f(SUN, sunX, sunY, sunZ);
        GL20.glUniform4i(STONE, detail, across, large, 0);
    }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }
}