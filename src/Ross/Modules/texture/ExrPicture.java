package Ross.Modules.texture;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * An OpenEXR picture, read a few rows at a time as it may be larger than the memory. Only the one kind that is needed: rows of red, green and
 * blue as half floats, in "ZIP" compression. Anything else is refused. Several threads may read at once.
 */
public final class ExrPicture implements Closeable {

    private static final int MAGIC = 20000630, VERSION = 2, ZIP = 3, HALF = 1;
    /** Rows in a part, but for the last. */
    public static final int ROWS = 16;
    /** Bytes at the beginning that have to hold its description. */
    private static final int HEADER = 1 << 16;

    private final FileChannel file;
    private final long[]      parts;
    public final int          width, height;

    public ExrPicture(Path path) throws IOException {
        file = FileChannel.open(path);
        try {
            ByteBuffer in = read(0, (int) Math.min(HEADER, file.size()));
            if (in.getInt() != MAGIC || in.getInt() != VERSION) throw new IOException("Not a plain OpenEXR picture: " + path);
            int across = 0, down = 0;
            for (String name = text(in); !name.isEmpty(); name = text(in)) {
                text(in);    // what type it is of
                int size = in.getInt(), next = in.position() + size;
                switch (name) {
                    case "compression" -> need(in.get() == ZIP, "compression");
                    case "lineOrder"   -> need(in.get() == 0, "order of rows");
                    case "channels"    -> {
                        for (String channel : new String[] {"B", "G", "R"}) {
                            need(text(in).equals(channel) && in.getInt() == HALF, "channels");
                            in.position(in.position() + 12);
                        }
                        need(in.get() == 0, "channels");
                    }
                    case "dataWindow"  -> {
                        need(in.getInt() == 0 && in.getInt() == 0, "window");
                        across = in.getInt() + 1;
                        down   = in.getInt() + 1;
                    }
                    default -> { }
                }
                in.position(next);
            }
            need(across > 0 && across <= 1 << 16 && down > 0 && down <= 1 << 16, "size");
            width  = across;
            height = down;
            parts  = new long[(height + ROWS - 1) / ROWS];
            ByteBuffer table = read(in.position(), parts.length * Long.BYTES);
            for (int i = 0; i < parts.length; i++) parts[i] = table.getLong();
        } catch (IOException | RuntimeException e) {
            file.close();
            throw e;
        }
    }

    private static void need(boolean met, String what) throws IOException {
        if (!met) throw new IOException("This kind of OpenEXR picture cannot be read: " + what);
    }

    /** Up to the next 0. */
    private static String text(ByteBuffer in) {
        StringBuilder text = new StringBuilder();
        for (byte b = in.get(); b != 0; b = in.get()) text.append((char) b);
        return text.toString();
    }

    private ByteBuffer read(long at, int bytes) throws IOException {
        ByteBuffer to = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN);
        while (to.hasRemaining()) {
            if (file.read(to, at + to.position()) < 0) throw new IOException("The picture ends too early");
        }
        return to.flip();
    }

    public int parts() { return parts.length; }

    /** The {@link #ROWS} rows of a part, from the top: red, green and blue of each pixel, as the bits of half floats. */
    public short[] part(int part) throws IOException {
        int        rows   = Math.min(ROWS, height - part * ROWS), bytes = rows * width * 3 * Short.BYTES;
        ByteBuffer head   = read(parts[part], 2 * Integer.BYTES);
        need(head.getInt() == part * ROWS, "order of parts");
        int        packed = head.getInt();
        need(packed > 0 && packed <= bytes, "length of a part");
        byte[] raw = read(parts[part] + 2 * Integer.BYTES, packed).array();
        if (packed < bytes) raw = unpacked(raw, bytes);

        short[] pixels = new short[rows * width * 3];
        for (int row = 0; row < rows; row++) {
            for (int channel = 0; channel < 3; channel++) {
                int from = (row * 3 + channel) * width * 2, to = row * width * 3 + 2 - channel;    // blue comes first
                for (int x = 0; x < width; x++, from += 2, to += 3) pixels[to] = (short) (raw[from] & 255 | raw[from + 1] << 8);
            }
        }
        return pixels;
    }

    /** Each byte is stored as its difference from the one before, and the first bytes of all numbers before the second ones. */
    private static byte[] unpacked(byte[] packed, int bytes) throws IOException {
        byte[]   mixed    = new byte[bytes], raw = new byte[bytes];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            int done = 0;
            while (done < bytes) {
                int more = inflater.inflate(mixed, done, bytes - done);
                need(more > 0, "a part is too short");
                done += more;
            }
        } catch (DataFormatException e) {
            throw new IOException("A part of the picture is damaged", e);
        } finally {
            inflater.end();
        }
        for (int i = 1; i < bytes; i++) mixed[i] = (byte) (mixed[i] + mixed[i - 1] - 128);
        int half = (bytes + 1) / 2;
        for (int i = 0; i < bytes; i++) raw[i] = mixed[(i & 1) * half + i / 2];
        return raw;
    }

    @Override public void close() throws IOException { file.close(); }
}