package Ross.Modules.world.surface;

import Ross.Modules.world.region.Biome;
import Ross.Modules.world.region.HashNoise;
import Ross.Modules.world.region.LandRules;
import Ross.Modules.world.region.NoiseLayer;
import Ross.Modules.world.region.Region;
import Ross.Modules.world.region.RegionCoord;

import static Ross.Modules.world.region.LandRules.smoothstep;
import static Ross.Modules.world.surface.RockNoise.*;

/**
 * The exact ground of a world: height and colour at any point, worked out from the regions around it. Any number of
 * threads may use one at once.
 *
 * <p>A point's height does not depend on the spacing or area it is asked with, so neighbouring tiles always meet.
 */
public final class Surface {

    /** How far beyond the points asked for the surface looks, in metres. Regions must be present that far out. */
    public static final double MARGIN = 64;

    /** Finds regions. Must have every region within {@link #MARGIN} of the area being filled. */
    public interface Regions {
        Region at(RegionCoord coord);
    }

    /** What one fill writes to as it goes from point to point. */
    private static final class Scratch {
        final Cliff.Point cliff = new Cliff.Point();
        final RockNoise.Cell cell = new RockNoise.Cell();
    }

    private final HashNoise land;
    private final LandRules rules;
    private final RockNoise noise;
    private final Cliff cliff;
    private final Mountain mountain;

    public Surface(long seed) {
        land = new HashNoise(seed);
        rules = new LandRules(land);
        noise = new RockNoise(seed);
        cliff = new Cliff(land, noise);
        mountain = new Mountain(noise);
    }

    /**
     * Fills a square grid of points; the one at column i and row j goes to index {@code j * size + i}.
     *
     * @param x       world position of column 0 in metres
     * @param z       world position of row 0 in metres
     * @param spacing metres between points
     * @param heights metres above sea level; the sea floor is negative
     * @param colours soil colour as {@code rock << 24 | blue << 16 | green << 8 | red}, which OpenGL reads as RGBA bytes.
     *                The terrain shader paints rock over the soil: everywhere where rock is 255, and only on very steep
     *                ground where it is 0
     */
    public void fill(double x, double z, double spacing, int size, Regions regions, float[] heights, int[] colours) {
        double far = (size - 1) * spacing;
        RegionPatch patch = new RegionPatch(regions, x, z, x + far, z + far);
        Scratch scratch = new Scratch();

        for (int j = 0; j < size; j++) {
            double wz = z + j * spacing;
            for (int i = 0; i < size; i++) {
                point(x + i * spacing, wz, patch, scratch, j * size + i, heights, colours);
            }
        }
    }

    private void point(double x, double z, RegionPatch patch, Scratch scratch, int index, float[] heights,
                       int[] colours) {
        patch.moveTo(x, z);
        double shore = patch.shore();

        Cliff.Point face = scratch.cliff;
        double strength = shore > -Cliff.REACH_TO_SEA ? patch.coastCliff() : 0;
        if (strength > 0) cliff.shape(x, z, shore, strength, face);
        else face.clear();

        double height;
        if (shore >= 0) {
            height = landHeight(x, z, shore, scratch) + face.rise;
        } else {
            height = seaFloor(x, z, shore, patch);
            // A cliff may stand out into the water, and its foot is at sea level there
            height += (face.rise - height) * face.overWater;
        }
        height += face.bump;

        heights[index] = (float) height;
        colours[index] = rgba(soil(x, z, height, patch, face), face.rock);
    }

    // ---- Height -----------------------------------------------------------

    /** Height of dry ground without its cliffs. */
    private double landHeight(double x, double z, double shore, Scratch scratch) {
        double base = (1 - Math.exp(-shore / 900)) * (90 + 75 * land.at(NoiseLayer.HILLS, x, z));
        // Flatter near the sea
        base *= 1 - 0.55 * smoothstep(200, 40, shore);

        double roll = smoothstep(60, 260, shore);
        if (roll > 0) {
            base += roll * (5 * noise.smooth(ROLL, 170, x, z) + 2 * noise.smooth(ROLL_DETAIL, 60, x, z));
        }

        double amount = rules.mountain(x, z, shore);
        if (amount > 0) base += mountain.height(x, z, amount, scratch.cell);

        return base;
    }

    /** The bed of the sea, with a bumpy top to the reefs. */
    private double seaFloor(double x, double z, double shore, RegionPatch patch) {
        double floor = -patch.depth() * smoothstep(-2, 18, -shore) - 0.02;
        double coral = patch.coral();
        if (coral > 0) {
            // The region has reefs up to 2 m below the surface; this cuts hollows into them, down to 5 m
            double reef = -2 - 3 * (1 - smoothstep(-0.3, 0.5, noise.smooth(REEF, 14, x, z)));
            floor += coral * Math.min(0, reef - floor);
        }
        return floor;
    }

    // ---- Colour -----------------------------------------------------------

    /** The soil colour as 0xRRGGBB. */
    private int soil(double x, double z, double height, RegionPatch patch, Cliff.Point face) {
        boolean wet = height < 0.3;
        boolean reefDepth = height <= -2 && height >= -9;
        // Nothing else lies under water, so no cell need be looked up there
        if (wet && !reefDepth) return Palette.WET_SAND;

        // Looked up a little to the side, so that biomes do not meet along the cell grid
        double sx = x + 7 * noise.smooth(SOIL_X, 35, x, z);
        double sz = z + 7 * noise.smooth(SOIL_Z, 35, x, z);
        Biome biome = patch.biomeNear(sx, sz);
        if (wet || biome == Biome.WATER) {
            return reefDepth && (patch.flagsNear(sx, sz) & Region.CORAL) != 0 ? Palette.CORAL : Palette.WET_SAND;
        }

        // In front of a cliff line lies beach, whatever grows behind it
        boolean low = height > 0.3 && height < 12;
        if (face.front && low && face.rock < 0.5 && (biome == Biome.COAST_GRASS || biome == Biome.DRY_SCRUB)) {
            return land.at(NoiseLayer.ROCK, x, z) > 0.2 ? Palette.ROCKY_BEACH : Palette.SAND;
        }
        // And no beach lies on top of one
        if ((biome == Biome.SAND || biome == Biome.ROCKY_BEACH) && height > 14) return Palette.COAST_GRASS;
        return Palette.of(biome);
    }

    private static int rgba(int rgb, double rock) {
        int alpha = (int) Math.round(rock * 255);
        return alpha << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16;
    }
}
