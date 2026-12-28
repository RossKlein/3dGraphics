package Ross.Modules.tree;

/**
 * Kinds of trees by all but their outline: bark, leaves and the tone of those, and the form of the trunk. Each {@link Habit} is always of the same kind, so that
 * a tree can be told by its outline.
 */
public enum Species {

    // leaves, bark, how large its buttresses and how deep the furrows of its trunk are, and the tone that brings the
    // average of its leaves half way to that of all: as painted, a canopy of them is a patchwork
    MAHOGANY (Spray.MAHOGANY,  Bark.STRINGY,   1,    1,   1.04, 1.01, 1.05),
    /** A smooth column on great walls. */
    KAPOK    (Spray.KAPOK,     Bark.BUTTRESS,  1.2,  .45,  .99,  .97,  .99),
    /** As if many trunks had grown together. */
    FIG      (Spray.FIG,       Bark.PATCHWORK, 1,    2.2, 1.25, 1.17, 1.16),
    /** A smooth pole that hardly widens at its foot. */
    MANGO    (Spray.MANGO,     Bark.RAINBOW,   .3,   .3,   .91, 1.19, 1.05),
    HEART    (Spray.HEART,     Bark.PEELING,   .45,  .5,   .95,  .94,  .96),
    /** Quick to fill a gap: a slender round pole with rings. */
    CECROPIA (Spray.CECROPIA,  Bark.PALM,      .22,  .1,  1.01,  .99,  .92),
    RAIN_TREE(Spray.RAIN_TREE, Bark.CEDAR,     .6,   .7,   .92,  .95,  .92),
    COCONUT  (Spray.COCONUT_FROND, Bark.PALM,  0,    0,    1,    1,    1),
    CANE     (Spray.CANE_FROND,    Bark.CANE,  0,    0,    1,    1,    1);

    /** The kind that trees of a habit are. */
    public static Species of(Habit habit) {
        return switch (habit) {
            case COLUMN, OLD_GIANT, WINDSWEPT -> MAHOGANY;
            case EMERGENT, TWIN               -> KAPOK;
            case TWISTED, ROUND, ANCIENT      -> FIG;
            case VASE, WEEPING, LEANING       -> MANGO;
            case PAGODA                       -> HEART;
            case CANDELABRA, SAPLING          -> CECROPIA;
            case UMBRELLA, PARASOL, FORKED    -> RAIN_TREE;
            case COCONUT                      -> COCONUT;
            case CANE                         -> CANE;
        };
    }

    /** Metres across a spray and a bunch on a tree, whatever its leaves: how closely they are set goes by this. */
    static final double SPRAY = Spray.MAHOGANY.metres, BUNCH = Clump.metres(Spray.MAHOGANY);

    /** By how much single trees differ in warmth and in light, as a share. */
    private static final double WARMTH = .11, LIGHT = .08;
    /** The share of trees that have just put out new leaves, and the tone of those. */
    private static final double NEW = .012;
    private static final double[] FRESH = {1.17, .99, .84};

    public final Spray spray;
    public final Bark  bark;
    final double buttress, furrows;
    private final double red, green, blue;

    Species(Spray spray, Bark bark, double buttress, double furrows, double red, double green, double blue) {
        this.spray = spray;
        this.bark  = bark;
        this.buttress = buttress;
        this.furrows  = furrows;
        this.red   = red;
        this.green = green;
        this.blue  = blue;
    }

    /**
     * What the colour of the leaves of one tree is multiplied with: red, green and blue from the lowest byte up, 255 for
     * twice. The highest byte makes it an ordinary number if it is taken for a float.
     *
     * @param tint  -1 dark and cool to 1 light and warm
     * @param one   0 to 1, another for every tree, as are {@code two} and {@code three}
     */
    public int tone(double tint, double one, double two, double three) {
        double warm = 2 * one - 1 + tint, light = 1 + LIGHT * (2 * two - 1);
        double r = red * light * (1 + WARMTH * warm), g = green * light * (1 + .3 * WARMTH * warm), b = blue * light * (1 - WARMTH * warm);
        if (three < NEW) {
            r *= FRESH[0];
            g *= FRESH[1];
            b *= FRESH[2];
        }
        return 0x3F << 24 | part(b) << 16 | part(g) << 8 | part(r);
    }

    private static int part(double times) { return (int) Math.max(0, Math.min(255, Math.round(times * 127.5))); }
}