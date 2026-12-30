package Ross.Modules.rock;

import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.stone.WorldStones;

import java.util.List;
import java.util.SplittableRandom;

/**
 * What the rock of one world is like, so that worlds differ in more than where things are. Drawn from the seed, within
 * ranges that look right.
 *
 * @param lead   the style most of its cliffs have
 * @param stones what its surface is like from close by, by slot of {@link WorldStones}
 */
public record RockCharacter(RockKind.Style lead, List<StoneRecipe> stones) {

    static RockCharacter of(long seed) {
        SplittableRandom random = new SplittableRandom(seed * 0x5DEECE66DL + 11);
        // mostly thin sharp beds; the weathered style makes the softest cliffs, so few worlds are led by it
        int draw = random.nextInt(20);
        RockKind.Style lead = draw < 15 ? RockKind.Style.LAYERED
                : draw < 18 ? RockKind.Style.COLUMNS : RockKind.Style.WORN;
        return new RockCharacter(lead, WorldStones.of(seed));
    }
}