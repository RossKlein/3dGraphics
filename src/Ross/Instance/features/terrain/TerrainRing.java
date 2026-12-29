package Ross.Instance.features.terrain;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.stream.TerrainStore;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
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
 * The layer of this level in the two arrays of {@link GroundTextures}, {@code RING_VERTS × RING_VERTS}. A layer is
 * addressed by world position: the point at step {@code (sx, sz)} of this level lives in texel
 * {@code (sx & 255, sz & 255)}. Moving therefore rewrites only what is newly exposed, and since a tile is aligned to
 * a fraction of the texture, any part of one is a single unbroken rectangle in it.
 *
 * <h3>Missing tiles</h3>
 * The ring never generates terrain. Where a tile is not ready it shows a coarser level's ground, see {@link StandIn}, and copies the tile
 * in once it arrives.
 *
 * <h3>Threading</h3>
 * All methods that touch GL state must run on the GL thread.
 */
final class TerrainRing {

    // ---- Ring identity ----------------------------------------------------

    private static final int NV = World.RING_VERTS;    // vertices per side
    private static final int NQ = World.RING_QUADS;    // quads per side

    private final int lod;
    final float       step;    // world units per cell = World.LOD_STEP[lod]

    // ---- Hole -------------------------------------------------------------

    /** Rings above LOD 0 leave out the quads from {@code HOLE_START} up to {@code HOLE_END} on both axes. */
    private static final int HOLE_START = 65;
    private static final int HOLE_END   = NV - HOLE_START;          // 191
    static final int         IHW        = HOLE_END - HOLE_START;    // 126

    // ---- GL handles -------------------------------------------------------

    private final GroundTextures ground;   // whose layer lod is this ring's
    private int vaoId;         // VAO (no VBOs — vertex shader uses gl_VertexID)
    private int eboId;         // index buffer
    private int indexCount;

    // ---- Contents ---------------------------------------------------------

    /** Ring centre in steps; the textures hold the steps from {@code centre - NV/2} to {@code centre + NV/2 - 1}. */
    private int centerStepX, centerStepZ;
    private boolean filled;

    /** Texels along each side of the squares that water is drawn in, and how many of those there are along a side. */
    static final int WATER_SQUARE = 16, WATER_SQUARES = NV / WATER_SQUARE;
    /** Whether there is water at or near each texel, and in how many of each square's there is. */
    private final boolean[] wet      = new boolean[NV * NV];
    private final int[]     wetCount = new int[WATER_SQUARES * WATER_SQUARES];

    /** Metres to either side of the shore, and above and below the sea, that waves may wash over; and how many such texels each of the same squares has. */
    private static final float COAST_WIDE = 70, COAST_HIGH = 7, COAST_LOW = -5;
    private final boolean[] coast      = new boolean[NV * NV];
    private final int[]     coastCount = new int[WATER_SQUARES * WATER_SQUARES];

    /** The kind of ground at each texel, or below zero; how many of each kind there are in each of the same squares; and a bit for each there is. */
    private static final int KINDS = 32;
    private final byte[] kind      = new byte[NV * NV];
    private final int[]  kindCount = new int[KINDS * WATER_SQUARES * WATER_SQUARES];
    private final int[]  kinds     = new int[WATER_SQUARES * WATER_SQUARES];

    /** Tiles the window shows a stand-in for. */
    private final Set<TileKey> waiting = new HashSet<>();

    // ---- Reusable upload buffers ------------------------------------------

    static final float[] DRY = {Surface.NO_WATER, 0, 0, 0}, NO_SWELL = {-2600, 0, 0};

    /** Each holds one tile, the most that is uploaded at once. */
    private FloatBuffer heightBuf;
    private IntBuffer   colourBuf;
    private FloatBuffer waterBuf;
    private FloatBuffer swellBuf;

    // -----------------------------------------------------------------------

    TerrainRing(int lod, GroundTextures ground) {
        this.lod    = lod;
        this.ground = ground;
        this.step   = World.LOD_STEP[lod];
        Arrays.fill(kind, (byte) -1);
    }

    // ---- GL lifecycle -----------------------------------------------------

    /** Allocate VAO and IBO. Must be on the GL thread. */
    public void initGL() {
        // VAO (vertex-less — only an IBO; vertex shader derives positions from gl_VertexID)
        vaoId = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vaoId);

        // ---- IBO layout -------------------------------------------------------
        //
        // LOD 0 is the full NQ×NQ grid; LOD > 0 is a hollow frame that omits the
        // inner HOLE_START..HOLE_END-1 square.
        //
        // Why holeStart=65 (not 64):
        //   Rings snap centers to their own step size, so the centres of adjacent
        //   rings differ by up to one step_fine.  The fine ring reaches 127
        //   step_fine from its centre on its short side.  holeStart=64 → hole
        //   radius 64 * step_coarse = 128 step_fine, leaving gaps.  holeStart=65 →
        //   126 step_fine, so the fine ring always reaches the hole's edge and
        //   overlaps the coarse ring by up to 3 step_fine.

        int frameQuads = (lod == 0) ? (NQ * NQ)
                                    : (NQ * NQ - IHW * IHW);
        indexCount = frameQuads * 6;

        IntBuffer ib = MemoryUtil.memAllocInt(indexCount);

        for (int ix = 0; ix < NQ; ix++) {
            for (int iz = 0; iz < NQ; iz++) {
                if (lod > 0
                        && ix >= HOLE_START && ix < HOLE_END
                        && iz >= HOLE_START && iz < HOLE_END) {
                    continue;
                }
                // CCW winding → upward normal
                int v0 =  ix      * NV + iz;
                int v1 =  ix      * NV + iz + 1;
                int v2 = (ix + 1) * NV + iz;
                int v3 = (ix + 1) * NV + iz + 1;
                ib.put(v0).put(v1).put(v2);
                ib.put(v1).put(v3).put(v2);
            }
        }

        ib.flip();
        eboId = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, eboId);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, ib, GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(ib);

        GL30.glBindVertexArray(0);

        heightBuf = MemoryUtil.memAllocFloat(4 * TileKey.SAMPLES * TileKey.SAMPLES);
        colourBuf = MemoryUtil.memAllocInt(TileKey.SAMPLES * TileKey.SAMPLES);
        waterBuf  = MemoryUtil.memAllocFloat(4 * TileKey.SAMPLES * TileKey.SAMPLES);
        swellBuf  = MemoryUtil.memAllocFloat(3 * TileKey.SAMPLES * TileKey.SAMPLES);
    }

    /** Free all GL resources. Must be on the GL thread. */
    public void dispose() {
        GL30.glDeleteVertexArrays(vaoId);
        GL15.glDeleteBuffers(eboId);
        MemoryUtil.memFree(heightBuf);
        MemoryUtil.memFree(colourBuf);
        MemoryUtil.memFree(waterBuf);
        MemoryUtil.memFree(swellBuf);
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
                int fromX = Math.max(x0, key.firstStepX()), toX = Math.min(x1, key.firstStepX() + size);
                int fromZ = Math.max(z0, key.firstStepZ()), toZ = Math.min(z1, key.firstStepZ() + size);
                if (tile != null && coarser > 0) tile = StandIn.of(key, tile, store::tile, fromX, fromZ, toX, toZ);
                write(tile, fromX, fromZ, toX, toZ);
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
                write(tile, x0, z0, x1, z1);
                keys.remove();
            }
        }
    }

    /**
     * Uploads a rectangle that lies within one tile of this level.
     *
     * @param source the tile to read, or null for flat wet sand at sea level
     */
    private void write(TerrainTile source, int x0, int z0, int x1, int z1) {
        heightBuf.clear();
        colourBuf.clear();
        waterBuf.clear();
        swellBuf.clear();
        float[] water = source == null ? null : source.water(), swell = source == null ? null : source.swell();
        for (int sz = z0; sz < z1; sz++) {
            for (int sx = x0; sx < x1; sx++) {
                float height = 0f;
                int   colour = 0;
                float damp   = 0f;
                float shore  = 0f;
                float lush   = 1f;
                if (source != null) {
                    int i = (sz - source.key().firstStepZ()) * TileKey.SAMPLES + sx - source.key().firstStepX();
                    height = source.heights()[i];
                    colour = source.colours()[i];
                    damp   = (source.damp()[i] & 0xFF) / 255f;
                    shore  = source.shore()[i] / Surface.SHORE_STEPS;
                    lush   = (source.lush()[i] & 0xFF) / 255f;
                    if (swell != null) swellBuf.put(swell[3 * i]).put(swell[3 * i + 1]).put(swell[3 * i + 2]);
                    if (water != null) waterBuf.put(water, 4 * i, 4);
                }
                boolean near = water != null && waterBuf.get(waterBuf.position() - 4) > Surface.NO_WATER;
                int     tx   = sx & (NV - 1), tz = sz & (NV - 1);
                if (wet[tz * NV + tx] != near) {
                    wet[tz * NV + tx] = near;
                    wetCount[tz / WATER_SQUARE * WATER_SQUARES + tx / WATER_SQUARE] += near ? 1 : -1;
                }
                boolean washed = swell != null && Math.abs(shore) < COAST_WIDE && height < COAST_HIGH && height > COAST_LOW;
                if (coast[tz * NV + tx] != washed) {
                    coast[tz * NV + tx] = washed;
                    coastCount[tz / WATER_SQUARE * WATER_SQUARES + tx / WATER_SQUARE] += washed ? 1 : -1;
                }
                count(tz * NV + tx, tz / WATER_SQUARE * WATER_SQUARES + tx / WATER_SQUARE, (byte) colour);
                heightBuf.put(height).put(damp).put(shore).put(lush);
                colourBuf.put(colour);
            }
        }
        heightBuf.flip();
        colourBuf.flip();
        waterBuf.flip();
        swellBuf.flip();

        int tx = x0 & (NV - 1);
        int tz = z0 & (NV - 1);
        GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, ground.heightTex());
        GL12.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, tx, tz, lod, x1 - x0, z1 - z0, 1,
                GL11.GL_RGBA, GL11.GL_FLOAT, heightBuf);
        GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, ground.colourTex());
        GL12.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, tx, tz, lod, x1 - x0, z1 - z0, 1,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, colourBuf);
        if (water != null) {
            GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, ground.waterTex());
            GL12.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, tx, tz, lod, x1 - x0, z1 - z0, 1,
                    GL11.GL_RGBA, GL11.GL_FLOAT, waterBuf);
        } else {
            GL44.glClearTexSubImage(ground.waterTex(), 0, tx, tz, lod, x1 - x0, z1 - z0, 1, GL11.GL_RGBA, GL11.GL_FLOAT, DRY);
        }
        if (swell != null) {
            GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, ground.swellTex());
            GL12.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, tx, tz, lod, x1 - x0, z1 - z0, 1,
                    GL11.GL_RGB, GL11.GL_FLOAT, swellBuf);
        } else {
            GL44.glClearTexSubImage(ground.swellTex(), 0, tx, tz, lod, x1 - x0, z1 - z0, 1, GL11.GL_RGB, GL11.GL_FLOAT, NO_SWELL);
        }
        GL11.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, 0);
        ground.changed(lod, x0, z0, x1, z1);
    }

    /** Notes which kind of ground a texel has now. */
    private void count(int texel, int square, byte now) {
        byte before = kind[texel];
        if (before == now) return;
        kind[texel] = now;
        if (before >= 0 && --kindCount[KINDS * square + before] == 0) kinds[square] &= ~(1 << before);
        if (kindCount[KINDS * square + now]++ == 0) kinds[square] |= 1 << now;
    }

    /** Whether a rectangle lies within the ring and its hole, in metres of the world. Of what does not, it knows nothing. */
    boolean covers(float minX, float minZ, float maxX, float maxZ) {
        return minX >= originStepX() * step && maxX < (originStepX() + NV) * step && minZ >= originStepZ() * step && maxZ < (originStepZ() + NV) * step;
    }

    /** Of every square that a rectangle touches, in metres of the world, all kinds of ground in it: a bit for each. */
    int kinds(float minX, float minZ, float maxX, float maxZ) {
        int found = 0;
        for (int z = square(minZ); z <= square(maxZ); z++) {
            for (int x = square(minX); x <= square(maxX); x++) {
                found |= kinds[(z & WATER_SQUARES - 1) * WATER_SQUARES + (x & WATER_SQUARES - 1)];
            }
        }
        return found;
    }

    /** Whether there is water in any square that a rectangle touches. */
    boolean wet(float minX, float minZ, float maxX, float maxZ) {
        for (int z = square(minZ); z <= square(maxZ); z++) {
            for (int x = square(minX); x <= square(maxX); x++) if (wetIn(x, z) > 0) return true;
        }
        return false;
    }

    private int square(float metres) { return (int) Math.floor(metres / (step * WATER_SQUARE)); }

    /** Adds, for each square of the window with water in it, the world step of its first corner and the level. */
    int waterSquares(int[] into, int count) { return squares(wetCount, into, count); }

    /** The same for each with ground that waves may wash over. */
    int coastSquares(int[] into, int count) { return squares(coastCount, into, count); }

    private int squares(int[] counts, int[] into, int count) {
        int x0 = Math.floorDiv(originStepX(), WATER_SQUARE), z0 = Math.floorDiv(originStepZ(), WATER_SQUARE);
        // one more than there are: the window seldom begins with a square
        for (int z = z0; z <= z0 + WATER_SQUARES; z++) {
            for (int x = x0; x <= x0 + WATER_SQUARES; x++) {
                // the far corners belong to the next ones
                if (in(counts, x, z) + in(counts, x + 1, z) + in(counts, x, z + 1) + in(counts, x + 1, z + 1) == 0) continue;
                into[count++] = x * WATER_SQUARE;
                into[count++] = z * WATER_SQUARE;
                into[count++] = lod;
            }
        }
        return count;
    }

    private int wetIn(int x, int z) { return in(wetCount, x, z); }

    private static int in(int[] counts, int x, int z) { return counts[(z & WATER_SQUARES - 1) * WATER_SQUARES + (x & WATER_SQUARES - 1)]; }

    // ---- Render -----------------------------------------------------------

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
}
