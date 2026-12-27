package Ross.Modules.world.terrain.region;

/** Finds finished regions. */
public interface Regions {
    Region at(RegionCoord coord);

    /** The biome of the cell nearest to a world position in metres, or null if its region is not finished. */
    default Biome biomeAt(double x, double z) {
        int cellX = (int) Math.round(x / RegionCoord.CELL_SIZE), cellZ = (int) Math.round(z / RegionCoord.CELL_SIZE);
        RegionCoord where  = new RegionCoord(Math.floorDiv(cellX, RegionCoord.CELLS), Math.floorDiv(cellZ, RegionCoord.CELLS));
        Region      region = at(where);
        return region == null ? null : region.biome(cellX - where.firstCellX(), cellZ - where.firstCellZ());
    }
}
