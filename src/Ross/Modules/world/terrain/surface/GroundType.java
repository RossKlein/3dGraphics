package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Curves;
import Ross.Modules.world.terrain.region.Biome;

/**
 * The kinds of ground and everything that sets how each looks: the one place for these numbers. A terrain point stores
 * only its kind; the shader draws the rest per pixel, see {@code common/soil.glsl}. Rock is painted over it.
 *
 * <p>The ordinal is what the colour texture holds, so it reaches the GPU.
 */
public enum GroundType {
    //             colour    second    share  piece  relief  drawn as     tuft: height, density, clumping  loose
    WET_SAND    (0xE6D5A4, 0xC4AF80, 0.16f, 0.45f, 0.10f, Style.RIPPLES, 0f,    0f,    0f,   true),
    SAND        (0xECD9A4, 0xD0B882, 0.20f, 0.55f, 0.18f, Style.RIPPLES, 0f,    0f,    0f,   true),
    /** Stronger than it looks in the game: the water over it takes out most of the red. */
    CORAL       (0xF08460, 0xCC5C7C, 0.35f, 0.80f, 0.45f, Style.PEBBLES, 0f,    0f,    0f,   false),
    /** Shingle, whose colours here are those of arid places. */
    ROCKY_BEACH (0xB0AFA7, 0x8C8B83, 0.40f, 0.18f, 0.50f, Style.PEBBLES, 0f,    0f,    0f,   true),
    COAST_GRASS (0x83AD51, 0x978150, 0.28f, 0.32f, 0.40f, Style.FLECKS,  0.35f, 0.60f, 0.5f, false),
    DRY_SCRUB   (0xA2884F, 0xCBB46C, 0.40f, 0.38f, 0.35f, Style.FLECKS,  0.40f, 0.40f, 0.8f, false),
    GRASSLAND   (0x72A04A, 0x836A3D, 0.28f, 0.32f, 0.40f, Style.FLECKS,  0.50f, 0.90f, 0.3f, false),
    CLEARING    (0x91B658, 0x8E7946, 0.22f, 0.32f, 0.32f, Style.FLECKS,  0.30f, 1.00f, 0.2f, false),
    LIGHT_CANOPY(0x42803A, 0x715C31, 0.36f, 0.45f, 0.45f, Style.FLECKS,  0.45f, 0.25f, 0.9f, false),
    DENSE_JUNGLE(0x1D5931, 0x4A3A24, 0.40f, 0.36f, 0.48f, Style.FLECKS,  0.50f, 0.08f, 1.0f, false),
    SWAMP_FOREST(0x505C29, 0x52492F, 0.32f, 0.36f, 0.32f, Style.FLECKS,  0.55f, 0.30f, 0.9f, false),
    CLOUD_FOREST(0x35654F, 0x598645, 0.34f, 0.32f, 0.48f, Style.FLECKS,  0.25f, 0.40f, 0.8f, false);

    /** How the two colours lie. The ordinal reaches the shader. */
    public enum Style { FLECKS, RIPPLES, PEBBLES }

    /** The colours of shingle in humid places, where its stone is slate. */
    public static final int SHINGLE_DAMP = 0x8A8F94, SHINGLE_DAMP_SECOND = 0x6A7078;
    /** The climate's dampness up to which stone is the dry kind, and from which it is slate; as in rock.glsl. */
    public static final float DRY_UP_TO = 0.35f, DAMP_FROM = 0.6f;

    /** As 0xRRGGBB. */
    public final int colour, second;
    /** Share of the ground that takes the second colour. */
    public final float share;
    /** Metres across of the flecks or pebbles, or from one ripple to the next. */
    public final float size;
    /** Slope of the small unevenness, which only the light shows. */
    public final float relief;
    public final Style style;
    /** For the grass that will stand on it: metres high, the share of clumps that grow, how much they gather. */
    public final float tuftHeight, tuftDensity, tuftClump;
    /** Loose sand or shingle, against which rock ends in a hard line. */
    public final boolean loose;

    GroundType(int colour, int second, float share, float size, float relief, Style style,
               float tuftHeight, float tuftDensity, float tuftClump, boolean loose) {
        this.colour      = colour;
        this.second      = second;
        this.share       = share;
        this.size        = size;
        this.relief      = relief;
        this.style       = style;
        this.tuftHeight  = tuftHeight;
        this.tuftDensity = tuftDensity;
        this.tuftClump   = tuftClump;
        this.loose       = loose;
    }

    /** The colour of the whole from too far off to tell its pieces apart, as 0xRRGGBB. */
    int mean(double damp) {
        int mean = mix(colour, second, share);
        if (this != ROCKY_BEACH) return mean;
        return mix(mean, mix(SHINGLE_DAMP, SHINGLE_DAMP_SECOND, share),
                   Curves.smoothstep(DRY_UP_TO, DAMP_FROM, damp));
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
