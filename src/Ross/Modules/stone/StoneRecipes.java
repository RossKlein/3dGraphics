package Ross.Modules.stone;

import java.util.List;

/** Every kind of stone there is, in the order they stand in the gallery: the tries at one stone beside each other. */
public final class StoneRecipes {

    private StoneRecipes() { }

    public static final List<StoneRecipe> ALL = List.of(
            SandstoneRecipes.LAMINAE, SandstoneRecipes.FLAGSTONE, SandstoneRecipes.WARPED,
            SandstoneRecipes.CROSS, SandstoneRecipes.SPALLED, SandstoneRecipes.STREAKED,
            LimestoneRecipes.CHALK, LimestoneRecipes.GULLIED, LimestoneRecipes.FLAKED,
            LimestoneRecipes.PITTED, LimestoneRecipes.RAINWORN,
            MassiveRecipes.CRAG,
            MassiveRecipes.JOINTED, MassiveRecipes.STACKED, MassiveRecipes.SLABBED, MassiveRecipes.CRAZED,
            MassiveRecipes.FLINT_BOLD, MassiveRecipes.FLINT_QUIET,
            SlateRecipes.BLUE, SlateRecipes.PHYLLITE,
            OtherRecipes.GRANITE);
}
