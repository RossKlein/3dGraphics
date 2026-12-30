package Ross.Modules.shaders;

/** Draws black over the picture, see {@code res/shaders/fade/black.glsl}. */
public final class BlackShader extends Shader {

    public BlackShader() { super("/shaders/smoothing/vertex.glsl", "/shaders/fade/black.glsl"); }

    /** How black, 0 to 1. Once started. */
    public void load(double shows) { uniform1f("uShows", (float) shows); }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}