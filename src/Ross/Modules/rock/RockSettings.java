package Ross.Modules.rock;

/**
 * Everything that decides what one rock looks like. All sizes are in metres. The same settings always give the same
 * rock.
 *
 * @param shape  the big form
 * @param seed   chooses one rock of the many these settings allow; below a million, so that it stays exact in the
 *               waves of the layers
 * @param size   height of a stack or cliff, width of a boulder, outcrop or cluster
 * @param body   proportions of the big form
 * @param relief what is cut into and pushed out of it
 */
public record RockSettings(Shape shape, int seed, double size, Body body, Relief relief) {

    /** Size of a rock from which the relief of the presets is used at full strength. */
    private static final double FULL_RELIEF_SIZE = 24;
    /** How much slower than the size the relief of a smaller rock shrinks. */
    private static final double RELIEF_POWER = .7;

    public enum Shape {
        /** Rows of overlapping boulders against a sloping wall, larger and further forward at the foot. */
        STACK,
        /** One boulder. */
        BOULDER,
        /** A large boulder with smaller ones around it. */
        OUTCROP,
        /** One upright wall. */
        CLIFF,
        /** A few boulders grown together, side by side and on top of each other. */
        CLUSTER,
        /** A thin plate of bedded rock with a flat back, to lie on a mountain side. */
        PLATE
    }

    /**
     * Proportions of the big form. Each value matters only to the shapes it names.
     *
     * @param lean  cliffs: how far the top hangs over, 0 is upright
     * @param fade  width of the border over which the relief dies out, 0 for none
     * @param count stacks and clusters: number of boulders, 2 to 5 for a cluster
     * @param merge stacks and clusters: width of the soft fillet between two boulders
     * @param back  stacks only: how much further back the top is than the foot; negative overhangs
     * @param shift stacks only: how far the layers of one boulder may lie above or below those of the next
     * @param round 0 for boulders with flat faces and sharp edges, 1 for worn ones
     * @param tall  single boulders: height as a share of the width, 0 to leave it to the seed. Clusters: factor on the
     *              heights of their boulders, 0 for 1
     * @param deep  single boulders only: depth as a share of the width, 0 to leave it to the seed
     * @param faces number of flat faces of each boulder, 0 for the usual 15; 6 to 9 give broken, lopsided blocks
     */
    public record Body(double lean, double fade, int count, double merge, double back, double shift, double round,
                       double tall, double deep, int faces) { }

    /**
     * The rock noise.
     *
     * @param bulge      height of the large bulges and gullies
     * @param bulgeSize  their width
     * @param layer      how far hard layers stand out from soft ones
     * @param layerSize  average thickness of a layer
     * @param tilt       of the layers, in degrees; see {@link RockSettings#bed} for which way
     * @param block      how far single blocks stand out
     * @param blockSize  their width
     * @param crackWidth width of the cracks between blocks and layers
     * @param crackDepth their depth
     * @param grain      height of the small lumps
     * @param grainSize  their width
     * @param scale      by how much all of this has been shrunk for a small rock; 1 for none
     * @param jointed    rock that has broken along its joints rather than weathered: beds with sharp ledges, blocks with
     *                   flat faces of their own and narrow cracks, on a big form with crisp edges. The bulges and grain
     *                   stay as they are
     */
    public record Relief(double bulge, double bulgeSize, double layer, double layerSize, double tilt, double block,
                         double blockSize, double crackWidth, double crackDepth, double grain, double grainSize,
                         double scale, boolean jointed) {

        /** Every length multiplied by k. */
        Relief scaled(double k) {
            return new Relief(bulge * k, bulgeSize * k, layer * k, layerSize * k, tilt, block * k, blockSize * k,
                    crackWidth * k, crackDepth * k, grain * k, grainSize * k, scale * k, jointed);
        }
    }

    /**
     * The unit normal of the beds of a finished mesh, upward, in mesh coordinates. The beds are the planes on which
     * {@code y cos(tilt) + .8 x sin(tilt) + .6 z sin(tilt)} is constant: a positive tilt makes them fall towards +x and
     * +z. Moving the origin and growing a level leave their direction as it is. A plate's are level, its y up the face.
     */
    public float[] bed() {
        double tilt = shape == Shape.PLATE ? 0 : relief.tilt * Math.PI / 180;
        double x = .8 * StrictMath.sin(tilt), y = StrictMath.cos(tilt), z = .6 * StrictMath.sin(tilt);
        double length = Math.sqrt(x * x + y * y + z * z);
        return new float[] {(float) (x / length), (float) (y / length), (float) (z / length)};
    }

    /** Beds of hard and soft rock, split into blocks. */
    public static final RockSettings LAYERED = new RockSettings(Shape.STACK, 26710, 30,
            new Body(0, 0, 16, 1.2, 6, 0.8, 0.35, 0, 0, 0),
            new Relief(1.28, 8, 0.4, 1.04, 7, 0.56, 2.72, 0.24, 0.48, 0.064, 0.72, 1, false));

    /** Thick rounded beds, weathered until the cracks are shallow. */
    public static final RockSettings WORN = new RockSettings(Shape.STACK, 26710, 30,
            new Body(0, 0, 12, 3.4, 6, 0.8, 1, 0, 0, 0),
            new Relief(1.7, 8, 0.16, 1.9, 7, 0.1, 2.72, 0.4, 0.14, 0.03, 0.72, 1, false));

    /** Upright pillars divided by deep joints, with hardly any beds. */
    public static final RockSettings COLUMNS = new RockSettings(Shape.STACK, 26710, 30,
            new Body(0, 0, 8, 4, 7, 3, 0.55, 0, 0, 0),
            new Relief(0.4, 60, 0.1, 10, 2, 1.0, 2.7, 0.25, 0.7, 0.03, 0.9, 1, false));

    public RockSettings withShape(Shape shape) {
        return new RockSettings(shape, seed, size, body, relief);
    }

    public RockSettings withSeed(int seed) {
        return new RockSettings(shape, seed, size, body, relief);
    }

    public RockSettings withSize(double size) {
        return new RockSettings(shape, seed, size, body, relief);
    }

    public RockSettings withBody(Body body) {
        return new RockSettings(shape, seed, size, body, relief);
    }

    public RockSettings withRelief(Relief relief) {
        return new RockSettings(shape, seed, size, body, relief);
    }

    /**
     * The same style on a rock of another size. A smaller one also gets shallower and finer relief, though not by as
     * much as it shrinks, as a 2 m stone would be torn apart by the bulges of a cliff. To be applied to a preset,
     * not to what this has already returned.
     */
    public RockSettings scaledTo(double size) {
        double k = Math.min(1, StrictMath.pow(size / FULL_RELIEF_SIZE, RELIEF_POWER));
        Body b = body;
        return new RockSettings(shape, seed, size,
                new Body(b.lean, b.fade, b.count, b.merge * k, b.back, b.shift, b.round, b.tall, b.deep, b.faces),
                relief.scaled(k));
    }
}
