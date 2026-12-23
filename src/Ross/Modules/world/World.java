package Ross.Modules.world;

/**
 * World constants, defined here as the single source of truth so that the terrain rings, their shaders and the
 * chunk classes agree.
 */
public final class World {

    private World() { }

    // ---- Spatial constants ------------------------------------------------

    /** Side length of one chunk in world units. */
    public static final float CHUNK_SIZE = 64f;

    /** Number of clipmap levels (0 = finest). */
    public static final int LOD_COUNT = 6;

    // ---- Geometry clipmap constants ---------------------------------------

    /**
     * Vertices per side of each clipmap ring, and the size of its GPU texture
     * (power of 2 — allows fast toroidal wrap via bitwise AND in the shader).
     */
    public static final int RING_VERTS = 256;
    public static final int RING_QUADS = RING_VERTS - 1;

    /** How far ring skirts hang below their edge, in cells of that ring. */
    public static final float RING_SKIRT_STEPS = 4f;

    /**
     * World units per cell for each clipmap LOD level.
     * Ring L covers RING_QUADS * LOD_STEP[L] world units per side:
     *   LOD 0: 255 ×  1 =  255 units
     *   LOD 1: 255 ×  2 =  510 units
     *   LOD 2: 255 ×  4 = 1020 units
     *   LOD 3: 255 ×  8 = 2040 units
     *   LOD 4: 255 × 16 = 4080 units
     *   LOD 5: 255 × 32 = 8160 units, so land reaches about 4 km from the camera
     */
    public static final int[] LOD_STEP = new int[LOD_COUNT];

    static {
        for (int lod = 0; lod < LOD_COUNT; lod++) {
            LOD_STEP[lod] = 1 << lod;
        }
    }

    // ---- Load radii (in chunk units) -------------------------------------

    /** Chunks within this many chunks of the camera are wanted; the coarsest prop LOD ends here. */
    public static final int LOAD_RADIUS = 64;
}
