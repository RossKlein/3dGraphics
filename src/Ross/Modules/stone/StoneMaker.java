package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Texture;
import Ross.Modules.texture.TexturePacker;

/** Runs a recipe and packs what it made. */
public final class StoneMaker {

    public static final int TEXELS = 1024;

    /**
     * To be raised whenever any recipe, or what they are built on, would give other bytes: textures that are kept on
     * disk are told apart only by this, the stone's name, part, seed and size.
     */
    public static final int VERSION = 1;

    private StoneMaker() { }

    /**
     * The same recipe, part and seed give the same bytes.
     *
     * @param part   for a stone without a face across its beds, {@code ACROSS} is its {@code DETAIL}
     * @param texels across, a power of two
     */
    public static Texture make(StoneRecipe recipe, StoneRecipe.Part part, int seed, int texels) {
        if (part == StoneRecipe.Part.ACROSS && recipe.across() == null) part = StoneRecipe.Part.DETAIL;
        boolean large = part == StoneRecipe.Part.LARGE;
        Canvas canvas = new Canvas(texels, large ? StoneRecipe.LARGE_METRES : StoneRecipe.DETAIL_METRES,
                Noise.hash(seed, recipe.name().hashCode(), part.ordinal()));
        StoneRecipe.Surface surface = switch (part) {
            case DETAIL -> recipe.detail();
            case ACROSS -> recipe.across();
            case LARGE  -> recipe.large();
        };
        surface.make(canvas);
        return TexturePacker.slopesAndTone(canvas, large ? StoneRecipe.LARGE_SLOPE : StoneRecipe.DETAIL_SLOPE);
    }
}
