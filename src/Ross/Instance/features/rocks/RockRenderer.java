package Ross.Instance.features.rocks;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.BlockPool;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.FrameList;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockCharacter;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.rock.RockSize;
import Ross.Modules.shaders.RockShader;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.world.terrain.placement.PlateLie;
import Ross.Modules.world.terrain.placement.RockKey;
import Ross.Modules.world.terrain.placement.RockPacking;
import Ross.Modules.world.terrain.placement.RockTile;
import Ross.Modules.world.terrain.placement.RockTiles;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL33.glBindVertexArray;

/**
 * Draws every rock in sight with two calls, and every rock that casts into a layer of the shadow map with two more.
 *
 * <p>Each frame the squares within reach of each size are looked up, and every rock of those in view is tested by
 * itself, given a level of detail and counted in the bucket of its mesh. The instance records are then written bucket
 * by bucket, one draw command to a bucket, nearest first within each so that they hide what is behind them. Everything
 * is kept in flat arrays that are reused, so a frame allocates next to nothing.
 *
 * <p>Nothing appears, goes or changes its shape at once: it dissolves, pixel by pixel in an ordered dither. All of it
 * follows from the distance alone, so that it goes as fast as the camera flies and stands still with it. Over the last
 * {@link #FADE_SHARE} of its reach a rock thins out; over a stretch of {@link #CHANGE_SHARE} one level of detail gives
 * way to the next, both drawn and the pixels divided between them. Only squares that are late appear in time. Such rocks
 * have buckets of their own, after all the others, and are drawn by a second program. A rock casts a shadow only while all of
 * it is there, or the ground seen through it would be dark.
 *
 * <p>For each layer of the shadow map the same is done over again with the layer's box in place of the view, since what
 * is behind the camera casts shadows too. Levels of detail are still those of the camera, or rocks would shade
 * themselves.
 *
 * <p>The shader meets the rocks with the {@link DrawnGround}, so this draws after the terrain.
 */
public final class RockRenderer implements RenderFeature {

    /**
     * A rock of the library, not yet on the GPU.
     *
     * @param levels finest first
     * @param centre of a sphere that holds every level, from the mesh's origin
     * @param min    corner of the box round the finest level, from the mesh's origin
     * @param max    the opposite corner
     */
    record Rock(List<Level> levels, float[] centre, float radius, float[] min, float[] max) {

        /** One level of detail, packed. */
        record Level(ByteBuffer vertices, ByteBuffer indices, double cell) { }

        /** Packs the meshes of one rock, finest first. Makes no GL calls, so it runs on a worker. */
        static Rock of(RockMesh[] meshes) {
            float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
            float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
            for (RockMesh mesh : meshes) {
                float[] p = mesh.positions();
                for (int i = 0; i < p.length; i++) {
                    min[i % 3] = Math.min(min[i % 3], p[i]);
                    max[i % 3] = Math.max(max[i % 3], p[i]);
                }
            }
            float[] centre = { (min[0] + max[0]) / 2, (min[1] + max[1]) / 2, (min[2] + max[2]) / 2 };

            double      furthest = 0;
            List<Level> levels   = new ArrayList<>(meshes.length);
            for (RockMesh mesh : meshes) {
                float[] p = mesh.positions();
                for (int i = 0; i < p.length; i += 3) {
                    double x = p[i] - centre[0], y = p[i + 1] - centre[1], z = p[i + 2] - centre[2];
                    furthest = Math.max(furthest, x * x + y * y + z * z);
                }
                levels.add(new Level(RockVertices.vertices(mesh), RockVertices.indices(mesh), mesh.cell()));
            }
            // The finest alone, which the others stay close to.
            float[] low  = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
            float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
            float[] fine = meshes[0].positions();
            for (int i = 0; i < fine.length; i++) {
                low[i % 3]  = Math.min(low[i % 3], fine[i]);
                high[i % 3] = Math.max(high[i % 3], fine[i]);
            }
            return new Rock(levels, centre, (float) Math.sqrt(furthest), low, high);
        }
    }

    /** A rock of the library on the GPU. */
    private record Kind(MeshPool.Range[] levels, float[] cells,
                        float x, float y, float z, float radius, float metres, boolean plate, int bed) {

        /** How much further than its mesh says a placed copy may reach. */
        float bend() { return plate ? RockShader.BEND : 0; }
    }

    private static final RockSize[] SIZES = RockSize.values();

    /** A coarse surface is off by roughly this much of its cell. */
    private static final double ERROR_PER_CELL   = 0.35;
    private static final double MAX_ERROR_PIXELS = 2.5;

    /** The last share of a size's reach over which its rocks dissolve. */
    private static final float FADE_SHARE = 0.2f;
    /** A coarser level takes over while the rock gets further off by this share of where it may first be used. */
    private static final float CHANGE_SHARE = 0.3f;
    /** Of the way through such a change, at both ends, over which its shadow is moved out of the way and back. */
    private static final float APART_SHARE = 0.15f;
    /** Seconds that the rocks of a square take to appear if it is late, and then their shadows. */
    private static final float APPEAR_SECONDS = 0.7f, SHADE_SECONDS = 0.3f;
    /** Share of the length over which a rock dissolves, before it, over which its shadow does. */
    private static final float SHADE_AHEAD = 0.35f;
    /** The longest step between frames that counts, in seconds. */
    private static final float LONGEST_STEP = 0.1f;

    /** Every pixel, as {@link #share} has it. */
    private static final int WHOLE = 0xFFFF << 16;

    /** Metres; see {@link RockShader#loadCamera}. */
    private static final double ANCHOR_STEP = 4096;

    /** Bands of distance that rocks are put in order by, each about an eighth further off than the one before. */
    private static final int BANDS = 128;

    private static final int INITIAL_INSTANCES = 1 << 14;
    private static final int INITIAL_PLATES    = 1 << 10;

    private final RockTiles     tiles;
    private final RockCatalog   catalog;
    private final DrawnGround   ground;
    private final Kind[]        kinds;
    private int                 levelCount = 1;

    private RockShader     shader;
    private RockShader     dissolving;
    private RockShader     depth;
    private RockShader     dissolvingDepth;
    private MeshPool       pool;

    /**
     * What one picture shows, as it is in the frame's list.
     *
     * @param solid the first of its commands, of the rocks that are fully there
     */
    private record Picture(FrameList.Section section, int solid, int commands) { }

    /** Of this frame: the layers of the shadow map, then the screen; null for one without rocks. */
    private final Picture[] pictures = new Picture[ShadowFrame.LAYERS + 1];
    private static final int SCREEN = ShadowFrame.LAYERS;

    /** The keys last looked up, per size, so that asking again allocates nothing. */
    private final RockKey[][] keys   = new RockKey[SIZES.length][];
    private final int[]       window = new int[SIZES.length];

    /** Seconds for which each square of {@link #keys} has been there, if it was late; else {@link #EVER}. */
    private final float[][] since = new float[SIZES.length][];
    private static final float EVER = Float.MAX_VALUE;

    /** How the plates lie, and for each square of {@link #keys} the tile whose plates are in it, and their blocks. */
    private BlockPool lies;
    private final RockTile[][] laid   = new RockTile[SIZES.length][];
    private final int[][][]    blocks = new int[SIZES.length][][];
    private long  frameTime;
    private float step;     // seconds since the last frame of the screen

    // The rocks in view this frame, in the order they were found. One between two levels is there twice.
    private RockTile[] seenTiles = new RockTile[64];
    private int[][]    seenBlocks = new int[64][];
    private int        seenTileCount;
    private int[]      seenTile   = new int[INITIAL_INSTANCES];
    private int[]      seenRock   = new int[INITIAL_INSTANCES];
    private int[]      seenBucket = new int[INITIAL_INSTANCES];
    private float[]    seenX      = new float[INITIAL_INSTANCES];
    private float[]    seenY      = new float[INITIAL_INSTANCES];
    private float[]    seenZ      = new float[INITIAL_INSTANCES];
    private int[]      seenShare  = new int[INITIAL_INSTANCES];
    private int[]      seenBand   = new int[INITIAL_INSTANCES];
    private int        seen;

    /** The rocks in view, nearest first. */
    private int[]       order = new int[INITIAL_INSTANCES];
    private final int[] bands = new int[BANDS];

    /**
     * Per bucket, which is a level and a kind, first of the rocks fully there and then of the dissolving ones: how many
     * rocks, then where the next one's record goes.
     */
    private int[] buckets = new int[0];

    /** The four sides of what is being gathered for, camera-relative: inward unit normal and distance, as ShadowFrame. */
    private final float[] planes = new float[16];
    private boolean       casting;          // gathering for the shadow map
    private float         smallestRadius;   // below which a rock would not show in it

    // Of this frame.
    private double cameraX, cameraY, cameraZ;
    private float  errorDistance;   // metres at which one metre of error is as small as is allowed

    RockRenderer(RockCatalog catalog, RockTiles tiles, DrawnGround ground) {
        this.ground  = ground;
        this.catalog = catalog;
        this.tiles   = tiles;
        this.kinds   = new Kind[catalog.kinds().size()];
        for (int i = 0; i < SIZES.length; i++) {
            window[i] = 2 * (SIZES[i].reach / SIZES[i].tile) + 4;
            keys[i]   = new RockKey[window[i] * window[i]];
            since[i]  = new float[window[i] * window[i]];
            laid[i]   = new RockTile[window[i] * window[i]];
            blocks[i] = new int[window[i] * window[i]][];
        }
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        RockCharacter character = catalog.character();
        ground.use(character.stones());
        shader = gpu.own(RockShader.instanced(character.dry(), character.damp()), RockShader::exit);
        dissolving = gpu.own(RockShader.dissolving(character.dry(), character.damp()), RockShader::exit);
        pool   = gpu.own(new MeshPool(RockVertices.STRIDE, RockVertices.LAYOUT), MeshPool::dispose);
        lies   = gpu.own(new BlockPool(PlateLie.WORDS, INITIAL_PLATES), BlockPool::dispose);
        depth   = gpu.own(RockShader.shadow(), RockShader::exit);
        dissolvingDepth = gpu.own(RockShader.dissolvingShadow(), RockShader::exit);
    }

    void upload(RockKind kind, Rock rock) {
        if (rock == null) return;
        MeshPool.Range[] levels = new MeshPool.Range[rock.levels().size()];
        float[]          cells  = new float[levels.length];
        for (int i = 0; i < levels.length; i++) {
            Rock.Level level = rock.levels().get(i);
            levels[i] = pool.add(level.vertices(), level.indices());
            cells[i]  = (float) level.cell();
        }
        float[] c = rock.centre();
        kinds[kind.id()] = new Kind(levels, cells, c[0], c[1], c[2], rock.radius(), (float) kind.size().metres,
                kind.form() == RockKind.Form.PLATE, packBed(kind.bed()));
        levelCount = Math.max(levelCount, levels.length);
    }

    void upload(int slot, StoneRecipe.Part part, Texture texture) {
        if (texture != null) ground.upload(slot, part, texture);
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        submit(pictures[SCREEN], shader, dissolving);
    }

    @Override
    public void renderShadow(ShadowFrame shadow) {
        submit(pictures[shadow.layer()], depth, dissolvingDepth);
    }

    /** Picks the rocks in view and writes their records and draw commands. */
    @Override
    public void list(RenderFrame frame, FrameList list) {
        look(frame.view(), frame.height());
        sides(frame.view().view(), frame.view().projection());
        casting = false;
        smallestRadius = 0;
        long now = System.nanoTime();
        step = Math.min(LONGEST_STEP, (now - frameTime) * 1e-9f);
        frameTime = now;
        pictures[SCREEN] = gatherAll(list);
    }

    /** As {@link #list}, for the rocks that cast into one layer of the shadow map. */
    @Override
    public void listShadow(ShadowFrame shadow, FrameList list) {
        look(shadow.view(), shadow.height());
        System.arraycopy(shadow.planes(), 0, planes, 0, planes.length);
        casting = true;
        smallestRadius = shadow.texel();    // less than two texels across
        pictures[shadow.layer()] = gatherAll(list);
    }

    private void look(FrameSnapshot view, int frameHeight) {
        Vec3f camera = view.cameraPos();
        cameraX = camera.x();
        cameraY = camera.y();
        cameraZ = camera.z();
        errorDistance = (float) (ERROR_PER_CELL / MAX_ERROR_PIXELS * view.projection().m11() * frameHeight / 2.0);
    }

    private Picture gatherAll(FrameList list) {
        int bucketCount = 2 * levelCount * kinds.length;
        if (buckets.length != bucketCount) buckets = new int[bucketCount];
        else Arrays.fill(buckets, 0);
        Arrays.fill(bands, 0);
        seen = 0;
        seenTileCount = 0;
        try (Profiler.Scope s = Profiler.scope("pick rocks")) {
            for (int i = 0; i < SIZES.length; i++) gather(i);
        }
        Picture picture = null;
        if (seen > 0) {
            try (Profiler.Scope s = Profiler.scope("sort and write rocks")) {
                picture = write(list);
            }
        }
        // Squares that are dropped must not be held on to.
        Arrays.fill(seenTiles, 0, seenTileCount, null);
        return picture;
    }

    private void submit(Picture picture, RockShader whole, RockShader partly) {
        if (picture == null) return;
        int anchorX = (int) (Math.floor(cameraX / ANCHOR_STEP) * ANCHOR_STEP);
        int anchorZ = (int) (Math.floor(cameraZ / ANCHOR_STEP) * ANCHOR_STEP);
        ground.bind();
        pool.bind();
        long offset = picture.section.bind(RockShader.INSTANCES);
        lies.bind(RockShader.LIES);
        draw(whole, anchorX, anchorZ, offset, picture.solid);
        draw(partly, anchorX, anchorZ, offset + (long) picture.solid * FrameList.COMMAND_BYTES,
                picture.commands - picture.solid);
        picture.section.unbind(RockShader.INSTANCES);
        glBindVertexArray(0);
        ground.unbind();
    }

    private void draw(RockShader program, int anchorX, int anchorZ, long offset, int count) {
        if (count == 0) return;
        program.startShader();
        program.loadCamera(anchorX, anchorZ,
                (float) (cameraX - anchorX), (float) cameraY, (float) (cameraZ - anchorZ));
        pool.drawIndirect(offset, count);
        program.stopShader();
    }

    // ---- Culling ----------------------------------------------------------

    /** The sides of the view: the last row of projection times view, plus and minus each of the first two. */
    private void sides(Mat4f v, Mat4f p) {
        for (int plane = 0; plane < 4; plane++) {
            int   row  = plane / 2;
            float sign = plane % 2 == 0 ? 1 : -1;
            float a = (row == 0 ? p.m00() : p.m10()) * sign + p.m30();
            float b = (row == 0 ? p.m01() : p.m11()) * sign + p.m31();
            float c = (row == 0 ? p.m02() : p.m12()) * sign + p.m32();
            float x = a * v.m00() + b * v.m10() + c * v.m20();
            float y = a * v.m01() + b * v.m11() + c * v.m21();
            float z = a * v.m02() + b * v.m12() + c * v.m22();
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            planes[4 * plane]     = x / length;
            planes[4 * plane + 1] = y / length;
            planes[4 * plane + 2] = z / length;
            planes[4 * plane + 3] = 0;      // through the camera
        }
    }

    private boolean sphereInView(float x, float y, float z, float radius) {
        float[] p = planes;
        return p[0]  * x + p[1]  * y + p[2]  * z + p[3]  >= -radius
            && p[4]  * x + p[5]  * y + p[6]  * z + p[7]  >= -radius
            && p[8]  * x + p[9]  * y + p[10] * z + p[11] >= -radius
            && p[12] * x + p[13] * y + p[14] * z + p[15] >= -radius;
    }

    /** Whether any of the box can be seen: for each side, its corner furthest inwards is tried. */
    private boolean boxInView(float x0, float y0, float z0, float x1, float y1, float z1) {
        float[] p = planes;
        for (int i = 0; i < 16; i += 4) {
            float a = p[i], b = p[i + 1], c = p[i + 2];
            if (a * (a > 0 ? x1 : x0) + b * (b > 0 ? y1 : y0) + c * (c > 0 ? z1 : z0) + p[i + 3] < 0) return false;
        }
        return true;
    }

    /** Looks at the squares of one size around the camera. */
    private void gather(int sizeIndex) {
        RockSize size  = SIZES[sizeIndex];
        double   tile  = size.tile;
        double   reach = size.reach;
        double   slack = 2 * size.metres;      // how far a rock may stick out of its square, before it is looked up
        int      wide  = window[sizeIndex];
        RockKey[] known = keys[sizeIndex];
        float[]   there = since[sizeIndex];

        int x0 = (int) Math.floor((cameraX - reach - slack) / tile);
        int x1 = (int) Math.floor((cameraX + reach + slack) / tile);
        int z0 = (int) Math.floor((cameraZ - reach - slack) / tile);
        int z1 = (int) Math.floor((cameraZ + reach + slack) / tile);
        for (int z = z0; z <= z1; z++) {
            double dz = Math.max(0, Math.max(z * tile - cameraZ, cameraZ - (z + 1) * tile));
            for (int x = x0; x <= x1; x++) {
                double dx  = Math.max(0, Math.max(x * tile - cameraX, cameraX - (x + 1) * tile));
                double far = reach + slack;
                if (dx * dx + dz * dz > far * far) continue;

                int     slot = Math.floorMod(z, wide) * wide + Math.floorMod(x, wide);
                RockKey key  = known[slot];
                if (key == null || key.x() != x || key.z() != z) {
                    known[slot] = key = new RockKey(size, x, z);
                    there[slot] = EVER;
                }
                RockTile found = tiles.rocks(key);
                if (found == null) there[slot] = 0;
                if (laid[sizeIndex][slot] != found) lay(found, sizeIndex, slot);
                if (found == null || found.count() == 0) continue;
                if (!casting && there[slot] < EVER) {
                    there[slot] = there[slot] < APPEAR_SECONDS + SHADE_SECONDS ? there[slot] + step : EVER;
                }
                look(found, size, blocks[sizeIndex][slot], there[slot]);
            }
        }
    }

    /** Brings the lies of a square's plates to the GPU in place of those of the square before it; null for none. */
    private void lay(RockTile tile, int sizeIndex, int slot) {
        int[] old = blocks[sizeIndex][slot];
        if (old != null) for (int block : old) lies.free(block);
        int[] now = null;
        if (tile != null && tile.lies().length > 0) {
            now = new int[tile.lies().length / PlateLie.WORDS];
            for (int i = 0; i < now.length; i++) now[i] = lies.add(tile.lies(), i * PlateLie.WORDS);
        }
        blocks[sizeIndex][slot] = now;
        laid[sizeIndex][slot] = tile;
    }

    /**
     * Tests every rock of one square and notes those in view.
     *
     * @param plates the blocks of its plates in {@link #lies}, or null if it has none
     * @param since  seconds for which the square has been there
     */
    private void look(RockTile tile, RockSize size, int[] plates, float since) {
        float[] radii   = tile.radius();
        float   largest = 0;
        for (float r : radii) largest = Math.max(largest, r);

        RockKey key     = tile.key();
        float   cornerX = (float) (key.minX() - cameraX);
        float   cornerZ = (float) (key.minZ() - cameraZ);
        // Plates are of the largest size only, and leave their square and its heights as far as they are bent.
        float   bend    = size == RockSize.COLOSSAL ? RockShader.BEND : 0;
        float   margin  = 1.5f * largest + bend;
        if (!boxInView(cornerX - margin, (float) (tile.minY() - cameraY) - bend, cornerZ - margin,
                       cornerX + size.tile + margin, (float) (tile.maxY() - cameraY) + bend,
                       cornerZ + size.tile + margin)) {
            return;
        }

        int count = tile.count();
        reserve(seen + 2 * count);
        if (seenTileCount == seenTiles.length) {
            seenTiles  = Arrays.copyOf(seenTiles, 2 * seenTileCount);
            seenBlocks = Arrays.copyOf(seenBlocks, 2 * seenTileCount);
        }
        int tileIndex = seenTileCount;
        seenBlocks[seenTileCount]  = plates;
        seenTiles[seenTileCount++] = tile;

        short[] kind  = tile.kind();
        float[] place = tile.place();
        int[]   look  = tile.look();
        // Differences of large numbers are taken once per square, in double, so that nothing shakes far out.
        double  fromX = key.minX() - cameraX;
        double  fromZ = key.minZ() - cameraZ;
        float   reach = size.reach;
        float   fadeLength = FADE_SHARE * reach;

        for (int i = 0; i < count; i++) {
            Kind k = kinds[kind[i] & 0xFFFF];
            if (k == null) continue;
            int   at    = i * RockTile.PLACE;
            float x     = (float) (fromX + place[at]);
            float y     = (float) (place[at + 1] - cameraY);
            float z     = (float) (fromZ + place[at + 2]);
            float scale = place[at + 3];
            float radius = k.radius * scale;
            if (radius < smallestRadius) continue;

            float bound = radius + k.bend() + RockPacking.dropped(look[i * RockTile.LOOK + 5]);

            // Cheaply first: most of what is too far is so wherever the rock's middle is turned to.
            float roughly = reach + bound + (Math.abs(k.x) + Math.abs(k.y) + Math.abs(k.z)) * scale;
            if (x * x + y * y + z * z > roughly * roughly) continue;

            // The middle of the sphere, turned as the rock is.
            int   first  = look[i * RockTile.LOOK];
            int   second = look[i * RockTile.LOOK + 1];
            float qx = (short) first * (1f / 32767), qy = (first >> 16) * (1f / 32767);
            float qz = (short) second * (1f / 32767), qw = (second >> 16) * (1f / 32767);
            float vx = k.x * scale, vy = k.y * scale, vz = k.z * scale;
            float tx = 2 * (qy * vz - qz * vy), ty = 2 * (qz * vx - qx * vz), tz = 2 * (qx * vy - qy * vx);
            float mx = x + vx + qw * tx + qy * tz - qz * ty;
            float my = y + vy + qw * ty + qz * tx - qx * tz;
            float mz = z + vz + qw * tz + qx * ty - qy * tx;

            float squared = mx * mx + my * my + mz * mz;
            if (squared >= reach * reach || !sphereInView(mx, my, mz, bound)) continue;
            float distance = (float) Math.sqrt(squared);

            // From the surface, not the middle: the near side of a large rock is what shows its coarseness.
            float nearest = distance - radius;
            float perCell = scale * errorDistance;
            int   level   = k.cells.length - 1;
            while (level > 0 && k.cells[level] * perCell >= nearest) level--;

            float inside  = (reach - distance) / fadeLength;
            float there   = Math.min(Math.min(1f, inside), since / APPEAR_SECONDS);
            float shade   = Math.min(Math.min(1f, (inside - 1) / SHADE_AHEAD), (since - APPEAR_SECONDS) / SHADE_SECONDS);
            if ((casting ? shade : there) <= 0) continue;

            // How far this level has taken over from the one before.
            float from    = k.cells[level] * perCell;
            float changed = level == 0 ? 1 : Math.min(1f, (nearest - from) / (CHANGE_SHARE * from));

            // The exponent and two more bits of the squared distance: a logarithm for next to nothing.
            int band = Math.max(0, Math.min(BANDS - 1, (Float.floatToRawIntBits(squared) >>> 21) - (127 << 2)));
            int id   = kind[i] & 0xFFFF;
            if (casting) {
                // One level casts for both, moved away from the sun so that neither lies in the shadow of the other.
                float apart = Math.min(1f, Math.min(changed, 1 - changed) / APART_SHARE);
                see(tileIndex, i, changed < 0.5f ? level - 1 : level, id, x, y, z, share(apart, shade), band);
                continue;
            }
            float parted = there * changed;
            if (parted > 0) see(tileIndex, i, level, id, x, y, z, share(0, parted), band);
            if (parted < there) see(tileIndex, i, level - 1, id, x, y, z, share(parted, there), band);
        }
    }

    /**
     * The pixels whose threshold is between the two, as a record has them. For the shadow map the first is instead how far
     * the rock is moved from the sun.
     */
    private static int share(float from, float to) {
        return Math.round(from * 0xFFFF) | Math.round(to * 0xFFFF) << 16;
    }

    private void see(int tile, int rock, int level, int kind, float x, float y, float z, int share, int band) {
        int bucket = level * kinds.length + kind + (share == WHOLE ? 0 : levelCount * kinds.length);
        buckets[bucket]++;
        bands[band]++;
        seenBand[seen]   = band;
        seenTile[seen]   = tile;
        seenRock[seen]   = rock;
        seenBucket[seen] = bucket;
        seenX[seen]      = x;
        seenY[seen]      = y;
        seenZ[seen]      = z;
        seenShare[seen]  = share;
        seen++;
    }

    /** The size of a record: its sign tells the shader whether it is a plate. */
    private static float size(Kind kind, float scale) {
        return (kind.plate ? -kind.metres : kind.metres) * scale;
    }

    /** The upper half of a record's last word: x and z of the beds' normal, a signed byte each. */
    private static int packBed(float[] bed) {
        return (Math.round(bed[0] * 127) & 0xFF) << 16 | (Math.round(bed[2] * 127) & 0xFF) << 24;
    }

    private void reserve(int rocks) {
        if (rocks <= seenRock.length) return;
        int length = Math.max(rocks, 2 * seenRock.length);
        seenTile   = Arrays.copyOf(seenTile, length);
        seenRock   = Arrays.copyOf(seenRock, length);
        seenBucket = Arrays.copyOf(seenBucket, length);
        seenX      = Arrays.copyOf(seenX, length);
        seenY      = Arrays.copyOf(seenY, length);
        seenZ      = Arrays.copyOf(seenZ, length);
        seenShare  = Arrays.copyOf(seenShare, length);
        seenBand   = Arrays.copyOf(seenBand, length);
        order      = new int[length];
    }

    // ---- Writing ----------------------------------------------------------

    /** Sorts by counting: first where each bucket starts, then every record straight to its place. */
    private Picture write(FrameList list) {
        int commands = 0, solidCommands = 0;
        for (int b = 0; b < buckets.length; b++) {
            if (buckets[b] == 0) continue;
            commands++;
            if (b < buckets.length / 2) solidCommands++;
        }
        FrameList.Section section = list.add(RockShader.INSTANCE_BYTES, seen, commands);
        sort();

        // Finest levels first, which are mostly the nearest, so that they hide what is drawn after them.
        long command = section.commands();
        int  start   = 0;
        for (int b = 0; b < buckets.length; b++) {
            int count = buckets[b];
            if (count == 0) continue;
            MeshPool.Range mesh = kinds[b % kinds.length].levels[b / kinds.length % levelCount];
            MemoryUtil.memPutInt(command, mesh.indexCount());
            MemoryUtil.memPutInt(command + 4, count);
            MemoryUtil.memPutInt(command + 8, mesh.firstIndex());
            MemoryUtil.memPutInt(command + 12, mesh.baseVertex());
            MemoryUtil.memPutInt(command + 16, start);
            command += FrameList.COMMAND_BYTES;
            buckets[b] = start;
            start += count;
        }

        long records = section.records();
        for (int n = 0; n < seen; n++) {
            int      i     = order[n];
            RockTile tile  = seenTiles[seenTile[i]];
            int      rock  = seenRock[i];
            int[]    look  = tile.look();
            int      at    = rock * RockTile.LOOK;
            float    scale = tile.place()[rock * RockTile.PLACE + 3];

            long to = records + (long) buckets[seenBucket[i]]++ * RockShader.INSTANCE_BYTES;
            MemoryUtil.memPutFloat(to, seenX[i]);
            MemoryUtil.memPutFloat(to + 4, seenY[i]);
            MemoryUtil.memPutFloat(to + 8, seenZ[i]);
            MemoryUtil.memPutFloat(to + 12, scale);
            MemoryUtil.memPutInt(to + 16, look[at]);
            MemoryUtil.memPutInt(to + 20, look[at + 1]);
            MemoryUtil.memPutInt(to + 24, look[at + 4]);
            MemoryUtil.memPutInt(to + 28, seenShare[i]);
            MemoryUtil.memPutFloat(to + 32, size(kinds[tile.kind()[rock] & 0xFFFF], scale));
            Kind kind = kinds[tile.kind()[rock] & 0xFFFF];
            MemoryUtil.memPutInt(to + 36, look[at + 5] & 0xFFFF | kind.bed);
            MemoryUtil.memPutInt(to + 40, kind.plate ? seenBlocks[seenTile[i]][look[at + 2]]
                    : Float.floatToRawIntBits(RockPacking.dropped(look[at + 5])));
        }
        return new Picture(section, solidCommands, commands);
    }

    /** Puts {@link #order} nearest first, by counting. */
    private void sort() {
        int start = 0;
        for (int b = 0; b < BANDS; b++) {
            int count = bands[b];
            bands[b] = start;
            start += count;
        }
        for (int i = 0; i < seen; i++) order[bands[seenBand[i]]++] = i;
    }
}
