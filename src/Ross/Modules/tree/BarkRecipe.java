package Ross.Modules.tree;

import Ross.Modules.made.WorkingMemory;
import Ross.Modules.texture.ColourPacker;
import Ross.Modules.texture.Painting;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** The texture of a {@link Bark} as a thing that is made once and kept. It takes some seconds of all cores to make. */
public record BarkRecipe(Bark bark) implements TreeTextureRecipe {

    public static final int   TEXELS    = 2048;
    public static final float MAX_SLOPE = 2f;

    private static final int   SEED   = 12;
    private static final float RELIEF = .8f;

    /** That one takes while it is painted. */
    private static final int MEGABYTES = 450;

    @Override public String folder() { return "bark"; }

    @Override public String id() { return bark.name().toLowerCase(Locale.ROOT); }

    /** To be raised whenever what is painted changes. */
    @Override public int version() { return 1; }

    @Override public Object settings() { return List.of(bark, SEED, TEXELS, Bark.METRES, MAX_SLOPE, RELIEF); }

    @Override
    public TreeTexture make(BooleanSupplier cancelled) {
        return WorkingMemory.with(MEGABYTES, () -> {
            if (cancelled.getAsBoolean()) return null;
            // twice as fine as it is kept, which smooths the edges
            Painting painting = new Painting(2 * TEXELS, Bark.METRES, SEED + bark.ordinal());
            bark.paint(painting);
            if (cancelled.getAsBoolean()) return null;
            return TreeTextureRecipe.of(ColourPacker.pack(painting, mean(painting), RELIEF, MAX_SLOPE, new float[3]));
        });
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
}