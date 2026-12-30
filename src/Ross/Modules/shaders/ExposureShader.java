package Ross.Modules.shaders;

import Ross.Modules.math.Vec3f;
import Ross.Modules.view.Rounding;

/**
 * One step of getting the eye used to the light. All is tuned in {@code res/shaders/exposure/tuning.glsl}. The sun comes
 * from the {@code FrameData} uniform block.
 */
public class ExposureShader extends Shader {

    public enum Step {
        /** The picture on texture unit 0, as brightness on a few pixels. */
        SHRINK("/shaders/smoothing/vertex.glsl", "/shaders/exposure/shrink.glsl"),
        /** Of that on unit 0 and how far the eye was open on unit 1, how far it is open now, on a single pixel. */
        MEASURE("/shaders/smoothing/vertex.glsl", "/shaders/exposure/measure.glsl"),
        /** The picture on unit 0 as the eye sees it that is open as far as unit 1 has it. */
        SHOW("/shaders/exposure/vertex.glsl", "/shaders/exposure/fragment.glsl");

        private final String vertex, fragment;

        Step(String vertex, String fragment) {
            this.vertex   = vertex;
            this.fragment = fragment;
        }
    }

    public ExposureShader(Step step) {
        super(step.vertex, step.fragment);
    }

    /** For {@link Step#MEASURE}: since the eye was last measured, negative if never. The shader has to be started. */
    public void setSeconds(float seconds) {
        uniform1f("uSeconds", seconds);
    }

    /** For {@link Step#SHOW}: whether AgX maps the picture to the screen, or what is brighter than white is cut off. */
    public void setToneMapped(boolean toneMapped) {
        uniform1i("uToneMapped", toneMapped ? 1 : 0);
    }

    /** For {@link Step#SHOW}, once started: whether greens, shadows and highlights are corrected, see {@code exposure/grade.glsl}. */
    public void setColourCorrected(boolean corrected) {
        uniform1i("uColourCorrected", corrected ? 1 : 0);
    }

    /** For {@link Step#SHOW}, once started: whether unit 2 has a glow to add, see {@code bloom/tuning.glsl}. */
    public void setBlooms(boolean blooms) {
        uniform1i("uBlooms", blooms ? 1 : 0);
    }

    /** For {@link Step#SHOW}, once started: how the picture of the flat world is bent. */
    public void setRounding(Rounding rounding) {
        uniform1f("uOver", (float) rounding.over());
        if (rounding.over() <= 0) return;
        float high = (float) rounding.half(), wide = high * rounding.seen().aspect();
        setAxis("uSeenRight", rounding.axis(wide, 0, 0));
        setAxis("uSeenUp",    rounding.axis(0, high, 0));
        setAxis("uSeenAhead", rounding.axis(0, 0, -1));
    }

    private void setAxis(String name, Vec3f v) { uniform3f(name, v.x, v.y, v.z); }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}