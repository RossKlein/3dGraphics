package Ross.Modules.shaders;

import org.lwjgl.opengl.GL20;

/** Lines that show what can be touched, see {@code res/shaders/collider/}. */
public final class ColliderShader extends Shader {

    // Fixed by layout qualifiers in the GLSL.
    private static final int OFFSET = 0, COLOUR = 1;

    public ColliderShader() { super("/shaders/collider/vertex.glsl", "/shaders/collider/fragment.glsl"); }

    @Override protected void bindAttributes() { }

    /**
     * The shader must be started.
     *
     * @param x from the camera to where the lines are measured from, metres, as are {@code y} and {@code z}
     */
    public void load(float x, float y, float z, float[] colour) {
        GL20.glUniform3f(OFFSET, x, y, z);
        GL20.glUniform3f(COLOUR, colour[0], colour[1], colour[2]);
    }
}
