package Ross.Instance.features.rocks;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.rock.RockSize;
import Ross.Modules.shaders.RockShader;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL33.glBindVertexArray;

/**
 * Draws the rocks of the gallery in rows, small ones in front and each larger size behind, with a floor and a figure for
 * scale.
 */
public final class RockGalleryRenderer implements RenderFeature {

    /** One level of detail of a rock, not yet on the GPU. */
    record Level(ByteBuffer vertices, ByteBuffer indices, double cell) { }

    /**
     * A generated rock, not yet on the GPU.
     *
     * @param levels finest first
     * @param min    corner of the box around the rock, from its origin
     * @param max    the opposite corner
     */
    record Rock(List<Level> levels, float[] min, float[] max) { }

    /** A rock on the GPU and where it stands. */
    private record Placed(MeshPool.Range[] levels, double[] cellSizes, float x, float z, float[] min, float[] max) { }

    /** Share of each rock's height that is in the ground, as its foot is rounded. */
    private static final float SUNK = .08f;

    /** A coarse surface is off by roughly this much of its cell. */
    private static final double ERROR_PER_CELL   = 0.35;
    private static final double MAX_ERROR_PIXELS = 1.5;

    private static final float FLOOR_HALF    = 1000f;
    private static final float FIGURE_HEIGHT = 1.8f;
    private static final float FIGURE_RADIUS = 0.3f;
    private static final float FIGURE_GAP    = 3f;

    private static final float[] NO_TURN = { 1, 0, 0,  0, 1, 0,  0, 0, 1 };

    private final Placed[] rocks;
    /** Where each rock stands. */
    private final float[]  x;
    private final float[]  z;

    private RockShader     shader;
    private MeshPool       pool;
    private MeshPool.Range floor;
    private MeshPool.Range figure;

    /** @param sizes of the rocks, those of one size together and the smallest first */
    RockGalleryRenderer(List<RockSize> sizes) {
        rocks = new Placed[sizes.size()];
        x     = new float[rocks.length];
        z     = new float[rocks.length];
        layOut(sizes);
    }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new RockShader(), RockShader::exit);
        pool   = gpu.own(new MeshPool(RockVertices.STRIDE, RockVertices.LAYOUT), MeshPool::dispose);
        floor  = add(floorMesh());
        figure = add(capsuleMesh());
    }

    void upload(int index, Rock rock) {
        if (rock == null) return;
        MeshPool.Range[] levels    = new MeshPool.Range[rock.levels().size()];
        double[]         cellSizes = new double[levels.length];
        for (int i = 0; i < levels.length; i++) {
            Level level = rock.levels().get(i);
            levels[i]    = pool.add(level.vertices(), level.indices());
            cellSizes[i] = level.cell();
        }
        rocks[index] = new Placed(levels, cellSizes, x[index], z[index], rock.min(), rock.max());
    }

    private MeshPool.Range add(RockMesh mesh) {
        return pool.add(RockVertices.vertices(mesh), RockVertices.indices(mesh));
    }

    // ---- Layout -----------------------------------------------------------

    /** Metres between rocks of a size, and how many stand in one row. */
    private static float spacing(RockSize size) {
        return switch (size) {
            case SMALL  -> 5f;
            case MEDIUM -> 12f;
            case LARGE  -> 26f;
            case HUGE   -> 60f;
            case COLOSSAL -> 135f;
        };
    }

    private static int perRow(RockSize size) {
        return switch (size) {
            case SMALL  -> 10;
            case MEDIUM -> 11;
            case LARGE  -> 9;
            case HUGE   -> 6;
            case COLOSSAL -> 6;
        };
    }

    /**
     * Rows centred on x = 0, where the camera starts, the first at z = 0 and the others behind it. Every other row is
     * moved half a place aside, so that those behind show through.
     */
    private void layOut(List<RockSize> sizes) {
        float depth = 0;
        int   row   = 0;
        for (int first = 0; first < sizes.size(); row++) {
            RockSize size = sizes.get(first);
            int      end  = first;
            while (end < sizes.size() && end - first < perRow(size) && sizes.get(end) == size) end++;
            float space = spacing(size);
            // a row of another size needs the room of both
            if (first > 0) depth += (space + spacing(sizes.get(first - 1))) / 2f;
            for (int i = first; i < end; i++) {
                x[i] = (i - first - (end - first - 1) / 2f + (row % 2 == 0 ? -.25f : .25f)) * space;
                z[i] = -depth;
            }
            first = end;
        }
    }

    // ---- Level of detail --------------------------------------------------

    /**
     * The coarsest level that is off by less than about a pixel and a half.
     *
     * @param distance    metres from the camera
     * @param cellSizes   of the levels, finest first
     * @param frameHeight pixels
     * @param projectionY element [1][1] of the projection matrix
     */
    static int level(double distance, double[] cellSizes, int frameHeight, float projectionY) {
        double pixelsPerMetre = projectionY * frameHeight / 2.0 / Math.max(distance, 0.001);
        for (int i = cellSizes.length - 1; i > 0; i--) {
            if (cellSizes[i] * ERROR_PER_CELL * pixelsPerMetre < MAX_ERROR_PIXELS) return i;
        }
        return 0;
    }

    /** To the box around the rock: rocks are too large for the distance to their origin to say how near they are. */
    private static double distance(Vec3f camera, Placed rock) {
        double dx = outside(camera.x() - rock.x(), rock.min()[0], rock.max()[0]);
        double dy = outside(camera.y(),            rock.min()[1], rock.max()[1]);
        double dz = outside(camera.z() - rock.z(), rock.min()[2], rock.max()[2]);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double outside(double p, double min, double max) {
        return Math.max(0, Math.max(min - p, p - max));
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        // Positions are relative to the camera, so each mesh moves instead of the view.
        Vec3f camera      = frame.view().cameraPos();
        float projectionY = frame.view().projection().m11();

        shader.startShader();
        pool.bind();

        float centreZ = rocks.length > 0 ? z[rocks.length - 1] / 2f : 0f;
        drawMesh(floor, camera, 0f, 0f, centreZ, RockShader.SAND_TINT);

        for (Placed rock : rocks) {
            if (rock == null) continue;
            int level = level(distance(camera, rock), rock.cellSizes(), frame.height(), projectionY);
            float sunk = SUNK * (rock.max()[1] - rock.min()[1]);
            drawMesh(rock.levels()[level], camera, rock.x(), -sunk, rock.z(), RockShader.NO_TINT);
        }

        // Among the small rocks, between the two in the middle of the first row.
        int middle = Math.min(rocks.length, perRow(RockSize.SMALL)) / 2;
        if (middle > 0) {
            drawMesh(figure, camera, (x[middle - 1] + x[middle]) / 2f, 0f, FIGURE_GAP, RockShader.TEAL_TINT);
        }

        glBindVertexArray(0);
        shader.stopShader();
    }

    private void drawMesh(MeshPool.Range mesh, Vec3f camera, float x, float y, float z, float tint) {
        shader.loadRock(x - camera.x(), y - camera.y(), z - camera.z(), 1f, NO_TURN, tint);
        pool.draw(mesh);
    }

    // ---- Floor and figure -------------------------------------------------

    private static RockMesh floorMesh() {
        float h = FLOOR_HALF;
        float[] positions = { -h, 0, -h,   h, 0, -h,   h, 0, h,   -h, 0, h };
        float[] normals   = { 0, 1, 0,     0, 1, 0,    0, 1, 0,   0, 1, 0 };
        int[]   indices   = { 3, 2, 1,  3, 1, 0 };
        return plainMesh(positions, normals, indices);
    }

    /** Standing on y = 0: rings from the lower pole to the upper one, with a straight side in the middle. */
    private static RockMesh capsuleMesh() {
        int     around    = 24;
        int     perCap    = 8;
        int     rings     = 2 * (perCap + 1);
        float[] positions = new float[rings * around * 3];
        float[] normals   = new float[positions.length];
        int[]   indices   = new int[(rings - 1) * around * 6];

        int v = 0;
        for (int ring = 0; ring < rings; ring++) {
            boolean upper    = ring > perCap;
            double  latitude = Math.PI / 2 * ((upper ? ring - perCap - 1 : ring - perCap) / (double) perCap);
            float   centre   = upper ? FIGURE_HEIGHT - FIGURE_RADIUS : FIGURE_RADIUS;
            for (int s = 0; s < around; s++, v += 3) {
                double angle = 2 * Math.PI * s / around;
                normals[v]     = (float) (Math.cos(latitude) * Math.sin(angle));
                normals[v + 1] = (float) Math.sin(latitude);
                normals[v + 2] = (float) (Math.cos(latitude) * Math.cos(angle));
                positions[v]     = FIGURE_RADIUS * normals[v];
                positions[v + 1] = centre + FIGURE_RADIUS * normals[v + 1];
                positions[v + 2] = FIGURE_RADIUS * normals[v + 2];
            }
        }

        int i = 0;
        for (int ring = 0; ring < rings - 1; ring++) {
            for (int s = 0; s < around; s++) {
                int a = ring * around + s;
                int b = ring * around + (s + 1) % around;
                indices[i++] = a;
                indices[i++] = b;
                indices[i++] = a + around;
                indices[i++] = b;
                indices[i++] = b + around;
                indices[i++] = a + around;
            }
        }
        return plainMesh(positions, normals, indices);
    }

    /** A mesh without rock's surface values: nothing in a crack and everything open to the sky. */
    private static RockMesh plainMesh(float[] positions, float[] normals, int[] indices) {
        int     vertices = positions.length / 3;
        float[] none     = new float[vertices];
        float[] open     = new float[vertices];
        Arrays.fill(open, 1f);
        return new RockMesh(positions, normals, none, none, open, indices, 0);
    }
}
