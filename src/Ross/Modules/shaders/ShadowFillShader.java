package Ross.Modules.shaders;

import org.lwjgl.opengl.GL20;

/** Fills a layer of the shadow map with how deep it is needed, see {@code res/shaders/shadow/fill_vertex.glsl}. */
public final class ShadowFillShader extends Shader {

    // Fixed by layout qualifiers in the GLSL.
    private static final int LAYER = 0, SLACK = 1;

    /** @param piece texels along a side of a piece */
    public ShadowFillShader(int piece) {
        super("/shaders/shadow/fill_vertex.glsl", "/shaders/common/depth.glsl", new ShaderDefines().put("PIECE", piece));
    }

    @Override protected void bindAttributes() { }

    /**
     * The shader must be started.
     *
     * @param pieces along a side
     * @param slack  added to the depth, 1 for all of it
     */
    public void loadLayer(int layer, int pieces, int texels, float slack) {
        GL20.glUniform3i(LAYER, layer, pieces, texels);
        GL20.glUniform1f(SLACK, slack);
    }
}