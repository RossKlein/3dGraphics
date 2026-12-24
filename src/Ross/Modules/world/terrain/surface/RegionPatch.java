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
    private final float[] damp;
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
        damp = new float[cells];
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
                // At the shore the two are the same, so that the value has no step there
                damp[i] = signed > 0 ? region.wetness(cx, cz) : region.humidity(cx, cz) + 0.05f;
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
        return smooth(shore);
    }

    /** The way from land to water, in 256ths of a turn from x to z. */
    int seaward() {
        // The slope at each of the four cells around, taken from the eight around that one, and blended in between
        double acrossX = 0, acrossZ = 0;
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 2; column++) {
                double share = (column == 0 ? 1 - fx : fx) * (row == 0 ? 1 - fz : fz);
                int i = corner + row * width + column;
                acrossX += share * (2 * (shore[i - 1] - shore[i + 1])
                        + shore[i - width - 1] - shore[i - width + 1] + shore[i + width - 1] - shore[i + width + 1]);
                acrossZ += share * (2 * (shore[i - width] - shore[i + width])
                        + shore[i - width - 1] - shore[i + width - 1] + shore[i - width + 1] - shore[i + width + 1]);
            }
        }
        return (int) Math.round(Math.atan2(acrossZ, acrossX) * 128 / Math.PI) & 0xFF;
    }

    /** {@link Region#coastCliff} between the cells. */
    double coastCliff() {
        return smooth(coastCliff);
    }

    /** How damp the climate is: {@link Region#wetness} on land, {@link Region#humidity} carried on over water. */
    double damp() {
        return (damp[corner] * (1 - fx) + damp[corner + 1] * fx) * (1 - fz)
                + (damp[corner + width] * (1 - fx) + damp[corner + width + 1] * fx) * fz;
    }

    /**
     * A cubic spline over the 4x4 cells around the point. Cliffs stand by these values, and blending only the nearest
     * cells would leave a fold in their faces along every cell border.
     */
    private double smooth(float[] values) {
        double x0 = (1 - fx) * (1 - fx) * (1 - fx), x3 = fx * fx * fx;
        double x1 = 3 * x3 - 6 * fx * fx + 4, x2 = 6 - x0 - x1 - x3;
        double z0 = (1 - fz) * (1 - fz) * (1 - fz), z3 = fz * fz * fz;
        double z1 = 3 * z3 - 6 * fz * fz + 4, z2 = 6 - z0 - z1 - z3;

        double sum = 0;
        for (int row = 0, i = corner - width - 1; row < 4; row++, i += width) {
            double along = x0 * values[i] + x1 * values[i + 1] + x2 * values[i + 2] + x3 * values[i + 3];
            sum += along * (row == 0 ? z0 : row == 1 ? z1 : row == 2 ? z2 : z3);
        }
        return sum / 36;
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
