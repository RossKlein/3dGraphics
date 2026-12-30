package Ross.Instance.features.corals;

import Ross.Modules.coral.CoralKind;
import Ross.Modules.coral.CoralShape;
import Ross.Modules.coral.CoralSize;
import Ross.Modules.made.Recipe;
import Ross.Modules.render.MeshPool;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.rock.SolidMesher;
import Ross.Modules.scatter.ScatterModel;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.lwjgl.opengl.GL33.*;

/**
 * Every level of detail of one coral, in units of its shape. A vertex is 20 bytes: position as three floats, then a word with
 * the normal as {@code common/unpack.glsl} reads it and how open it is there in z, then one with how near a tip it is in x.
 */
record CoralRecipe(CoralKind kind) implements Recipe<ScatterModel> {

    /** To be raised whenever the same kind would give other bytes. */
    static final int VERSION = 3;

    static final int STRIDE = 20;
    static final List<MeshPool.Attribute> LAYOUT = List.of(
            new MeshPool.Attribute(0, 3, GL_FLOAT, false, 0),
            new MeshPool.Attribute(1, 4, GL_INT_2_10_10_10_REV, true, 12),
            new MeshPool.Attribute(2, 4, GL_INT_2_10_10_10_REV, true, 16));

    /** Cells of the finest level along the shape's width of 2, as far as choosing a level goes, each further one having half: the thin ones lose their branches sooner. */
    private static final double CELLS = 24, CELLS_THIN = 15, CELLS_ROCK = 44;
    /** How far out of the surface it is looked for what stands in the way of the light. */
    private static final double[] LOOKED = {.05, .12, .25, .45};

    @Override public String folder()   { return "corals"; }
    @Override public String id()       { return Integer.toString(kind.id()); }
    @Override public int    version()  { return VERSION; }
    @Override public Object settings() { return kind; }

    private static boolean thin(CoralKind kind) {
        return switch (kind.form()) {
            case STAGHORN, LETTUCE, FAN, TUBES -> true;
            default                            -> false;
        };
    }

    private int[] triangles() {
        boolean thin = thin(kind);
        return switch (kind.size()) {
            case REEF   -> new int[] {14000, 5000, 1600, 480, 140};
            case HEAD   -> new int[] {7000, 2400, 750, 220};
            case COLONY -> thin ? new int[] {4800, 2200, 900, 360} : new int[] {2600, 800, 240, 80};
            case SMALL  -> thin ? new int[] {1800, 850, 360} : new int[] {900, 300, 90};
        };
    }

    @Override
    public ScatterModel make(BooleanSupplier cancelled) {
        CoralShape shape = kind.shape();
        int resolution = kind.size() == CoralSize.REEF ? 112 : kind.size() == CoralSize.HEAD ? 88 : thin(kind) ? 104 : 72;
        RockMesh[] meshes = SolidMesher.make(shape, shape.box(), resolution, triangles(), cancelled);
        if (meshes == null) return null;

        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        float[] p = meshes[0].positions();
        for (int i = 0; i < p.length; i++) {
            min[i % 3] = Math.min(min[i % 3], p[i]);
            max[i % 3] = Math.max(max[i % 3], p[i]);
        }
        float[] centre = {(min[0] + max[0]) / 2, (min[1] + max[1]) / 2, (min[2] + max[2]) / 2};
        double furthest = 0;
        List<ScatterModel.Level> levels = new ArrayList<>();
        for (int level = 0; level < meshes.length; level++) {
            RockMesh mesh = meshes[level];
            float[] at = mesh.positions();
            for (int i = 0; i < at.length; i += 3) {
                furthest = Math.max(furthest, Math.pow(at[i] - centre[0], 2) + Math.pow(at[i + 1] - centre[1], 2) + Math.pow(at[i + 2] - centre[2], 2));
            }
            levels.add(new ScatterModel.Level(vertices(shape, mesh), indices(mesh), 2 / (kind.size().rock() ? CELLS_ROCK : thin(kind) ? CELLS_THIN : CELLS) * (1 << level)));
        }
        return new ScatterModel(levels, centre, (float) Math.sqrt(furthest), min, max);
    }

    private static ByteBuffer vertices(CoralShape shape, RockMesh mesh) {
        ByteBuffer out = buffer(mesh.vertices() * STRIDE);
        float[] p = mesh.positions(), faces = mesh.normals();
        for (int v = 0; v < mesh.vertices(); v++) {
            float x = p[3 * v], y = p[3 * v + 1], z = p[3 * v + 2];
            // that of the shape itself, but on a level so coarse that it is another surface
            double[] n = shape.normal(x, y, z, .8 * mesh.cell());
            double agree = n[0] * faces[3 * v] + n[1] * faces[3 * v + 1] + n[2] * faces[3 * v + 2];
            if (agree < .4) for (int d = 0; d < 3; d++) n[d] = faces[3 * v + d];

            double shut = 0;
            for (double far : LOOKED) {
                double py = y + n[1] * far, off = Math.min(shape.outside(x + n[0] * far, py, z + n[2] * far), py + .1);
                shut += Math.max(0, far - off) / far / LOOKED.length;
            }
            out.putFloat(x).putFloat(y).putFloat(z);
            out.putInt(octahedral(n) | signed(Math.max(0, 1 - 1.25 * shut)) << 20);
            out.putInt(signed(shape.tip(x, y, z)));
        }
        return out.flip();
    }

    private static ByteBuffer indices(RockMesh mesh) {
        ByteBuffer out = buffer(mesh.indices().length * Short.BYTES);
        for (int index : mesh.indices()) out.putShort((short) index);
        return out.flip();
    }

    private static ByteBuffer buffer(int bytes) { return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()); }

    private static int octahedral(double[] n) {
        double sum = Math.abs(n[0]) + Math.abs(n[1]) + Math.abs(n[2]), u = n[0] / sum, w = n[1] / sum;
        if (n[2] < 0) {
            double folded = (1 - Math.abs(w)) * (u < 0 ? -1 : 1);
            w = (1 - Math.abs(u)) * (w < 0 ? -1 : 1);
            u = folded;
        }
        return signed(u) | signed(w) << 10;
    }

    private static int signed(double value) { return (int) Math.round(Math.max(-1, Math.min(1, value)) * 511) & 0x3FF; }

    // ---- Kept ---------------------------------------------------------------

    @Override
    public int bytes(ScatterModel made) {
        int bytes = 10 * Float.BYTES + Integer.BYTES;
        for (ScatterModel.Level level : made.levels()) bytes += Double.BYTES + 2 * Integer.BYTES + level.vertices().remaining() + level.indices().remaining();
        return bytes;
    }

    @Override
    public void write(ScatterModel made, ByteBuffer out) {
        out.putFloat(made.radius());
        for (float[] three : List.of(made.centre(), made.min(), made.max())) for (float f : three) out.putFloat(f);
        out.putInt(made.levels().size());
        for (ScatterModel.Level level : made.levels()) {
            out.putDouble(level.cell());
            out.putInt(level.vertices().remaining()).put(level.vertices().duplicate());
            out.putInt(level.indices().remaining()).put(level.indices().duplicate());
        }
    }

    @Override
    public ScatterModel read(ByteBuffer in) {
        float   radius = in.getFloat();
        float[] centre = three(in), min = three(in), max = three(in);
        int     count  = in.getInt();
        if (count < 1) throw new IllegalStateException("A coral without levels");
        List<ScatterModel.Level> levels = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double cell = in.getDouble();
            ByteBuffer vertices = part(in), indices = part(in);
            levels.add(new ScatterModel.Level(vertices, indices, cell));
        }
        return new ScatterModel(levels, centre, radius, min, max);
    }

    private static float[] three(ByteBuffer in) { return new float[] {in.getFloat(), in.getFloat(), in.getFloat()}; }

    private static ByteBuffer part(ByteBuffer in) {
        int        bytes = in.getInt();
        ByteBuffer out   = in.slice(in.position(), bytes).order(ByteOrder.nativeOrder());
        in.position(in.position() + bytes);
        return out;
    }
}
