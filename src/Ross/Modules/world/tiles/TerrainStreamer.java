package Ross.Modules.world.tiles;

import Ross.Modules.CancelToken;
import Ross.Modules.Job;
import Ross.Modules.world.World;
import Ross.Modules.world.region.Region;
import Ross.Modules.world.region.RegionCoord;
import Ross.Modules.world.region.RegionGenerator;
import Ross.Modules.world.surface.Surface;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Keeps the ground around the camera in a {@link TerrainStore}: decides which regions and tiles are needed, creates
 * the background jobs that make the missing ones, cancels those no longer wanted, and forgets old ground. Used by one
 * thread at a time; its jobs run on workers.
 */
public final class TerrainStreamer {

    /** Side of the squares, in metres, between which the camera has to move before the wanted ground is worked out. */
    private static final double SQUARE = RegionCoord.CELL_SIZE;

    /** Steps wanted beyond a ring on each side. More than a ring can move while the camera stays in one square. */
    private static final int LEAD = 32;

    /** How many tiles outside the wanted rectangle a job survives, and a finished tile. Stops churn at its edge. */
    private static final int JOB_SLACK = 1, TILE_SLACK = 2;

    /** The tiles one level wants; all bounds are inclusive. */
    private record Window(int level, int minX, int minZ, int maxX, int maxZ) {

        static Window around(int level, double x, double z) {
            int  spacing = 1 << level;
            int  half    = World.RING_VERTS / 2;
            long cx      = Math.round(x / spacing);
            long cz      = Math.round(z / spacing);
            return new Window(level, tile(cx - half - LEAD), tile(cz - half - LEAD),
                              tile(cx + half - 1 + LEAD), tile(cz + half - 1 + LEAD));
        }

        private static int tile(long step) { return Math.toIntExact(Math.floorDiv(step, TileKey.SAMPLES)); }

        boolean contains(TileKey key, int slack) {
            return key.x() >= minX - slack && key.x() <= maxX + slack
                    && key.z() >= minZ - slack && key.z() <= maxZ + slack;
        }
    }

    private final RegionGenerator generator;
    private final Surface         surface;
    private final TerrainStore    store;

    private final Map<RegionCoord, Job> regionJobs = new HashMap<>();
    private final Map<TileKey, Job>     tileJobs   = new HashMap<>();

    private double squareX = Double.NaN, squareZ = Double.NaN;

    public TerrainStreamer(RegionGenerator generator, Surface surface, TerrainStore store) {
        this.generator = generator;
        this.surface   = surface;
        this.store     = store;
    }

    /**
     * Call every tick.
     *
     * @param x camera position in metres
     * @param z camera position in metres
     * @return new jobs to submit, in this order; all are {@link Job#background}
     */
    public List<Job> update(double x, double z) {
        double sx = Math.floor(x / SQUARE);
        double sz = Math.floor(z / SQUARE);
        if (sx == squareX && sz == squareZ && !anyCancelled()) return List.of();
        squareX = sx;
        squareZ = sz;

        // FAILED jobs stay, so that they are not made again.
        Predicate<Job> over = job -> job.getStatus() == Job.Status.DONE || job.getStatus() == Job.Status.CANCELLED;
        regionJobs.values().removeIf(over);
        tileJobs.values().removeIf(over);

        Window[]         windows = new Window[World.LOD_COUNT];
        Set<RegionCoord> needed  = new HashSet<>();
        for (int level = 0; level < World.LOD_COUNT; level++) {
            Window w = windows[level] = Window.around(level, x, z);
            needed.addAll(touching(new TileKey(level, w.minX, w.minZ), new TileKey(level, w.maxX, w.maxZ)));
        }

        List<Job> regions = new ArrayList<>();
        List<Job> tiles   = new ArrayList<>();
        for (int level = World.LOD_COUNT - 1; level >= 0; level--) {
            for (TileKey key : missing(windows[level], x, z)) {
                Job job = tileJob(key, regions);
                if (job != null) {
                    tileJobs.put(key, job);
                    tiles.add(job);
                }
            }
        }

        // Cancelling comes before forgetting: a tile job relies on that order.
        cancel(tileJobs, key -> !windows[key.level()].contains(key, JOB_SLACK));
        cancel(regionJobs, coord -> !needed.contains(coord));
        store.tiles.keySet().removeIf(key -> !windows[key.level()].contains(key, TILE_SLACK));
        store.regions.keySet().removeIf(coord -> needed.stream().noneMatch(
                n -> Math.abs(n.x() - coord.x()) <= 1 && Math.abs(n.z() - coord.z()) <= 1));

        regions.addAll(tiles);
        return regions;
    }

    /** Whether a tracked job was cancelled from outside, so that its ground may have to be asked for again. */
    private boolean anyCancelled() {
        return Stream.concat(regionJobs.values().stream(), tileJobs.values().stream())
                .anyMatch(job -> job.getStatus() == Job.Status.CANCELLED);
    }

    /** The window's tiles that are neither stored nor being made, nearest the camera first. */
    private List<TileKey> missing(Window w, double x, double z) {
        List<TileKey> keys = new ArrayList<>();
        for (int tz = w.minZ; tz <= w.maxZ; tz++) {
            for (int tx = w.minX; tx <= w.maxX; tx++) {
                TileKey key = new TileKey(w.level, tx, tz);
                if (store.tile(key) == null && !tileJobs.containsKey(key)) keys.add(key);
            }
        }
        keys.sort(Comparator.comparingDouble(key -> {
            double width = TileKey.SAMPLES * (double) key.spacing();
            double dx    = (key.x() + 0.5) * width - x;
            double dz    = (key.z() + 0.5) * width - z;
            return dx * dx + dz * dz;
        }));
        return keys;
    }

    /** The regions the surface may ask for while filling the tiles of the rectangle between two of one level. */
    private static List<RegionCoord> touching(TileKey first, TileKey last) {
        double width = TileKey.SAMPLES * (double) first.spacing();
        RegionCoord from = RegionCoord.at(first.x() * width - Surface.MARGIN, first.z() * width - Surface.MARGIN);
        RegionCoord to   = RegionCoord.at((last.x() + 1) * width + Surface.MARGIN,
                                          (last.z() + 1) * width + Surface.MARGIN);
        List<RegionCoord> coords = new ArrayList<>();
        for (int z = from.z(); z <= to.z(); z++) {
            for (int x = from.x(); x <= to.x(); x++) coords.add(new RegionCoord(x, z));
        }
        return coords;
    }

    // ---- Jobs -------------------------------------------------------------

    /**
     * A job for the tile, adding to {@code newRegions} those for regions nobody is making yet.
     *
     * @return null if a region it needs has failed, since the job could never run
     */
    private Job tileJob(TileKey key, List<Job> newRegions) {
        List<Job> waitFor = new ArrayList<>();
        for (RegionCoord coord : touching(key, key)) {
            Job region = regionJobs.get(coord);
            if (region == null) {
                if (store.at(coord) != null) continue;
                region = regionJob(coord);
                regionJobs.put(coord, region);
                newRegions.add(region);
            }
            if (region.getStatus() == Job.Status.FAILED) return null;
            waitFor.add(region);
        }

        // By priority, because within one the scheduler goes by when a job became ready, and a coarse tile can
        // be the last to become so.
        Job.Priority priority = key.level() >= World.LOD_COUNT - 2 ? Job.Priority.HIGH
                              : key.level() >= 2                   ? Job.Priority.NORMAL
                              : Job.Priority.LOW;
        Job job = job("terrain:tile " + key.level() + " " + key.x() + "," + key.z(), priority, self -> {
            // Held here, so that the streamer forgetting a region cannot take it away during the fill. It only
            // forgets one that this job needs after cancelling the job.
            Map<RegionCoord, Region> near = new HashMap<>();
            for (RegionCoord coord : touching(key, key)) near.put(coord, store.at(coord));
            if (self.isCancelled()) return;

            float[] heights = new float[TileKey.SAMPLES * TileKey.SAMPLES];
            int[]   colours = new int[TileKey.SAMPLES * TileKey.SAMPLES];
            double  spacing = key.spacing();
            surface.fill(key.firstStepX() * spacing, key.firstStepZ() * spacing, spacing, TileKey.SAMPLES,
                         near::get, heights, colours);
            if (!self.isCancelled()) store.tiles.put(key, new TerrainTile(key, heights, colours));
        });
        job.dependsOn.addAll(waitFor);
        return job;
    }

    private Job regionJob(RegionCoord coord) {
        return job("terrain:region " + coord.x() + "," + coord.z(), Job.Priority.HIGH, self -> {
            Region region = generator.generate(coord, self::isCancelled);
            if (region != null) store.regions.put(coord, region);
        });
    }

    private static Job job(String name, Job.Priority priority, Consumer<Job> code) {
        Job job = new Job() {
            @Override public void code() { code.accept(this); }
        };
        job.name        = name;
        job.priority    = priority;
        job.background  = true;
        job.cancelToken = new CancelToken();
        return job;
    }

    /** Cancels and drops the unwanted jobs, except failed ones. */
    private static <K> void cancel(Map<K, Job> jobs, Predicate<K> unwanted) {
        for (Iterator<Map.Entry<K, Job>> i = jobs.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<K, Job> entry = i.next();
            Job job = entry.getValue();
            if (!unwanted.test(entry.getKey()) || job.getStatus() == Job.Status.FAILED) continue;
            job.cancelToken.cancel();
            i.remove();
        }
    }
}
