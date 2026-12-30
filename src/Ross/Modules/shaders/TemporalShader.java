package Ross.Modules.shaders;

import Ross.Modules.math.Mat4f;

/**
 * Blends a picture into those before it: its colours on texture unit 0, its depth on unit 1 and the blend so far on
 * unit 2. The camera comes from the {@code FrameData} uniform block.
 */
public class TemporalShader extends Shader {

    public TemporalShader() {
        super("/shaders/smoothing/vertex.glsl", "/shaders/temporal/fragment.glsl");
    }

    /** How many times larger than it is the sky is drawn, now and in the frame before. The shader has to be started. */
    public void setSkyZoom(float now, float before) { uniform2f("uSkyZoom", now, before); }

    /** Pixels right and up that the picture is shifted by. The shader has to be started, as for the others. */
    public void setShift(float x, float y) {
        uniform2f("uShift", x, y);
    }

    /** There is nothing to blend with. */
    public void setNoneBefore() {
        uniform1i("uAnyBefore", 0);
    }

    /**
     * The camera of the picture before.
     *
     * @param x       metres that the camera has moved since, as {@code y} and {@code z}
     * @param seconds since then
     */
    public void setBefore(Mat4f view, Mat4f projection, float x, float y, float z, float seconds) {
        uniform1i("uAnyBefore", 1);
        bindUniformMatrix4fvLocation(view, "uViewBefore", false);
        uniform2f("uZoomBefore", projection.m00(), projection.m11());
        uniform3f("uMoved", x, y, z);
        uniform1f("uSeconds", seconds);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
