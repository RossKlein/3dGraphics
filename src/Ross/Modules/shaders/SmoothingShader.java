package Ross.Modules.shaders;

/** Smooths edges and what is far away in a finished picture: its colours on texture unit 0, its depth on unit 1. */
public class SmoothingShader extends Shader {

    public SmoothingShader() {
        super("/shaders/smoothing/vertex.glsl", "/shaders/smoothing/fragment.glsl");
    }

    /** Whether edges are smoothed, and whether what is far away is blurred. The shader has to be started. */
    public void setWork(boolean edges, boolean blurs) {
        uniform1i("uEdges", edges ? 1 : 0);
        uniform1i("uBlurs", blurs ? 1 : 0);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}