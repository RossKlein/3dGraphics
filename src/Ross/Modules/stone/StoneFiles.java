package Ross.Modules.stone;

import Ross.Modules.made.TextureRecipe;

import java.util.List;
import java.util.Locale;

/** The textures of stones as things that are made once and kept. */
public final class StoneFiles {

    /** Another seed gives other pieces of the same stones. */
    private static final int SEED = 12;

    private StoneFiles() { }

    /** @param part not {@code ACROSS} for a stone that has none */
    public static TextureRecipe texture(StoneRecipe recipe, StoneRecipe.Part part) {
        // Named by their values: the recipe itself holds functions, which spell out differently in every run.
        return new TextureRecipe("stone", recipe.number() + "-" + part.name().toLowerCase(Locale.ROOT),
                StoneMaker.VERSION, List.of(recipe.name(), part, SEED, StoneMaker.TEXELS),
                // a worker cannot be stopped within one texture, which is a few seconds
                cancelled -> cancelled.getAsBoolean() ? null
                        : StoneMaker.make(recipe, part, SEED, StoneMaker.TEXELS));
    }
}
