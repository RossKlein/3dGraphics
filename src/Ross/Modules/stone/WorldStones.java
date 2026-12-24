package Ross.Modules.stone;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The few stones that one world is made of, drawn from its seed: those of one kind of place are alike, so worlds differ
 * and each looks of a piece. A stone is known by its slot in the list, which is what the ground and the rocks store.
 */
public final class WorldStones {

    /** The first of the two of dry mountains, and of dry sea cliffs. */
    public static final int MOUNTAIN = 0, COAST = 2;
    /** The one of dry hills, of humid mountains and of any other humid place. */
    public static final int HILL = 4, DAMP_MOUNTAIN = 5, DAMP = 6;

    public static final int COUNT = 7;

    /** Large and blocky. */
    private static final List<StoneRecipe> MOUNTAINS = List.of(MassiveRecipes.CRAG, MassiveRecipes.JOINTED,
            MassiveRecipes.STACKED, MassiveRecipes.SLABBED, MassiveRecipes.CRAZED, OtherRecipes.GRANITE);
    /** Layered, or worn by water. */
    private static final List<StoneRecipe> COASTS = List.of(SandstoneRecipes.LAMINAE, SandstoneRecipes.FLAGSTONE,
            SandstoneRecipes.WARPED, SandstoneRecipes.CROSS, LimestoneRecipes.CHALK, LimestoneRecipes.GULLIED,
            LimestoneRecipes.PITTED, LimestoneRecipes.RAINWORN);
    private static final List<StoneRecipe> HILLS = List.of(SandstoneRecipes.SPALLED, LimestoneRecipes.FLAKED,
            MassiveRecipes.FLINT_BOLD, MassiveRecipes.FLINT_QUIET);

    private WorldStones() { }

    /** The stones of a world, by slot. */
    public static List<StoneRecipe> of(long seed) {
        SplittableRandom random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L + 29);
        List<StoneRecipe> stones = new ArrayList<>(COUNT);
        two(MOUNTAINS, random, stones);
        two(COASTS, random, stones);
        stones.add(HILLS.get(random.nextInt(HILLS.size())));
        stones.add(SlateRecipes.BLUE);
        stones.add(SlateRecipes.PHYLLITE);
        return List.copyOf(stones);
    }

    private static void two(List<StoneRecipe> from, SplittableRandom random, List<StoneRecipe> into) {
        int first = random.nextInt(from.size());
        into.add(from.get(first));
        into.add(from.get((first + 1 + random.nextInt(from.size() - 1)) % from.size()));
    }
}
