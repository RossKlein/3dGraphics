package Ross.Modules.stone;

import java.util.List;
import java.util.SplittableRandom;

/**
 * The few stones that one world is made of, drawn from its seed: those of one kind of place are alike, so worlds differ
 * and each looks of a piece. Every kind of place has a red one and a white one, which take turns over the land. A stone
 * is known by its slot in the list, which is what the ground and the rocks store.
 */
public final class WorldStones {

    /** The first of the two of each kind of place: mountains, sea cliffs, and what is left where it is dry and humid. */
    public static final int MOUNTAIN = 0, COAST = 2, HILL = 4, DAMP = 6;
    /** To be added to those. */
    public static final int RED = 0, WHITE = 1;

    public static final int COUNT = 8;

    /** Large and blocky. The red one is the same in every world. */
    private static final List<StoneRecipe> RED_MOUNTAINS = List.of(SandstoneRecipes.STREAKED);
    private static final List<StoneRecipe> WHITE_MOUNTAINS = List.of(MassiveRecipes.CRAG, MassiveRecipes.JOINTED,
            MassiveRecipes.CRAZED, OtherRecipes.GRANITE);
    /** Layered, or worn by water. */
    private static final List<StoneRecipe> RED_COASTS = List.of(SandstoneRecipes.LAMINAE, SandstoneRecipes.WARPED,
            LimestoneRecipes.GULLIED, LimestoneRecipes.RAINWORN);
    private static final List<StoneRecipe> WHITE_COASTS = List.of(SandstoneRecipes.FLAGSTONE, SandstoneRecipes.CROSS,
            LimestoneRecipes.CHALK, LimestoneRecipes.PITTED);
    private static final List<StoneRecipe> RED_HILLS = List.of(SandstoneRecipes.SPALLED, MassiveRecipes.FLINT_BOLD);
    private static final List<StoneRecipe> WHITE_HILLS = List.of(LimestoneRecipes.FLAKED, MassiveRecipes.FLINT_QUIET);
    private static final List<StoneRecipe> RED_DAMP = List.of(SlateRecipes.PHYLLITE, MassiveRecipes.STACKED,
            MassiveRecipes.SLABBED);
    private static final List<StoneRecipe> WHITE_DAMP = List.of(SlateRecipes.BLUE);

    private WorldStones() { }

    /** The stones of a world, by slot. */
    public static List<StoneRecipe> of(long seed) {
        SplittableRandom random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L + 29);
        return List.of(one(RED_MOUNTAINS, random), one(WHITE_MOUNTAINS, random),
                       one(RED_COASTS, random),    one(WHITE_COASTS, random),
                       one(RED_HILLS, random),     one(WHITE_HILLS, random),
                       one(RED_DAMP, random),      one(WHITE_DAMP, random));
    }

    private static StoneRecipe one(List<StoneRecipe> from, SplittableRandom random) {
        return from.get(random.nextInt(from.size()));
    }
}