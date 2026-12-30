package Ross.Modules.shaders;

import Ross.Modules.space.Asteroids;
import org.lwjgl.opengl.GL20;

/** Draws the dust between the rocks of the opening over the whole picture, with its depth on texture unit 0, see {@code res/shaders/space/dust.glsl}. */
public final class DustShader extends Shader {

    // Fixed by layout qualifiers in the GLSL.
    private static final int SUN    = 0;
    private static final int CLOUDS = 1;

    public DustShader() { super("/shaders/sky/vertex.glsl", "/shaders/space/dust.glsl", new ShaderDefines().put("CLOUDS", Asteroids.DUST)); }

    /**
     * The shader must be started.
     *
     * @param sunX   from the camera, as are {@code sunY} and {@code sunZ}
     * @param clouds four numbers each: where it is from the camera, and its radius
     */
    public void load(float sunX, float sunY, float sunZ, float[] clouds) {
        GL20.glUniform3f(SUN, sunX, sunY, sunZ);
        GL20.glUniform4fv(CLOUDS, clouds);
    }

    @Override
    protected void bindAttributes() { bindAttributeLocation(0, "aPos"); }
}