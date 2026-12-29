package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.DepthPass;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.region.Waters;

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
    private final float[] swell;
    private final float[] open;
    private final float[] rough;
    private final float[] coastCliff;
    private final float[] backed;
    private final float[] depth;
    /** 1 for a cell where corals grow, else 0. */
    private final float[] coral;
    private final float[] damp;
    /** 1 for a cell of sand, or of coast grass that is on no sea cliff, else 0. */
    private final float[] sandy;
    /** 1 for a cell of gravel, else 0. */
    private final float[] shingle;
    private final byte[] biome;
    private final byte[] flags;

    /** The regions under the patch, which hold its water, and the first of those. */
    private final Region[] here;
    private final int waterX, waterZ, waterColumns;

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
        swell = new float[cells];
        open = new float[cells];
        rough = new float[cells];
        coastCliff = new float[cells];
        backed = new float[cells];
        depth = new float[cells];
        coral = new float[cells];
        damp = new float[cells];
        sandy = new float[cells];
        shingle = new float[cells];
        biome = new byte[cells];
        flags = new byte[cells];
        copy(regions);

        RegionCoord from = RegionCoord.at(minX, minZ), to = RegionCoord.at(maxX, maxZ);
        waterX = from.x();
        waterZ = from.z();
        waterColumns = to.x() - from.x() + 1;
        here = new Region[waterColumns * (to.z() - from.z() + 1)];
        for (int i = 0; i < here.length; i++) {
            here[i] = regions.at(new RegionCoord(waterX + i % waterColumns, waterZ + i / waterColumns));
        }
    }

    /** Of the nearest region under the patch, as points may be asked about that lie a few metres beside it. */
    private Region region(double x, double z) {
        RegionCoord in = RegionCoord.at(x, z);
        int column = Math.max(0, Math.min(waterColumns - 1, in.x() - waterX));
        int row = Math.max(0, Math.min(here.length / waterColumns - 1, in.z() - waterZ));
        return here[row * waterColumns + column];
    }

    private Waters waters(double x, double z) { return region(x, z).waters(); }

    private Waters rivers(double x, double z) { return region(x, z).rivers(); }
    /** Metres from streams and ponds up to which {@link #water} knows of them. */
    double streamReach() { return Waters.BANK; }

    /** The stream or pond around a position. */
    void water(double x, double z, Waters.At out) { waters(x, z).at(x, z, out); }

    /** The river or lake around a position, and the delta. */
    void river(double x, double z, Waters.At out) { rivers(x, z).at(x, z, out); }

    void arm(double x, double z, double spacing, Waters.At out) { rivers(x, z).arm(x, z, spacing, out); }

    void fan(double x, double z, double stray, Waters.Fan out) { rivers(x, z).fan(x, z, stray, out); }

    /** See {@link Waters#spring}. The square must lie in the patch. */
    boolean spring(double fromX, double fromZ, double side, double[] to) {
        return rivers(fromX, fromZ).spring(fromX, fromZ, side, to) || waters(fromX, fromZ).spring(fromX, fromZ, side, to);
    }

    double waterWithin(double x, double z, double most) {
        return Math.min(waters(x, z).distance(x, z, most), rivers(x, z).distance(x, z, most));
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
                float way = region.swellDistance(cx, cz);
                swell[i] = way > 0 ? way - SHORE_SHIFT : way + SHORE_SHIFT;
                open[i] = region.open(cx, cz);
                rough[i] = region.rough(cx, cz);
                coastCliff[i] = region.coastCliff(cx, cz);
                backed[i] = region.backed(cx, cz);
                depth[i] = signed > 0 ? DepthPass.AT_SHORE : region.depth(cx, cz);
                coral[i] = (region.flags(cx, cz) & Region.CORAL) != 0 ? 1 : 0;
                // At the shore the two are the same, so that the value has no step there
                damp[i] = signed > 0 ? region.wetness(cx, cz) : region.humidity(cx, cz) + 0.05f;
                shingle[i] = (region.flags(cx, cz) & Region.SHINGLE) != 0 ? 1 : 0;
                biome[i] = (byte) region.biome(cx, cz).ordinal();
                flags[i] = (byte) region.flags(cx, cz);
                Biome what = region.biome(cx, cz);
                sandy[i] = what == Biome.SAND || what == Biome.COAST_GRASS && (region.flags(cx, cz) & Region.SEA_CLIFF) == 0 ? 1 : 0;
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

    /** Metres to the land that waves run towards: positive on it, negative elsewhere. */
    double swell() { return smooth(swell); }

    /** 0 to 1: how much open water they come over. */
    double open() { return smooth(open); }

    /** 0 to 1: how much rougher the high land around makes the sea. */
    double rough() { return smooth(rough); }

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

    /** {@link Region#backed} between the cells. */
    double backed() { return smooth(backed); }

    /** 0 to 1: how much of what is around is sand, or low coast behind it. */
    double sandy() {
        return smooth(sandy);
    }

    /** 0 to 1: how much of what is around is a beach of gravel or the sea floor before one. */
    double shingle() {
        return smooth(shingle);
    }

    /** How damp the climate is: {@link Region#wetness} on land, {@link Region#humidity} carried on over water. */
    double damp() {
        return (damp[corner] * (1 - fx) + damp[corner + 1] * fx) * (1 - fz)
                + (damp[corner + width] * (1 - fx) + damp[corner + width + 1] * fx) * fz;
    }

    /**
     * A cubic spline over the 4x4 cells around the point. Cliffs and the sea bed stand by these values, and blending only the
     * nearest cells would leave a fold in them along every cell border.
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

    /** Water depth in metres, on without a fold from cell to cell. */
    double depth() { return smooth(depth); }

    /** 0 to 1: how much of what is around has coral. */
    double coral() { return smooth(coral); }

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
