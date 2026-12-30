package Ross.Instance.features.terrain;

import Ross.Modules.Job;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.view.Tick;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.far.FarLand;
import Ross.Modules.world.terrain.far.FarPiece;
import Ross.Modules.world.terrain.region.RegionCoord;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Has the land go on beyond the rings of the ground, for whoever sees it from high up. There is none until it is asked for by {@link #make},
 * and it is not seen before {@link #show}. All but the drawing is for the update thread.
 */
public final class FarLandFeature implements SceneFeature {

    /** Pieces that are made at once. Each takes most of a second, and the ground around the camera needs the workers too. */
    private static final int AT_ONCE = 3;

    private final MadeStore       world;
    private final TerrainPipeline pipeline;
    private final long            seed;
    private final FarLandRenderer renderer;

    private final Deque<Job> left   = new ArrayDeque<>();
    private final List<Job>  making = new ArrayList<>();
    private int     all;
    private boolean failed;

    FarLandFeature(MadeStore world, TerrainPipeline pipeline, long seed, TerrainRenderer ground) {
        this.world    = world;
        this.pipeline = pipeline;
        this.seed     = seed;
        this.renderer = new FarLandRenderer(ground);
    }

    @Override public RenderFeature renderer() { return renderer; }

    /** Begins to make it around a place, in the ticks to come. Once only. */
    public void make(Vec3f around) {
        FarLand   land   = new FarLand(around.x(), around.z());
        List<Job> pieces = new ArrayList<>();
        for (RegionCoord where : land.regions()) {
            Job piece = new Job() {
                @Override public void code() {
                    FarPiece made = world.get(new FarPiece.Made(pipeline, seed, where), this::isCancelled);
                    if (made != null) land.put(where, made);
                }
            };
            piece.name       = "far land:" + where.x() + "," + where.z();
            piece.priority   = Job.Priority.IDLE;
            piece.background = true;
            pieces.add(piece);
        }
        left.addAll(pieces);
        // A strip at a time, so that no frame waits for all of it.
        for (int strip = 0; strip < FarLandRenderer.STRIPS; strip++) {
            int which = strip;
            Job upload = new Job() {
                @Override public void code() { renderer.upload(land, which); }
            };
            upload.name     = "far land:upload";
            upload.glThread = true;
            upload.dependsOn.addAll(pieces);
            left.add(upload);
        }
        all = left.size();
    }

    @Override
    public List<Job> update(Tick tick) {
        for (Job job : making) {
            Job.Status status = job.getStatus();
            if (status == Job.Status.FAILED || status == Job.Status.CANCELLED) failed = true;
        }
        making.removeIf(job -> job.getStatus().isFinished());
        if (left.isEmpty() || failed) return List.of();
        List<Job> more = new ArrayList<>();
        // The uploads come last and wait by themselves for the pieces that are still being made.
        while (!left.isEmpty() && making.size() < AT_ONCE) {
            Job job = left.poll();
            making.add(job);
            more.add(job);
        }
        return more;
    }

    /** How much of it is there, 0 to 1. */
    public float made() { return all == 0 ? 0 : 1 - (left.size() + making.size()) / (float) all; }

    /** Whether it never will be. */
    public boolean failed() { return failed; }

    /** Has it seen from now on. */
    public void show() { renderer.show(); }
}
