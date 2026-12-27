package Ross.Modules.grass;

import Ross.Modules.world.terrain.surface.GroundType;

import java.util.ArrayList;
import java.util.List;

/**
 * What the grass gallery shows: a bed of every kind on its own ground, before each some clumps by themselves, and behind
 * them a wide meadow with stands of tall grass, to see from afar.
 */
public final class GrassGallery {

    /** How a bed is grown over. The ordinal reaches the shaders, see {@code res/shaders/grass/gallery.glsl}. */
    public enum Shape {
        /** All over. */
        WHOLE,
        /** Thinning out towards its front, where it turns to sand. */
        SHORE,
        /** Round a pool in its middle. */
        POOL,
        /** Here and there. */
        STANDS,
        /** All over, with only spots of sun, as under trees. */
        SHADED,
        /** One row, apart from each other. */
        SINGLE
    }

    /**
     * A rectangle of the ground, metres.
     *
     * @param kind   null if no grass grows there
     * @param ground null if it is the ground around that shows
     * @param wet    -1 for ground that is as dry as it gets, to 1 for sodden, 0 for its usual look
     */
    public record Bed(Grass kind, GroundType ground, Shape shape, float minX, float minZ, float maxX, float maxZ, double wet) {
        Bed(Grass kind, GroundType ground, Shape shape, float minX, float minZ, float maxX, float maxZ) {
            this(kind, ground, shape, minX, minZ, maxX, maxZ, 0);
        }

        /** Metres between clumps. */
        public double apart() { return shape == Shape.SINGLE ? SINGLES : kind == null ? 1 : kind.apart; }
    }

    private static final float  WIDE = 15, DEEP = 26, STEP = 19, FRONT = -5;
    private static final double SINGLES = 3;
    /** The meadow behind, and how far off it begins. */
    private static final float  FIELD = 120, FIELD_FROM = -48, FIELD_TO = -260;

    public static final List<Bed> BEDS = beds();

    private static List<Bed> beds() {
        List<Bed> out = new ArrayList<>();
        for (Grass kind : Grass.values()) {
            GroundType ground = switch (kind) {
                case MEADOW, TALL -> GroundType.GRASSLAND;
                case COAST        -> GroundType.DUNES;
                case DRY          -> GroundType.DRY_SCRUB;
                case REEDS        -> GroundType.SWAMP_FOREST;
                case SHADE        -> GroundType.LIGHT_CANOPY;
            };
            Shape shape = switch (kind) {
                case COAST -> Shape.SHORE;
                case REEDS -> Shape.POOL;
                case SHADE -> Shape.SHADED;
                default    -> Shape.WHOLE;
            };
            float x = middle(kind);
            out.add(new Bed(kind, ground, shape, x - WIDE / 2, FRONT - DEEP, x + WIDE / 2, FRONT));
        }
        out.add(new Bed(Grass.MEADOW, GroundType.GRASSLAND, Shape.WHOLE, -FIELD, FIELD_TO, FIELD, FIELD_FROM));
        // no ground of their own, as they stand on what is there
        out.add(new Bed(Grass.TALL, null, Shape.STANDS, -FIELD, FIELD_TO, FIELD, FIELD_FROM));
        for (Grass kind : Grass.values()) {
            // four on a lattice of three metres
            float x = (float) (Math.round((middle(kind) - 2 * SINGLES) / SINGLES) * SINGLES);
            out.add(new Bed(kind, null, Shape.SINGLE, x, 0, x + 12, 3));
        }
        return List.copyOf(out);
    }

    /** Metres from the middle of the row to that of a kind's bed. */
    private static float middle(Grass kind) { return (kind.ordinal() - (Grass.values().length - 1) / 2f) * STEP; }

    /** What grows where the camera is, or nearest to it. */
    public static String nearest(double x, double z) {
        if (z < (FRONT - DEEP + FIELD_FROM) / 2) return "Meadow with tall grass";
        Grass best = Grass.MEADOW;
        for (Grass kind : Grass.values()) if (Math.abs(middle(kind) - x) < Math.abs(middle(best) - x)) best = kind;
        return best.title;
    }

    private GrassGallery() { }
}