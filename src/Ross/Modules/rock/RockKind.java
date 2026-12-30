package Ross.Modules.rock;

/**
 * One rock of a world's library, of which any number of copies may be placed.
 *
 * @param id       index in {@link RockCatalog#kinds}
 * @param settings what it is generated from
 */
public record RockKind(int id, RockSize size, Style style, Form form, RockSettings settings) {

    /** The unit normal of its beds in mesh coordinates, see {@link RockSettings#bed}. */
    public float[] bed() {
        return settings.bed();
    }

    /**
     * The flat face on top of it, before relief: its unit normal in mesh coordinates, then the metres it is above the
     * mesh's origin. Not for a cluster, face or plate.
     */
    public double[] top() {
        return RockShape.top(settings);
    }

    public enum Style { LAYERED, WORN, COLUMNS }

    public enum Form {
        /** About as wide as high. */
        BOULDER,
        /** Low and flat, for ledges. */
        SLAB,
        /** Upright, for ridges and corners. */
        TALL,
        /** Few flat faces and sharp edges, as if broken off. */
        BROKEN,
        /** Several boulders grown together. */
        CLUSTER,
        /** A piece of wall with a flat back. Its front is towards +z. */
        FACE,
        /**
         * A thin plate of bedded rock to be bent onto a mountain. Its mesh has x across the face, y up along it and z
         * out of it; the origin is the middle of the plate, and z = 0 is the ground.
         */
        PLATE
    }
}
