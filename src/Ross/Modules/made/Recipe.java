package Ross.Modules.made;

import java.nio.ByteBuffer;
import java.util.function.BooleanSupplier;

/**
 * Something that is made from settings, the same bytes every time, and that a {@link MadeStore} can therefore keep: how
 * it is told apart, how it is made and how it is turned into bytes and back.
 */
public interface Recipe<T> {

    /** A plain name, shared by everything of one sort: where in the store it is kept. */
    String folder();

    /** A plain name that no other recipe of the folder has. */
    String id();

    /** To be raised whenever the same settings would give other bytes. The settings are told apart without it. */
    int version();

    /**
     * Everything it is made from. Its {@code toString} is what is compared, so it has to spell out the values alike in
     * every run, as records, enums and lists of them do; a lambda does not.
     */
    Object settings();

    /** A file larger than this cannot be one of these, and is not read. */
    default long mostBytes() {
        return 1 << 26;
    }

    /** On a worker. Null if cancelled. */
    T make(BooleanSupplier cancelled);

    /** The number of bytes that {@link #write} puts. */
    int bytes(T made);

    /** Puts what was made, leaving its own buffers as they were. */
    void write(T made, ByteBuffer out);

    /**
     * What {@link #write} put, all of it. The buffer is direct and little-endian and nobody else's, so what is read may
     * keep slices of it rather than copies. Anything wrong may simply be thrown.
     */
    T read(ByteBuffer in);
}
