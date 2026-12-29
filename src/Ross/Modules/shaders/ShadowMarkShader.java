package Ross.Modules.shaders;

import org.lwjgl.opengl.GL20;

/** The steps by which it is marked where shadows are needed, see {@code res/shaders/shadow}. */
public final class ShadowMarkShader extends Shader {

    /** Along a side of the groups of all of them. */
    public static final int GROUP = 8;
    /** Pixels between the lines of sight along which the air is marked. */
    public static final int APART = 16;

    /** Fixed by a layout qualifier in the GLSL. */
    private static final int LEVEL = 0;

    private ShadowMarkShader(String file, ShaderDefines defines) { super("/shaders/shadow/" + file + ".glsl", defines); }

    /** What every pixel needs, or the air before it. */
    public static ShadowMarkShader mark(boolean air) {
        ShaderDefines defines = new ShaderDefines().put("GROUP", GROUP).put("APART", APART);
        return new ShadowMarkShader("mark", air ? defines.put("AIR", 1) : defines);
    }

    /** Makes a level of what {@code hiding/test.glsl} reads, the finest one from the marks. */
    public static ShadowMarkShader widen(boolean finest) {
        ShaderDefines defines = new ShaderDefines().put("GROUP", GROUP);
        return new ShadowMarkShader("widen", finest ? defines.put("FINEST", 1) : defines);
    }

    @Override protected void bindAttributes() { }

    /** Which level is made. The shader must be started. */
    public void loadLevel(int level) { GL20.glUniform1i(LEVEL, level); }
}