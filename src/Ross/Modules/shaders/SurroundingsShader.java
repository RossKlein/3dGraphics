package Ross.Modules.shaders;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;
import org.lwjgl.opengl.GL20;

/** Makes the map of {@code common/surroundings.glsl}. The ground must be bound. */
public final class SurroundingsShader extends Shader {

    /** Texels along a side of its groups. */
    public static final int GROUP = 8;

    /** The ring of the ground whose points the map has: they are 16 m apart. */
    public static final int RING = 4;

    // Fixed by a layout qualifier in the GLSL.
    private static final int LEAFY = 0;

    public SurroundingsShader() {
        super("/shaders/surroundings/map.glsl", new ShaderDefines().put("RING_VERTS", World.RING_VERTS).put("LOD_COUNT", World.LOD_COUNT)
                .put("RING", RING).put("GROUND_KINDS", GroundType.values().length));
        float[] leafy = new float[GroundType.values().length];
        for (GroundType type : GroundType.values()) leafy[type.ordinal()] = type.leafy();
        startShader();
        GL20.glUniform1fv(LEAFY, leafy);
        stopShader();
    }

    @Override
    protected void bindAttributes() { }
}
