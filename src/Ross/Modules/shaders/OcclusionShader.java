package Ross.Modules.shaders;

/** One step of the ambient occlusion. The camera comes from the {@code FrameData} uniform block. */
public class OcclusionShader extends Shader {

    public enum Step {
        /** Of the depth on texture unit 0, how near every second pixel is. */
        SHRINK("shrink"),
        /** Of that on unit 0 and the depth on unit 1, how open each of those is. */
        GATHER("gather"),
        /** Darkens the picture on unit 3, by the openness on unit 0, the nearness on unit 1 and the depth on unit 2. */
        LAY("lay");

        private final String file;

        Step(String file) { this.file = file; }
    }

    public OcclusionShader(Step step) {
        super("/shaders/smoothing/vertex.glsl", "/shaders/occlusion/" + step.file + ".glsl");
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
