package Ross.Modules.space;

import Ross.Modules.texture.ExrPicture;
import Ross.Modules.texture.LightBlocks;

import org.lwjgl.BufferUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The picture of the whole sky, in a file that goes to the graphics card as it is: {@link LightBlocks} of the picture and of ever smaller copies of
 * it, each from the top. It is too large for git, so {@code Ross.Instance.FetchStars} makes it, and the game does without if it is not there.
 */
public final class StarMap {

    /** In the working directory, like worlds/. */
    public static final Path FILE = Path.of("fetched", "stars.bin");

    private static final int MAGIC = 0x53544152, VERSION = 1, HEADER = 16;
    /** Height of the smallest copy: a screen never shows as much of the sky as would need less. */
    private static final int SMALLEST = 32;
    /** Pixels from the top to the bottom of the picture that is drawn up to which the copy of half the size is as fine as can be seen. */
    private static final int HALF_WILL_DO = 1440;
    /** Rows that go to the graphics card at once at most, so that no frame waits long for them. */
    private static final int ROWS = 128;

    /**
     * Some rows of the picture or of one of its copies.
     *
     * @param level 0 for the picture, 1 for the copy of half its size and so on
     * @param top   the first row, and {@code height} how many there are
     * @param at    where they are in the file
     */
    public record Strip(int level, int top, int width, int height, long at) {
        public int bytes() { return width / 4 * (height / 4) * LightBlocks.BYTES; }
    }

    public final int width, height;

    private StarMap(int width, int height) {
        this.width  = width;
        this.height = height;
    }

    /** Null if there is none, or not a whole one that this version of the program can read. */
    public static StarMap open() {
        if (!Files.exists(FILE)) return null;
        try (FileChannel file = FileChannel.open(FILE)) {
            ByteBuffer head = read(file, 0, ByteBuffer.allocate(HEADER));
            if (head.getInt() != MAGIC || head.getInt() != VERSION) return null;
            StarMap map = new StarMap(head.getInt(), head.getInt());
            return file.size() == map.bytes() ? map : null;
        } catch (IOException e) {
            System.err.println("[Stars] Could not read " + FILE + ": " + e);
            return null;
        }
    }

    public int levels() { return Integer.numberOfTrailingZeros(height / SMALLEST) + 1; }

    /** Where a level begins in the file. */
    private long begins(int level) {
        long at = HEADER;
        for (int i = 0; i < level; i++) at += (long) (width >> i) * (height >> i);    // one byte for each pixel
        return at;
    }

    private long bytes() { return begins(levels()); }

    /** The finest level that is worth loading. The first takes three quarters of all the memory. */
    public static int finest(int pictureHeight) { return pictureHeight > HALF_WILL_DO ? 0 : 1; }

    /** All of it from a level on, the smallest first. */
    public List<Strip> strips(int finest) {
        List<Strip> strips = new ArrayList<>();
        for (int level = levels() - 1; level >= finest; level--) {
            int across = width >> level, down = height >> level;
            for (int top = 0; top < down; top += ROWS) strips.add(new Strip(level, top, across, Math.min(ROWS, down - top), begins(level) + (long) top * across));
        }
        return strips;
    }

    /** The blocks of a strip, for the graphics card. From any thread. */
    public static ByteBuffer read(Strip strip) {
        try (FileChannel file = FileChannel.open(FILE)) {
            return read(file, strip.at, BufferUtils.createByteBuffer(strip.bytes()));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + FILE, e);
        }
    }

    private static ByteBuffer read(FileChannel file, long at, ByteBuffer to) throws IOException {
        while (to.hasRemaining()) {
            if (file.read(to, at + to.position()) < 0) throw new IOException("The file ends too early");
        }
        return to.flip();
    }

    // ---- Making it ---------------------------------------------------------

    /** Makes the file out of a picture of the sky. Takes all processors. */
    public static void make(Path picture) throws IOException {
        Path part = FILE.resolveSibling(FILE.getFileName() + ".part");
        Files.createDirectories(FILE.toAbsolutePath().getParent());
        try (ExrPicture from = new ExrPicture(picture);
             FileChannel to  = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            if (from.width != 2 * from.height || Integer.bitCount(from.height) != 1 || from.height < ROWS) {
                throw new IOException("A picture of the sky has to be twice as wide as it is high, and that a power of 2");
            }
            StarMap map = new StarMap(from.width, from.height);
            write(to, 0, ByteBuffer.allocate(HEADER).putInt(MAGIC).putInt(VERSION).putInt(map.width).putInt(map.height).flip());

            // The picture itself does not fit into the memory of every computer, but its copies do.
            short[] half = new short[map.width / 2 * (map.height / 2) * 3];
            IntStream.range(0, from.parts()).parallel().forEach(i -> {
                try {
                    short[] rows = from.part(i);
                    int     top  = i * ExrPicture.ROWS;
                    write(to, map.begins(0) + (long) top * map.width, blocks(rows, map.width, 0, ExrPicture.ROWS));
                    shrink(rows, map.width, 0, ExrPicture.ROWS, half, top / 2);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            short[] pixels = half;
            for (int level = 1; level < map.levels(); level++) {
                int     across = map.width >> level, down = map.height >> level, number = level;
                short[] now    = pixels, next = new short[across / 2 * (down / 2) * 3];
                IntStream.range(0, down / 16).parallel().forEach(i -> {
                    try {
                        write(to, map.begins(number) + (long) i * 16 * across, blocks(now, across, i * 16, 16));
                        shrink(now, across, i * 16, 16, next, i * 8);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                pixels = next;
            }
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        Files.move(part, FILE, StandardCopyOption.REPLACE_EXISTING);
    }

    private static ByteBuffer blocks(short[] pixels, int width, int top, int rows) {
        ByteBuffer blocks = ByteBuffer.allocate(width * rows).order(ByteOrder.LITTLE_ENDIAN);
        for (int y = top; y < top + rows; y += 4) {
            for (int x = 0; x < width; x += 4) LightBlocks.write(pixels, width, x, y, blocks);
        }
        return blocks.flip();
    }

    /** Has each pixel of {@code to} be the mean of four, as light, from its row {@code at} on. */
    private static void shrink(short[] from, int width, int top, int rows, short[] to, int at) {
        for (int y = 0; y < rows / 2; y++) {
            for (int x = 0; x < width / 2; x++) {
                for (int c = 0; c < 3; c++) {
                    int   one = ((top + 2 * y) * width + 2 * x) * 3 + c, below = one + width * 3;
                    float sum = light(from[one]) + light(from[one + 3]) + light(from[below]) + light(from[below + 3]);
                    to[((at + y) * (width / 2) + x) * 3 + c] = bits(sum / 4);
                }
            }
        }
    }

    /** What the bits of a half float stand for, and 0 for all below that and for what is not a number. */
    static float light(short bits) {
        if (bits <= 0 || bits >= 0x7C00) return 0;
        int power = bits >> 10, rest = bits & 1023;
        return power == 0 ? rest * 0x1p-24f : Float.intBitsToFloat(power + 112 << 23 | rest << 13);
    }

    /** The bits of the half float that is nearest. */
    static short bits(float light) {
        if (light >= 65504) return 0x7BFF;
        if (light < 0x1p-14f) return (short) Math.round(light / 0x1p-24f);
        return (short) ((Float.floatToIntBits(light) + 0x1000 >> 13) - (112 << 10));
    }

    private static void write(FileChannel file, long at, ByteBuffer from) throws IOException {
        while (from.hasRemaining()) at += file.write(from, at);
    }
}