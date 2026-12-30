package Ross.Instance.features.rocks;

import Ross.Modules.made.Recipe;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockLibrary;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.scatter.ScatterModel;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Every level of detail of one rock, packed. Its bytes are the sphere and the box round the rock, then for each level
 * its cell and its two buffers, each after its length.
 */
record RockRecipe(RockKind kind) implements Recipe<ScatterModel> {

    /**
     * To be raised whenever the same settings would give other bytes: when the making of rocks or their packing
     * changes. The settings themselves are told apart without it.
     */
    static final int VERSION = 5;

    @Override public String folder()   { return "rocks"; }
    @Override public String id()       { return Integer.toString(kind.id()); }
    @Override public int    version()  { return VERSION; }
    @Override public Object settings() { return kind; }

    @Override
    public ScatterModel make(BooleanSupplier cancelled) {
        RockMesh[] meshes = RockLibrary.make(kind, cancelled);
        return meshes == null ? null : pack(meshes);
    }

    /** @param meshes the levels, finest first */
    private static ScatterModel pack(RockMesh[] meshes) {
        float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        for (RockMesh mesh : meshes) widen(min, max, mesh.positions());
        float[] centre = { (min[0] + max[0]) / 2, (min[1] + max[1]) / 2, (min[2] + max[2]) / 2 };

        double furthest = 0;
        List<ScatterModel.Level> levels = new ArrayList<>(meshes.length);
        for (RockMesh mesh : meshes) {
            float[] p = mesh.positions();
            for (int i = 0; i < p.length; i += 3) {
                double x = p[i] - centre[0], y = p[i + 1] - centre[1], z = p[i + 2] - centre[2];
                furthest = Math.max(furthest, x * x + y * y + z * z);
            }
            levels.add(new ScatterModel.Level(RockVertices.vertices(mesh), RockVertices.indices(mesh), mesh.cell()));
        }
        // The finest alone, which the others stay close to.
        float[] low  = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        widen(low, high, meshes[0].positions());
        return new ScatterModel(levels, centre, (float) Math.sqrt(furthest), low, high);
    }

    private static void widen(float[] min, float[] max, float[] positions) {
        for (int i = 0; i < positions.length; i++) {
            min[i % 3] = Math.min(min[i % 3], positions[i]);
            max[i % 3] = Math.max(max[i % 3], positions[i]);
        }
    }

    @Override
    public int bytes(ScatterModel rock) {
        int bytes = 10 * Float.BYTES + Integer.BYTES;
        for (ScatterModel.Level level : rock.levels()) {
            bytes += Double.BYTES + 2 * Integer.BYTES + level.vertices().remaining() + level.indices().remaining();
        }
        return bytes;
    }

    @Override
    public void write(ScatterModel rock, ByteBuffer out) {
        out.putFloat(rock.radius());
        for (float c : rock.centre()) out.putFloat(c);
        for (float c : rock.min()) out.putFloat(c);
        for (float c : rock.max()) out.putFloat(c);
        out.putInt(rock.levels().size());
        for (ScatterModel.Level level : rock.levels()) {
            out.putDouble(level.cell());
            // Duplicates, so that the rock is still there to be uploaded.
            out.putInt(level.vertices().remaining()).put(level.vertices().duplicate());
            out.putInt(level.indices().remaining()).put(level.indices().duplicate());
        }
    }

    @Override
    public ScatterModel read(ByteBuffer in) {
        float   radius = in.getFloat();
        float[] centre = triple(in), min = triple(in), max = triple(in);
        int     count  = in.getInt();
        List<ScatterModel.Level> levels = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double     cell     = in.getDouble();
            ByteBuffer vertices = buffer(in);
            ByteBuffer indices  = buffer(in);
            levels.add(new ScatterModel.Level(vertices, indices, cell));
        }
        if (levels.isEmpty()) throw new IllegalStateException("A rock without levels");
        return new ScatterModel(levels, centre, radius, min, max);
    }

    private static float[] triple(ByteBuffer in) {
        return new float[] { in.getFloat(), in.getFloat(), in.getFloat() };
    }

    /** The next length and that many bytes, as the buffer that uploading takes. */
    private static ByteBuffer buffer(ByteBuffer in) {
        int        bytes = in.getInt();
        ByteBuffer out   = in.slice(in.position(), bytes).order(ByteOrder.nativeOrder());
        in.position(in.position() + bytes);
        return out;
    }
}
