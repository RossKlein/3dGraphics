package Ross.Modules.shaders;

import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassPictures;
import Ross.Modules.world.terrain.surface.GroundType;
import org.lwjgl.opengl.GL20;

/**
 * Draws clumps of grass without any mesh: its vertices only have a number, see {@code res/shaders/grass/vertex.glsl}.
 * Where the clumps are it reads from what a {@link GrassPlaceShader} has written.
 */
public final class GrassShader extends Shader {

    /** Rows of two vertices up a blade. */
    public static final int ROWS = 7;

    // Fixed by layout qualifiers in the GLSL.
    private static final int SLANT = 65, FIELD = 66, SOIL = 67, FIELDS = 68;

    public GrassShader() { this(GrassKinds.defines()); }

    /** For taking the {@link GrassPictures}. */
    public static GrassShader pictures() {
        return new GrassShader(GrassKinds.defines().put("VIEWED", 1).put("VIEW_METRES", (float) GrassPictures.METRES));
    }

    private GrassShader(ShaderDefines defines) {
        super("/shaders/grass/vertex.glsl", "/shaders/grass/fragment.glsl", defines.put("ROWS", ROWS));
        startShader();
        GrassKinds.load();
        stopShader();
    }

    @Override
    protected void bindAttributes() {
        // There are none.
    }

    /**
     * Which picture is taken next. The shader must be started.
     *
     * @param side  clumps along each side of the field
     * @param steep radians that is looked down
     * @param way   radians from x to z that is looked along
     */
    public void loadPicture(Grass kind, int side, double steep, double way, GroundType on) {
        boolean down = steep > 1.57;
        GL20.glUniform4f(SLANT, down ? 0 : (float) Math.cos(way), down ? 0 : (float) Math.sin(way),
                down ? 0 : (float) (1 / Math.tan(steep)), (float) Math.sin(steep));
        GL20.glUniform2i(FIELD, kind.ordinal(), side);
        int rgb = on.mean(.5, 1);
        GL20.glUniform3f(SOIL, (rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }

    /** Which fields are drawn for it: the first by x and z, the one that is taken being 0, and how many each way. */
    public void loadFields(int x, int z, int wide, int long_) { GL20.glUniform4i(FIELDS, x, z, wide, long_); }

    /** For the wind. The shader must be started. */
    public void loadSeconds(double seconds) { GL20.glUniform1f(GrassKinds.SECONDS, (float) seconds); }
}