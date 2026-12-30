package Ross.Modules.tree;

import Ross.Modules.texture.ColourPacker;
import Ross.Modules.texture.ColourTexture;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;

/** The texture of a {@link Bark} as a thing that is made once and kept. It takes ten seconds or more to make. */
public record BarkRecipe(Bark bark) implements TreeTextureRecipe {

    public static final int   TEXELS    = 2048;
    public static final float MAX_SLOPE = 2f;

    private static final int   SEED   = 12;
    private static final float RELIEF = .8f;

    /** One being painted takes some 400 MB, so not every worker may be at it at once. */
    private static final Semaphore PAINTING = new Semaphore(2);

    @Override public String folder() { return "bark"; }

    @Override public String id() { return bark.name().toLowerCase(Locale.ROOT); }

    /** To be raised whenever what is painted changes. */
    @Override public int version() { return 1; }

    @Override public Object settings() { return List.of(bark, SEED, TEXELS, Bark.METRES, MAX_SLOPE, RELIEF); }

    @Override
    public TreeTexture make(BooleanSupplier cancelled) {
        PAINTING.acquireUninterruptibly();
        try {
            if (cancelled.getAsBoolean()) return null;
            // twice as fine as it is kept, which smooths the edges
            Painting painting = new Painting(2 * TEXELS, Bark.METRES, SEED + bark.ordinal());
            bark.paint(painting);
            if (cancelled.getAsBoolean()) return null;
            ColourTexture made = ColourPacker.pack(painting, mean(painting), RELIEF, MAX_SLOPE, new float[3]);
            return new TreeTexture(texture(made, made.colour(), 4), texture(made, made.slope(), 2));
        } finally {
            PAINTING.release();
        }
    }

    /** Its own mean colour, so that packing changes nothing about it. */
    private static int mean(Painting p) {
        double r = 0, g = 0, b = 0;
        for (int i = 0; i < p.red.length; i++) {
            r += p.red[i];
            g += p.green[i];
            b += p.blue[i];
        }
        int n = p.red.length;
        return Painting.rgb((float) (r / n), (float) (g / n), (float) (b / n));
    }

    /** With whatever channels there are in the first of four. */
    private static Texture texture(ColourTexture made, byte[][] levels, int channels) {
        ByteBuffer[] out = new ByteBuffer[levels.length];
        for (int level = 0; level < out.length; level++) {
            int count = levels[level].length / channels;
            out[level] = ByteBuffer.allocateDirect(count * 4);
            for (int i = 0; i < count; i++) {
                for (int c = 0; c < channels; c++) out[level].put(i * 4 + c, levels[level][i * channels + c]);
            }
        }
        return new Texture(made.texels(), made.metres(), made.maxSlope(), made.lowest(), made.highest(), out);
    }
}