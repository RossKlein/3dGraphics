package Ross.Modules.rock;

/**
 * One rock of a world's library, of which any number of copies may be placed.
 *
 * @param id       index in {@link RockCatalog#kinds}
 * @param settings what it is generated from
 */
public record RockKind(int id, RockSize size, Style style, Form form, RockSettings settings) {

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
        FACE
    }
}
