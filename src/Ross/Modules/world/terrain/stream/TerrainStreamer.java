package Ross.Modules.world.terrain.stream;

import Ross.Modules.CancelToken;
import Ross.Modules.Job;
import Ross.Modules.rock.RockSize;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.placement.RockKey;
import Ross.Modules.world.terrain.placement.RockPlacer;
import Ross.Modules.world.terrain.placement.RockTile;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Keeps the ground around the camera in a {@link TerrainStore}: decides which regions, tiles and squares of rocks are
 * needed, creates the background jobs that make the missing ones, cancels those no longer wanted, and forgets old
 * ground. Used by one
 * thread at a time; its jobs run on workers.
 */
public final class TerrainStreamer {

    /** Side of the squares, in metres, between which the camera has to move before the wanted ground is worked out. */
    private static final double SQUARE = RegionCoord.CELL_SIZE;

    /** Steps wanted beyond a ring on each side. More than a ring can move while the camera stays in one square. */
    private static final int LEAD = 32;

    /** How many tiles outside the wanted rectangle a job survives, and a finished tile. Stops churn at its edge. */
    private static final int JOB_SLACK = 1, TILE_SLACK = 2;

    /** Metres beyond the reach of its size that a square of rocks is wanted, so that it is there in time. */
    private static final double ROCK_LEAD = 48;

    /** Further metres that a job for rocks survives, and a finished square. */
    private static final double ROCK_JOB_SLACK = 64, ROCK_SLACK = 192;

    /** How far out the rocks are that a world is not shown without. The rest arrive in the first seconds. */
    private static final double ROCKS_AT_START = 1000;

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

    private final TerrainPipeline pipeline;
    private final TerrainStore    store;

    private final Map<RegionCoord, Job> regionJobs = new HashMap<>();
    private final Map<TileKey, Job>     tileJobs   = new HashMap<>();
    private final Map<RockKey, Job>     rockJobs   = new HashMap<>();

    private double squareX = Double.NaN, squareZ = Double.NaN;

    public TerrainStreamer(TerrainPipeline pipeline, TerrainStore store) {
        this.pipeline = pipeline;
        this.store    = store;
    }

    /**
     * Call every tick.
     *
     * @param x camera position in metres
     * @param z camera position in metres
     * @return new jobs to submit, in this order; all are {@link Job#background}
     */
    public List<Job> update(double x, double z) {
        return update(x, z, Double.MAX_VALUE);
    }

    /**
     * Like {@link #update}, but with only the nearer rocks, for the jobs a world waits for before it is shown. The next
     * update asks for the rest.
     */
    public List<Job> start(double x, double z) {
        List<Job> jobs = update(x, z, ROCKS_AT_START);
        squareX = Double.NaN;
        return jobs;
    }

    private List<Job> update(double x, double z, double rockHorizon) {
        double sx = Math.floor(x / SQUARE);
        double sz = Math.floor(z / SQUARE);
        if (sx == squareX && sz == squareZ && !anyCancelled()) return List.of();
        squareX = sx;
        squareZ = sz;

        // FAILED jobs stay, so that they are not made again.
        Predicate<Job> over = job -> job.getStatus() == Job.Status.DONE || job.getStatus() == Job.Status.CANCELLED;
        regionJobs.values().removeIf(over);
        tileJobs.values().removeIf(over);
        rockJobs.values().removeIf(over);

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

        // Huge ones first, as they make the outline of the land.
        for (RockSize size : RockSize.values()) {
            for (RockKey key : squares(size, x, z, Math.min(size.reach + ROCK_LEAD, rockHorizon))) {
                List<RegionCoord> coords = touching(key);
                needed.addAll(coords);
                if (store.rocks(key) != null || rockJobs.containsKey(key)) continue;
                Job job = rockJob(key, coords, regions);
                if (job != null) {
                    rockJobs.put(key, job);
                    tiles.add(job);
                }
            }
        }

        // Cancelling comes before forgetting: the jobs for tiles and rocks rely on that order.
        cancel(tileJobs, key -> !windows[key.level()].contains(key, JOB_SLACK));
        cancel(rockJobs, key -> distance(key, x, z) > key.size().reach + ROCK_LEAD + ROCK_JOB_SLACK);
        cancel(regionJobs, coord -> !needed.contains(coord));
        store.tiles.keySet().removeIf(key -> !windows[key.level()].contains(key, TILE_SLACK));
        store.rocks.keySet().removeIf(key -> distance(key, x, z) > key.size().reach + ROCK_LEAD + ROCK_SLACK);
        store.regions.keySet().removeIf(coord -> needed.stream().noneMatch(
                n -> Math.abs(n.x() - coord.x()) <= 1 && Math.abs(n.z() - coord.z()) <= 1));

        regions.addAll(tiles);
        return regions;
    }

    /** Whether a tracked job was cancelled from outside, so that its ground may have to be asked for again. */
    private boolean anyCancelled() {
        return Stream.of(regionJobs, tileJobs, rockJobs).flatMap(jobs -> jobs.values().stream())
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

    /** The squares of one size that have any point within {@code radius} metres, nearest first. */
    private static List<RockKey> squares(RockSize size, double x, double z, double radius) {
        List<RockKey> keys = new ArrayList<>();
        int fromZ = (int) Math.floor((z - radius) / size.tile), toZ = (int) Math.floor((z + radius) / size.tile);
        int fromX = (int) Math.floor((x - radius) / size.tile), toX = (int) Math.floor((x + radius) / size.tile);
        for (int tz = fromZ; tz <= toZ; tz++) {
            for (int tx = fromX; tx <= toX; tx++) {
                RockKey key = new RockKey(size, tx, tz);
                if (distance(key, x, z) <= radius) keys.add(key);
            }
        }
        keys.sort(Comparator.comparingDouble(key -> Math.hypot(key.minX() + size.tile / 2.0 - x,
                                                               key.minZ() + size.tile / 2.0 - z)));
        return keys;
    }

    /** Metres from a position to the nearest point of a square. */
    private static double distance(RockKey key, double x, double z) {
        double side = key.size().tile;
        return Math.hypot(Math.max(0, Math.max(key.minX() - x, x - key.minX() - side)),
                          Math.max(0, Math.max(key.minZ() - z, z - key.minZ() - side)));
    }

    /** The regions that placing the rocks of a square may ask for. */
    private static List<RegionCoord> touching(RockKey key) {
        double side = key.size().tile;
        return regions(key.minX() - RockPlacer.MARGIN, key.minZ() - RockPlacer.MARGIN,
                       key.minX() + side + RockPlacer.MARGIN, key.minZ() + side + RockPlacer.MARGIN);
    }

    /** The regions the surface may ask for while filling the tiles of the rectangle between two of one level. */
    private static List<RegionCoord> touching(TileKey first, TileKey last) {
        double width = TileKey.SAMPLES * (double) first.spacing();
        return regions(first.x() * width - Surface.MARGIN, first.z() * width - Surface.MARGIN,
                       (last.x() + 1) * width + Surface.MARGIN, (last.z() + 1) * width + Surface.MARGIN);
    }

    /** The regions under a rectangle of world positions. */
    private static List<RegionCoord> regions(double minX, double minZ, double maxX, double maxZ) {
        RegionCoord from = RegionCoord.at(minX, minZ);
        RegionCoord to   = RegionCoord.at(maxX, maxZ);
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
        // By priority, because within one the scheduler goes by when a job became ready, and a coarse tile can
        // be the last to become so.
        Job.Priority priority = key.level() >= World.LOD_COUNT - 2 ? Job.Priority.HIGH
                              : key.level() >= 2                   ? Job.Priority.NORMAL
                              : Job.Priority.LOW;
        return onRegions("terrain:tile " + key.level() + " " + key.x() + "," + key.z(), priority,
                touching(key, key), newRegions, (self, near) -> {
                    TerrainTile tile = pipeline.tile(key, near);
                    if (!self.isCancelled()) store.tiles.put(key, tile);
                });
    }

    /** As {@link #tileJob}, for a square of rocks. Huge rocks show from furthest away, so they come first. */
    private Job rockJob(RockKey key, List<RegionCoord> coords, List<Job> newRegions) {
        Job.Priority priority = key.size() == RockSize.HUGE ? Job.Priority.NORMAL : Job.Priority.LOW;
        return onRegions("terrain:rocks " + key.size() + " " + key.x() + "," + key.z(), priority, coords, newRegions,
                (self, near) -> {
                    RockTile rocks = pipeline.rocks(key, near, self::isCancelled);
                    if (rocks != null && !self.isCancelled()) store.rocks.put(key, rocks);
                });
    }

    /** A job that reads regions and so has to wait for them, or null if one of them has failed. */
    private Job onRegions(String name, Job.Priority priority, List<RegionCoord> coords, List<Job> newRegions,
                          BiConsumer<Job, Regions> code) {
        List<Job> waitFor = new ArrayList<>();
        for (RegionCoord coord : coords) {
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

        Job job = job(name, priority, self -> {
            // Held here, so that the streamer forgetting a region cannot take it away while it is read. It only
            // forgets one that this job needs after cancelling the job.
            Map<RegionCoord, Region> near = new HashMap<>();
            for (RegionCoord coord : coords) near.put(coord, store.at(coord));
            if (!self.isCancelled()) code.accept(self, near::get);
        });
        job.dependsOn.addAll(waitFor);
        return job;
    }

    private Job regionJob(RegionCoord coord) {
        return job("terrain:region " + coord.x() + "," + coord.z(), Job.Priority.HIGH, self -> {
            Region region = pipeline.region(coord, self::isCancelled);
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
