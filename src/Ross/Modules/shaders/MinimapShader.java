package Ross.Modules.shaders;

/** Shader for the map in the corner. Loads GLSL from {@code res/shaders/minimap/}. */
public class MinimapShader extends Shader {

    private static final String VERT = "/shaders/minimap/vertex.glsl";
    private static final String FRAG = "/shaders/minimap/fragment.glsl";

    public MinimapShader() {
        super(VERT, FRAG);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }

    /** Where the map is on the screen: its centre and half its size in clip space, and half its size in pixels. */
    public void loadPlace(float x, float y, float halfWidth, float halfHeight, float halfPixels) {
        uniform2f("uCentre", x, y);
        uniform2f("uHalf", halfWidth, halfHeight);
        uniform1f("uPixels", halfPixels);
    }

    /** What part of the texture it shows: its centre and how far it reaches, both as a share of the texture. */
    public void loadMap(float x, float z, float reach) {
        uniform2f("uMap", x, z);
        uniform1f("uReach", reach);
    }

    /** Sine and cosine of the way the camera looks, clockwise from north. */
    public void loadHeading(float sine, float cosine) {
        uniform2f("uHeading", sine, cosine);
    }
}
