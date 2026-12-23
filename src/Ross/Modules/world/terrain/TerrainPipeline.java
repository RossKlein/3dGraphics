package Ross.Modules.world.terrain;

import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.*;
import Ross.Modules.world.terrain.surface.*;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * How the ground of a world is made, from first step to last. Start reading here: the constructor lists every step in
 * the order it runs.
 *
 * <ol>
 * <li><b>Region</b>: what is here? Coast, cliffs, biomes and depth over 8 km, in 16 m cells. Shared by all levels.
 * <li><b>Surface</b>: what shape and colour is it exactly? Asked point by point.
 * <li><b>Tile</b>: the points one level needs in one place.
 * <li><b>Stream</b>: which regions and tiles are needed now. See {@code TerrainStreamer}.
 * <li><b>Draw</b>: tiles copied into rings around the camera. See {@code TerrainRenderer}.
 * </ol>
 *
 * <p>A new feature that has to look around itself (distances, flow) is a {@link RegionPass}; one that only needs its
 * own spot is a {@link SurfaceLayer}. Holds nothing but the seed, so any number of threads may use one at once.
 */
public final class TerrainPipeline {

    public final RegionGenerator regions;
    public final Surface         surface;

    public TerrainPipeline(long seed) {
        HashNoise land = new HashNoise(seed);
        RockNoise rock = new RockNoise(seed);
        LandRules rules = new LandRules(land);

        regions = new RegionGenerator(rules, List.of(
                new CoastPass(),
                new CliffPass(),
                new BiomePass(),
                new DepthPass()));

        surface = new Surface(List.of(
                new HillLayer(land, rock),
                new MountainLayer(rules, rock),
                new SeaFloorLayer(rock),
                new CliffLayer(land, rock),
                new SoilLayer(land, rock)));
    }

    /**
     * Stage 1. Takes a good fraction of a second, so run it as a background job.
     *
     * @param cancelled checked between passes
     * @return the region, or null if cancelled
     */
    public Region region(RegionCoord where, BooleanSupplier cancelled) {
        return regions.generate(where, cancelled);
    }

    /**
     * Stages 2 and 3. Takes a few milliseconds.
     *
     * @param near must have every region within {@link Surface#MARGIN} of the tile
     */
    public TerrainTile tile(TileKey which, Regions near) {
        float[] heights = new float[TileKey.SAMPLES * TileKey.SAMPLES];
        int[]   colours = new int[TileKey.SAMPLES * TileKey.SAMPLES];
        double  spacing = which.spacing();
        surface.fill(which.firstStepX() * spacing, which.firstStepZ() * spacing, spacing, TileKey.SAMPLES, near,
                     heights, colours);
        return new TerrainTile(which, heights, colours);
    }
}
