package Ross.Modules.shaders;

import Ross.Modules.nest.NestTexture;

/** Draws the nest, see {@code res/shaders/nest}. */
public final class NestShader extends Shader {

    /** Texture units: an array of the {@link NestTexture}s, and one of their slopes. */
    public static final int COLOURS = 0, SLOPES = 1;

    private NestShader(String fragment) {
        super("/shaders/nest/vertex.glsl", fragment, new ShaderDefines().put("SLOPE", NestTexture.MAX_SLOPE)
                .put("TWIGS_METRES", NestTexture.WOUND.metres).put("BARK_METRES", NestTexture.BARK.metres));
    }

    public static NestShader lit() { return new NestShader("/shaders/nest/fragment.glsl"); }

    /** Its depth alone, for the shadow map. */
    public static NestShader shadow() { return new NestShader("/shaders/common/depth.glsl"); }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }

    /** Where it is, from the camera. Once started, as {@link #loadSwings}. */
    public void loadOrigin(double x, double y, double z) { uniform3f("uOrigin", (float) x, (float) y, (float) z); }

    /** Metres a second that the wind moves it by. Only for {@link #lit}. */
    public void loadSwings(double speed) { uniform1f("uSwings", (float) speed); }
}