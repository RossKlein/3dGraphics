package Ross.Modules.accent;

import Ross.Modules.tree.Bark;

/**
 * What a piece of an {@link Accent} is covered with. The ordinal of {@link Kind} reaches the shader, see
 * {@code res/shaders/accent/fragment.glsl}.
 *
 * @param bark    for {@link Kind#BARK}
 * @param picture for {@link Kind#PICTURE}
 * @param colour  {@code 0xRRGGBB}: the colour itself, but for barks and pictures what theirs is multiplied with, where
 *                {@code 0x808080} leaves it as it is and {@code 0xFFFFFF} doubles it
 * @param moss    0 to 1: how much grows on what looks up. For a picture, how withered it is
 * @param rough   0 to 1: for bark how far it is bleached to the silver grey of old dead wood, for a plain colour how speckled
 */
public record Skin(Kind kind, Bark bark, Picture picture, int colour, double moss, double rough) {

    public enum Kind {
        /** Wood, whose texture is wrapped round it. */
        BARK,
        /** Leaves with holes between them. */
        PICTURE,
        /** One colour, a little speckled: mushrooms, berries, clay, stalks. */
        PLAIN,
        /** Rings and cracks, as where a trunk was cut or has broken. */
        GRAIN,
        /** Soft and hummocky, with fine tips. */
        MOSS
    }

    private static final int AS_IT_IS = 0x808080;

    public static Skin of(Bark bark)       { return new Skin(Kind.BARK, bark, null, AS_IT_IS, 0, 0); }
    public static Skin of(Picture picture) { return new Skin(Kind.PICTURE, null, picture, AS_IT_IS, 0, 0); }
    public static Skin plain(int colour)   { return new Skin(Kind.PLAIN, null, null, colour, 0, .3); }
    public static Skin grain(int colour)   { return new Skin(Kind.GRAIN, null, null, colour, 0, 0); }
    public static Skin moss(int colour)    { return new Skin(Kind.MOSS, null, null, colour, 0, 0); }

    public Skin colour(int colour)      { return new Skin(kind, bark, picture, colour, moss, rough); }
    public Skin mossy(double moss)      { return new Skin(kind, bark, picture, colour, moss, rough); }
    public Skin withered(double share)  { return mossy(share); }
    public Skin rough(double rough)     { return new Skin(kind, bark, picture, colour, moss, rough); }
    public Skin bleached(double share)  { return rough(share); }

    /** The number of its texture among those of its sort. */
    int layer() {
        return switch (kind) {
            case BARK    -> bark.ordinal();
            case PICTURE -> Accents.layer(picture);
            default      -> 0;
        };
    }
}
