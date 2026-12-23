package Ross.Modules.world;

/**
 * World constants and (eventually) the chunk map + streaming manager.
 *
 * Constants are defined here as the single source of truth so that
 * ChunkCoord, ChunkMesh, LODSelector, and the shaders all agree.
 *
 * Full streaming/management logic (update loop, load/unload radii, instance
 * batches) will be added here once the individual chunk subsystems are tested.
 */
public final class World {

    private World() { }

    // ---- Spatial constants ------------------------------------------------

    /** Side length of one chunk in world units. */
    public static final float CHUNK_SIZE = 64f;

    /**
     * Number of vertices along one side of a full-resolution (LOD 0) chunk.
     * One quad per world unit, so there is one vertex more than CHUNK_SIZE.
     */
    public static final int HEIGHTMAP_SIZE = (int) CHUNK_SIZE + 1;

    /** Number of LOD levels pre-generated per chunk (0 = full, 4 = coarsest). */
    public static final int LOD_COUNT = 5;

    /**
     * Vertex count along one side for each LOD level; each level has half the
     * quads of the one before.
     * LOD 0 = 65, LOD 1 = 33, LOD 2 = 17, LOD 3 = 9, LOD 4 = 5.
     */
    public static final int[] LOD_GRID_SIZES = new int[LOD_COUNT];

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
     *   LOD 0: 255 ×  1 =  255 units (~4 chunks)
     *   LOD 1: 255 ×  2 =  510 units (~8 chunks)
     *   LOD 2: 255 ×  4 = 1020 units (~16 chunks)
     *   LOD 3: 255 ×  8 = 2040 units (~32 chunks)
     *   LOD 4: 255 × 16 = 4080 units (~64 chunks)
     */
    public static final int[] LOD_STEP = new int[LOD_COUNT];

    static {
        for (int lod = 0; lod < LOD_COUNT; lod++) {
            LOD_STEP[lod]       = 1 << lod;
            LOD_GRID_SIZES[lod] = ((HEIGHTMAP_SIZE - 1) >> lod) + 1;
        }
    }

    // ---- Load radii (in chunk units) -------------------------------------

    /** Start generating any chunk within this many chunks of the camera.
     *  (2r+1)² chunks are loaded simultaneously — at r=64 that is 16641.
     *  With CHUNK_SIZE=64 this covers 64×64=4096 world units in each direction. */
    public static final int LOAD_RADIUS   = 64;

    /** Unload any chunk further than this from the camera. */
    public static final int UNLOAD_RADIUS = 80;
}
