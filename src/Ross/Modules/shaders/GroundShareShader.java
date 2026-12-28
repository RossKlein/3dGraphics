package Ross.Modules.shaders;

import Ross.Modules.world.World;

import static org.lwjgl.opengl.GL20.glUniform1i;
import static org.lwjgl.opengl.GL20.glUniform4i;

/** Works out how much of the ground is of each kind, see {@code res/shaders/terrain/shares.glsl}. The ground must be bound. */
public final class GroundShareShader extends Shader {

    /** Texels along a side of the groups it works in. */
    public static final int GROUP = 8;

    // Fixed by layout qualifiers in the GLSL.
    private static final int RING = 0, STRETCH = 1;

    /**
     * @param first ring that has shares
     * @param wider rings coarser from which what grows takes its shares
     */
    public GroundShareShader(int first, int wider) {
        super("/shaders/terrain/shares.glsl", new ShaderDefines()
                .put("RING_VERTS", World.RING_VERTS).put("LOD_COUNT", World.LOD_COUNT)
                .put("FIRST", first).put("WIDER", wider).put("GROUP", GROUP));
    }

    @Override protected void bindAttributes() { }

    /** Picks the ring and the stretch of it, in half steps with exclusive ends, that the next dispatch is of. The shader must be started. */
    public void load(int ring, int x0, int z0, int x1, int z1) {
        glUniform1i(RING, ring);
        glUniform4i(STRETCH, x0, z0, x1, z1);
    }
}