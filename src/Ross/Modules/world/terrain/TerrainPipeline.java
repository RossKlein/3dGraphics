package Ross.Modules.world.terrain;

import Ross.Modules.rock.RockCatalog;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.placement.*;
import Ross.Modules.world.terrain.region.*;
import Ross.Modules.world.terrain.surface.*;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * How the ground of a world is made, from first step to last. Start reading here: the constructor lists every step in
 * the order it runs.
 *
 * <ol>
 * <li><b>Region</b>: what is here? Coast, cliffs, biomes and depth over 8 km, in 16 m cells. Then where its streams run
 *     and its ponds lie, see {@link WaterCourses}. Shared by all levels.
 * <li><b>Surface</b>: what shape and colour is it exactly? Asked point by point.
 * <li><b>Tile</b>: the points one level needs in one place.
 * <li><b>Scatter</b>: what is strewn over the ground of one square, such as the rocks, which become its cliffs, and the
 *     trees, corals and bushes. See {@link Scatter}, {@link RockPlacer}, {@link TreePlacer}, {@link CoralPlacer} and
 *     {@link AccentPlacer}.
 * <li><b>Stream</b>: which regions, tiles and squares are needed now. See {@code TerrainStreamer}.
 * <li><b>Draw</b>: tiles copied into rings around the camera, rocks picked from their squares every frame. See
 *     {@code TerrainRenderer} and {@code ScatterRenderer}.
 * </ol>
 *
 * <p>A new feature that has to look around itself (distances, flow) is a {@link RegionPass}; one that only needs its
 * own spot is a {@link SurfaceLayer}; a new reason for rocks to lie somewhere is a {@link RockRule};
 * something else to be strewn over the ground is a {@link Scatter}. Holds nothing but
 * what follows from the seed, so any number of threads may use one at once.
 */
public class TerrainPipeline {

    public final RegionGenerator regions;
    public final RiverCourses    rivers;
    public final WaterCourses    waters;
    public final Surface         surface;
    public final RockCatalog     rocks;

    /** All that is strewn over the ground, what the rest depends on or is hidden by first. */
    public final List<Scatter> scatters;

    public TerrainPipeline(long seed) {
        HashNoise land = new HashNoise(seed);
        RockNoise rock = new RockNoise(seed);
        LandRules rules = new LandRules(land);

        regions = new RegionGenerator(rules, List.of(
                new CoastPass(),
                new SwellPass(),
                new CliffPass(),
                new RoughPass(),
                new BiomePass(),
                new DepthPass()));

        StoneMap stones = new StoneMap(seed);
        HillLayer hills = new HillLayer(land, rock);
        rivers = new RiverCourses(seed, rules, land, hills);
        List<SurfaceLayer> dry = List.of(
                hills,
                new MountainLayer(rules, rock),
                new SeaFloorLayer(rock),
                new CliffLayer(land, rock),
                new SoilLayer(rock),
                new RiverLayer(rock));
        waters = new WaterCourses(seed, new Surface(stones, dry), rock);

        // Streams are not led round dunes but cut through them, as rivers do.
        List<SurfaceLayer> all = new ArrayList<>(dry);
        all.add(all.size() - 1, new DuneLayer(rock));
        all.add(new WaterLayer(rock));
        all.add(new LushLayer(rock));
        surface = new Surface(stones, all);

        rocks = new RockCatalog(seed);
        RockPlacer rockPlacer = new RockPlacer(seed, surface, rocks, List.of(
                new SteepRule(),
                new FlatTopRule(),
                new MountainRule(),
                new RimRule(),
                new RubbleRule(),
                new ShoreRule(),
                new ShingleRule(),
                new StackRule(),
                new RiverRule(),
                new SpringRule(),
                new FieldRule()));
        scatters = List.of(rockPlacer, new TreePlacer(seed, surface, rockPlacer, rocks), new CoralPlacer(seed, surface),
                new AccentPlacer(seed, surface, rockPlacer, rocks));
    }

    /**
     * Stage 1. Takes a good fraction of a second, so run it as a background job.
     *
     * @param cancelled checked between passes
     * @return the region, or null if cancelled
     */
    public Region region(RegionCoord where, BooleanSupplier cancelled) {
        Region region = regions.generate(where, cancelled);
        if (region == null || cancelled.getAsBoolean()) return null;
        region.withRivers(rivers.find(where));
        return cancelled.getAsBoolean() ? null : region.with(waters.find(region));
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
        short[] shore   = new short[heights.length];
        byte[]  lush    = new byte[heights.length];
        double  spacing = which.spacing();
        float[] water   = new float[4 * heights.length];
        float[] swell   = new float[3 * heights.length];
        boolean wet = surface.fill(which.firstStepX() * spacing, which.firstStepZ() * spacing, spacing, TileKey.SAMPLES, near,
                     heights, colours, damp, shore, lush, water, swell);
        boolean coast = false;
        for (short far : shore) coast |= far < Surface.SWELL_IN * Surface.SHORE_STEPS && far > -Surface.SWELL_OUT * Surface.SHORE_STEPS;
        return new TerrainTile(which, heights, colours, damp, shore, lush, wet ? water : null, coast ? swell : null);
    }
}
