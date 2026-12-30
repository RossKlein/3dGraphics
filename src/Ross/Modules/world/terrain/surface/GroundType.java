package Ross.Modules.world.terrain.surface;

import Ross.Modules.grass.Grass;
import Ross.Modules.world.terrain.noise.Curves;
import Ross.Modules.world.terrain.region.Biome;

/**
 * The kinds of ground and everything that sets how each looks: the one place for these numbers. A terrain point stores
 * only its kind; the shader draws the rest per pixel, see {@code common/soil.glsl}. Rock is painted over it.
 *
 * <p>The ordinal is what the colour texture holds, so it reaches the GPU.
 */
public enum GroundType {
    //             colour    second    share  piece  relief  drawn as       loose
    WET_SAND    (0xE6D5A4, 0xC4AF80, 0.16f, 0.45f, 0.10f, Style.RIPPLES, true),
    SAND        (0xECD9A4, 0xD0B882, 0.20f, 0.55f, 0.18f, Style.RIPPLES, true),
    /** Shingle, whose colours here are those of arid places. A little sand is dusted over it, see {@link #SANDY}. */
    ROCKY_BEACH (0xC3B498, 0x8E7E68, 0.38f, 0.26f, 0.50f, Style.PEBBLES, true),
    COAST_GRASS (0x83AD51, 0x978150, 0.28f, 0.32f, 0.40f, Style.FLECKS,  false),
    DRY_SCRUB   (0xA2884F, 0xCBB46C, 0.40f, 0.38f, 0.35f, Style.FLECKS,  false),
    GRASSLAND   (0x72A04A, 0x836A3D, 0.28f, 0.32f, 0.40f, Style.FLECKS,  false),
    CLEARING    (0x91B658, 0x8E7946, 0.22f, 0.32f, 0.32f, Style.FLECKS,  false),
    LIGHT_CANOPY(0x42803A, 0x715C31, 0.36f, 0.45f, 0.45f, Style.FLECKS,  false),
    /** Dead leaves, and moss for the second colour, see {@link #litter}. */
    DENSE_JUNGLE(0x6A5038, 0x74762C, 0.15f, 0.36f, 0.48f, Style.FLECKS,  false),
    SWAMP_FOREST(0x4E402C, 0x686A2A, 0.24f, 0.36f, 0.32f, Style.FLECKS,  false),
    /** Moss, and yellower moss for the second colour. */
    CLOUD_FOREST(0x566F33, 0x848A3D, 0.36f, 0.32f, 0.48f, Style.FLECKS,  false),
    /** The bed of ponds. */
    MUD         (0x5B4A32, 0x46402A, 0.35f, 0.40f, 0.20f, Style.FLECKS,  false),
    /** Low coast behind the beach: the same sand, with straw lying on it, see {@link #STRAW}. Its colours are those of both together. */
    DUNES       (0xEAD7A0, 0xCEB67F, 0.20f, 0.55f, 0.18f, Style.RIPPLES, true);

    private static final GroundType[] ALL = values();

    public static GroundType at(int ordinal) { return ALL[ordinal]; }

    /** How the two colours lie. The ordinal reaches the shader. */
    public enum Style { FLECKS, RIPPLES, PEBBLES }

    /** The colours of shingle in humid places. */
    public static final int SHINGLE_DAMP = 0xA39B8D, SHINGLE_DAMP_SECOND = 0x706A62;
    /** How much of the colour of sand is dusted over shingle, 0 to 1, on average: a little more here and none there. */
    public static final float SANDY = 0.06f;
    /** The climate's dampness up to which shingle has its dry colours, and from which those of humid places. */
    public static final float DRY_UP_TO = 0.35f, DAMP_FROM = 0.6f;

    /** How thick straw lies on dunes, 0 to 1. The shader has its colour. */
    public static final float STRAW = 0.18f;

    /** The two colours of what has withered where little grows, see {@link LushLayer}, and how lush it is where nothing has. */
    public static final int   WITHERED = 0xB4A860, WITHERED_SECOND = 0xA38E55;
    public static final float GREEN_FROM = .75f;

    /** As 0xRRGGBB. */
    public final int colour, second;
    /** Share of the ground that takes the second colour. */
    public final float share;
    /** Metres across of the flecks or pebbles, or from one ripple to the next. */
    public final float size;
    /** Slope of the small unevenness, which only the light shows. */
    public final float relief;
    public final Style style;
    /** Loose sand or shingle, against which rock ends in a hard line. */
    public final boolean loose;

    GroundType(int colour, int second, float share, float size, float relief, Style style, boolean loose) {
        this.colour      = colour;
        this.second      = second;
        this.share       = share;
        this.size        = size;
        this.relief      = relief;
        this.style       = style;
        this.loose       = loose;
    }

    // ---- Under water --------------------------------------------------------

    /**
     * What a stream lays bare of a kind of ground: silt of two colours, in patches, with stones and dead leaves on it.
     *
     * @param stones share of it that has stones, whose colours are those of shingle
     * @param litter share of it that has leaves
     */
    public record Bed(int colour, int second, double stones, double litter) { }

    /** Null for what is the same under water. */
    public Bed bed() {
        return switch (this) {
            case WET_SAND, ROCKY_BEACH, MUD -> null;
            case SAND, DUNES  -> new Bed(0xCDB27C, 0xAE9362, .22, 0);
            case COAST_GRASS  -> new Bed(0xB49C69, 0x8C7850, .34, .02);
            case DRY_SCRUB    -> new Bed(0xAA8B5A, 0x7F6743, .60, .03);
            case GRASSLAND    -> new Bed(0x8F784F, 0x67553A, .48, .03);
            case CLEARING     -> new Bed(0x957D53, 0x6C593C, .48, .05);
            case LIGHT_CANOPY -> new Bed(0x7F6846, 0x584731, .42, .14);
            case DENSE_JUNGLE -> new Bed(0x6B5338, 0x463624, .36, .24);
            case SWAMP_FOREST -> new Bed(0x56492F, 0x393122, .08, .22);
            case CLOUD_FOREST -> new Bed(0x6B6655, 0x474636, .62, .10);
        };
    }

    // ---- Dead leaves --------------------------------------------------------

    /**
     * A floor of dead leaves, whose colour is the first of the ground, with moss of the second.
     *
     * @param canopy the colour of the forest, which the ground takes where it is too far off for trees to be drawn
     * @param rotted share of it on which the leaves have all but become earth
     */
    public record Litter(int canopy, double rotted) { }

    /** Null for ground that is drawn as flecks of its two colours. */
    public Litter litter() {
        return switch (this) {
            case DENSE_JUNGLE -> new Litter(0x2F4D2C, .28);
            case SWAMP_FOREST -> new Litter(0x51562B, .70);
            default           -> null;
        };
    }

    /**
     * Its colour from high up, as {@code 0xRRGGBB}: of closed forests that of the crowns in the sun and the gaps between them taken together, to
     * go with real trees beside it. Lighter than {@link Litter#canopy}, which goes with trees that are seen from their side.
     */
    public int fromAbove(double damp, double lush) {
        return switch (this) {
            case DENSE_JUNGLE -> 0x50672A;
            case SWAMP_FOREST -> 0x4F602C;
            default           -> mean(damp, lush);
        };
    }

    // ---- Mist ---------------------------------------------------------------

    /** How thick mist lies on it, 0 to 1. How thick 1 is the shader says, see {@code mist/lay.glsl}. */
    public float misty() {
        return switch (this) {
            case SWAMP_FOREST -> 1f;
            case CLOUD_FOREST -> .95f;
            case MUD          -> .85f;
            case DENSE_JUNGLE -> .75f;
            case LIGHT_CANOPY -> .5f;
            case CLEARING     -> .3f;
            case GRASSLAND    -> .12f;
            default           -> 0f;
        };
    }

    // ---- Leaves overhead ----------------------------------------------------

    /** How closed the leaves are over it, 0 to 1, which makes the light under them green, see {@code common/surroundings.glsl}. */
    public float leafy() {
        return switch (this) {
            case DENSE_JUNGLE, SWAMP_FOREST -> 1f;
            case CLOUD_FOREST               -> .85f;
            case LIGHT_CANOPY               -> .65f;
            case CLEARING                   -> .1f;
            default                         -> 0f;
        };
    }

    // ---- What grows on it ---------------------------------------------------

    /** How far it takes the colours of what has withered where least grows, 0 to 1. */
    public float withers() {
        return switch (this) {
            case COAST_GRASS, GRASSLAND, CLEARING -> .85f;
            case LIGHT_CANOPY                     -> .35f;
            default                               -> 0f;
        };
    }

    /** How dense a grass grows on this ground, times its own density; 0 for not at all. Reeds only do so at still water. */
    public float grows(Grass kind) {
        return switch (kind) {
            case MEADOW -> switch (this) {
                case GRASSLAND, CLEARING -> 1f;
                case COAST_GRASS         -> .85f;
                default                  -> 0f;
            };
            // in stands here and there
            case TALL -> switch (this) {
                case GRASSLAND -> 1f;
                case CLEARING  -> .5f;
                default        -> 0f;
            };
            case COAST -> switch (this) {
                case DUNES       -> 1f;
                case COAST_GRASS -> .25f;
                default          -> 0f;
            };
            case DRY   -> this == DRY_SCRUB ? 1f : 0f;
            case SHADE -> switch (this) {
                case LIGHT_CANOPY -> 1f;
                case SWAMP_FOREST -> .6f;
                case CLOUD_FOREST -> .7f;
                case DENSE_JUNGLE -> .12f;
                default           -> 0f;
            };
            case REEDS -> switch (this) {
                case MUD, SWAMP_FOREST, GRASSLAND, CLEARING, LIGHT_CANOPY, COAST_GRASS -> 1f;
                case DRY_SCRUB, DENSE_JUNGLE, CLOUD_FOREST                             -> .6f;
                default                                                                -> 0f;
            };
        };
    }

    /** The kinds of ground that a grass grows on: a bit for each, by its ordinal. */
    public static int where(Grass kind) {
        int found = 0;
        for (GroundType type : ALL) if (type.grows(kind) > 0) found |= 1 << type.ordinal();
        return found;
    }

    /** The colour of the whole from too far off to tell its pieces apart, as 0xRRGGBB. */
    public int mean(double damp, double lush) {
        int mean = mix(colour, second, share);
        if (withers() > 0) return mix(mean, mix(WITHERED, WITHERED_SECOND, share), withers() * (1 - Curves.smoothstep(0, GREEN_FROM, lush)));
        if (this != ROCKY_BEACH) return mean;
        int stones = mix(mean, mix(SHINGLE_DAMP, SHINGLE_DAMP_SECOND, share), Curves.smoothstep(DRY_UP_TO, DAMP_FROM, damp));
        return mix(stones, mix(SAND.colour, SAND.second, SAND.share), SANDY);
    }

    private static int mix(int from, int to, double t) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 0xFF, b = to >> shift & 0xFF;
            out |= (int) Math.round(a + (b - a) * t) << shift;
        }
        return out;
    }

    static GroundType of(Biome biome) {
        return switch (biome) {
            case WATER         -> WET_SAND;
            case SAND          -> SAND;
            case ROCKY_BEACH   -> ROCKY_BEACH;
            case COAST_GRASS   -> COAST_GRASS;
            case DRY_SCRUB     -> DRY_SCRUB;
            case GRASSLAND     -> GRASSLAND;
            case CLEARING      -> CLEARING;
            case LIGHT_CANOPY  -> LIGHT_CANOPY;
            case DENSE_JUNGLE  -> DENSE_JUNGLE;
            case SWAMP_FOREST  -> SWAMP_FOREST;
            case CLOUD_FOREST  -> CLOUD_FOREST;
        };
    }
}
