package Ross.Modules.shaders;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.far.FarPiece;

/** Draws one of the frames of land beyond the rings of the ground, which has to be bound. See {@code res/shaders/farland/vertex.glsl}. */
public final class FarLandShader extends Shader {

    /** Cells along a side of a frame, and between which of its points, counted from its middle, it has a hole. */
    public static final int SIDE = 512, HOLE_FROM = -(SIDE / 4 - 1), HOLE_TO = SIDE / 4 - 2;

    public FarLandShader() {
        super("/shaders/farland/vertex.glsl", "/shaders/farland/fragment.glsl", new ShaderDefines()
                .put("RING_VERTS", World.RING_VERTS).put("LOD_COUNT", World.LOD_COUNT)
                .put("SIDE", SIDE).put("HOLE_FROM", HOLE_FROM).put("HOLE_TO", HOLE_TO).put("SPACING", (float) FarPiece.SPACING));
    }

    @Override
    protected void bindAttributes() {
        // The vertex shader goes by gl_VertexID alone.
    }

    /**
     * Picks the frame that the next draw is of. The shader must be started.
     *
     * @param x     of its middle, from the camera, as is {@code z}
     * @param texel of the map there, along x, and {@code row} along z
     * @param every points of the map from one of its own to the next
     */
    public void loadFrame(float x, float z, int texel, int row, int every) {
        uniform2f("middle", x, z);
        uniform2i("texel", texel, row);
        uniform1i("every", every);
    }
}
