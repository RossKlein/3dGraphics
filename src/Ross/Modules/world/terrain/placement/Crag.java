package Ross.Modules.world.terrain.placement;

/**
 * The few parts of mountains whose faces crumble: rocks like those of the sea cliffs stand there, by the same rules, on
 * top of all that a mountain has anyway. Follows from the position alone, so all rules agree on where they are.
 */
final class Crag {

    /** Metres over which they come and go, and the noise from which there is one: about a fortieth of the faces then are. */
    private static final double SIZE = 170, FROM = 0.89;

    private Crag() { }

    static boolean at(Spot spot) {
        return spot.mountain > SteepRule.MOUNTAIN && Hash.noise(spot.seed, 152, spot.x, spot.z, SIZE) > FROM;
    }
}