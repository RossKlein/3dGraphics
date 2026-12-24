package Ross.Instance.features.rocks;

import Ross.Modules.made.Recipe;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockLibrary;
import Ross.Modules.rock.RockMesh;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Every level of detail of one rock, packed. Its bytes are the sphere and the box round the rock, then for each level
 * its cell and its two buffers, each after its length.
 */
record RockRecipe(RockKind kind) implements Recipe<RockRenderer.Rock> {

    /**
     * To be raised whenever the same settings would give other bytes: when the making of rocks or their packing
     * changes. The settings themselves are told apart without it.
     */
    static final int VERSION = 4;

    @Override public String folder()   { return "rocks"; }
    @Override public String id()       { return Integer.toString(kind.id()); }
    @Override public int    version()  { return VERSION; }
    @Override public Object settings() { return kind; }

    @Override
    public RockRenderer.Rock make(BooleanSupplier cancelled) {
        RockMesh[] meshes = RockLibrary.make(kind, cancelled);
        return meshes == null ? null : RockRenderer.Rock.of(meshes);
    }

    @Override
    public int bytes(RockRenderer.Rock rock) {
        int bytes = 10 * Float.BYTES + Integer.BYTES;
        for (RockRenderer.Rock.Level level : rock.levels()) {
            bytes += Double.BYTES + 2 * Integer.BYTES + level.vertices().remaining() + level.indices().remaining();
        }
        return bytes;
    }

    @Override
    public void write(RockRenderer.Rock rock, ByteBuffer out) {
        out.putFloat(rock.radius());
        for (float c : rock.centre()) out.putFloat(c);
        for (float c : rock.min()) out.putFloat(c);
        for (float c : rock.max()) out.putFloat(c);
        out.putInt(rock.levels().size());
        for (RockRenderer.Rock.Level level : rock.levels()) {
            out.putDouble(level.cell());
            // Duplicates, so that the rock is still there to be uploaded.
            out.putInt(level.vertices().remaining()).put(level.vertices().duplicate());
            out.putInt(level.indices().remaining()).put(level.indices().duplicate());
        }
    }

    @Override
    public RockRenderer.Rock read(ByteBuffer in) {
        float   radius = in.getFloat();
        float[] centre = triple(in), min = triple(in), max = triple(in);
        int     count  = in.getInt();
        List<RockRenderer.Rock.Level> levels = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double     cell     = in.getDouble();
            ByteBuffer vertices = buffer(in);
            ByteBuffer indices  = buffer(in);
            levels.add(new RockRenderer.Rock.Level(vertices, indices, cell));
        }
        if (levels.isEmpty()) throw new IllegalStateException("A rock without levels");
        return new RockRenderer.Rock(levels, centre, radius, min, max);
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
