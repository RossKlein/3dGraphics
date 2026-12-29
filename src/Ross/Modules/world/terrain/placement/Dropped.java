package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * How far the undersides of a rock are let down, which closes the gaps between it and those below: in patches of the sea
 * cliffs, so that some of a cliff is calm and the rest stays broken, and all over a {@link Crag} and over sheer and stepped cliffs. The rock vertex shader does it. Tops and fronts stay
 * where they are, and so does the outline of the cliff against the sky.
 */
final class Dropped {

    /** Metres over which the patches come and go, and the noise from which there is one and from which it is complete. */
    private static final double PATCH = 85, FROM = 0.48, FULL = 0.58;
    /** The most metres, for a huge and for a large rock. */
    private static final double HUGE = 6, LARGE = 3;
    /** By how much further those of a crag are. */
    private static final double CRAG = 1.8;
    /** How much of a coastal cliff the ground must be, and the degrees of slope from which it is a face. */
    private static final double COASTAL = 0.2, GENTLE = 34, FACE = 44;

    private Dropped() { }

    /** @param spot where the rock was laid */
    static double metres(PlacedRock rock, Spot spot) {
        RockSize size = rock.kind().size();
        double most = size == RockSize.HUGE ? HUGE : size == RockSize.LARGE ? LARGE : 0;
        if (most == 0 || rock.kind().form() == RockKind.Form.PLATE) return 0;
        // whole, or it would be too crumbly beside the broad faces of a mountain
        if (Crag.at(spot)) return most * CRAG;
        if (spot.coastCliff <= COASTAL || spot.mountain > SteepRule.MOUNTAIN) return 0;
        // a sheer wall is whole from end to end, and so are the faces of its steps
        if (Math.max(spot.sheer, spot.stepped) > Formation.OF_ITS_OWN) return most * CRAG * smoothstep(GENTLE, FACE, spot.slope);
        return most * smoothstep(GENTLE, FACE, spot.slope)
                * smoothstep(FROM, FULL, Hash.noise(spot.seed, 151, spot.x, spot.z, PATCH));
    }
}