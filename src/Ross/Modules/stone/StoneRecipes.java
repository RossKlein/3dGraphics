package Ross.Modules.stone;

import java.util.List;

/** Every kind of stone there is, in the order of their numbers in the gallery. */
public final class StoneRecipes {

    private StoneRecipes() { }

    public static final List<StoneRecipe> ALL = List.of(
            SandstoneRecipes.LAMINAE, SandstoneRecipes.FLAGSTONE, SandstoneRecipes.WARPED,
            SandstoneRecipes.CROSS, SandstoneRecipes.SPALLED,
            LimestoneRecipes.CHALK, LimestoneRecipes.GULLIED, LimestoneRecipes.FLAKED,
            LimestoneRecipes.PITTED, LimestoneRecipes.RAINWORN,
            MassiveRecipes.LUMPY, MassiveRecipes.CRAG, MassiveRecipes.FAULTED,
            MassiveRecipes.CRAZED, MassiveRecipes.CONCHOID,
            SlateRecipes.BLUE, SlateRecipes.RIVEN, SlateRecipes.PHYLLITE,
            OtherRecipes.BASALT, OtherRecipes.GRANITE);
}
