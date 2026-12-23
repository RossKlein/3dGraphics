package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;

/**
 * The region cells under one fill, copied out of the regions so that a point need not know which one it is in. Ask
 * about a point with {@link #moveTo}, then read what is there. One thread only.
 */
final class RegionPatch {

    /** Cells copied beyond the points: enough to blend between cells and to look a few metres to the side. */
    private static final int MARGIN = 2;

    /**
     * Cell centres next to the coast are 16 m either side of it by the region's count; this much is taken off each, so
     * that the line between them falls halfway.
     */
    private static final float SHORE_SHIFT = 8;

    private final long firstX, firstZ;
    private final int width, depthCells;

    private final float[] shore;
    private final float[] coastCliff;
    private final float[] depth;
    private final byte[] biome;
    private final byte[] flags;

    // ---- The point last moved to ------------------------------------------
    private int corner;
    private double fx, fz;

    /** Copies the cells around a rectangle of world positions. */
    RegionPatch(Regions regions, double minX, double minZ, double maxX, double maxZ) {
        firstX = cellBelow(minX) - MARGIN;
        firstZ = cellBelow(minZ) - MARGIN;
        width = Math.toIntExact(cellBelow(maxX) + MARGIN + 1 - firstX);
        depthCells = Math.toIntExact(cellBelow(maxZ) + MARGIN + 1 - firstZ);

        int cells = Math.multiplyExact(width, depthCells);
        shore = new float[cells];
        coastCliff = new float[cells];
        depth = new float[cells];
        biome = new byte[cells];
        flags = new byte[cells];
        copy(regions);
    }

    private void copy(Regions regions) {
        long lastX = firstX + width - 1, lastZ = firstZ + depthCells - 1;
        for (long rz = Math.floorDiv(firstZ, RegionCoord.CELLS); rz <= Math.floorDiv(lastZ, RegionCoord.CELLS); rz++) {
            for (long rx = Math.floorDiv(firstX, RegionCoord.CELLS); rx <= Math.floorDiv(lastX, RegionCoord.CELLS);
                    rx++) {
                copy(regions.at(new RegionCoord(Math.toIntExact(rx), Math.toIntExact(rz))));
            }
        }
    }

    /** The part of the patch that lies in one region. */
    private void copy(Region region) {
        int fromX = (int) Math.max(0, region.firstCellX - firstX);
        int fromZ = (int) Math.max(0, region.firstCellZ - firstZ);
        int toX = (int) Math.min(width, region.firstCellX + (long) RegionCoord.CELLS - firstX);
        int toZ = (int) Math.min(depthCells, region.firstCellZ + (long) RegionCoord.CELLS - firstZ);

        for (int z = fromZ; z < toZ; z++) {
            int cz = (int) (firstZ + z - region.firstCellZ);
            for (int x = fromX; x < toX; x++) {
                int cx = (int) (firstX + x - region.firstCellX);
                int i = z * width + x;
                float signed = region.shoreDistance(cx, cz);
                shore[i] = signed > 0 ? signed - SHORE_SHIFT : signed + SHORE_SHIFT;
                coastCliff[i] = region.coastCliff(cx, cz);
                depth[i] = region.depth(cx, cz);
                biome[i] = (byte) region.biome(cx, cz).ordinal();
                flags[i] = (byte) region.flags(cx, cz);
            }
        }
    }

    // ---- Values at a point ------------------------------------------------

    void moveTo(double x, double z) {
        double gx = x / RegionCoord.CELL_SIZE, gz = z / RegionCoord.CELL_SIZE;
        long i = (long) Math.floor(gx), j = (long) Math.floor(gz);
        fx = gx - i;
        fz = gz - j;
        corner = (int) (j - firstZ) * width + (int) (i - firstX);
    }

    /** Metres to the coastline: positive on land, negative in water. */
    double shore() {
        return between(shore);
    }

    private double between(float[] values) {
        return (values[corner] * (1 - fx) + values[corner + 1] * fx) * (1 - fz)
                + (values[corner + width] * (1 - fx) + values[corner + width + 1] * fx) * fz;
    }

    /** {@link Region#coastCliff} between the cells. */
    double coastCliff() {
        return between(coastCliff);
    }

    /** Water depth in metres blended over the water cells only, since land cells have none. */
    double depth() {
        double a = share(corner, (1 - fx) * (1 - fz));
        double b = share(corner + 1, fx * (1 - fz));
        double c = share(corner + width, (1 - fx) * fz);
        double d = share(corner + width + 1, fx * fz);
        double total = a + b + c + d;
        if (total <= 1e-6) return 0;
        return (a * depth[corner] + b * depth[corner + 1]
                + c * depth[corner + width] + d * depth[corner + width + 1]) / total;
    }

    /** 0 to 1: how much of what is around has coral. */
    double coral() {
        return weight(corner, (1 - fx) * (1 - fz)) + weight(corner + 1, fx * (1 - fz))
                + weight(corner + width, (1 - fx) * fz) + weight(corner + width + 1, fx * fz);
    }

    private double weight(int i, double weight) {
        return (flags[i] & Region.CORAL) != 0 ? weight : 0;
    }

    private double share(int i, double weight) {
        return shore[i] > 0 ? 0 : weight;
    }

    // ---- Nearest cell -----------------------------------------------------

    /** The biome of the cell nearest to a position, which must be within a few metres of the fill. */
    Biome biomeNear(double x, double z) {
        return Biome.of(biome[nearest(x, z)]);
    }

    /** The {@link Region} flags of the cell nearest to a position. */
    int flagsNear(double x, double z) {
        return flags[nearest(x, z)];
    }

    private int nearest(double x, double z) {
        long i = Math.round(x / RegionCoord.CELL_SIZE), j = Math.round(z / RegionCoord.CELL_SIZE);
        return (int) (j - firstZ) * width + (int) (i - firstX);
    }

    private static long cellBelow(double position) {
        return (long) Math.floor(position / RegionCoord.CELL_SIZE);
    }
}
