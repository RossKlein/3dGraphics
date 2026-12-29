package Ross.Modules.shaders;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;
import org.lwjgl.opengl.GL20;

/** One step of drawing the mist on the ground, see {@code res/shaders/mist/}. The ground must be bound for both. */
public final class MistShader extends Shader {

    /** Texels along a side of the groups of {@link #map}. */
    public static final int GROUP = 8;

    /** The ring of the ground whose points the map has: they are 16 m apart. */
    private static final int RING = 4;

    // Fixed by layout qualifiers in the GLSL.
    private static final int MISTY = 0, SUNWARD = 0;

    private MistShader(ShaderDefines defines) { super("/shaders/mist/map.glsl", defines); }

    private MistShader() { super("/shaders/smoothing/vertex.glsl", "/shaders/mist/lay.glsl", defines()); }

    /** How much mist lies where. */
    public static MistShader map() {
        GroundType[] types = GroundType.values();
        MistShader shader = new MistShader(defines().put("GROUND_KINDS", types.length));
        float[] misty = new float[types.length];
        for (GroundType type : types) misty[type.ordinal()] = type.misty();
        shader.startShader();
        GL20.glUniform1fv(MISTY, misty);
        shader.stopShader();
        return shader;
    }

    /** Lays it over the world. */
    public static MistShader lay() { return new MistShader(); }

    /** Whether it is brighter towards the sun. Only for {@link #lay}, which must be started. */
    public void loadSunward(boolean on) { GL20.glUniform1f(SUNWARD, on ? 1 : 0); }

    static ShaderDefines defines() {
        return new ShaderDefines().put("RING_VERTS", World.RING_VERTS).put("LOD_COUNT", World.LOD_COUNT).put("RING", RING);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
    }
}
