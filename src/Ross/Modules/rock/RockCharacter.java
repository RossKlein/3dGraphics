package Ross.Modules.rock;

import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.stone.WorldStones;

import java.util.List;
import java.util.SplittableRandom;

/**
 * What the rock of one world is like, so that worlds differ in more than where things are. Drawn from the seed, within
 * ranges that look right.
 *
 * @param lead the style most of its cliffs have
 * @param dry    the colours of stone in arid places, a pale grey
 * @param damp   those in humid places, a slate
 * @param stones what its surface is like from close by, by slot of {@link WorldStones}
 */
public record RockCharacter(RockKind.Style lead, Stone dry, Stone damp, List<StoneRecipe> stones) {

    /** One kind of stone: the colours of its hard and its soft layers, 0xRRGGBB. */
    public record Stone(int light, int dark) { }

    /**
     * The kinds to draw from. All are grey: brown stone looks like bare earth next to grass and sand. The two of a
     * world are far enough apart to be told apart, and none is so dark that its shaded side turns black.
     */
    private static final Stone[] DRY = {
            new Stone(0xC4C6C3, 0x868A8B),   // grey limestone
            new Stone(0xD6D7D2, 0x969A9B),   // pale chalk
            new Stone(0xCCCDC8, 0x8B8E8E),   // weathered limestone
            new Stone(0xC7CBCD, 0x868C8F)};  // silver grey
    private static final Stone[] DAMP = {
            new Stone(0x87909C, 0x545D68),   // blue slate
            new Stone(0x80858C, 0x565A63),   // dark slate
            new Stone(0x808892, 0x515964),   // slate
            new Stone(0x84908A, 0x546059)};  // green slate

    /** How far one world's stone may be from its kind: in lightness, and in each channel on its own. */
    private static final double LIGHTNESS = .04, HUE = .025;

    static RockCharacter of(long seed) {
        SplittableRandom random = new SplittableRandom(seed * 0x5DEECE66DL + 11);
        // mostly thin sharp beds, as slate has; the weathered style makes the softest cliffs, so few worlds are led by it
        int draw = random.nextInt(20);
        RockKind.Style lead = draw < 15 ? RockKind.Style.LAYERED
                : draw < 18 ? RockKind.Style.COLUMNS : RockKind.Style.WORN;
        return new RockCharacter(lead, drawn(DRY, random), drawn(DAMP, random), WorldStones.of(seed));
    }

    /** One of the kinds, a little lighter or darker and off in hue: the same for both colours, so it stays one stone. */
    private static Stone drawn(Stone[] kinds, SplittableRandom random) {
        Stone stone = kinds[random.nextInt(kinds.length)];
        double light = 1 + LIGHTNESS * (random.nextDouble() * 2 - 1);
        double[] shift = new double[3];
        for (int i = 0; i < 3; i++) shift[i] = light * (1 + HUE * (random.nextDouble() * 2 - 1));
        return new Stone(shifted(stone.light(), shift), shifted(stone.dark(), shift));
    }

    /** Red, green and blue of a colour, each multiplied by its own factor. */
    private static int shifted(int colour, double[] factor) {
        int out = 0;
        for (int i = 0; i < 3; i++) {
            int channel = colour >> (16 - i * 8) & 0xFF;
            out = out << 8 | (int) Math.min(255, Math.round(channel * factor[i]));
        }
        return out;
    }
}
