package Ross.Modules.shaders;

/** One step of drawing the sun's rays. The sun comes from the {@code FrameData} uniform block. */
public class GodRaysShader extends Shader {

    public enum Step {
        /** Of the picture on texture unit 0, how much light comes from where. */
        LIGHT("light"),
        /** Of that on unit 0, the rays. */
        RAYS("fragment"),
        /** The picture on unit 0 with the rays on unit 1. */
        ADD("add");

        private final String file;

        Step(String file) { this.file = file; }
    }

    public GodRaysShader(Step step) {
        super("/shaders/godrays/vertex.glsl", "/shaders/godrays/" + step.file + ".glsl");
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
