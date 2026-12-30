package Ross.Modules.shaders;

/** Draws the picture on texture unit 0 over another one, see {@code res/shaders/fade/fragment.glsl}. */
public final class FadeShader extends Shader {

    public FadeShader() { super("/shaders/smoothing/vertex.glsl", "/shaders/fade/fragment.glsl"); }

    /**
     * Once started.
     *
     * @param shows how much of it is seen, 0 to 1
     * @param grown how many times larger it is, about the middle
     */
    public void load(float shows, float grown) {
        uniform1f("uShows", shows);
        uniform1f("uGrown", grown);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}