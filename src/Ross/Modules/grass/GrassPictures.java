package Ross.Modules.grass;

/**
 * The pictures of fields of grass that lie on the ground further off, where single blades cannot be made out: which kinds
 * there are pictures of, and from where they are taken. One from straight above to a kind, and for each of three angles
 * one to each way that one may look. See {@code res/shaders/grass/cover.glsl}.
 */
public final class GrassPictures {

    /** The kinds, in the order of the pictures: all that grow on land. As many as {@code common/ground.glsl} says. */
    public static final Grass[] KINDS = {Grass.MEADOW, Grass.SHADE, Grass.TALL, Grass.COAST, Grass.DRY};

    /** Metres that a picture is wide, after which it repeats; a whole share of 4096. And its texels along each side. */
    public static final int METRES = 32, TEXELS = 512;

    /** Ways that are looked along, evenly around. */
    public static final int WAYS = 6;

    /** How steeply down is looked, in radians, besides straight. */
    public static final double[] STEEPNESS = {Math.toRadians(52), Math.toRadians(28), Math.toRadians(13)};

    /** Pictures of one kind. */
    public static final int EACH = 1 + STEEPNESS.length * WAYS;

    /**
     * How many fields before the one that is taken, along an axis, have blades that reach into the picture. Looked at from a
     * slant, a blade shows as far on as it is high by the cotangent.
     *
     * @param way how much of the way one looks goes along that axis, -1 to 1; the other way round for those behind it
     */
    public static int before(Grass kind, double steep, double way) {
        double leans = Math.max(0, way) * 1.25 * kind.high / Math.tan(steep) + 1.7 * kind.apart + 1.25 * kind.high * (kind.lean + kind.curve);
        return Math.max(1, (int) Math.ceil(leans / METRES));
    }

    static boolean of(Grass kind) {
        for (Grass one : KINDS) if (one == kind) return true;
        return false;
    }

    private GrassPictures() { }
}