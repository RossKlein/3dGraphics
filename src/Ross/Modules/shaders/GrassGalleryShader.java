package Ross.Modules.shaders;

import org.lwjgl.opengl.GL20;

/** The ground of a gallery: one level square, with the beds painted on it by the pixel. */
public final class GrassGalleryShader extends Shader {

    /** Beds with a ground of their own. The uniforms are arrays of so many, one after the other, as the GLSL has them. */
    private final int beds;

    public GrassGalleryShader(int beds) {
        super("/shaders/grass/gallery_vertex.glsl", "/shaders/grass/gallery_fragment.glsl", new ShaderDefines().put("BEDS", beds));
        this.beds = beds;
    }

    @Override
    protected void bindAttributes() {
        // There are none.
    }

    /**
     * Sets a bed for good. The shader must be started.
     *
     * @param share of the ground that has the second colour
     * @param size  metres across its flecks
     * @param below share of the light that reaches it between the blades, more than 0
     */
    public void loadBed(int bed, float minX, float minZ, float maxX, float maxZ, int shape, int colour, int second, float share, float size, float below) {
        GL20.glUniform4f(bed, minX, minZ, maxX, maxZ);
        colour(beds + bed, colour);
        colour(2 * beds + bed, second);
        GL20.glUniform4f(3 * beds + bed, shape, share, size, below);
    }

    private static void colour(int location, int rgb) {
        GL20.glUniform3f(location, (rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }
}