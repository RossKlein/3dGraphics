package Ross.Modules.world.terrain.tile;

/**
 * Which tile. Points of level L lie at multiples of {@code 1 << L} metres ("steps"); a tile is a square of
 * {@link #SAMPLES} of them a side.
 */
public record TileKey(int level, int x, int z) {

    public static final int SAMPLES = 64;

    /** The tile holding a point given in steps of its level. */
    public static TileKey at(int level, int stepX, int stepZ) {
        return new TileKey(level, Math.floorDiv(stepX, SAMPLES), Math.floorDiv(stepZ, SAMPLES));
    }

    /** Metres between points. */
    public int spacing() { return 1 << level; }

    /** Column 0 in steps. */
    public int firstStepX() { return x * SAMPLES; }

    /** Row 0 in steps. */
    public int firstStepZ() { return z * SAMPLES; }
}
