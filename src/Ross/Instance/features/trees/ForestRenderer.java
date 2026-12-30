package Ross.Instance.features.trees;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.FrameList;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.Hiding;
import Ross.Modules.render.Listing;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.PanoramaFrame;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.render.Sight;
import Ross.Modules.render.SunShade;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.scatter.Squares;
import Ross.Modules.shaders.TreeShader;
import Ross.Modules.texture.Noise;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.Crown;
import Ross.Modules.tree.Detail;
import Ross.Modules.tree.Species;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeMesh;
import Ross.Modules.tree.TreeParts;
import Ross.Modules.tree.TreeSquare;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL33.*;

/**
 * Draws the trees of a world, which come in squares and are copies of a few shapes. All copies of a shape in one version
 * share one run of records, and each of its meshes is one command that draws them all, so any forest takes a handful of
 * calls. The further off a tree the simpler it is, see {@link Versions}, and towards the reach of its layer it dissolves.
 * No picture has more leaves than {@link #MOST}, see {@link Thinning}. Those hidden behind others on the screen, and those whose shadow
 * falls where nobody sees it, are left out by the graphics card, see {@link Hiding}.
 */
final class ForestRenderer implements RenderFeature {

    /**
     * The most triangles of leaves in each layer of the shadow map and on the screen, where every one is drawn twice. Above that
     * trees lose leaves, the most hidden ones first.
     */
    private static final int[] MOST = {6_000_000, 3_000_000, 3_000_000, 3_000_000, 12_000_000};
    /** From this version on trees are so simple that all of their leaves stay. */
    private static final int SIMPLE = Detail.DISTANT.ordinal();

    /** A mesh on its way to the graphics card. @param ends of leaves, for each step of {@link Thinning} how many indices it has */
    private record Buffers(ByteBuffer vertices, ByteBuffer indices, int[] ends, List<TreeMesh.Part> parts) { }

    /**
     * Triangles in one part of a tree, for each {@link Detail}. Small parts leave out more of what is hidden, but there are more of them to look at. The wood of the farthest trees is so little that it stays whole.
     */
    private static final int[] PART_LEAVES = {512, 256, 128, 64, 64}, PART_WOOD = {1024, 512, 256, 128, Integer.MAX_VALUE / 3};

    /** One version of a shape, not yet on the graphics card. The crown is null in all versions but {@link Detail#MIDDLE}. */
    record Grown(List<Buffers> wood, List<Buffers> lianas, List<Buffers> leaves, Crown crown) {
        /** @param level whether the ground is, so that fallen leaves can lie on it */
        static Grown of(TreeParts tree, Detail detail, boolean level) {
            List<TreeMesh> leaves = new ArrayList<>(tree.leaves());
            if (level) leaves.addAll(tree.litter());
            return new Grown(buffers(tree.wood(), false, detail), buffers(tree.lianas(), false, detail), buffers(leaves, true, detail), detail == Detail.MIDDLE ? Crown.of(tree) : null);
        }

        private static List<Buffers> buffers(List<TreeMesh> meshes, boolean thinned, Detail detail) {
            float[] shares = new float[Thinning.STEPS];
            for (int i = 0; i < shares.length; i++) shares[i] = Thinning.share(i);
            List<Buffers> out = new ArrayList<>();
            for (TreeMesh mesh : meshes) {
                if (mesh.triangles() == 0) continue;
                int[] ends = thinned ? mesh.strew(shares) : null;
                List<TreeMesh.Part> parts = mesh.part((thinned ? PART_LEAVES : PART_WOOD)[detail.ordinal()], ends);
                out.add(new Buffers(mesh.vertices(), mesh.indices(), ends, parts));
            }
            return out;
        }
    }

    private static final MeshPool.Range[] NOTHING = {};

    /**
     * Its meshes by material: {@link #WOOD}, {@link #LIANAS}, {@link #LEAVES}.
     *
     * @param ends      of each mesh of leaves, for each step of {@link Thinning} how many indices it has
     * @param triangles of all its leaves
     */
    private record Version(MeshPool.Range[][] meshes, int[][] ends, int triangles, Part[][] parts, int[] firstPart) { }
    /** A part of one of its meshes, and the first of that material as {@link Hiding} counts them. */
    private record Part(MeshPool.Range mesh, int first, int[] ends) { }
    private static final int WOOD = 0, LIANAS = 1, LEAVES = 2;

    private static final int DETAILS = Detail.values().length;

    /** Bytes of a tree in {@code tree/vertex.glsl}. */
    private static final int RECORD = 64;

    /** Of each shape. */
    private final Species[] species = Stand.SHAPES.stream().map(shape -> Species.of(shape.habit())).toArray(Species[]::new);

    private static final float MOSS = .9f, LIANA_MOSS = .6f;

    private static final TreeSquare.Trees LAYER = TreeSquare.Trees.TREES;
    /** Squares along a side of the area whose keys are kept. */
    private static final int   WINDOW = 2 * (LAYER.reach() / LAYER.tile()) + 4;
    /** Times the size of its shape beyond which a tree is not drawn any finer. */
    private static final float LARGEST = 1.35f;
    /** Metres that are added to how far off a crown is, for the distances of {@link Versions}, which count from the middle of a tree. */
    private static final float TO_MIDDLE = 40;
    /** Share of its reach from which on a tree dissolves. */
    private static final float FADE = .85f;
    /** How far below its foot a tree may reach on a slope, to a metre from its trunk. */
    private static final float LEANT = .5f;

    private final Squares      squares;
    private final SquareKey[]  keys = new SquareKey[WINDOW * WINDOW];
    private final TreeTextures textures = new TreeTextures();
    private final int          shapes   = Stand.SHAPES.size();

    /** By version and shape. */
    private final Version[] versions = new Version[DETAILS * shapes];
    /** Of each shape, metres: how far it reaches from its trunk, below its foot, and up. */
    private final float[] radius = new float[shapes], low = new float[shapes], high = new float[shapes];
    /** Of each shape. */
    private final Crown[] crowns = new Crown[shapes];
    private MeshPool.Range ground;

    private TreeShader wood, fadingWood, leavesDepth, leaves, woodShadow, leavesShadow, unspottedShadow, plain, woodPanorama, leavesPanorama;
    private MeshPool   pool;

    // ---- Of this frame -----------------------------------------------------

    /** Commands of one picture that are drawn alike: which is the first and how many. */
    private record Run(int first, int count) { }

    /** What one picture shows: wood, lianas, leaves, then the wood and lianas that are partly there. @param boxes for {@link Hiding}, or null */
    private record Picture(FrameList.Section section, Run[] runs, Hiding.Boxes boxes) { }
    private static final int RUNS = 5, FADING = 3;

    private static final int SCREEN = Listing.SCREEN, PANORAMA = Listing.PANORAMA;
    private final Picture[] pictures = new Picture[PANORAMA + 1];
    private final Picking[] pickings = new Picking[pictures.length];

    private float cameraX, cameraY, cameraZ;
    /** The place that the trees are drawn around, from the camera. */
    private float middleX, middleZ;
    /** A square within reach, and where its corner is from the camera. */
    private record Near(TreeSquare square, float x, float z, float cameraY) {
        /** Metres from the camera to one of its trees. */
        float away(int i) {
            float[] place = square.place();
            int     at = i * Square.PLACE;
            return Versions.away(x + place[at], place[at + 1] - cameraY, z + place[at + 2]);
        }

        /** Metres along the ground to it from a place that is itself given from the camera. */
        float along(int i, float fromX, float fromZ) {
            float dx = x + square.place()[i * Square.PLACE] - fromX, dz = z + square.place()[i * Square.PLACE + 2] - fromZ;
            return (float) Math.sqrt(dx * dx + dz * dz);
        }

        boolean inSight(Sight sight) {
            float side = LAYER.tile(), out = (float) LAYER.metres();
            return sight.box(x - out, square.minY() - cameraY, z - out, x + side + out, square.maxY() - cameraY, z + side + out);
        }
    }

    /** Nearest first. All pictures go by it, and it does not change while they are worked out. */
    private final List<Near> near = new ArrayList<>();

    private static final int STEPS = Thinning.STEPS;

    private final Hiding hiding = new Hiding();

    ForestRenderer(Squares squares) {
        this.squares = squares;
        for (int i = 0; i < pickings.length; i++) pickings[i] = new Picking(i);
    }

    TreeTextures textures() { return textures; }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        wood         = gpu.own(TreeShader.wood(true), TreeShader::exit);
        fadingWood   = gpu.own(TreeShader.fadingWood(true), TreeShader::exit);
        leavesDepth  = gpu.own(TreeShader.leavesDepth(true), TreeShader::exit);
        leaves       = gpu.own(TreeShader.foremostLeaves(true), TreeShader::exit);
        woodShadow   = gpu.own(TreeShader.woodShadow(true), TreeShader::exit);
        leavesShadow = gpu.own(TreeShader.leavesShadow(true, true), TreeShader::exit);
        unspottedShadow = gpu.own(TreeShader.leavesShadow(true, false), TreeShader::exit);
        plain        = gpu.own(TreeShader.wood(false), TreeShader::exit);
        woodPanorama   = gpu.own(TreeShader.woodPanorama(), TreeShader::exit);
        leavesPanorama = gpu.own(TreeShader.leavesPanorama(), TreeShader::exit);
        pool         = gpu.own(new MeshPool(TreeMesh.STRIDE, TreeGalleryRenderer.LAYOUT), MeshPool::dispose);
        textures.init(gpu);
        hiding.init(gpu);
    }

    void uploadGround(TreeMesh mesh) {
        if (mesh != null) ground = pool.add(mesh.vertices(), mesh.indices());
    }

    void upload(int shape, Detail detail, Grown grown) {
        if (grown == null) return;
        MeshPool.Range[][]  ranges    = {add(grown.wood), add(grown.lianas), add(grown.leaves)};
        List<List<Buffers>> given     = List.of(grown.wood, grown.lianas, grown.leaves);
        Part[][]            parts     = new Part[3][];
        int[]               firstPart = new int[3];
        for (int material = 0; material < 3; material++) {
            List<Part> of = new ArrayList<>();
            firstPart[material] = hiding.parts();
            for (int m = 0; m < ranges[material].length; m++) {
                for (TreeMesh.Part part : given.get(material).get(m).parts) {
                    hiding.part(part.box());
                    of.add(new Part(ranges[material][m], ranges[material][m].firstIndex() + part.first(), part.ends()));
                }
            }
            parts[material] = of.toArray(Part[]::new);
        }
        Version version = new Version(ranges,
                grown.leaves.stream().map(Buffers::ends).toArray(int[][]::new), grown.leaves.stream().mapToInt(mesh -> mesh.ends[0] / 3).sum(), parts, firstPart);
        versions[detail.ordinal() * shapes + shape] = version;
        if (grown.crown != null) crowns[shape] = grown.crown;
        for (MeshPool.Range[] meshes : version.meshes) {
            for (MeshPool.Range mesh : meshes) {
                MeshPool.Box b = mesh.box();
                radius[shape] = Math.max(radius[shape], (float) Math.hypot(Math.max(-b.x0(), b.x1()), Math.max(-b.z0(), b.z1())));
                low[shape]    = Math.min(low[shape], b.y0());
                high[shape]   = Math.max(high[shape], b.y1());
            }
        }
    }

    private MeshPool.Range[] add(List<Buffers> meshes) {
        return meshes.stream().map(mesh -> pool.add(mesh.vertices, mesh.indices)).toList().toArray(NOTHING);
    }

    // ---- Picking -----------------------------------------------------------

    /**
     * As far as a tree of full size would be that looks as large, which decides its version. By the nearest of its leaves: the
     * crowns of the tallest are a hundred metres above others, and a point at one height for all is far from some.
     */
    private float seeming(Near of, int i) {
        float[] place = of.square.place();
        int     at    = i * Square.PLACE;
        float   tall  = place[at + 3], wide = number(of, i * TreeSquare.LOOK + TreeSquare.WIDE);
        Crown   crown = crowns[of.square.kind()[i]];
        if (crown == null) return of.away(i) / Math.min(LARGEST, tall);
        return (TO_MIDDLE + crown.away(of.x + place[at], place[at + 1] - cameraY, of.z + place[at + 2], tall, wide)) / Math.min(LARGEST, tall);
    }

    @Override public boolean finds() { return true; }

    /** Looks up the squares within reach, nearest first. */
    @Override
    public void find(RenderFrame frame) {
        Vec3f camera = frame.view().cameraPos(), centre = frame.view().centre();
        cameraX = camera.x();
        cameraY = camera.y();
        cameraZ = camera.z();
        middleX = centre.x() - cameraX;
        middleZ = centre.z() - cameraZ;
        double side = LAYER.tile(), reach = LAYER.seen(cameraY);
        long[] order = new long[keys.length];
        int    count = 0;
        for (int z = (int) Math.floor((centre.z() - reach) / side); z * side < centre.z() + reach; z++) {
            for (int x = (int) Math.floor((centre.x() - reach) / side); x * side < centre.x() + reach; x++) {
                double dx = outside(x * side, side, centre.x()), dz = outside(z * side, side, centre.z());
                if (dx * dx + dz * dz > reach * reach) continue;
                dx = outside(x * side, side, cameraX);
                dz = outside(z * side, side, cameraZ);
                int slot = Math.floorMod(z, WINDOW) * WINDOW + Math.floorMod(x, WINDOW);
                if (keys[slot] == null || keys[slot].x() != x || keys[slot].z() != z) keys[slot] = new SquareKey(LAYER, x, z);
                order[count++] = (long) (dx * dx + dz * dz) << 32 | slot;
            }
        }
        Arrays.sort(order, 0, count);
        near.clear();
        for (int i = 0; i < count; i++) {
            SquareKey  key    = keys[(int) order[i]];
            TreeSquare square = (TreeSquare) squares.square(key);
            if (square != null && square.count() > 0) near.add(new Near(square, (float) (key.minX() - cameraX), (float) (key.minZ() - cameraZ), cameraY));
        }
    }

    /** How far a number is from a stretch of others, 0 within it. */
    private static double outside(double from, double length, double at) { return Math.max(0, Math.max(from - at, at - from - length)); }

    @Override public Listing listing(RenderFrame frame) { return pickings[SCREEN].by(picking -> picking.screen(frame)); }

    @Override public Listing shadowListing(ShadowFrame shadow) { return pickings[shadow.layer()].by(picking -> picking.shadow(shadow)); }

    @Override public Listing panoramaListing(PanoramaFrame panorama) { return pickings[PANORAMA].by(picking -> picking.panorama(panorama)); }

    /** Metres from water up to which trees are mirrored though they are not on the screen, and to which they are in each version but the finest. */
    private static final float   MIRRORED = 400;
    private static final float[] MIRRORED_TO = {0, 40, 80, 150, MIRRORED};
    /** Metres from the place that the panorama is seen from within which nothing of a tree may be, or it would hide all others. */
    private static final float   MIRRORED_FROM = 2, MIRRORED_TRUNK = 2.5f;

    private static float number(Near of, int word) { return Float.intBitsToFloat(of.square.look()[word]); }

    /**
     * Works out one picture. Each has all that it writes to for itself, as several threads are at it at once, each with another picture:
     * shared, the lines of memory would go to and fro between them.
     */
    private final class Picking extends Listing {

        private final int      picture;
        private final Thinning thinning = new Thinning();
        private Consumer<Picking> look;

        /**
         * Trees with the same meshes: by version and shape those that are all there, then those that are partly, then by
         * shape those of which only the lianas are drawn; and each of these by the steps of {@link Thinning}.
         */
        private final int[] buckets = new int[(2 * DETAILS + 1) * shapes * STEPS];
        // What is seen, in the order it was found: which of the squares, and in the low half which of its trees. One between
        // two versions is there twice.
        private int[]   seenTree   = new int[1024], seenBucket = new int[1024], seenThin = new int[1024];
        private float[] seenFrom   = new float[1024], seenTo = new float[1024];
        private int     seen;
        private int[]   commands = new int[5 * 256];
        private int     commandCount;
        private Run[]   runs;
        // For Hiding, or not if it does not pick from them: the trees of a bucket are of one kind, how many parts each has, and the places in its list
        private final boolean hides;
        private final int[]   kindOf = new int[buckets.length];
        private int[]   kinds = new int[Hiding.KIND * 256], partsOf = new int[256];
        private int     kindCount, places, partCount;
        // where it goes
        private FrameList.Section section;
        private Hiding.Boxes      boxes;
        /** Round the tree last asked for, from the camera. */
        private float x0, y0, z0, x1, y1, z1;

        Picking(int picture) {
            super("trees", picture);
            this.picture = picture;
            this.hides   = picture != PANORAMA;
        }

        Picking by(Consumer<Picking> look) {
            this.look = look;
            return this;
        }

        @Override
        public void pick() {
            thinning.begin();
            seen = 0;
            look.accept(this);
            if (seen > 0) count();
        }

        @Override
        public void reserve(FrameList list) {
            section = seen == 0 ? null : list.add(RECORD, seen, commandCount);
            boxes   = seen == 0 || !hides ? null : hiding.begin(list, seen, kinds, kindCount, partCount, places, commandCount);
            pictures[picture] = seen == 0 ? null : new Picture(section, runs, boxes);
        }
        private void screen(RenderFrame frame) {
            float reach = LAYER.seen(cameraY);
            for (int n = 0; n < near.size(); n++) {
                Near of = near.get(n);
                if (!of.inSight(frame.sight())) continue;
                for (int i = 0; i < of.square.count(); i++) {
                    if (!inSight(of, i, frame.sight())) continue;
                    float away = seeming(of, i), gone = Noise.smooth(FADE * reach, reach, of.along(i, middleX, middleZ)), from = 1;
                    int   before = seen, leaves = 0;
                    for (int version = 0; version < DETAILS && from > gone; version++) {
                        float to = from;
                        from = Math.max(gone, Versions.taken(version + 1, away));
                        if (from >= to) continue;
                        int bucket = version * shapes + of.square.kind()[i];
                        see(n << 16 | i, from <= 0 && to >= 1 ? bucket : DETAILS * shapes + bucket, from, to);
                        leaves += thinned(version, of.square.kind()[i]);
                    }
                    if (leaves == 0) continue;
                    float[] place = of.square.place();
                    int     at    = i * Square.PLACE;
                    Crown   crown = crowns[of.square.kind()[i]];
                    int     tree  = crown == null ? thinning.unknown(leaves) : thinning.seen(crown, of.x + place[at], place[at + 1] - cameraY, of.z + place[at + 2],
                            place[at + 3], number(of, i * TreeSquare.LOOK + TreeSquare.WIDE), leaves);
                    for (int k = before; k < seen; k++) if (seenBucket[k] / STEPS % (DETAILS * shapes) < SIMPLE * shapes) seenThin[k] = tree;
                }
            }
            thinning.settle(MOST[SCREEN], true);
        }

        private void shadow(ShadowFrame shadow) {
            Vec3f sun = shadow.view().sunDir();
            int casting = Versions.casting(shadow.radius()).ordinal() * shapes;
            for (int n = 0; n < near.size(); n++) {
                Near of = near.get(n);
                if (!of.inSight(shadow.sight())) continue;
                for (int i = 0; i < of.square.count(); i++) {
                    if (!inSight(of, i, shadow.sight()) || dark(of, i, shadow.shade())) continue;
                    int shape = of.square.kind()[i];
                    see(n << 16 | i, casting + shape, 0, 1);
                    int   leaves = thinned(casting / shapes, shape);
                    Crown crown  = crowns[shape];
                    if (leaves > 0) {
                        float[] place = of.square.place();
                        int     at    = i * Square.PLACE;
                        seenThin[seen - 1] = crown == null ? thinning.unknown(leaves) : thinning.lit(crown, of.x + place[at], place[at + 1] - cameraY, of.z + place[at + 2],
                                place[at + 3], number(of, i * TreeSquare.LOOK + TreeSquare.WIDE), leaves, sun.x(), sun.y(), sun.z(), shadow.radius());
                    }
                    // Vines hang by themselves, so their shadows are missed, up close.
                    if (shadow.layer() == 0 && Versions.taken(1, seeming(of, i)) <= 0) see(n << 16 | i, 2 * DETAILS * shapes + shape, 0, 1);
                }
            }
            thinning.settle(MOST[shadow.layer()], false);
        }

        private void panorama(PanoramaFrame panorama) {
            for (int n = 0; n < near.size(); n++) {
                Near of = near.get(n);
                if (!of.inSight(panorama.sight())) continue;
                for (int i = 0; i < of.square.count(); i++) {
                    Crown crown = crowns[of.square.kind()[i]];
                    if (crown == null) continue;
                    float[] place = of.square.place();
                    int     at    = i * Square.PLACE;
                    float   x = of.x + place[at] - panorama.x(), z = of.z + place[at + 2] - panorama.z(), foot = (float) Math.hypot(x, z);
                    if (foot > MIRRORED || foot < MIRRORED_TRUNK || !inSight(of, i, panorama.sight())) continue;
                    float   away  = crown.away(x, place[at + 1] - cameraY - panorama.y(), z, place[at + 3], number(of, i * TreeSquare.LOOK + TreeSquare.WIDE));
                    if (away < MIRRORED_FROM) continue;
                    int     version = 1;
                    while (version < DETAILS - 1 && away > MIRRORED_TO[version]) version++;
                    see(n << 16 | i, version * shapes + of.square.kind()[i], 0, 1);
                }
            }
        }

        /** How many triangles of leaves a version has that may be left out; if none may, they are counted as they are. */
        private int thinned(int version, int shape) {
            Version of = versions[version * shapes + shape];
            if (of == null) return 0;
            if (version < SIMPLE) return of.triangles;
            thinning.add(of.triangles);
            return 0;
        }

        /** Whether it stands in the shade of a cloud with all of it. */
        private boolean dark(Near of, int i, SunShade shade) {
            int   at = i * Square.PLACE, s = of.square.kind()[i];
            float half = .5f * high[s] * of.square.place()[at + 3];
            return shade.dark(of.x + of.square.place()[at], of.square.place()[at + 1] - cameraY + half, of.z + of.square.place()[at + 2], half + radius[s]);
        }

        private boolean inSight(Near of, int i, Sight sight) {
            measure(of, i);
            return sight.box(x0, y0, z0, x1, y1, z1);
        }

        /** Finds the box round a tree. */
        private void measure(Near of, int i) {
            float[] place = of.square.place();
            int     at = i * Square.PLACE, s = of.square.kind()[i];
            float   x = of.x + place[at], y = place[at + 1] - cameraY, z = of.z + place[at + 2], tall = place[at + 3];
            // the slope may lift or lower its foot
            float   r = radius[s] * Float.intBitsToFloat(of.square.look()[i * TreeSquare.LOOK + TreeSquare.WIDE]);
            // and it leans and bends to one side
            int     look = i * TreeSquare.LOOK;
            float   up = high[s] * tall, out = number(of, look + TreeSquare.BEND) * number(of, look + TreeSquare.STRAIGHT);
            float   asideX = Math.abs(number(of, look + TreeSquare.LEAN_X)) * up + Math.abs(number(of, look + TreeSquare.RISE_X)) * out;
            float   asideZ = Math.abs(number(of, look + TreeSquare.LEAN_Z)) * up + Math.abs(number(of, look + TreeSquare.RISE_Z)) * out;
            x0 = x - r - asideX;
            x1 = x + r + asideX;
            y0 = y + low[s] * tall - LEANT * r;
            y1 = y + up;
            z0 = z - r - asideZ;
            z1 = z + r + asideZ;
        }

        private void see(int i, int bucket, float from, float to) {
            if (seen == seenTree.length) {
                seenTree   = Arrays.copyOf(seenTree, 2 * seen);
                seenBucket = Arrays.copyOf(seenBucket, 2 * seen);
                seenThin   = Arrays.copyOf(seenThin, 2 * seen);
                seenFrom   = Arrays.copyOf(seenFrom, 2 * seen);
                seenTo     = Arrays.copyOf(seenTo, 2 * seen);
            }
            seenTree[seen]   = i;
            seenBucket[seen] = bucket * STEPS;
            seenThin[seen]   = -1;
            seenFrom[seen]   = from;
            seenTo[seen++]   = to;
        }

        /** Counts what is seen by buckets, and makes the commands. */
        private void count() {
            Arrays.fill(buckets, 0);
            for (int n = 0; n < seen; n++) {
                if (seenThin[n] >= 0) seenBucket[n] += thinning.step(seenThin[n], chance(seenTree[n]));
                buckets[seenBucket[n]]++;
            }
            commandCount = 0;
            int   parted = DETAILS * shapes, hung = 2 * parted;
            runs = new Run[RUNS];
            if (hides) {
                // the first kind is that of trees that are not on the card yet, and has no parts
                kindCount = 1;
                places    = partsOf[0] = 0;
                Arrays.fill(kinds, 0, Hiding.KIND, 0);
                Arrays.fill(kindOf, 0);
                runs[0] = parts(WOOD, 0, parted);
                int first = commandCount;
                parts(LIANAS, 0, parted);
                parts(LIANAS, hung, hung + shapes);
                runs[1] = new Run(first, commandCount - first);
                runs[2] = parts(LEAVES, 0, hung);
                runs[FADING]     = parts(WOOD, parted, hung);
                runs[FADING + 1] = parts(LIANAS, parted, hung);
            } else {
                runs[0] = run(WOOD, 0, parted);
                int first = commandCount;
                run(LIANAS, 0, parted);
                run(LIANAS, hung, hung + shapes);
                runs[1] = new Run(first, commandCount - first);
                runs[2] = run(LEAVES, 0, hung);
                runs[FADING]     = run(WOOD, parted, hung);
                runs[FADING + 1] = run(LIANAS, parted, hung);
            }

            partCount = 0;
            if (hides) for (int n = 0; n < seen; n++) partCount += partsOf[kindOf[seenBucket[n]]];
        }

        /** Writes the commands, and the records bucket by bucket and nearest first in each. */
        @Override
        public void write() {
            if (seen == 0) return;
            long commandsTo = section.commands(), recordsTo = section.records(), boxesTo = hides ? boxes.things().records() : 0;
            for (int k = 0; k < 5 * commandCount; k++) MemoryUtil.memPutInt(commandsTo + 4L * k, commands[k]);

            starts();
            int firstPart = 0;
            for (int n = 0; n < seen; n++) {
                Near       of     = near.get(seenTree[n] >>> 16);
                TreeSquare square = of.square;
                int        i      = seenTree[n] & 0xFFFF, at = i * Square.PLACE, look = i * TreeSquare.LOOK;
                float      wide   = Float.intBitsToFloat(square.look()[look + TreeSquare.WIDE]);
                int        record = buckets[seenBucket[n]]++;
                long       to     = recordsTo + (long) RECORD * record;
                MemoryUtil.memPutFloat(to,      of.x + square.place()[at]);
                MemoryUtil.memPutFloat(to + 4,  square.place()[at + 1] - cameraY);
                MemoryUtil.memPutFloat(to + 8,  of.z + square.place()[at + 2]);
                MemoryUtil.memPutFloat(to + 12, square.place()[at + 3]);
                MemoryUtil.memPutFloat(to + 16, square.cos(i) * wide);
                MemoryUtil.memPutFloat(to + 20, square.sin(i) * wide);
                MemoryUtil.memPutInt(to + 24,   square.look()[look + TreeSquare.TONE]);
                MemoryUtil.memPutFloat(to + 28, kind(square.look()[look + TreeSquare.NUMBER], square.kind()[i]));
                MemoryUtil.memPutFloat(to + 32, seenFrom[n]);
                MemoryUtil.memPutFloat(to + 36, seenTo[n]);
                MemoryUtil.memPutInt(to + 40,   square.look()[look + TreeSquare.RISE_X]);
                MemoryUtil.memPutInt(to + 44,   square.look()[look + TreeSquare.RISE_Z]);
                for (int k = 0; k < 4; k++) MemoryUtil.memPutInt(to + 48 + 4 * k, square.look()[look + TreeSquare.LEAN_X + k]);
                if (hides) {
                    measure(of, i);
                    int kind = kindOf[seenBucket[n]];
                    Hiding.box(boxesTo, record, kind, firstPart, x0, y0, z0, x1, y1, z1);
                    firstPart += partsOf[kind];
                }
            }
        }

        /** 0 to 1, always the same for a tree. */
        private float chance(int tree) {
            int number = near.get(tree >>> 16).square.look()[(tree & 0xFFFF) * TreeSquare.LOOK + TreeSquare.NUMBER];
            return (number * 0x9E3779B9 >>> 8) * 0x1p-24f;
        }

        /** A tree's own number and its bark in one that a float holds exactly, as {@code tree/vertex.glsl} takes it apart. */
        private float kind(int number, int shape) { return 1 + (number | textures.layer(species[shape].bark) << 16); }

        /** Turns the count of every bucket into where its first record is. */
        private void starts() {
            int start = 0;
            for (int b = 0; b < buckets.length; b++) {
                int count = buckets[b];
                buckets[b] = start;
                start += count;
            }
        }

        /** Commands for one material of what is in some of the buckets, which must still be counts. */
        private Run run(int material, int from, int to) {
            int first = commandCount, start = 0;
            for (int b = 0; b < to; b++) {
                // the last ones are the lianas of the finest version
                Version version = b < from ? null : versions[b % (DETAILS * shapes)];
                int     before  = start;
                for (int step = 0; step < STEPS; step++) {
                    int count = buckets[b * STEPS + step];
                    if (count > 0 && version != null && material == LEAVES) {
                        if (step == 0) for (int m = 0; m < version.ends.length; m++) command(version.meshes[LEAVES][m], version.meshes[LEAVES][m].firstIndex(), version.ends[m][step], count, start);
                        // they are thinned part by part
                        else for (Part part : version.parts[LEAVES]) command(part.mesh, part.first, part.ends[step], count, start);
                    }
                    start += count;
                }
                // all of them have the same wood
                if (start > before && version != null && material != LEAVES) {
                    for (MeshPool.Range mesh : version.meshes[material]) {
                        command(mesh, mesh.firstIndex(), mesh.indexCount(), start - before, before);
                    }
                }
            }
            return new Run(first, commandCount - first);
        }

        /** As {@link #run}, for {@link Hiding}: a command for each part, with a place in the list for each tree that may show it. */
        private Run parts(int material, int from, int to) {
            int first = commandCount;
            for (int b = from; b < to; b++) {
                Version version = versions[b % (DETAILS * shapes)];
                if (version == null) continue;
                Part[] parts = version.parts[material];
                int    all   = 0, at = commandCount;
                for (int step = 0; step < STEPS; step++) {
                    int bucket = b * STEPS + step, count = buckets[bucket];
                    if (count == 0) continue;
                    all += count;
                    if (kindOf[bucket] == 0) {
                        kindOf[bucket] = kindCount;
                        if ((kindCount + 1) * Hiding.KIND > kinds.length) {
                            kinds   = Arrays.copyOf(kinds, 2 * kinds.length);
                            partsOf = Arrays.copyOf(partsOf, 2 * partsOf.length);
                        }
                        Arrays.fill(kinds, kindCount * Hiding.KIND, (kindCount + 1) * Hiding.KIND, 0);
                        partsOf[kindCount++] = 0;
                    }
                    int kind = kindOf[bucket], entry = kind * Hiding.KIND + 4 * material;
                    kinds[entry]     = material == LEAVES ? commandCount : at;
                    kinds[entry + 1] = version.firstPart[material];
                    kinds[entry + 2] = parts.length;
                    if (parts.length > 1) partsOf[kind] += parts.length;
                    if (material != LEAVES) continue;
                    for (Part part : parts) {
                        command(part.mesh, part.first, part.ends[step], count, places);
                        places += count;
                    }
                }
                if (material == LEAVES || all == 0) continue;
                for (Part part : parts) {
                    command(part.mesh, part.first, part.ends[0], all, places);
                    places += all;
                }
            }
            return new Run(first, commandCount - first);
        }

        private void command(MeshPool.Range mesh, int firstIndex, int indices, int count, int start) {
            int at = 5 * commandCount++;
            if (at + 5 > commands.length) commands = Arrays.copyOf(commands, 2 * commands.length);
            commands[at]     = indices;
            commands[at + 1] = count;
            commands[at + 2] = firstIndex;
            commands[at + 3] = mesh.baseVertex();
            commands[at + 4] = start;
        }
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void renderPanorama(PanoramaFrame panorama) {
        Picture picture = pictures[PANORAMA];
        if (picture == null) return;
        textures.bind();
        pool.bind();
        glDisable(GL_CULL_FACE);
        long offset = picture.section.bind(0);
        drawWood(woodPanorama, picture.runs[0], picture.runs[1], offset);
        draw(leavesPanorama, picture.runs[2], offset);
        picture.section.unbind(0);
        end();
    }

    @Override
    public void draw(RenderFrame frame) {
        Picture picture = pictures[SCREEN];
        if (picture != null) hiding.first(frame, picture.section, picture.boxes);
        textures.bind();
        pool.bind();
        // leaves have no back, and tubes are open at their ends
        glDisable(GL_CULL_FACE);
        if (picture != null) {
            // Leaves twice, first their depth alone, so that only those in front are coloured, and only trees that have any there.
            Hiding.onlyNumbers(true);
            draw(leavesDepth, picture.runs[2], bind(picture, Hiding.Lot.FIRST));
            hiding.second(frame, picture.section, picture.boxes);
            textures.bind();
            draw(leavesDepth, picture.runs[2], bind(picture, Hiding.Lot.SECOND));
            Hiding.onlyNumbers(false);
            long offset = bind(picture, Hiding.Lot.BOTH);
            drawWood(wood, picture.runs[0], picture.runs[1], offset);
            drawWood(fadingWood, picture.runs[FADING], picture.runs[FADING + 1], offset);
            hiding.shown(frame, picture.section, picture.boxes);
            textures.bind();
            glDepthMask(false);
            glDepthFunc(GL_EQUAL);
            draw(leaves, picture.runs[2], bind(picture, Hiding.Lot.SHOWN));
            glDepthFunc(GL_LESS);
            glDepthMask(true);
            picture.section.unbind(0);
        }
        if (ground != null) {
            plain.startShader();
            plain.loadOrigin(-cameraX, -cameraY, -cameraZ);
            plain.loadBark(-1, 0x5A4C36, 0);
            pool.draw(ground, frame.sight(), -cameraX, -cameraY, -cameraZ, 1);
            plain.stopShader();
        }
        end();
    }

    @Override
    public void renderShadow(ShadowFrame shadow) {
        Picture picture = pictures[shadow.layer()];
        if (picture == null) return;
        hiding.needed(shadow, picture.section, picture.boxes);
        textures.bindForShadow();
        pool.bind();
        glDisable(GL_CULL_FACE);
        long offset = bind(picture, Hiding.Lot.FIRST);
        draw(woodShadow, picture.runs[0], offset);
        draw(woodShadow, picture.runs[1], offset);
        draw(shadow.coarse() ? unspottedShadow : leavesShadow, picture.runs[2], offset);
        picture.section.unbind(0);
        end();
    }

    /** Binds what {@link Hiding} has picked of a picture, and gives the offset of its commands. */
    private long bind(Picture picture, Hiding.Lot lot) {
        picture.section.bind(0);
        return hiding.commands(lot, picture.boxes);
    }

    private static void end() {
        glEnable(GL_CULL_FACE);
        glBindVertexArray(0);
    }

    private void drawWood(TreeShader shader, Run trunks, Run lianas, long offset) {
        shader.startShader();
        shader.loadOwnBark(MOSS);
        submit(trunks, offset);
        shader.loadBark(textures.layer(Bark.BUTTRESS), 0, LIANA_MOSS);
        submit(lianas, offset);
        shader.stopShader();
    }

    private void draw(TreeShader shader, Run run, long offset) {
        shader.startShader();
        submit(run, offset);
        shader.stopShader();
    }

    private void submit(Run run, long offset) {
        if (run.count > 0) pool.drawIndirect(offset + (long) run.first * FrameList.COMMAND_BYTES, run.count);
    }
}
