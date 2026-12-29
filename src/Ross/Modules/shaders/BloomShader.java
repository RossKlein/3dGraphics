package Ross.Modules.shaders;

/** One step of the glow around what is brighter than white. All is tuned in {@code res/shaders/bloom/tuning.glsl}. */
public class BloomShader extends Shader {

    public enum Step {
        /** The picture on texture unit 0, for a target half its size. */
        SHRINK("shrink"),
        /** The one on unit 0, for a target twice its size that blends it in by its alpha. */
        WIDEN("widen");

        private final String file;

        Step(String file) { this.file = file; }
    }

    public BloomShader(Step step) {
        super("/shaders/smoothing/vertex.glsl", "/shaders/bloom/" + step.file + ".glsl");
    }

    /** For {@link Step#SHRINK}, once started: whether it is the picture itself, of which only the brightest is kept. */
    public void setFirst(boolean first) { uniform1i("uFirst", first ? 1 : 0); }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
