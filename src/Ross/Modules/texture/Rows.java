package Ross.Modules.texture;

import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** Rows of a picture that are worked out side by side, on as many of the processor's cores as are free. No row may need another one of the same turn. */
public final class Rows {

    /** Rows that one thread takes at a time, and texels a side below which splitting them up is not worth it. */
    private static final int TOGETHER = 16, SMALL = 256;

    private Rows() { }

    /** Returns when all are done. */
    public static void each(int rows, IntConsumer row) {
        if (rows < SMALL) {
            for (int y = 0; y < rows; y++) row.accept(y);
            return;
        }
        IntStream.range(0, (rows + TOGETHER - 1) / TOGETHER).parallel().forEach(k -> {
            for (int y = k * TOGETHER; y < Math.min(rows, (k + 1) * TOGETHER); y++) row.accept(y);
        });
    }
}
