package Ross.Instance.features.terrain;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.stream.TerrainStore;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * One level of a geometry clipmap.
 *
 * <h3>Geometry</h3>
 * A static {@code RING_QUADS × RING_QUADS} grid (255 × 255 quads,
 * 256 × 256 vertices). Vertex positions are computed entirely in the
 * vertex shader from {@code gl_VertexID} — no position VBO is needed.
 *
 * <h3>Textures</h3>
 * Heights ({@code R32F}) and soil colours with rock ({@code RGBA8}), both {@code RING_VERTS × RING_VERTS}. They are
 * addressed by world position: the point at step {@code (sx, sz)} of this level lives in texel
 * {@code (sx & 255, sz & 255)}. Moving therefore rewrites only what is newly exposed, and since a tile is aligned to
 * a fraction of the texture, any part of one is a single unbroken rectangle in it.
 *
 * <h3>Missing tiles</h3>
 * The ring never generates terrain. Where a tile is not ready it shows a coarser level's ground and copies the tile
 * in once it arrives.
 *
 * <h3>Threading</h3>
 * All methods that touch GL state must run on the GL thread.
 */
final class TerrainRing {

    // ---- Ring identity ----------------------------------------------------

    public final int   lod;
    public final int   NV;     // vertices per side = World.RING_VERTS = 256
    public final int   NQ;     // quads per side    = World.RING_QUADS = 255
    public final float step;   // world units per cell = World.LOD_STEP[lod]

    // ---- Skirt constants (must match vertex.glsl) -------------------------

    /**
     * Regular vertex IDs: 0 .. NV*NV-1  (ix = vid/NV, iz = vid%NV).
     *
     * Outer skirt vertices start here.  Each of the 4 outer edges stores NV
     * sunk copies of its edge vertices, laid out as:
     *   edge 0 (iz=0,  top):    OUTER_BASE + 0*NV + ix   → ix=0..NV-1, iz=0
     *   edge 1 (iz=NQ, bottom): OUTER_BASE + 1*NV + ix   → ix=0..NV-1, iz=NQ
     *   edge 2 (ix=0,  left):   OUTER_BASE + 2*NV + iz   → ix=0, iz=0..NV-1
     *   edge 3 (ix=NQ, right):  OUTER_BASE + 3*NV + iz   → ix=NQ, iz=0..NV-1
     */
    public static final int OUTER_BASE  = World.RING_VERTS * World.RING_VERTS; // 65536

    /**
     * Hole (inner ring perimeter) skirt vertex base.  Only used in IBO for LOD > 0.
     * Layout (IHW = HOLE_END - HOLE_START = 126 vertices per inner edge):
     *   edge 0 (iz=HOLE_START, inner top):    INNER_BASE + 0*IHW + j
     *   edge 1 (iz=HOLE_END-1, inner bottom): INNER_BASE + 1*IHW + j
     *   edge 2 (ix=HOLE_START, inner left):   INNER_BASE + 2*IHW + j
     *   edge 3 (ix=HOLE_END-1, inner right):  INNER_BASE + 3*IHW + j
     * where j = 0..IHW-1.
     */
    public static final int HOLE_START  = 65;
    public static final int HOLE_END    = World.RING_VERTS - HOLE_START; // 191
    public static final int IHW         = HOLE_END - HOLE_START;         // 126
    public static final int INNER_BASE  = OUTER_BASE + 4 * World.RING_VERTS; // 66560

    // ---- GL handles -------------------------------------------------------

    private int heightTex;     // R32F
    private int colourTex;     // RGBA8, raw bytes
    private int vaoId;         // VAO (no VBOs — vertex shader uses gl_VertexID)
    private int eboId;         // index buffer
    public  int indexCount;    // total indices including skirts

    // ---- Contents ---------------------------------------------------------

    /** Ring centre in steps; the textures hold the steps from {@code centre - NV/2} to {@code centre + NV/2 - 1}. */
    private int centerStepX, centerStepZ;
    private boolean filled;

    /** Tiles the window shows a stand-in for. */
    private final Set<TileKey> waiting = new HashSet<>();

    // ---- Reusable upload buffers ------------------------------------------

    /** Each holds one tile, the most that is uploaded at once. */
    private FloatBuffer heightBuf;
    private IntBuffer   colourBuf;

    // -----------------------------------------------------------------------

    public TerrainRing(int lod) {
        this.lod  = lod;
        this.NV   = World.RING_VERTS;
        this.NQ   = World.RING_QUADS;
        this.step = World.LOD_STEP[lod];
    }

    // ---- GL lifecycle -----------------------------------------------------

    /** Allocate textures, VAO, and IBO. Must be on the GL thread. */
    public void initGL() {
        heightTex = createTexture(GL30.GL_R32F, GL11.GL_RED, GL11.GL_FLOAT);
        colourTex = createTexture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);

        // VAO (vertex-less — only an IBO; vertex shader derives positions from gl_VertexID)
        vaoId = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vaoId);

        // ---- IBO layout -------------------------------------------------------
        //
        // Section 1 — main terrain grid (same as before, HOLE_START/END are the
        //             static constants defined above):
        //   LOD 0: full NQ×NQ grid
        //   LOD > 0: hollow frame omitting inner HOLE_START..HOLE_END-1 square
        //
        // Why holeStart=65 (not 64):
        //   Rings snap centers to their own step size; worst-case misalignment
        //   between adjacent rings = step_coarse/2.  Fine outer radius = 127.5 *
        //   step_fine = 63.75 * step_coarse.  holeStart=64 → hole radius exactly
        //   64 * step_coarse, so the fine ring can be short by 0.25 * step_coarse
        //   under worst misalignment.  holeStart=65 → 63 * step_coarse hole radius,
        //   guaranteeing ≥ 0.75 * step_coarse overlap in all cases.
        //
        // Section 2 — outer-perimeter skirts (all 4 edges, all LODs):
        //   Sunk copies of edge vertices hang down by ringStep * 4 world units
        //   (computed in the vertex shader from the skirt vertex ID range).
        //   Winding verified CCW for each edge's outward normal direction.
        //
        // Section 3 — inner-hole skirts (LOD > 0 only):
        //   Sunk copies of the hole-perimeter vertices bridge the gap between
        //   the coarse ring's inner boundary and the finer ring's outer boundary.

        int frameQuads = (lod == 0) ? (NQ * NQ)
                                    : (NQ * NQ - IHW * IHW);
        int outerSkirtIndices = 4 * NQ * 6;
        indexCount = frameQuads * 6 + outerSkirtIndices;

        IntBuffer ib = MemoryUtil.memAllocInt(indexCount);

        // ---- Section 1: main grid -------------------------------------------
        for (int ix = 0; ix < NQ; ix++) {
            for (int iz = 0; iz < NQ; iz++) {
                if (lod > 0
                        && ix >= HOLE_START && ix < HOLE_END
                        && iz >= HOLE_START && iz < HOLE_END) {
                    continue;
                }
                // CCW winding → upward normal (matches original terrain)
                int v0 =  ix      * NV + iz;
                int v1 =  ix      * NV + iz + 1;
                int v2 = (ix + 1) * NV + iz;
                int v3 = (ix + 1) * NV + iz + 1;
                ib.put(v0).put(v1).put(v2);
                ib.put(v1).put(v3).put(v2);
            }
        }

        // ---- Section 2: outer-perimeter skirts ------------------------------
        // Skirts face INWARD (toward the ring center / the player), so they are
        // visible when the player looks outward from the ring's interior.
        // This covers the height-seam gap at each ring boundary as seen from
        // the player's perspective.
        //
        // Winding gives CCW normal pointing toward the ring center:
        //   top    (iz=0):  inward = +Z → T(v0,s0,v1) T(v1,s0,s1)
        //   bottom (iz=NQ): inward = -Z → T(v0,v1,s0) T(v1,s1,s0)
        //   left   (ix=0):  inward = +X → T(v0,v1,s0) T(v1,s1,s0)
        //   right  (ix=NQ): inward = -X → T(v0,s0,v1) T(v1,s0,s1)

        // Top (iz = 0, inward normal = +Z)
        for (int ix = 0; ix < NQ; ix++) {
            int v0 =  ix      * NV;
            int v1 = (ix + 1) * NV;
            int s0 = OUTER_BASE           + ix;
            int s1 = OUTER_BASE           + ix + 1;
            ib.put(v0).put(s0).put(v1);
            ib.put(v1).put(s0).put(s1);
        }

        // Bottom (iz = NQ, inward normal = -Z)
        for (int ix = 0; ix < NQ; ix++) {
            int v0 =  ix      * NV + NQ;
            int v1 = (ix + 1) * NV + NQ;
            int s0 = OUTER_BASE + NV      + ix;
            int s1 = OUTER_BASE + NV      + ix + 1;
            ib.put(v0).put(v1).put(s0);
            ib.put(v1).put(s1).put(s0);
        }

        // Left (ix = 0, inward normal = +X)
        for (int iz = 0; iz < NQ; iz++) {
            int v0 = iz;
            int v1 = iz + 1;
            int s0 = OUTER_BASE + 2 * NV + iz;
            int s1 = OUTER_BASE + 2 * NV + iz + 1;
            ib.put(v0).put(v1).put(s0);
            ib.put(v1).put(s1).put(s0);
        }

        // Right (ix = NQ, inward normal = -X)
        for (int iz = 0; iz < NQ; iz++) {
            int v0 = NQ * NV + iz;
            int v1 = NQ * NV + iz + 1;
            int s0 = OUTER_BASE + 3 * NV + iz;
            int s1 = OUTER_BASE + 3 * NV + iz + 1;
            ib.put(v0).put(s0).put(v1);
            ib.put(v1).put(s0).put(s1);
        }

        ib.flip();
        eboId = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, eboId);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, ib, GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(ib);

        GL30.glBindVertexArray(0);

        heightBuf = MemoryUtil.memAllocFloat(TileKey.SAMPLES * TileKey.SAMPLES);
        colourBuf = MemoryUtil.memAllocInt(TileKey.SAMPLES * TileKey.SAMPLES);
    }

    /** An uninitialised texture the size of the ring; {@code GL_REPEAT} does the wrapping. */
    private int createTexture(int internalFormat, int format, int type) {
        int id = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, NV, NV, 0, format, type, (ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        return id;
    }

    /** Free all GL resources. Must be on the GL thread. */
    public void dispose() {
        GL30.glDeleteVertexArrays(vaoId);
        GL15.glDeleteBuffers(eboId);
        GL11.glDeleteTextures(heightTex);
        GL11.glDeleteTextures(colourTex);
        MemoryUtil.memFree(heightBuf);
        MemoryUtil.memFree(colourBuf);
    }

    // ---- Texture fill -----------------------------------------------------

    /**
     * Moves the ring to the camera, fills what that exposes and copies in tiles that have arrived. The first call
     * fills everything. GL thread only.
     */
    public void update(TerrainStore store, float camX, float camZ) {
        int newCX = Math.round(camX / step);
        int newCZ = Math.round(camZ / step);
        int dx = newCX - centerStepX;
        int dz = newCZ - centerStepZ;
        centerStepX = newCX;
        centerStepZ = newCZ;

        int x0 = originStepX(), x1 = x0 + NV;
        int z0 = originStepZ(), z1 = z0 + NV;
        if (!filled || Math.abs(dx) >= NV || Math.abs(dz) >= NV) {
            fill(store, x0, z0, x1, z1);
            filled = true;
        } else {
            if (dx > 0)      fill(store, x1 - dx, z0, x1, z1);
            else if (dx < 0) fill(store, x0, z0, x0 - dx, z1);
            if (dz > 0)      fill(store, x0, z1 - dz, x1, z1);
            else if (dz < 0) fill(store, x0, z0, x1, z0 - dz);
        }

        if (!waiting.isEmpty()) copyArrivals(store);
    }

    /** Fills a rectangle of the window, given in steps with exclusive ends, one tile at a time. */
    private void fill(TerrainStore store, int x0, int z0, int x1, int z1) {
        int size = TileKey.SAMPLES;
        for (int tz = Math.floorDiv(z0, size); tz <= Math.floorDiv(z1 - 1, size); tz++) {
            for (int tx = Math.floorDiv(x0, size); tx <= Math.floorDiv(x1 - 1, size); tx++) {
                TileKey key = new TileKey(lod, tx, tz);
                TerrainTile tile = store.tile(key);
                int coarser = 0;
                if (tile == null) {
                    waiting.add(key);
                    // A whole tile of this level lies within one tile of any coarser level.
                    while (tile == null && lod + ++coarser < World.LOD_COUNT) {
                        tile = store.tile(new TileKey(lod + coarser, tx >> coarser, tz >> coarser));
                    }
                }
                write(tile, coarser,
                        Math.max(x0, key.firstStepX()), Math.max(z0, key.firstStepZ()),
                        Math.min(x1, key.firstStepX() + size), Math.min(z1, key.firstStepZ() + size));
            }
        }
    }

    /** Replaces stand-ins whose tile is now ready, and forgets those that have left the window. */
    private void copyArrivals(TerrainStore store) {
        int size = TileKey.SAMPLES;
        for (Iterator<TileKey> keys = waiting.iterator(); keys.hasNext(); ) {
            TileKey key = keys.next();
            int x0 = Math.max(originStepX(), key.firstStepX());
            int z0 = Math.max(originStepZ(), key.firstStepZ());
            int x1 = Math.min(originStepX() + NV, key.firstStepX() + size);
            int z1 = Math.min(originStepZ() + NV, key.firstStepZ() + size);
            if (x0 >= x1 || z0 >= z1) {
                keys.remove();
                continue;
            }
            TerrainTile tile = store.tile(key);
            if (tile != null) {
                write(tile, 0, x0, z0, x1, z1);
                keys.remove();
            }
        }
    }

    /**
     * Uploads a rectangle that lies within one tile of this level.
     *
     * @param source  the tile to read, or null for flat black ground at sea level
     * @param coarser how many levels above this one {@code source} is; its nearest point is used
     */
    private void write(TerrainTile source, int coarser, int x0, int z0, int x1, int z1) {
        heightBuf.clear();
        colourBuf.clear();
        for (int sz = z0; sz < z1; sz++) {
            for (int sx = x0; sx < x1; sx++) {
                float height = 0f;
                int   colour = 0;
                if (source != null) {
                    int i = ((sz >> coarser) - source.key().firstStepZ()) * TileKey.SAMPLES
                            + (sx >> coarser) - source.key().firstStepX();
                    height = source.heights()[i];
                    colour = source.colours()[i];
                }
                heightBuf.put(height);
                colourBuf.put(colour);
            }
        }
        heightBuf.flip();
        colourBuf.flip();

        int tx = x0 & (NV - 1);
        int tz = z0 & (NV - 1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, heightTex);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, tx, tz, x1 - x0, z1 - z0,
                GL11.GL_RED, GL11.GL_FLOAT, heightBuf);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, colourTex);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, tx, tz, x1 - x0, z1 - z0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, colourBuf);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
    }

    // ---- Render -----------------------------------------------------------

    /** Binds the heights to texture unit 0 and the colours to unit 1, leaving unit 0 active. */
    public void bindTextures() {
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, colourTex);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, heightTex);
    }

    /** Issue the draw call. The caller is responsible for shader setup. */
    public void draw() {
        GL30.glBindVertexArray(vaoId);
        GL11.glDrawElements(GL11.GL_TRIANGLES, indexCount, GL11.GL_UNSIGNED_INT, 0);
        GL30.glBindVertexArray(0);
    }

    // ---- World-space helpers (for shader uniforms) -----------------------

    /** Camera-relative X of this ring's center, given the camera's world X. */
    public float camRelCenterX(float camWorldX) {
        return centerStepX * step - camWorldX;
    }

    /** Camera-relative Z of this ring's center, given the camera's world Z. */
    public float camRelCenterZ(float camWorldZ) {
        return centerStepZ * step - camWorldZ;
    }

    /** World step-coordinate of ring column ix=0. */
    public int originStepX() { return centerStepX - NV / 2; }
    public int originStepZ() { return centerStepZ - NV / 2; }

    /** Texture column that holds ring column ix=0. */
    public int texOriginX() { return originStepX() & (NV - 1); }
    public int texOriginZ() { return originStepZ() & (NV - 1); }
}
