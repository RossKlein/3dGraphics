package Ross.Modules.world.terrain.region;

/** Which region. Cell {@code i} of the world lies at exactly {@code i * CELL_SIZE} metres. */
public record RegionCoord(int x, int z) {

    /** Metres between cells; the same as the spacing of the coarsest terrain ring. */
    public static final int CELL_SIZE = 16;

    /** Cells along one side of a region, which is therefore 8,192 m wide. */
    public static final int CELLS = 512;

    /** The region holding a world position in metres. */
    public static RegionCoord at(double x, double z) {
        double width = CELLS * (double) CELL_SIZE;
        return new RegionCoord((int) Math.floor(x / width), (int) Math.floor(z / width));
    }

    /** World cell index of the region's first column. */
    public int firstCellX() { return Math.multiplyExact(x, CELLS); }

    /** World cell index of the region's first row. */
    public int firstCellZ() { return Math.multiplyExact(z, CELLS); }
}
