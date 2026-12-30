package Ross.Modules.made;

import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Function;
import java.util.function.BooleanSupplier;

/**
 * A recipe for any {@link Texture}, with however many bytes to a texel.
 *
 * @param maker makes it from the settings; null if cancelled
 */
public record TextureRecipe(String folder, String id, int version, Object settings,
                            Function<BooleanSupplier, Texture> maker) implements Recipe<Texture> {

    private static final int HEADER_BYTES = 2 * Integer.BYTES + 4 * Float.BYTES;

    @Override
    public Texture make(BooleanSupplier cancelled) {
        return maker.apply(cancelled);
    }

    @Override
    public int bytes(Texture made) {
        int bytes = HEADER_BYTES;
        for (ByteBuffer level : made.levels()) bytes += Integer.BYTES + level.remaining();
        return bytes;
    }

    @Override
    public void write(Texture made, ByteBuffer out) {
        out.putInt(made.texels()).putFloat(made.metres()).putFloat(made.maxSlope())
                .putFloat(made.lowest()).putFloat(made.highest()).putInt(made.levels().length);
        // Duplicates, so that the texture is still there to be uploaded.
        for (ByteBuffer level : made.levels()) out.putInt(level.remaining()).put(level.duplicate());
    }

    @Override
    public Texture read(ByteBuffer in) {
        int   texels = in.getInt();
        float metres = in.getFloat(), maxSlope = in.getFloat(), lowest = in.getFloat(), highest = in.getFloat();
        ByteBuffer[] levels = new ByteBuffer[in.getInt()];
        for (int i = 0; i < levels.length; i++) {
            int bytes = in.getInt();
            levels[i] = in.slice(in.position(), bytes).order(ByteOrder.nativeOrder());
            in.position(in.position() + bytes);
        }
        return new Texture(texels, metres, maxSlope, lowest, highest, levels);
    }
}
