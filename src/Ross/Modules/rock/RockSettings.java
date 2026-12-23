package Ross.Modules.rock;

/**
 * Everything that decides what one rock looks like. All sizes are in metres. The same settings always give the same
 * rock.
 *
 * @param shape      the big form
 * @param seed       chooses one rock of the many these settings allow; below a million, so that it stays exact in the
 *                   waves of the layers
 * @param size       height of a stack or cliff, width of a boulder or outcrop
 * @param lean       cliffs only: how far the top hangs over, 0 is upright
 * @param fade       width of the border over which the relief dies out, 0 for none
 * @param count      stacks only: number of boulders
 * @param merge      stacks only: width of the soft fillet between two boulders
 * @param back       stacks only: how much further back the top is than the foot; negative overhangs
 * @param shift      stacks only: how far the layers of one boulder may lie above or below those of the next
 * @param bulge      height of the large bulges and gullies
 * @param bulgeSize  their width
 * @param layer      how far hard layers stand out from soft ones
 * @param layerSize  average thickness of a layer
 * @param tilt       of the layers, in degrees
 * @param block      how far single blocks stand out
 * @param blockSize  their width
 * @param crackWidth width of the cracks between blocks and layers
 * @param crackDepth their depth
 * @param grain      height of the small lumps
 * @param grainSize  their width
 * @param round      0 for boulders with flat faces and sharp edges, 1 for worn ones
 */
public record RockSettings(
        Shape  shape,
        int    seed,
        double size,
        double lean,
        double fade,
        int    count,
        double merge,
        double back,
        double shift,
        double bulge,
        double bulgeSize,
        double layer,
        double layerSize,
        double tilt,
        double block,
        double blockSize,
        double crackWidth,
        double crackDepth,
        double grain,
        double grainSize,
        double round) {

    public enum Shape {
        /** Rows of overlapping boulders against a sloping wall, larger and further forward at the foot. */
        STACK,
        /** One boulder. */
        BOULDER,
        /** A large boulder with smaller ones around it. */
        OUTCROP,
        /** One upright wall. */
        CLIFF
    }

    /** Beds of hard and soft rock, split into blocks. */
    public static final RockSettings LAYERED = new RockSettings(Shape.STACK, 26710, 30, 0, 0, 16, 1.2, 6, 0.8,
            1.28, 8, 0.4, 1.04, 7, 0.56, 2.72, 0.24, 0.48, 0.064, 0.72, 0.35);

    /** Thick rounded beds, weathered until the cracks are shallow. */
    public static final RockSettings WORN = new RockSettings(Shape.STACK, 26710, 30, 0, 0, 12, 3.4, 6, 0.8,
            1.7, 8, 0.16, 1.9, 7, 0.1, 2.72, 0.4, 0.14, 0.03, 0.72, 1);

    /** Upright pillars divided by deep joints, with hardly any beds. */
    public static final RockSettings COLUMNS = new RockSettings(Shape.STACK, 26710, 30, 0, 0, 8, 4, 7, 3,
            0.4, 60, 0.1, 10, 2, 1.0, 2.7, 0.25, 0.7, 0.03, 0.9, 0.55);

    public RockSettings withShape(Shape shape) {
        return new RockSettings(shape, seed, size, lean, fade, count, merge, back, shift, bulge, bulgeSize, layer,
                layerSize, tilt, block, blockSize, crackWidth, crackDepth, grain, grainSize, round);
    }

    public RockSettings withSeed(int seed) {
        return new RockSettings(shape, seed, size, lean, fade, count, merge, back, shift, bulge, bulgeSize, layer,
                layerSize, tilt, block, blockSize, crackWidth, crackDepth, grain, grainSize, round);
    }

    public RockSettings withSize(double size) {
        return new RockSettings(shape, seed, size, lean, fade, count, merge, back, shift, bulge, bulgeSize, layer,
                layerSize, tilt, block, blockSize, crackWidth, crackDepth, grain, grainSize, round);
    }
}
