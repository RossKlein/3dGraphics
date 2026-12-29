package Ross.Modules.render;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.scatter.Squares;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/**
 * Draws everything of one kind that is strewn over the ground, such as the rocks: all that is in sight with two calls,
 * and all that casts into a layer of the shadow map with two more. A subclass says what is its own: its shaders, and
 * the record of one copy that they read.
 *
 * <p>Each frame the squares within reach of each {@link Layer} are looked up, and every thing in those in view is tested
 * by itself, given a level of detail and counted in the bucket of its mesh. The instance records are then written bucket
 * by bucket, one draw command to a bucket, nearest first within each so that they hide what is behind them. Everything
 * is kept in flat arrays that are reused, so a frame allocates next to nothing. Several threads do all this, each for another
 * picture, see {@link Listing}; the GL thread only sends what is new to the GPU.
 *
 * <p>Nothing appears, goes or changes its shape at once: it dissolves, pixel by pixel in an ordered dither. All of it
 * follows from the distance alone, so that it goes as fast as the camera flies and stands still with it. Over the last
 * {@link #FADE_SHARE} of its reach a thing thins out; over a stretch of {@link #CHANGE_SHARE} one level of detail gives
 * way to the next, both drawn and the pixels divided between them. Only squares that are late appear in time. Such
 * things have buckets of their own, after all the others, and are drawn by a second program. A thing casts a shadow only
 * while all of it is there, or the ground seen through it would be dark.
 *
 * <p>For each layer of the shadow map the same is done over again with the layer's box in place of the view, since what
 * is behind the camera casts shadows too. Levels of detail are still those of the camera, or things would shade
 * themselves.
 *
 * @param <S> its squares
 */
public abstract class ScatterRenderer<S extends Square> implements RenderFeature {

    /**
     * A model on the GPU.
     *
     * @param x    middle of its sphere from its origin, as are {@code y} and {@code z}
     * @param bend metres that a placed copy may reach further than its mesh says
     */
    private record Kind(MeshPool.Range[] levels, float[] cells, float x, float y, float z, float radius, float bend) { }

    private static final double MAX_ERROR_PIXELS = 2.5;

    /** Coarser levels come nearer while there are more triangles than {@link #most}, at the most to this share of their distance. */
    private static final float NEAREST_SHARE = 0.4f;
    /** By how much of it they do so in a second. Slowly, as all of them change at once. */
    private static final float LIMIT_SPEED = 0.25f;
    /** Share of {@link #most} below which they go back. In between nothing moves. */
    private static final float ROOM = 0.8f;

    /** The last share of a layer's reach over which its things dissolve. */
    private static final float FADE_SHARE = 0.2f;
    /** A coarser level takes over while the thing gets further off by this share of where it may first be used. */
    private static final float CHANGE_SHARE = 0.3f;
    /** Of the way through such a change, at both ends, over which its shadow is moved out of the way and back. */
    private static final float APART_SHARE = 0.15f;
    /** Seconds that the things of a square take to appear if it is late, and then their shadows. */
    private static final float APPEAR_SECONDS = 0.7f, SHADE_SECONDS = 0.3f;
    /** Share of the length over which a thing dissolves, before it, over which its shadow does. */
    private static final float SHADE_AHEAD = 0.35f;
    /** The longest step between frames that counts, in seconds. */
    private static final float LONGEST_STEP = 0.1f;

    /** Every pixel, as {@link #share} has it. */
    private static final int WHOLE = 0xFFFF << 16;

    /** Bands of distance that things are put in order by, each about an eighth further off than the one before. */
    private static final int BANDS = 128;

    private static final int INITIAL_INSTANCES = 1 << 14;

    private final Squares                  squares;
    private final Layer[]                  layers;
    private final Kind[]                   kinds;
    private final double                   errorPerCell;
    private final int                      recordBytes;
    private final int                      stride;
    private final List<MeshPool.Attribute> layout;

    private int      levelCount = 1;
    private MeshPool pool;

    /**
     * What one picture shows, as it is in the frame's list.
     *
     * @param solid the first of its commands, of the things that are fully there
     */
    private record Picture(FrameList.Section section, int solid, int commands) { }

    /** Of this frame: the layers of the shadow map, then the screen; null for one with nothing in it. */
    private final Picture[] pictures = new Picture[Listing.SCREEN + 1];
    private final List<Picking> pickings = new ArrayList<>();
    private static final int SCREEN = Listing.SCREEN;

    /** The keys last looked up, per layer, so that asking again allocates nothing. */
    private final SquareKey[][] keys;
    private final int[]         window;

    /** Seconds for which each square of {@link #keys} has been there, if it was late; else {@link #EVER}. */
    private final float[][] since;
    private static final float EVER = Float.MAX_VALUE;

    /** For each square of {@link #keys} the one that was last found, and what {@link #arrived} gave for it. */
    private final Square[][] found;
    private final int[][][]  kept;
    private long  frameTime;

    // The squares of this frame that have anything in them, layer by layer, and of each what the two above have. All pictures go by
    // them, and they do not change while those are worked out.
    private Square[]    nearSquares = new Square[256];
    private int[][]     nearKept    = new int[256][];
    private float[]     nearSince   = new float[256];
    /** Where those of each layer begin, and behind the last one where they end. */
    private final int[] nearFirst;
    private int         nearCount;
    /** Of each place in {@link #keys} that has another square than before: the layer, the place, and which of the near ones it is or -1. */
    private int[]       news = new int[3 * 64];
    private int         newCount;

    // Of this frame.
    private double cameraX, cameraY, cameraZ;
    private float  errorDistance;   // metres at which one metre of error is as small as is allowed

    private float  share = 1;       // of their distance at which the levels change now, because of the limit
    /**
     * @param name         of the things, for profiles
     * @param layers       biggest first, which makes the outline of the land
     * @param kindCount    how many models there are; {@link Square#kind} is below it
     * @param errorPerCell how far a level of detail is off, as a share of its {@link ScatterModel.Level#cell}
     * @param recordBytes  that {@link #write} fills for each copy
     * @param stride       bytes per vertex of the models
     * @param layout       of a vertex
     */
    protected ScatterRenderer(String name, Squares squares, Layer[] layers, int kindCount, double errorPerCell,
                              int recordBytes, int stride, List<MeshPool.Attribute> layout) {
        this.squares      = squares;
        this.layers       = layers;
        this.kinds        = new Kind[kindCount];
        this.errorPerCell = errorPerCell;
        this.recordBytes  = recordBytes;
        this.stride       = stride;
        this.layout       = layout;
        this.keys   = new SquareKey[layers.length][];
        this.window = new int[layers.length];
        this.since  = new float[layers.length][];
        this.found  = new Square[layers.length][];
        this.kept   = new int[layers.length][][];
        this.nearFirst = new int[layers.length + 1];
        for (int i = 0; i < pictures.length; i++) pickings.add(new Picking(name, i));
        for (int i = 0; i < layers.length; i++) {
            window[i] = 2 * (layers[i].reach() / layers[i].tile()) + 4;
            int places = window[i] * window[i];
            keys[i]  = new SquareKey[places];
            since[i] = new float[places];
            found[i] = new Square[places];
            kept[i]  = new int[places][];
        }
    }

    // ---- What a subclass says ----------------------------------------------

    /**
     * What a program is for. On the screen all is drawn twice: first its depth alone, then lit, so that only what is in front
     * has to be. The copies of those called partly are only partly there, and the program has to look at their share.
     */
    protected enum Pass {
        WHOLE, PARTLY,
        /** Depth alone; of the whole ones for the shadow map too. */
        WHOLE_DEPTH, PARTLY_DEPTH,
        /** Depth alone, for the shadow map. */
        PARTLY_SHADOW
    }

    /** Draws commands with one of its programs, whose storage block of records is bound at binding 0. */
    protected abstract void draw(MeshPool pool, Pass pass, long offset, int commands);

    /** Binds whatever else its programs read. */
    protected abstract void bind();
    protected abstract void unbind();

    /**
     * Writes the record of one copy. On any thread, as {@link #slack}, {@link #bend} and {@link #casts} are: they may only read.
     *
     * @param to    address of its first byte
     * @param i     which thing of the square
     * @param kept  what {@link #arrived} gave for the square
     * @param x     of its origin from the camera, as are {@code y} and {@code z}
     * @param share which pixels it has: from and to which threshold of the dither, 0 to 1 in 65535ths, the first in the
     *              low half. For the shadow map the first is instead how far it is to be moved from the sun
     */
    protected abstract void write(long to, S square, int i, int[] kept, float x, float y, float z, int share);

    /** Metres by which one thing may reach out of its sphere, beyond the bend of its model. */
    protected float slack(S square, int i) { return 0; }

    /** The most that any model of a layer may be bent. */
    protected float bend(Layer layer) { return 0; }

    /** Triangles on the screen above which all of it slowly goes over to simpler levels. Nothing is ever left out. */
    protected abstract int most();

    /** Whether the things of a layer cast shadows at all. */
    protected boolean casts(Layer layer) { return true; }

    /** A square has come within reach. On the GL thread: whatever has to go to the GPU for it goes now; returns what it needs to know then. */
    protected int[] arrived(S square) { return null; }

    /** A square has gone, or was replaced. */
    protected void gone(int[] kept) { }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    /** To be called by a subclass that does more. */
    @Override
    public void init(GpuScope gpu) {
        pool = gpu.own(new MeshPool(stride, layout), MeshPool::dispose);
    }

    /** @param bend metres that a placed copy may reach further than its mesh says */
    protected void upload(int kind, ScatterModel model, float bend) {
        MeshPool.Range[] levels = new MeshPool.Range[model.levels().size()];
        float[]          cells  = new float[levels.length];
        for (int i = 0; i < levels.length; i++) {
            ScatterModel.Level level = model.levels().get(i);
            levels[i] = pool.add(level.vertices(), level.indices());
            cells[i]  = (float) level.cell();
        }
        float[] c = model.centre();
        kinds[kind] = new Kind(levels, cells, c[0], c[1], c[2], model.radius(), bend);
        levelCount  = Math.max(levelCount, levels.length);
    }

    // ---- What is near -----------------------------------------------------

    @Override public final boolean finds() { return true; }

    /** Looks up the squares within reach. What they show is for the {@link Picking}s to find out. */
    @Override
    public final void find(RenderFrame frame) {
        long  now  = System.nanoTime();
        float step = Math.min(LONGEST_STEP, (now - frameTime) * 1e-9f);
        frameTime = now;
        long triangles = pickings.get(SCREEN).triangles;    // of the frame before
        if (triangles > most())             share = Math.max(NEAREST_SHARE, share * (1 - LIMIT_SPEED * step));
        else if (triangles < ROOM * most()) share = Math.min(1, share * (1 + LIMIT_SPEED * step));

        Vec3f camera = frame.view().cameraPos();
        cameraX = camera.x();
        cameraY = camera.y();
        cameraZ = camera.z();
        errorDistance = (float) (share * errorPerCell / MAX_ERROR_PIXELS * frame.view().projection().m11() * frame.height() / 2.0);

        int before = nearCount;
        nearCount = 0;
        newCount  = 0;
        for (int i = 0; i < layers.length; i++) {
            nearFirst[i] = nearCount;
            find(i, step);
        }
        nearFirst[layers.length] = nearCount;
        // Squares that are dropped must not be held on to.
        if (before > nearCount) {
            Arrays.fill(nearSquares, nearCount, before, null);
            Arrays.fill(nearKept, nearCount, before, null);
        }
    }

    /** Looks up the squares of one layer around the camera. */
    private void find(int layerIndex, float step) {
        Layer  layer = layers[layerIndex];
        double tile  = layer.tile();
        double reach = layer.reach();
        double slack = 2 * layer.metres();     // how far a thing may stick out of its square, before it is looked up
        int    wide  = window[layerIndex];
        SquareKey[] known = keys[layerIndex];
        float[]     there = since[layerIndex];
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

                int       slot = Math.floorMod(z, wide) * wide + Math.floorMod(x, wide);
                SquareKey key  = known[slot];
                if (key == null || key.x() != x || key.z() != z) {
                    known[slot] = key = new SquareKey(layer, x, z);
                    there[slot] = EVER;
                }
                Square square = squares.square(key);
                if (square == null) there[slot] = 0;
                boolean isNew = found[layerIndex][slot] != square, empty = square == null || square.count() == 0;
                if (isNew) {
                    found[layerIndex][slot] = square;
                    if (3 * newCount + 3 > news.length) news = Arrays.copyOf(news, 2 * news.length);
                    news[3 * newCount]       = layerIndex;
                    news[3 * newCount + 1]   = slot;
                    news[3 * newCount++ + 2] = empty ? -1 : nearCount;
                }
                if (empty) continue;
                if (there[slot] < EVER) {
                    there[slot] = there[slot] < APPEAR_SECONDS + SHADE_SECONDS ? there[slot] + step : EVER;
                }
                if (nearCount == nearSquares.length) {
                    nearSquares = Arrays.copyOf(nearSquares, 2 * nearCount);
                    nearKept    = Arrays.copyOf(nearKept, 2 * nearCount);
                    nearSince   = Arrays.copyOf(nearSince, 2 * nearCount);
                }
                nearSquares[nearCount] = square;
                nearKept[nearCount]    = kept[layerIndex][slot];
                nearSince[nearCount++] = there[slot];
            }
        }
    }

    /** Has whatever belongs to new squares brought to the GPU. */
    @Override
    @SuppressWarnings("unchecked")      // its layers are its own, so nobody else fills them
    public final void sendFound() {
        for (int i = 0; i < newCount; i++) {
            int    layerIndex = news[3 * i], slot = news[3 * i + 1], near = news[3 * i + 2];
            Square square     = found[layerIndex][slot];
            int[]  old        = kept[layerIndex][slot];
            if (old != null) gone(old);
            kept[layerIndex][slot] = square == null ? null : arrived((S) square);
            if (near >= 0) nearKept[near] = kept[layerIndex][slot];
        }
        newCount = 0;
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public final void draw(RenderFrame frame) {
        submit(pictures[SCREEN], false);
    }

    @Override
    public final void renderShadow(ShadowFrame shadow) {
        submit(pictures[shadow.layer()], true);
    }

    /** Where the camera of this frame is. Good while drawing. */
    protected final double cameraX() { return cameraX; }
    protected final double cameraY() { return cameraY; }
    protected final double cameraZ() { return cameraZ; }
    private void submit(Picture picture, boolean casting) {
        if (picture == null) return;
        bind();
        pool.bind();
        long offset = picture.section.bind(0);
        if (casting) {
            draw(picture, offset, Pass.WHOLE_DEPTH, Pass.PARTLY_SHADOW);
        } else {
            glColorMask(false, false, false, false);
            draw(picture, offset, Pass.WHOLE_DEPTH, Pass.PARTLY_DEPTH);
            glColorMask(true, true, true, true);
            glDepthMask(false);
            glDepthFunc(GL_EQUAL);
            draw(picture, offset, Pass.WHOLE, Pass.PARTLY);
            glDepthFunc(GL_LESS);
            glDepthMask(true);
        }
        picture.section.unbind(0);
        glBindVertexArray(0);
        unbind();
    }

    private void draw(Picture picture, long offset, Pass whole, Pass partly) {
        int dissolving = picture.commands - picture.solid;
        if (picture.solid > 0) draw(pool, whole, offset, picture.solid);
        if (dissolving > 0) draw(pool, partly, offset + (long) picture.solid * FrameList.COMMAND_BYTES, dissolving);
    }

    // ---- Picking ----------------------------------------------------------

    @Override
    public final Listing listing(RenderFrame frame) { return pickings.get(SCREEN).of(frame.sight(), SunShade.NONE, 0); }

    /** Less than two texels across nothing would show. */
    @Override
    public final Listing shadowListing(ShadowFrame shadow) { return pickings.get(shadow.layer()).of(shadow.sight(), shadow.shade(), shadow.texel()); }

    /** As {@link #write} has it. */
    private static int share(float from, float to) {
        return Math.round(from * 0xFFFF) | Math.round(to * 0xFFFF) << 16;
    }

    /**
     * Works out one picture: picks what is in view, sorts it and writes its records and draw commands. Each has all that it writes to for
     * itself, as several threads are at it at once, each with another picture: shared, the lines of memory would go to and fro between them.
     */
    private final class Picking extends Listing {

        private final int     picture;
        private final boolean casting;          // for the shadow map
        private Sight         sight;
        private SunShade      shade;
        private float         smallestRadius;   // below which a thing would not show in it

        // The things in view this frame, in the order they were found: which of the near squares, and which of its things. One between
        // two levels is there twice.
        private int[]    seenSquare  = new int[INITIAL_INSTANCES];
        private int[]    seenThing   = new int[INITIAL_INSTANCES];
        private int[]    seenBucket  = new int[INITIAL_INSTANCES];
        private float[]  seenX       = new float[INITIAL_INSTANCES];
        private float[]  seenY       = new float[INITIAL_INSTANCES];
        private float[]  seenZ       = new float[INITIAL_INSTANCES];
        private int[]    seenShare   = new int[INITIAL_INSTANCES];
        private int[]    seenBand    = new int[INITIAL_INSTANCES];
        private int      seen;

        /** The things in view, nearest first. */
        private int[]       order = new int[INITIAL_INSTANCES];
        private final int[] bands = new int[BANDS];

        /**
         * Per bucket, which is a level and a kind, first of the things fully there and then of the dissolving ones: how many
         * things, then where the next one's record goes.
         */
        private int[] buckets = new int[0];

        private int  commands, solidCommands;
        private long triangles;
        private FrameList.Section section;

        Picking(String name, int picture) {
            super(name, picture);
            this.picture = picture;
            this.casting = picture != SCREEN;
        }

        Picking of(Sight sight, SunShade shade, float smallestRadius) {
            this.sight = sight;
            this.shade = shade;
            this.smallestRadius = smallestRadius;
            return this;
        }

        @Override
        public void pick() {
            int bucketCount = 2 * levelCount * kinds.length;
            if (buckets.length != bucketCount) buckets = new int[bucketCount];
            else Arrays.fill(buckets, 0);
            Arrays.fill(bands, 0);
            seen = 0;
            for (int i = 0; i < layers.length; i++) {
                if (casting && !casts(layers[i])) continue;
                for (int n = nearFirst[i]; n < nearFirst[i + 1]; n++) look(n, layers[i]);
            }
            count();
            sort();
        }

        @Override
        public void reserve(FrameList list) {
            section = seen == 0 ? null : list.add(recordBytes, seen, commands);
            pictures[picture] = seen == 0 ? null : new Picture(section, solidCommands, commands);
        }
        /**
         * Tests every thing of one square and notes those in view.
         *
         * @param squareIndex among the near ones
         */
        private void look(int squareIndex, Layer layer) {
            @SuppressWarnings("unchecked")
            S       square  = (S) nearSquares[squareIndex];
            float   since   = nearSince[squareIndex];     // seconds for which it has been there
            float[] radii   = square.radius();
            float   largest = 0;
            for (float r : radii) largest = Math.max(largest, r);

            SquareKey key     = square.key();
            float     cornerX = (float) (key.minX() - cameraX);
            float     cornerZ = (float) (key.minZ() - cameraZ);
            // What is bent leaves its square and its heights as far as that.
            float     bend    = bend(layer);
            float     margin  = 1.5f * largest + bend;
            if (!sight.box(cornerX - margin, (float) (square.minY() - cameraY) - bend, cornerZ - margin,
                           cornerX + layer.tile() + margin, (float) (square.maxY() - cameraY) + bend,
                           cornerZ + layer.tile() + margin)) {
                return;
            }

            int count = square.count();
            makeRoom(seen + 2 * count);


            short[] kind  = square.kind();
            float[] place = square.place();
            int[]   look  = square.look();
            int     words = square.words();
            // Differences of large numbers are taken once per square, in double, so that nothing shakes far out.
            double  fromX = key.minX() - cameraX;
            double  fromZ = key.minZ() - cameraZ;
            float   reach = layer.reach();
            float   fadeLength = FADE_SHARE * reach;

            for (int i = 0; i < count; i++) {
                Kind k = kinds[kind[i] & 0xFFFF];
                if (k == null) continue;
                int   at    = i * Square.PLACE;
                float x     = (float) (fromX + place[at]);
                float y     = (float) (place[at + 1] - cameraY);
                float z     = (float) (fromZ + place[at + 2]);
                float scale = place[at + 3];
                float radius = k.radius * scale;
                if (radius < smallestRadius) continue;

                float bound = radius + k.bend + slack(square, i);

                // Cheaply first: most of what is too far is so wherever the thing's middle is turned to.
                float roughly = reach + bound + (Math.abs(k.x) + Math.abs(k.y) + Math.abs(k.z)) * scale;
                if (x * x + y * y + z * z > roughly * roughly) continue;

                // The middle of the sphere, turned as the thing is.
                int   first  = look[i * words];
                int   second = look[i * words + 1];
                float qx = (short) first * (1f / 32767), qy = (first >> 16) * (1f / 32767);
                float qz = (short) second * (1f / 32767), qw = (second >> 16) * (1f / 32767);
                float vx = k.x * scale, vy = k.y * scale, vz = k.z * scale;
                float tx = 2 * (qy * vz - qz * vy), ty = 2 * (qz * vx - qx * vz), tz = 2 * (qx * vy - qy * vx);
                float mx = x + vx + qw * tx + qy * tz - qz * ty;
                float my = y + vy + qw * ty + qz * tx - qx * tz;
                float mz = z + vz + qw * tz + qx * ty - qy * tx;

                float squared = mx * mx + my * my + mz * mz;
                if (squared >= reach * reach || !sight.sphere(mx, my, mz, bound)) continue;
                if (casting && shade.dark(mx, my, mz, bound)) continue;
                float distance = (float) Math.sqrt(squared);

                // From the surface, not the middle: the near side of a large thing is what shows its coarseness.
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
                    see(squareIndex, i, changed < 0.5f ? level - 1 : level, id, x, y, z, share(apart, shade), band);
                    continue;
                }
                float parted = there * changed;
                if (parted > 0) see(squareIndex, i, level, id, x, y, z, share(0, parted), band);
                if (parted < there) see(squareIndex, i, level - 1, id, x, y, z, share(parted, there), band);
            }
        }

        private void see(int square, int thing, int level, int kind, float x, float y, float z, int share, int band) {
            int bucket = level * kinds.length + kind + (share == WHOLE ? 0 : levelCount * kinds.length);
            buckets[bucket]++;
            bands[band]++;
            seenBand[seen]   = band;
            seenSquare[seen] = square;
            seenThing[seen]  = thing;
            seenBucket[seen] = bucket;
            seenX[seen]      = x;
            seenY[seen]      = y;
            seenZ[seen]      = z;
            seenShare[seen]  = share;
            seen++;
        }

        private void makeRoom(int things) {
            if (things <= seenThing.length) return;
            int length = Math.max(things, 2 * seenThing.length);
            seenSquare = Arrays.copyOf(seenSquare, length);
            seenThing  = Arrays.copyOf(seenThing, length);
            seenBucket = Arrays.copyOf(seenBucket, length);
            seenX      = Arrays.copyOf(seenX, length);
            seenY      = Arrays.copyOf(seenY, length);
            seenZ      = Arrays.copyOf(seenZ, length);
            seenShare  = Arrays.copyOf(seenShare, length);
            seenBand   = Arrays.copyOf(seenBand, length);
            order      = new int[length];
        }

        /** Counts the commands and the triangles, while the buckets still have how many things are in them. */
        private void count() {
            commands = solidCommands = 0;
            triangles = 0;
            for (int b = 0; b < buckets.length; b++) {
                if (buckets[b] == 0) continue;
                commands++;
                if (b < buckets.length / 2) solidCommands++;
                triangles += (long) mesh(b).indexCount() / 3 * buckets[b];
            }
        }

        private MeshPool.Range mesh(int bucket) { return kinds[bucket % kinds.length].levels[bucket / kinds.length % levelCount]; }

        /** Sorts by counting: first where each bucket starts, then every record straight to its place. */
        @Override
        public void write() {
            if (seen == 0) return;
            // Finest levels first, which are mostly the nearest, so that they hide what is drawn after them.
            long command = section.commands();
            int  start   = 0;
            for (int b = 0; b < buckets.length; b++) {
                int count = buckets[b];
                if (count == 0) continue;
                MeshPool.Range mesh = mesh(b);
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
                int i = order[n];
                @SuppressWarnings("unchecked")
                S square = (S) nearSquares[seenSquare[i]];
                ScatterRenderer.this.write(records + (long) buckets[seenBucket[i]]++ * recordBytes, square, seenThing[i], nearKept[seenSquare[i]],
                        seenX[i], seenY[i], seenZ[i], seenShare[i]);
            }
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
}
