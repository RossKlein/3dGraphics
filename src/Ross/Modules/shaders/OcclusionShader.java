package Ross.Modules.shaders;

/** One step of the ambient occlusion. The camera comes from the {@code FrameData} uniform block. */
public class OcclusionShader extends Shader {

    public enum Step {
        /** Of the depth on texture unit 0, how near the nearest of every two by two pixels is. */
        SHRINK("shrink"),
        /** Of that on unit 0 and the depth on unit 1, how open each of those is. */
        GATHER("gather");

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
