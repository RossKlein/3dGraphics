package Ross.Instance.features.rocks;

import Ross.Modules.rock.RockKind;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;

/**
 * The packed rocks of one world on disk, so that they are made only on the first visit. One file to a rock, so that
 * each is loaded by itself. Safe from any thread as long as no two work on the same rock, and a file that another run
 * of the program is writing is never seen half done.
 *
 * <p>A file is a header and a body. The header is a magic number, {@link #VERSION}, a hash of the rock's settings and
 * the CRC-32 of the body; the body is the sphere round the rock, then for each level its cell and its two buffers, each
 * after its length. A file that does not match in every respect counts as not there: the rock is then made again and
 * the file replaced.
 */
final class RockFile {

    /**
     * To be raised whenever the same settings would give other bytes: when the making of rocks or their packing
     * changes. The settings themselves are told apart without it.
     */
    static final int VERSION = 4;

    private static final int MAGIC        = 0x524F434B;     // "ROCK"
    private static final int HEADER_BYTES = 4 + 4 + 8 + 4;

    /** Far beyond any rock, so that a file that cannot be one is not read into memory. */
    private static final long MOST_BYTES = 1 << 26;

    private static final AtomicBoolean COMPLAINED = new AtomicBoolean();

    private final Path folder;

    RockFile(Path folder) {
        this.folder = folder;
    }

    /** Where the rocks of the world of {@code seed} are kept, under the working directory. */
    static RockFile of(long seed) {
        return new RockFile(Path.of("worlds", Long.toHexString(seed), "rocks"));
    }

    Path path(RockKind kind) {
        return folder.resolve(kind.id() + ".bin");
    }

    // ---- Reading ----------------------------------------------------------

    /** The rock as it was written, or null if there is no sound file of it. */
    RockRenderer.Rock read(RockKind kind) {
        try {
            Path path = path(kind);
            if (!Files.isRegularFile(path) || Files.size(path) > MOST_BYTES) return null;
            ByteBuffer in = ByteBuffer.wrap(Files.readAllBytes(path)).order(ByteOrder.LITTLE_ENDIAN);
            if (in.getInt() != MAGIC || in.getInt() != VERSION || in.getLong() != hash(kind)) return null;
            if (in.getInt() != checksum(in.slice())) return null;

            float   radius = in.getFloat();
            float[] centre = { in.getFloat(), in.getFloat(), in.getFloat() };
            int     count  = in.getInt();
            List<RockRenderer.Rock.Level> levels = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                double     cell     = in.getDouble();
                ByteBuffer vertices = buffer(in);
                ByteBuffer indices  = buffer(in);
                levels.add(new RockRenderer.Rock.Level(vertices, indices, cell));
            }
            return levels.isEmpty() || in.hasRemaining() ? null : new RockRenderer.Rock(levels, centre, radius);
        } catch (IOException | RuntimeException e) {
            // A damaged or unreadable file is no worse than none.
            return null;
        }
    }

    /** The next length and that many bytes, as the direct buffer that uploading takes. */
    private static ByteBuffer buffer(ByteBuffer in) {
        int bytes = in.getInt();
        ByteBuffer out = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        out.put(0, in, in.position(), bytes);
        in.position(in.position() + bytes);
        return out;
    }

    // ---- Writing ----------------------------------------------------------

    /** Keeps the rock for another time. Failing to is reported once and otherwise ignored. */
    void write(RockKind kind, RockRenderer.Rock rock) {
        int size = HEADER_BYTES + 4 * Float.BYTES + Integer.BYTES;
        for (RockRenderer.Rock.Level level : rock.levels()) {
            size += Double.BYTES + 2 * Integer.BYTES + level.vertices().remaining() + level.indices().remaining();
        }
        ByteBuffer out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(MAGIC).putInt(VERSION).putLong(hash(kind)).putInt(0);
        out.putFloat(rock.radius());
        for (float c : rock.centre()) out.putFloat(c);
        out.putInt(rock.levels().size());
        for (RockRenderer.Rock.Level level : rock.levels()) {
            out.putDouble(level.cell());
            // Duplicates, so that the rock is still there to be uploaded.
            out.putInt(level.vertices().remaining()).put(level.vertices().duplicate());
            out.putInt(level.indices().remaining()).put(level.indices().duplicate());
        }
        out.putInt(HEADER_BYTES - Integer.BYTES, checksum(out.flip().position(HEADER_BYTES).slice()));

        Path path = path(kind);
        Path part = null;
        try {
            Files.createDirectories(folder);
            // Its own name for every writer, then moved into place in one step.
            part = Files.createTempFile(folder, kind.id() + ".", ".tmp");
            Files.write(part, out.array());
            Files.move(part, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            if (COMPLAINED.compareAndSet(false, true)) {
                System.err.println("[Rocks] cannot keep rocks in " + folder + ": " + e);
            }
            try {
                if (part != null) Files.deleteIfExists(part);
            } catch (IOException ignored) {
                // Nothing to be done, and nothing reads it.
            }
        }
    }

    // ---- What tells files apart -------------------------------------------

    private static int checksum(ByteBuffer body) {
        CRC32 crc = new CRC32();
        crc.update(body);
        return (int) crc.getValue();
    }

    /** FNV-1a of everything the rock is made from: records and enums spell out their values alike in every run. */
    private static long hash(RockKind kind) {
        long hash = 0xCBF29CE484222325L;
        for (byte b : kind.toString().getBytes(StandardCharsets.UTF_8)) hash = (hash ^ b & 0xFF) * 0x100000001B3L;
        return hash;
    }
}
