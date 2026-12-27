package Ross.Modules.stone;

import Ross.Modules.texture.Canvas;

/**
 * One kind of stone. It is seen as two textures laid on each other: a fine one for the grain of the surface, even all
 * over so that its repeats are not noticed, and a large one for the breaks and beds.
 *
 * @param number   that it is known by, a letter after it for another try at the same; it stays when others go
 * @param name     short, shown in the gallery
 * @param fractal  whether true fractal noise is what it is built on
 * @param colour   what it is coloured as
 * @param directed whether it has a way up, so that its textures may not be turned on a rock
 * @param detail   the fine face, as seen on the beds
 * @param across   the fine face that cuts the beds, or null where stone looks the same both ways
 * @param large    the breaks and beds, without any grain
 */
public record StoneRecipe(String number, String name, boolean fractal, Colour colour, boolean directed,
                          Surface detail, Surface across, Surface large) {

    /** Metres that the fine textures cover and that the large one does; neither a whole number of the other. */
    public static final float DETAIL_METRES = 2.0f, LARGE_METRES = 15.3f;

    /** The steepest slope that the textures hold. */
    public static final float DETAIL_SLOPE = 3f, LARGE_SLOPE = 2.5f;

    /** Both are sandstones, see {@code common/sandstone.glsl}: one with ochre beds and rust streaks, one all but white. */
    public enum Colour { WHITE, RED }

    /** The textures of one stone. */
    public enum Part { DETAIL, ACROSS, LARGE }

    /** Works the height and tone of one face into an empty canvas. */
    @FunctionalInterface
    public interface Surface {
        void make(Canvas canvas);
    }
}
