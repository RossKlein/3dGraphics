package Ross.Modules.world.terrain.placement;

import Ross.Modules.Check;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The promise of the rocks: a square's rocks follow from the world alone, whatever was made before it and on whichever
 * thread, every rock belongs to the square that its middle lies in, and no small rock lies on a steep slope.
 */
public final class RockPlacerTest {

    private static final long SEED = 0xDEADBEEF_CAFEBABEL;
    /** A coast with cliffs. */
    private static final double X = -7040, Z = 6784;

    public static void main(String[] args) {
        Check.run("squares are the same in any order and from any thread, and hold the middles of their rocks",
                120_000, RockPlacerTest::sameInAnyOrder);
        Check.finish();
    }

    private static void sameInAnyOrder() throws InterruptedException {
        TerrainPipeline pipeline = new TerrainPipeline(SEED);
        Map<RegionCoord, Region> made = new ConcurrentHashMap<>();
        Regions regions = coord -> made.computeIfAbsent(coord, c -> pipeline.region(c, () -> false));

        List<SquareKey> keys = new ArrayList<>();
        for (RockSize size : RockSize.values()) {
            int x = (int) Math.floor(X / size.tile), z = (int) Math.floor(Z / size.tile);
            for (int i = 0; i < 4; i++) keys.add(new SquareKey(size, x - i % 2, z - i / 2));
        }

        List<RockTile> first = new ArrayList<>();
        int rocks = 0;
        for (SquareKey key : keys) {
            RockTile tile = rocks(pipeline, key, regions);
            first.add(tile);
            rocks += tile.count();
            checkMiddles(pipeline, tile);
            if (key.layer() == RockSize.MEDIUM || key.layer() == RockSize.SMALL) checkSlopes(pipeline, regions, tile);
        }
        that(rocks > 250, "a cliff coast has only " + rocks + " rocks");

        // again, by another pipeline, backwards and all at once
        TerrainPipeline other = new TerrainPipeline(SEED);
        List<Integer> order = new ArrayList<>();
        for (int i = keys.size() - 1; i >= 0; i--) order.add(i);
        Map<Integer, RockTile> second = new ConcurrentHashMap<>();
        List<Thread> threads = new ArrayList<>();
        for (int i : order) {
            Thread thread = new Thread(() -> second.put(i, rocks(other, keys.get(i), regions)));
            thread.start();
            threads.add(thread);
        }
        for (Thread thread : threads) thread.join();

        for (int i = 0; i < keys.size(); i++) {
            RockTile a = first.get(i), b = second.get(i);
            that(b != null && Arrays.equals(a.kind(), b.kind()) && Arrays.equals(a.place(), b.place())
                    && Arrays.equals(a.look(), b.look()) && Arrays.equals(a.radius(), b.radius())
                    && a.minY() == b.minY() && a.maxY() == b.maxY(), "differs the second time: " + keys.get(i));
        }
    }

    private static RockTile rocks(TerrainPipeline pipeline, SquareKey key, Regions regions) {
        return (RockTile) pipeline.scatters.get(0).place(key, regions, () -> false);
    }

    private static void that(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    /** Measured on the surface itself and not on the coarser grid that rocks are placed by, hence the leeway. */
    private static void checkSlopes(TerrainPipeline pipeline, Regions regions, RockTile tile) {
        SquareKey key = tile.key();
        double minX = key.minX(), minZ = key.minZ(), side = key.layer().tile();
        SurfaceProbe probe = pipeline.surface.probe(regions, minX - 20, minZ - 20, minX + side + 20, minZ + side + 20);
        for (int i = 0; i < tile.count(); i++) {
            double x = minX + tile.place()[i * RockTile.PLACE], z = minZ + tile.place()[i * RockTile.PLACE + 2];
            double dx = height(probe, x + 4, z) - height(probe, x - 4, z);
            double dz = height(probe, x, z + 4) - height(probe, x, z - 4);
            double slope = Math.toDegrees(Math.atan(Math.hypot(dx, dz) / 8));
            that(slope < 40, "a small rock on a slope of " + slope + " degrees at " + x + ", " + z);
        }
    }

    private static double height(SurfaceProbe probe, double x, double z) {
        probe.moveTo(x, z);
        return probe.height();
    }

    /** The middle of a rock is half its height up its own upright axis from the origin of its mesh; a plate's is its origin. */
    private static void checkMiddles(TerrainPipeline pipeline, RockTile tile) {
        int side = tile.key().layer().tile();
        for (int i = 0; i < tile.count(); i++) {
            int at = i * RockTile.PLACE, to = i * RockTile.LOOK;
            int xy = tile.look()[to], zw = tile.look()[to + 1];
            double[] turn = {(short) xy / 32767.0, (xy >> 16) / 32767.0, (short) zw / 32767.0, (zw >> 16) / 32767.0};
            double up = Laying.rise(pipeline.rocks.kinds().get(tile.kind()[i])) * tile.place()[at + 3];
            double[] middle = Laying.rotate(turn, 0, up, 0);
            double x = tile.place()[at] + middle[0], z = tile.place()[at + 2] + middle[2];
            // the turn is packed into 16 bits a part, which moves a tall rock's middle by millimetres
            that(x > -0.05 && x < side + 0.05 && z > -0.05 && z < side + 0.05,
                    "a middle outside its square: " + x + ", " + z + " in " + tile.key());
        }
    }
}
