package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockSize;

import java.util.List;

/**
 * One reason for a rock to lie somewhere, such as steep ground or the foot of a cliff. Asked about one candidate spot
 * at a time. Holds no state, because many threads use the same rule; whatever looks random comes from the spot.
 */
public interface RockRule {

    /** Adds to {@code out} what lies at the spot because of this rule: usually nothing or one rock. */
    void place(Spot spot, List<PlacedRock> out);

    /**
     * On quiet ground, with neither a steep slope nor the coast near, only this share of the spots is looked at: those
     * whose {@code random(0)} is below it. Most rules want none, which makes plains and open sea cost next to nothing.
     */
    default double quiet(RockSize size) { return 0; }
}
