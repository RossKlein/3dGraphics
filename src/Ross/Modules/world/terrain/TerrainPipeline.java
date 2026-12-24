package Ross.Modules.world.terrain;

import Ross.Modules.rock.RockCatalog;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.placement.*;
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
 * <li><b>Rocks</b>: what lies on the ground of one square, and becomes its cliffs. See {@link RockPlacer}.
 * <li><b>Stream</b>: which regions, tiles and rocks are needed now. See {@code TerrainStreamer}.
 * <li><b>Draw</b>: tiles copied into rings around the camera, rocks picked from their squares every frame. See
 *     {@code TerrainRenderer} and {@code RockRenderer}.
 * </ol>
 *
 * <p>A new feature that has to look around itself (distances, flow) is a {@link RegionPass}; one that only needs its
 * own spot is a {@link SurfaceLayer}; a new reason for rocks to lie somewhere is a {@link RockRule}. Holds nothing but
 * what follows from the seed, so any number of threads may use one at once.
 */
public final class TerrainPipeline {

    public final RegionGenerator regions;
    public final Surface         surface;
    public final RockCatalog     rocks;

    private final RockPlacer placer;

    public TerrainPipeline(long seed) {
        HashNoise land = new HashNoise(seed);
        RockNoise rock = new RockNoise(seed);
        LandRules rules = new LandRules(land);

        regions = new RegionGenerator(rules, List.of(
                new CoastPass(),
                new CliffPass(),
                new BiomePass(),
                new DepthPass()));

        surface = new Surface(new StoneMap(seed), List.of(
                new HillLayer(land, rock),
                new MountainLayer(rules, rock),
                new SeaFloorLayer(rock),
                new CliffLayer(land, rock),
                new SoilLayer(land, rock)));

        rocks = new RockCatalog(seed);
        placer = new RockPlacer(seed, surface, rocks, List.of(
                new SteepRule(),
                new FlatTopRule(),
                new MountainRule(),
                new RimRule(),
                new RubbleRule(),
                new ShoreRule(),
                new StackRule(),
                new FieldRule()));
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
        byte[]  damp    = new byte[heights.length];
        byte[]  shore   = new byte[heights.length];
        double  spacing = which.spacing();
        surface.fill(which.firstStepX() * spacing, which.firstStepZ() * spacing, spacing, TileKey.SAMPLES, near,
                     heights, colours, damp, shore);
        return new TerrainTile(which, heights, colours, damp, shore);
    }

    /**
     * Stage 4. Takes up to a few tens of milliseconds.
     *
     * @param near      must have every region within {@link RockPlacer#MARGIN} of the square
     * @param cancelled checked now and then
     * @return the square's rocks, or null if cancelled
     */
    public RockTile rocks(RockKey which, Regions near, BooleanSupplier cancelled) {
        return placer.place(which, near, cancelled);
    }
}
