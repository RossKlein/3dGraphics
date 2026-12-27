package Ross.Modules.world.terrain.stream;

import Ross.Modules.Check;
import Ross.Modules.Job;
import Ross.Modules.JobScheduler;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The promise about failures: what failed is made again after 1 s and after 5 s, with what waited for it, and no more. */
public final class TerrainStreamerTest {

    /** The middle of region 0,0, and a tile there that needs no other region. */
    private static final double MIDDLE = 4096;
    private static final TileKey TILE = new TileKey(0, 64, 64);
    private static final String REGION_JOB = "terrain:region 0,0", TILE_JOB = "terrain:tile 0 64,64";

    /** Fails as often as it is told to. */
    private static final class Failing extends TerrainPipeline {
        volatile int regionFailures, tileFailures;

        Failing(int regionFailures, int tileFailures) {
            super(7);
            this.regionFailures = regionFailures;
            this.tileFailures   = tileFailures;
        }

        @Override public Region region(RegionCoord where, BooleanSupplier cancelled) {
            if (regionFailures-- > 0) throw new IllegalStateException("a region, on purpose");
            return super.region(where, cancelled);
        }

        @Override public TerrainTile tile(TileKey which, Regions near) {
            if (tileFailures-- > 0) throw new IllegalStateException("a tile, on purpose");
            return super.tile(which, near);
        }
    }

    private static final JobScheduler SCHEDULER = new JobScheduler(3, 2);

    private static long now;     // seconds

    public static void main(String[] args) {
        Check.run("a failed region is made again after 1 s and 5 s, with the tile that waited for it", 30_000,
                () -> comesBack(new Failing(2, 0), REGION_JOB));
        Check.run("so is a failed tile", 30_000, () -> comesBack(new Failing(0, 2), TILE_JOB));
        Check.run("a third failure is the last, and is told once", 30_000, TerrainStreamerTest::givesUp);
        Check.finish();
    }

    private static void comesBack(Failing pipeline, String failing) throws InterruptedException {
        TerrainStore    store    = new TerrainStore();
        TerrainStreamer streamer = streamer(pipeline, store);
        now = 100;
        run(streamer.update(MIDDLE, MIDDLE));
        for (int wait : new int[] {1, 5}) {
            that(!asked(streamer, failing), "asked for again at once");
            now += wait - 1;
            that(!asked(streamer, failing), "asked for again before " + wait + " s");
            now++;
            List<Job> again = streamer.update(MIDDLE, MIDDLE);
            that(has(again, failing), "not asked for again after " + wait + " s");
            that(has(again, TILE_JOB), "the tile is not asked for again after " + wait + " s");
            run(again);
        }
        that(store.tile(TILE) != null, "the tile is still missing");
    }

    private static void givesUp() throws InterruptedException {
        PrintStream           err  = System.err;
        ByteArrayOutputStream told = new ByteArrayOutputStream();
        System.setErr(new PrintStream(told, true));
        try {
            TerrainStreamer streamer = streamer(new Failing(100, 0), new TerrainStore());
            now = 100;
            run(streamer.update(MIDDLE, MIDDLE));
            for (int wait : new int[] {1, 5}) {
                streamer.update(MIDDLE, MIDDLE);
                now += wait;
                run(streamer.update(MIDDLE, MIDDLE));
            }
            for (int i = 0; i < 5; i++) {
                that(!asked(streamer, REGION_JOB), "asked for a fourth time");
                now += 1000;
            }
            // nor after flying off and back
            streamer.update(MIDDLE + 200_000, MIDDLE);
            that(!asked(streamer, REGION_JOB), "asked for a fourth time after coming back");
        } finally {
            System.setErr(err);
        }
        that(told.toString().split("Gave up on '" + REGION_JOB + "'", -1).length == 2, "not told once: " + told);
    }

    private static TerrainStreamer streamer(TerrainPipeline pipeline, TerrainStore store) {
        return new TerrainStreamer(pipeline, store, () -> now * 1_000_000_000L);
    }

    private static boolean asked(TerrainStreamer streamer, String name) {
        return has(streamer.update(MIDDLE, MIDDLE), name);
    }

    private static boolean has(List<Job> jobs, String name) {
        return jobs.stream().anyMatch(job -> job.name.equals(name));
    }

    /** Runs the region and the tile, if they are among the jobs, and leaves the thousands of others. */
    private static void run(List<Job> jobs) throws InterruptedException {
        List<Job> two = jobs.stream().filter(job -> job.name.equals(REGION_JOB) || job.name.equals(TILE_JOB)).toList();
        for (Job job : two) SCHEDULER.submit(job);
        for (Job job : two) job.await();
    }

    private static void that(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
