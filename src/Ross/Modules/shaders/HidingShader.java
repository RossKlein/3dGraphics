package Ross.Modules.shaders;

import Ross.Modules.math.Mat4f;

import static org.lwjgl.opengl.GL20.*;

/** The steps by which the graphics card leaves out what is hidden, see {@code res/shaders/hiding}. */
public final class HidingShader extends Shader {

    /** Pixels along a side of the finest pieces of the depth, and how many levels of ever larger ones there are. */
    public static final int TILE = 8, LEVELS = 7;
    /** Pieces along a side of the groups that the depth is made in, and how many things or commands a group of the others takes. */
    public static final int GROUP = 8, MANY = 64;

    // Fixed by layout qualifiers in the GLSL.
    private static final int NUMBER = 0, RIGHT = 1, UP = 2, BACK = 3, LENS = 4, MOVED = 5, PIXELS = 6, ROWS = 1, SUNLIT = 4;

    private HidingShader(String file, ShaderDefines defines) { super("/shaders/hiding/" + file + ".glsl", defines); }

    /** Makes a level of the depth, the finest one from the picture. */
    public static HidingShader depths(boolean finest) {
        ShaderDefines defines = new ShaderDefines().put("GROUP", GROUP).put("TILE", TILE);
        return new HidingShader("depths", finest ? defines.put("FROM_PICTURE", 1) : defines);
    }

    /** Finds what can be seen. */
    public static HidingShader test(boolean second, boolean parts) {
        ShaderDefines defines = round(second).put("TILE", TILE).put("LEVELS", LEVELS);
        return new HidingShader("test", parts ? defines.put("PARTS", 1) : defines);
    }

    /** Finds what casts where a shadow is needed. */
    public static HidingShader needed(boolean parts) {
        ShaderDefines defines = new ShaderDefines().put("SUN", 1).put("LEVELS", LEVELS);
        return new HidingShader("test", parts ? defines.put("PARTS", 1) : defines);
    }

    /** Writes that into the commands. */
    public static HidingShader commands(boolean second) { return new HidingShader("commands", round(second)); }

    /** Finds what shows, by the numbers in the picture. */
    public static HidingShader marks() { return new HidingShader("marks", new ShaderDefines().put("GROUP", GROUP).put("SURFACE_READ", 1)); }

    /** Lists that. */
    public static HidingShader marked() { return new HidingShader("marked", new ShaderDefines()); }

    /** Writes that list into the commands. */
    public static HidingShader shownCommands() { return new HidingShader("commands", new ShaderDefines().put("SHOWN", 1)); }

    private static ShaderDefines round(boolean second) {
        return second ? new ShaderDefines().put("SECOND", 1) : new ShaderDefines();
    }

    @Override protected void bindAttributes() { }

    /** The level that is made, or how many things or commands there are. The shader must be started. */
    public void loadNumber(int number) { glUniform1i(NUMBER, number); }

    /**
     * The camera that saw the depth, for {@link #test}.
     *
     * @param x metres that the camera of now is from it, as are {@code y} and {@code z}
     */
    public void loadCamera(Mat4f view, Mat4f projection, float x, float y, float z, int width, int height) {
        glUniform3f(RIGHT, view.m00(), view.m01(), view.m02());
        glUniform3f(UP,    view.m10(), view.m11(), view.m12());
        glUniform3f(BACK,  view.m20(), view.m21(), view.m22());
        glUniform4f(LENS, projection.m00(), projection.m11(), projection.m22(), projection.m23());
        glUniform3f(MOVED, x, y, z);
        glUniform2f(PIXELS, width, height);
    }

    /**
     * A layer of the shadow map, for {@link #needed}.
     *
     * @param rows   three times four numbers that take a camera-relative position to where it is in the layer
     * @param pieces that the layer has along a side
     * @param all    whether all of the layer is needed
     */
    public void loadLayer(float[] rows, float pieces, int layer, boolean all) {
        glUniform4fv(ROWS, rows);
        glUniform3f(SUNLIT, pieces, layer, all ? 1 : 0);
    }
}