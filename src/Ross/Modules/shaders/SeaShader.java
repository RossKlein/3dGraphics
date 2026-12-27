package Ross.Modules.shaders;

import Ross.Modules.world.World;

/**
 * Shader for the sea, drawn over the solid world: its surface seen from above, or what is seen from under it.
 *
 * Loads GLSL from {@code res/shaders/sea/}.  Camera, sun and wind come from the {@code FrameData} uniform block.
 */
public final class SeaShader extends Shader {

    /** Of the surface's grid: cells along a side of a patch, and patches all round the camera. */
    public static final int PATCH = 32, SECTORS = 24;
    /** Radians between two of its columns, and how much further out one row is than the one before, to its distance from the camera. */
    public static final double STEP = 2 * Math.PI / (PATCH * SECTORS);
    /** Metres to its last row, which stands for the horizon. */
    public static final float HORIZON = 5e6f;

    private SeaShader(String vertex, String fragment, ShaderDefines defines) {
        super("/shaders/sea/" + vertex, "/shaders/sea/" + fragment, defines);
    }

    /** Needs what {@code common/ground.glsl}, {@code common/waves.glsl} and {@code common/breakers.glsl} read. */
    public static SeaShader surface() {
        return new SeaShader("surface.glsl", "above.glsl", defines());
    }

    private static ShaderDefines defines() {
        return WaveShader.defines()
                .put("RING_VERTS", World.RING_VERTS)
                .put("LOD_COUNT",  World.LOD_COUNT)
                .put("PATCH",      PATCH)
                .put("COLUMNS",    PATCH * SECTORS)
                .put("HORIZON",    HORIZON);
    }

    /** The water that runs over the beach, on the ground's own grid. Needs the same. */
    public static SeaShader wash() {
        return new SeaShader("wash.glsl", "above.glsl", defines().put("WASH", 1));
    }

    /** On a quad over the whole picture. */
    public static SeaShader below() { return new SeaShader("vertex.glsl", "below.glsl", ShaderDefines.NONE); }

    /**
     * For {@link #surface} and {@link #wash}. The shader has to be started.
     *
     * @param height that the grid is made for: its rows lie as if seen from so many metres up
     * @param rows   of cells
     * @param seconds as {@code Waves} counts them, for the waves that come in to the shore
     * @param turns   likewise
     */
    public void loadGrid(float height, int rows, float seconds, int turns) {
        uniform1f("swellSeconds", seconds);
        uniform1f("swellTurns", turns);
        uniform1f("gridHeight", height);
        uniform1i("gridRows", rows);
    }

    @Override
    protected void bindAttributes() {
        bindAttributeLocation(0, "aPos");
        bindAttributeLocation(1, "aPatch");
    }
}
