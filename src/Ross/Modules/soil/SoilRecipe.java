package Ross.Modules.soil;

import Ross.Modules.made.Recipe;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.made.WorkingMemory;
import Ross.Modules.texture.ColourPacker;
import Ross.Modules.texture.ColourTexture;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** The textures of a {@link Soil} as a thing that is made once and kept. It takes some seconds to make. */
public record SoilRecipe(Soil soil) implements Recipe<SoilTextures> {

    public static final int   TEXELS    = 2048;
    public static final float METRES    = 8f;
    public static final float MAX_SLOPE = 2f;

    private static final int SEED = 12;

    /** That one takes while it is painted. */
    private static final int MEGABYTES = 450;

    /** Only for how it turns a texture into bytes and back. */
    private static final TextureRecipe ONE = new TextureRecipe("sand", "", 0, "", cancelled -> null);

    /** Named after the first that there were. */
    @Override public String folder() { return "sand"; }

    @Override public String id() { return soil.name().toLowerCase(Locale.ROOT); }

    /** To be raised whenever what is painted changes. */
    @Override public int version() { return 6; }

    @Override public Object settings() { return List.of(soil, SEED, TEXELS, METRES, MAX_SLOPE, soil.mean()); }

    @Override
    public SoilTextures make(BooleanSupplier cancelled) {
        return WorkingMemory.with(MEGABYTES, () -> {
            if (cancelled.getAsBoolean()) return null;
            // twice as fine as it is kept, which smooths the edges
            Painting painting = new Painting(2 * TEXELS, METRES, SEED + soil.ordinal());
            soil.paint.accept(painting);
            if (cancelled.getAsBoolean()) return null;
            ColourTexture made = ColourPacker.pack(painting, soil.mean(), soil.relief, MAX_SLOPE, new float[3]);
            return new SoilTextures(texture(made, made.colour(), 4), texture(made, made.slope(), 2));
        });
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

    @Override
    public int bytes(SoilTextures made) {
        return ONE.bytes(made.colour()) + ONE.bytes(made.slope());
    }

    @Override
    public void write(SoilTextures made, ByteBuffer out) {
        ONE.write(made.colour(), out);
        ONE.write(made.slope(), out);
    }

    @Override
    public SoilTextures read(ByteBuffer in) {
        Texture colour = ONE.read(in);
        return new SoilTextures(colour, ONE.read(in));
    }
}