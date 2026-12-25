package Ross.Modules.made;

import Ross.Modules.profile.Profiler;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.zip.CRC32;

/**
 * What has been made for one world, on disk, so that it is made only on the first visit: {@code <folder>/<id>.bin}, one
 * file to a thing so that each is loaded by itself. All of it may be deleted at any time. Safe from any thread, and a
 * file that another run of the program is writing is never seen half done.
 *
 * <p>A file is a header and a body. The header is a magic number, the recipe's version, a hash of its settings and the
 * CRC-32 of the body; the body is the recipe's. A file that does not match in every respect counts as not there: the
 * thing is then made again and the file replaced.
 */
public final class MadeStore {

    private static final int MAGIC        = 0x4544414D;     // "MADE"
    private static final int HEADER_BYTES = 4 + 4 + 8 + 4;

    /** Files younger than this are left alone, asked for or not: another run of the program may be at work. */
    private static final Duration LEFT_OVER = Duration.ofDays(1);

    private static final AtomicBoolean COMPLAINED = new AtomicBoolean();

    private final Path      made;
    private final Set<Path> asked = ConcurrentHashMap.newKeySet();

    /** @param made the directory that holds the folders of the recipes; created when first written to */
    public MadeStore(Path made) {
        this.made = made;
    }

    /** The store of the world kept under {@code name} in {@code worlds/}, under the working directory. */
    public static MadeStore of(String name) {
        return new MadeStore(Path.of("worlds", name, "made"));
    }

    /** The directory of the world that this is the store of. */
    public Path world() {
        return made.toAbsolutePath().getParent();
    }

    public Path path(Recipe<?> recipe) {
        return made.resolve(recipe.folder()).resolve(recipe.id() + ".bin");
    }

    /**
     * The thing as it was kept, or else made and kept. On a worker.
     *
     * @return null if cancelled
     */
    public <T> T get(Recipe<T> recipe, BooleanSupplier cancelled) {
        T kept;
        try (Profiler.Scope s = Profiler.scope("read from disk")) {
            kept = read(recipe);
        }
        if (kept != null) return kept;

        T fresh;
        try (Profiler.Scope s = Profiler.scope("make")) {
            fresh = recipe.make(cancelled);
        }
        if (fresh != null && !cancelled.getAsBoolean()) {
            try (Profiler.Scope s = Profiler.scope("write to disk")) {
                write(recipe, fresh);
            }
        }
        return fresh;
    }

    // ---- Reading ----------------------------------------------------------

    /** The thing as it was written, or null if there is no sound file of it. */
    public <T> T read(Recipe<T> recipe) {
        Path path = path(recipe);
        asked.add(path);
        try {
            if (!Files.isRegularFile(path)) return null;
            ByteBuffer in = load(path, recipe.mostBytes());
            if (in == null || in.getInt() != MAGIC || in.getInt() != recipe.version()
                    || in.getLong() != hash(recipe)) return null;
            if (in.getInt() != checksum(in.duplicate())) return null;

            ByteBuffer body = in.slice().order(ByteOrder.LITTLE_ENDIAN);
            T kept = recipe.read(body);
            return body.hasRemaining() ? null : kept;
        } catch (IOException | RuntimeException e) {
            // A damaged or unreadable file is no worse than none.
            return null;
        }
    }

    /** The whole file in a direct buffer, so that what goes on to the GPU is not copied again. */
    private static ByteBuffer load(Path path, long most) throws IOException {
        try (FileChannel file = FileChannel.open(path)) {
            long size = file.size();
            if (size < HEADER_BYTES || size > most) return null;
            ByteBuffer all = ByteBuffer.allocateDirect((int) size).order(ByteOrder.LITTLE_ENDIAN);
            while (all.hasRemaining()) {
                if (file.read(all) < 0) throw new EOFException(path + " became shorter while it was read");
            }
            return all.flip();
        }
    }

    // ---- Writing ----------------------------------------------------------

    /** Keeps the thing for another time. Failing to is reported once and otherwise ignored. */
    public <T> void write(Recipe<T> recipe, T thing) {
        Path path = path(recipe);
        asked.add(path);
        Path part = null;
        try {
            int size = HEADER_BYTES + recipe.bytes(thing);
            if (size > recipe.mostBytes()) throw new IOException("larger than its recipe allows: " + size + " bytes");
            ByteBuffer out = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
            out.putInt(MAGIC).putInt(recipe.version()).putLong(hash(recipe)).putInt(0);
            recipe.write(thing, out);
            if (out.hasRemaining()) throw new IOException("its recipe wrote fewer bytes than it said");
            out.putInt(HEADER_BYTES - Integer.BYTES, checksum(out.flip().position(HEADER_BYTES)));

            Files.createDirectories(path.getParent());
            // Its own name for every writer, then moved into place in one step.
            part = Files.createTempFile(path.getParent(), recipe.id() + ".", ".tmp");
            try (FileChannel file = FileChannel.open(part, StandardOpenOption.WRITE)) {
                out.position(0);
                while (out.hasRemaining()) file.write(out);
            }
            Files.move(part, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            if (COMPLAINED.compareAndSet(false, true)) {
                System.err.println("[Made] cannot keep things in " + made + ": " + e);
            }
            try {
                if (part != null) Files.deleteIfExists(part);
            } catch (IOException ignored) {
                // Nothing to be done, and nothing reads it.
            }
        }
    }

    // ---- Clearing out -----------------------------------------------------

    /**
     * Deletes what nobody has asked this store for, such as what an older version of the game made: files of its own
     * kinds, more than a day old, in the folders that have been asked for. So only once everything that the world keeps
     * has been asked for.
     */
    public void deleteLeftOvers() {
        FileTime before = FileTime.from(Instant.now().minus(LEFT_OVER));
        for (Path folder : asked.stream().map(Path::getParent).distinct().toList()) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.{bin,tmp}")) {
                for (Path file : files) {
                    if (!asked.contains(file) && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                            && Files.getLastModifiedTime(file).compareTo(before) < 0) {
                        Files.delete(file);
                    }
                }
            } catch (IOException | RuntimeException e) {
                // They only take up room, and the next visit tries again.
            }
        }
    }

    // ---- What tells files apart -------------------------------------------

    private static int checksum(ByteBuffer body) {
        CRC32 crc = new CRC32();
        crc.update(body);
        return (int) crc.getValue();
    }

    /** FNV-1a of the settings as they spell themselves out. */
    private static long hash(Recipe<?> recipe) {
        long hash = 0xCBF29CE484222325L;
        for (byte b : recipe.settings().toString().getBytes(StandardCharsets.UTF_8)) {
            hash = (hash ^ b & 0xFF) * 0x100000001B3L;
        }
        return hash;
    }
}
