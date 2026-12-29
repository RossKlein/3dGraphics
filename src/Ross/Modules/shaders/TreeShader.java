package Ross.Modules.shaders;

import Ross.Modules.tree.Bark;
import Ross.Modules.tree.BarkRecipe;
import org.lwjgl.opengl.GL20;

/**
 * Draws one {@code TreeMesh} at a time: wood with one {@code Bark}, or pictures of leaves with holes between them, see
 * {@code res/shaders/tree}.
 *
 * <p>Camera, sun and haze come from the {@code FrameData} uniform block.
 */
public final class TreeShader extends Shader {

    /** Texture units: arrays of the barks and of the leaves, each with their slopes, and for shadows how much sun gets through a crown. */
    public static final int BARKS = 0, BARK_SLOPES = 1, LEAVES = 2, LEAF_SLOPES = 3, SUN_SPOTS = 4;

    /** Metres a side that the picture at {@link #SUN_SPOTS} covers, after which it repeats. */
    public static final int SPOTS_METRES = 30;

    private static final String VERT  = "/shaders/tree/vertex.glsl";
    private static final String BARK  = "/shaders/tree/bark.glsl";
    private static final String LEAF  = "/shaders/tree/leaf.glsl";
    private static final String DEPTH = "/shaders/common/depth.glsl";

    // Fixed by layout qualifiers in the GLSL.
    private static final int ORIGIN = 0, LAYER = 1, PLAIN = 2, MOSS = 3, SHARE = 4, CROWN = 5;
    private static final int OWN = -2;

    private TreeShader(String fragment, ShaderDefines defines) {
        super(VERT, fragment, defines);
    }

    // For each: whether it draws many copies at once, whose records are bound as the storage block at 0 and say what
    // loadOrigin, loadShare and loadCrown say otherwise. Copies on the screen and in shadows are those that Hiding has picked.

    public static TreeShader wood(boolean copies) { return new TreeShader(BARK, picked(bark(copies), copies)); }

    /** As {@link #wood}, for trees that are only partly there, see {@link #loadShare}. */
    public static TreeShader fadingWood(boolean copies) { return new TreeShader(BARK, picked(bark(copies), copies).put("FADING", 1)); }

    private static ShaderDefines bark(boolean copies) {
        return defines(copies).put("BARK_METRES", Bark.METRES).put("BARK_SLOPE", BarkRecipe.MAX_SLOPE);
    }

    public static TreeShader leaves(boolean copies) {
        return new TreeShader(LEAF, defines(copies).put("LEAVES", 1).put("LEAF_SLOPE", 1f));
    }

    /**
     * As {@link #leaves}, but depth alone, for {@link #foremostLeaves} to go by. Leaves hide each other many times over, and
     * lighting them is most of the work. Copies write their number too, see {@code Hiding.shown}.
     */
    public static TreeShader leavesDepth(boolean copies) {
        ShaderDefines defines = picked(defines(copies), copies).put("LEAVES", 1).put("DEPTH", 1);
        return new TreeShader(LEAF, copies ? defines.put("NUMBERED", 1) : defines);
    }

    /** As {@link #leaves}, for depth that is there already and is compared for being equal. */
    public static TreeShader foremostLeaves(boolean copies) {
        return new TreeShader(LEAF, picked(defines(copies), copies).put("LEAVES", 1).put("LEAF_SLOPE", 1f).put("FOREMOST", 1));
    }

    /** As {@link #wood}, for copies in the panorama that water mirrors, all of which are drawn; and {@link #leavesPanorama} their leaves. */
    public static TreeShader woodPanorama() { return new TreeShader(BARK, bark(true).put("PANORAMA", 1)); }

    public static TreeShader leavesPanorama() {
        return new TreeShader(LEAF, defines(true).put("LEAVES", 1).put("LEAF_SLOPE", 1f).put("PANORAMA", 1));
    }

    /** As {@link #wood}, but depth alone, for the shadow map. */
    public static TreeShader woodShadow(boolean copies) { return new TreeShader(DEPTH, picked(defines(copies), copies)); }

    /**
     * As {@link #leaves}, but depth alone. It needs the pictures all the same.
     *
     * @param spotted whether some sun gets through, in spots
     */
    public static TreeShader leavesShadow(boolean copies, boolean spotted) {
        ShaderDefines defines = picked(defines(copies), copies).put("LEAVES", 1).put("DEPTH", 1);
        return new TreeShader(LEAF, spotted ? defines.put("SPOTS", 1).put("SPOTS_METRES", (float) SPOTS_METRES) : defines);
    }

    private static ShaderDefines picked(ShaderDefines defines, boolean copies) { return copies ? defines.put("PICKED", 1) : defines; }

    private static ShaderDefines defines(boolean copies) {
        ShaderDefines defines = new ShaderDefines();
        return copies ? defines.put("COPIES", 1).put("OWN", OWN) : defines;
    }

    @Override
    protected void bindAttributes() {
        // Locations are set by layout qualifiers in the vertex shader.
    }

    /** Where the origin of the next meshes is, from the camera. The shader must be started. */
    public void loadOrigin(float x, float y, float z) {
        GL20.glUniform3f(ORIGIN, x, y, z);
    }

    /** Which pixels the next meshes have: from and to which threshold of {@code common/dither.glsl}, 0 and 1 for all of them. */
    public void loadShare(float from, float to) {
        GL20.glUniform2f(SHARE, from, to);
    }

    /**
     * Lets some sun through the shadow of the next leaves, in spots. Only for a spotted {@link #leavesShadow}.
     *
     * @param x    of the middle of the crown, from the camera, as are {@code y} and {@code z}
     * @param seed another for every tree, more than 0
     */
    public void loadCrown(float x, float y, float z, int seed) {
        GL20.glUniform4f(CROWN, x, y, z, seed);
    }

    /** Lets nothing through the shadow of the next leaves but where the pictures have holes. */
    public void loadNoCrown() { GL20.glUniform4f(CROWN, 0, 0, 0, 0); }

    /**
     * What the next wood is covered with. Only for {@link #wood}.
     *
     * @param layer of its textures, or negative for {@code plain}, as {@code 0xRRGGBB}
     * @param moss  0 to 1
     */
    public void loadBark(int layer, int plain, float moss) {
        GL20.glUniform1i(LAYER, layer);
        GL20.glUniform3f(PLAIN, (plain >> 16 & 255) / 255f, (plain >> 8 & 255) / 255f, (plain & 255) / 255f);
        GL20.glUniform1f(MOSS, moss);
    }

    /** Covers the next wood with the bark that each tree's record names. Only for copies. */
    public void loadOwnBark(float moss) { loadBark(OWN, 0, moss); }
}