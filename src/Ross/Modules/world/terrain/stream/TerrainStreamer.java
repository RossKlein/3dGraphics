package Ross.Modules.world.terrain.stream;

import Ross.Modules.CancelToken;
import Ross.Modules.Job;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.placement.Scatter;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.tile.TerrainTile;
import Ross.Modules.world.terrain.tile.TileKey;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Keeps the ground around some {@link Anchor}s in a {@link TerrainStore}: decides which regions, tiles and squares of what is
 * strewn over the ground they need, creates the background jobs that make the missing ones, cancels those no longer
 * wanted, and forgets old ground. It does not know what the anchors are for. Used by one thread at a time; its jobs run on workers.
 *
 * <p>The first anchor is the most urgent, as that of the player is. Its jobs are all given out at once, in the order they are needed. As jobs
 * of the same priority run in the order they came, the other anchors get only a few at a time, or the first would wait for them.
 *
 * <p>A job that fails is made again after each of the {@link #RETRY_AFTER}, and then no more. The ground follows from the
 * seed, so that helps only if something passing was to blame, such as a lack of memory.
 */
public final class TerrainStreamer {

    /** Side of the squares, in metres, between which an anchor has to move before the ground it wants is worked out anew. */
    private static final double SQUARE = RegionCoord.CELL_SIZE;

    /** Steps wanted beyond a ring on each side. More than a ring can move while its anchor stays in one square. */
    private static final int LEAD = 32;

    /** How many tiles outside the wanted rectangle a job survives, and a finished tile. Stops churn at its edge. */
    private static final int JOB_SLACK = 1, TILE_SLACK = 2;

    /** Metres beyond the reach of its layer that a square is wanted, so that it is there in time. */
    private static final double SQUARE_LEAD = 48;

    /** Further metres that a job for a square survives, and a finished square. */
    private static final double SQUARE_JOB_SLACK = 64, SQUARE_SLACK = 192;

    /** How far out the squares are that a world is not shown without. The rest arrive in the first seconds. */
    private static final double SQUARES_AT_START = 1000;

    /** Metres: layers seen from further than this make the outline of the land, and their squares go first. */
    private static final int OUTLINE_REACH = 2000;

    /** Nanoseconds after a first failure, and after a second, until the same is tried again. */
    private static final long[] RETRY_AFTER = { 1_000_000_000L, 5_000_000_000L };

    /** Jobs that may be under way at once for each anchor but the first. */
    private static final int AT_ONCE = 48;

    /** Nanoseconds from one look at whether all of an anchor's ground is there to the next. */
    private static final long LOOK_AGAIN_AFTER = 1_000_000_000L;

    /** The ground that one anchor wants, from the square on that it was in when this was made. */
    private final class Place {
        final Anchor           anchor;
        final double           x, z;
        final Window[]         windows = new Window[World.LOD_COUNT];
        /** Nearest first in each layer. */
        final List<SquareKey>  squares = new ArrayList<>();
        final Set<RegionCoord> regions = new HashSet<>();
        /** What no job was looked for yet, each a {@link TileKey} or a {@link SquareKey}, and the jobs that are under way. */
        final Deque<Object>    missing = new ArrayDeque<>();
        final List<Job>        making  = new ArrayList<>();
        final int all;
        /** Whether all of it is there, which it then stays, and when to look again if not. */
        boolean whole;
        long    lookAt = clock.getAsLong();

        /** @param horizon metres beyond which no squares are wanted */
        Place(Anchor anchor, double horizon) {
            this.anchor = anchor;
            this.x      = anchor.x();
            this.z      = anchor.z();
            int tiles = 0;
            for (int level = 0; level < World.LOD_COUNT; level++) {
                Window w = windows[level] = Window.around(level, x, z);
                regions.addAll(touching(new TileKey(level, w.minX, w.minZ), new TileKey(level, w.maxX, w.maxZ)));
                tiles += (w.maxX - w.minX + 1) * (w.maxZ - w.minZ + 1);
            }
            for (Scatter scatter : pipeline.scatters) {
                for (Layer layer : scatter.layers()) {
                    List<SquareKey> keys = squares(layer, x, z, Math.min(layer.reach() + SQUARE_LEAD, horizon));
                    for (SquareKey key : keys) regions.addAll(touching(key, scatter.margin()));
                    squares.addAll(keys);
                }
            }
            all = tiles + squares.size();
        }

        boolean isAround(Anchor at) {
            return Math.floor(x / SQUARE) == Math.floor(at.x() / SQUARE) && Math.floor(z / SQUARE) == Math.floor(at.z() / SQUARE);
        }

        boolean wants(TileKey key, int slack) { return windows[key.level()].contains(key, slack); }

        boolean wants(SquareKey key, double slack) { return distance(key, x, z) <= key.layer().reach() + SQUARE_LEAD + slack; }

        /** @param key of a region, a tile or a square */
        boolean needs(Object key) {
            if (key instanceof TileKey tile)     return wants(tile, 0);
            if (key instanceof SquareKey square) return wants(square, 0);
            return key instanceof RegionCoord region && regions.contains(region);
        }

        /** Lists what is not there: coarse tiles first, as they cover the most, and what stands on them last. */
        void look() {
            missing.clear();
            for (int level = World.LOD_COUNT - 1; level >= 0; level--) {
                Window        w    = windows[level];
                List<TileKey> keys = new ArrayList<>();
                for (int tz = w.minZ; tz <= w.maxZ; tz++) {
                    for (int tx = w.minX; tx <= w.maxX; tx++) {
                        TileKey key = new TileKey(level, tx, tz);
                        if (store.tile(key) == null) keys.add(key);
                    }
                }
                keys.sort(Comparator.comparingDouble(key -> {
                    double width = TileKey.SAMPLES * (double) key.spacing();
                    double dx    = (key.x() + 0.5) * width - x;
                    double dz    = (key.z() + 0.5) * width - z;
                    return dx * dx + dz * dz;
                }));
                missing.addAll(keys);
            }
            for (SquareKey key : squares) if (store.square(key) == null) missing.add(key);
        }

        /** Once nothing is left to do for it, looks whether that has made all of it: some may have failed or been cancelled. */
        void settle(long now) {
            making.removeIf(job -> job.getStatus().isFinished());
            if (whole || !missing.isEmpty() || !making.isEmpty() || now - lookAt < 0) return;
            look();
            whole  = missing.isEmpty();
            lookAt = now + LOOK_AGAIN_AFTER;
        }
    }
    /** How often something has failed. */
    private static final class Failure {
        Job  job;       // the last that did
        int  count;
        long retryAt;
    }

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
    private final LongSupplier    clock;    // nanoseconds

    private final Map<RegionCoord, Job> regionJobs = new HashMap<>();
    private final Map<TileKey, Job>     tileJobs   = new HashMap<>();
    private final Map<SquareKey, Job>   squareJobs = new HashMap<>();

    /** By the key of the region, tile or square, until it is made after all. */
    private final Map<Object, Failure> failures = new HashMap<>();

    /** One for each anchor, in their order. */
    private final List<Place> places = new ArrayList<>();

    public TerrainStreamer(TerrainPipeline pipeline, TerrainStore store) {
        this(pipeline, store, System::nanoTime);
    }

    TerrainStreamer(TerrainPipeline pipeline, TerrainStore store, LongSupplier clock) {
        this.pipeline = pipeline;
        this.store    = store;
        this.clock    = clock;
    }

    /**
     * Call every tick.
     *
     * @param anchors all there are now, the most urgent first. Ground that none of them wants is forgotten
     * @return new jobs to submit, in this order; all are {@link Job#background}
     */
    public List<Job> update(List<Anchor> anchors) {
        long    now     = clock.getAsLong();
        boolean again   = anyToAskAgain(now);
        boolean changed = follow(anchors);
        if (again || changed) {
            dropFinished(now);
            forget();
        }
        if (again) for (Place place : places) if (!place.whole) place.look();
        for (Place place : places) place.settle(now);
        return newJobs(now);
    }

    /**
     * Like {@link #update}, but with only the nearer squares, for the jobs a world waits for before it is shown. The next
     * update asks for the rest.
     */
    public List<Job> start(Anchor anchor) {
        long  now   = clock.getAsLong();
        Place place = new Place(anchor, SQUARES_AT_START);
        place.look();
        places.clear();
        places.add(place);
        List<Job> jobs = newJobs(now);
        places.clear();
        return jobs;
    }

    /** How much of the ground around an anchor is there, 0 to 1. */
    public float made(Anchor anchor) {
        Place place = placeOf(anchor);
        if (place == null) return 0;
        return place.whole ? 1 : Math.min(.99f, 1 - (place.missing.size() + place.making.size()) / (float) place.all);
    }

    /** Whether some of that was given up, so that it will never all be there. */
    public boolean failed(Anchor anchor) {
        Place place = placeOf(anchor);
        return place != null && failures.entrySet().stream()
                .anyMatch(failure -> failure.getValue().count > RETRY_AFTER.length && place.needs(failure.getKey()));
    }

    /** The last, if there are several: the first of them may move on. */
    private Place placeOf(Anchor anchor) {
        for (int i = places.size() - 1; i >= 0; i--) if (places.get(i).anchor.equals(anchor)) return places.get(i);
        return null;
    }

    /** Works out anew what the anchors want that have moved. Returns whether any has, or whether there are more or fewer. */
    private boolean follow(List<Anchor> anchors) {
        boolean changed = places.size() != anchors.size();
        while (places.size() > anchors.size()) places.remove(places.size() - 1);
        for (int i = 0; i < anchors.size(); i++) {
            if (i < places.size() && places.get(i).isAround(anchors.get(i))) continue;
            Place place = new Place(anchors.get(i), Double.MAX_VALUE);
            place.look();
            if (i < places.size()) places.set(i, place); else places.add(place);
            changed = true;
        }
        return changed;
    }

    /** Cancels jobs and drops ground that no anchor wants any more. */
    private void forget() {
        Set<RegionCoord> needed = new HashSet<>();
        for (Place place : places) needed.addAll(place.regions);
        // Cancelling comes before forgetting: the jobs for tiles and squares rely on that order.
        cancel(tileJobs, key -> !wanted(key, JOB_SLACK));
        cancel(squareJobs, key -> !wanted(key, SQUARE_JOB_SLACK));
        cancel(regionJobs, coord -> !needed.contains(coord));
        store.tiles.keySet().removeIf(key -> !wanted(key, TILE_SLACK));
        store.squares.keySet().removeIf(key -> !wanted(key, SQUARE_SLACK));
        store.regions.keySet().removeIf(coord -> needed.stream().noneMatch(
                n -> Math.abs(n.x() - coord.x()) <= 1 && Math.abs(n.z() - coord.z()) <= 1));
    }

    private boolean wanted(TileKey key, int slack) {
        for (Place place : places) if (place.wants(key, slack)) return true;
        return false;
    }

    private boolean wanted(SquareKey key, double slack) {
        for (Place place : places) if (place.wants(key, slack)) return true;
        return false;
    }

    /** Jobs for what is missing, as many as each place may have: first those for new regions, as the others wait for them. */
    private List<Job> newJobs(long now) {
        if (places.stream().allMatch(place -> place.missing.isEmpty())) return List.of();
        dropFinished(now);
        List<Job> regions = new ArrayList<>(), made = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            Place place = places.get(i);
            int   most  = i == 0 ? Integer.MAX_VALUE : AT_ONCE;
            while (place.making.size() < most && !place.missing.isEmpty()) {
                Object key = place.missing.poll();
                Job    job = key instanceof TileKey tile ? jobFor(tile, regions, made) : jobFor((SquareKey) key, regions, made);
                if (job != null) place.making.add(job);
            }
        }
        regions.addAll(made);
        return regions;
    }

    /** The job that makes it, which goes into {@code made} if it is new. Null if it is there by now, or cannot be made. */
    private Job jobFor(TileKey key, List<Job> regions, List<Job> made) {
        if (store.tile(key) != null) return null;
        return tracked(tileJobs, key, made, () -> tileJob(key, regions));
    }

    private Job jobFor(SquareKey key, List<Job> regions, List<Job> made) {
        if (store.square(key) != null) return null;
        return tracked(squareJobs, key, made, () -> {
            for (Scatter scatter : pipeline.scatters) {
                if (scatter.layers().contains(key.layer())) return squareJob(scatter, key, touching(key, scatter.margin()), regions);
            }
            throw new IllegalStateException("Nobody strews " + key);
        });
    }

    private static <K> Job tracked(Map<K, Job> jobs, K key, List<Job> made, Supplier<Job> make) {
        Job job = jobs.get(key);
        if (job != null) return job;
        job = make.get();
        if (job == null) return null;
        jobs.put(key, job);
        made.add(job);
        return job;
    }
    /** Whether a tracked job was cancelled from outside, or failed a while ago, so that its ground may be missing. */
    private boolean anyToAskAgain(long now) {
        return Stream.of(regionJobs, tileJobs, squareJobs).flatMap(jobs -> jobs.entrySet().stream())
                .anyMatch(entry -> entry.getValue().getStatus() == Job.Status.CANCELLED
                        || isRetryDue(entry.getKey(), entry.getValue(), now));
    }

    private void dropFinished(long now) {
        dropFinished(regionJobs, now);
        dropFinished(tileJobs, now);
        dropFinished(squareJobs, now);
    }

    /** Failed jobs stay until it is time to try again, so that they are not made again before. */
    private void dropFinished(Map<?, Job> jobs, long now) {
        jobs.entrySet().removeIf(entry -> {
            Job.Status status = entry.getValue().getStatus();
            if (status == Job.Status.DONE) failures.remove(entry.getKey());
            return status == Job.Status.DONE || status == Job.Status.CANCELLED
                    || isRetryDue(entry.getKey(), entry.getValue(), now);
        });
    }
    /** Whether the job has failed and it is time for another. Counts the failure when it first sees it. */
    private boolean isRetryDue(Object key, Job job, long now) {
        if (job.getStatus() != Job.Status.FAILED) return false;
        Failure failure = failures.computeIfAbsent(key, k -> new Failure());
        if (failure.job != job) {
            failure.job = job;
            failure.count++;
            if (failure.count <= RETRY_AFTER.length) {
                failure.retryAt = now + RETRY_AFTER[failure.count - 1];
            } else {
                System.err.println("[Terrain] Gave up on '" + job.name + "' after " + failure.count + " tries");
            }
        }
        return failure.count <= RETRY_AFTER.length && now - failure.retryAt >= 0;
    }

    /** The squares of one layer that have any point within {@code radius} metres, nearest first. */
    private static List<SquareKey> squares(Layer layer, double x, double z, double radius) {
        List<SquareKey> keys = new ArrayList<>();
        double side = layer.tile();
        int fromZ = (int) Math.floor((z - radius) / side), toZ = (int) Math.floor((z + radius) / side);
        int fromX = (int) Math.floor((x - radius) / side), toX = (int) Math.floor((x + radius) / side);
        for (int tz = fromZ; tz <= toZ; tz++) {
            for (int tx = fromX; tx <= toX; tx++) {
                SquareKey key = new SquareKey(layer, tx, tz);
                if (distance(key, x, z) <= radius) keys.add(key);
            }
        }
        keys.sort(Comparator.comparingDouble(key -> Math.hypot(key.minX() + side / 2 - x, key.minZ() + side / 2 - z)));
        return keys;
    }

    /** Metres from a position to the nearest point of a square. */
    private static double distance(SquareKey key, double x, double z) {
        double side = key.layer().tile();
        return Math.hypot(Math.max(0, Math.max(key.minX() - x, x - key.minX() - side)),
                          Math.max(0, Math.max(key.minZ() - z, z - key.minZ() - side)));
    }

    /** The regions that filling a square may ask for. */
    private static List<RegionCoord> touching(SquareKey key, double margin) {
        double side = key.layer().tile();
        return regions(key.minX() - margin, key.minZ() - margin, key.minX() + side + margin, key.minZ() + side + margin);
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
        // be the last to become so. All come before what stands on them: there are few, and nobody is to see the ground
        // under the camera wait for thousands of squares of trees far away.
        Job.Priority priority = key.level() >= World.LOD_COUNT - 2 ? Job.Priority.HIGH : Job.Priority.NORMAL;
        return onRegions("terrain:tile " + key.level() + " " + key.x() + "," + key.z(), priority,
                touching(key, key), newRegions, (self, near) -> {
                    TerrainTile tile = pipeline.tile(key, near);
                    if (!self.isCancelled()) store.tiles.put(key, tile);
                });
    }

    /** As {@link #tileJob}, for a square of what is strewn over the ground. */
    private Job squareJob(Scatter scatter, SquareKey key, List<RegionCoord> coords, List<Job> newRegions) {
        Job.Priority priority = key.layer().reach() > OUTLINE_REACH ? Job.Priority.LOW : Job.Priority.IDLE;
        return onRegions("terrain:" + scatter.name() + " " + key.layer() + " " + key.x() + "," + key.z(), priority, coords,
                newRegions, (self, near) -> {
                    Square square = scatter.place(key, near, self::isCancelled);
                    if (square != null && !self.isCancelled()) store.squares.put(key, square);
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
