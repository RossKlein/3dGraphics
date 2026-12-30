package Ross.Instance.features.dive;

import Ross.Instance.features.terrain.FarLandFeature;
import Ross.Instance.features.terrain.TerrainFeature;
import Ross.Modules.Job;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.Staged;
import Ross.Modules.view.Dive;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Led;
import Ross.Modules.view.Sequence;
import Ross.Modules.view.WorldView;
import Ross.Modules.world.terrain.LandingPlace;
import Ross.Modules.world.terrain.far.FarLand;
import Ross.Modules.world.terrain.stream.Anchor;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * The way down from the edge of space to a tree, which any overworld can play. It takes that tree, all the land around it, which then stays
 * loaded, and the land beyond. What of these is there already is not made again.
 */
public final class DiveFeature implements SceneFeature, Staged {

    /** Shares of the whole that finding the tree counts for, and the land around it. The land beyond is the rest. */
    private static final float FINDING = .05f, AROUND = .55f;

    private final TerrainFeature                          ground;
    private final FarLandFeature                          beyond;
    private final Function<BooleanSupplier, LandingPlace> find;

    /** Written by the job that finds it. */
    private volatile LandingPlace landing;
    private Job  finding;
    // null until its land is asked for
    private Dive   dive;
    private Anchor tree;
    /** Where it was played, or null if it never was. */
    private volatile WorldView view;

    /**
     * @param landing where it leads to, or null if that is not known yet
     * @param find    looks for that on a worker, given what turns true once it is no longer wanted
     */
    public DiveFeature(TerrainFeature ground, FarLandFeature beyond, LandingPlace landing, Function<BooleanSupplier, LandingPlace> find) {
        this.ground  = ground;
        this.beyond  = beyond;
        this.landing = landing;
        this.find    = find;
    }

    @Override public Staged staged() { return this; }

    @Override
    public List<Job> getReady() {
        if (dive != null) return List.of();
        LandingPlace place = landing;
        if (place != null) {
            dive = new Dive(place.top(), place.seaward());
            // Both go on with it in the ticks to come.
            tree = Anchor.at(dive.centre());
            ground.hold(tree);
            beyond.make(dive.centre());
            return List.of();
        }
        if (finding != null) return List.of();
        finding = new Job() {
            @Override public void code() { landing = find.apply(this::isCancelled); }
        };
        finding.name       = "dive:find a tree";
        finding.background = true;
        return List.of(finding);
    }

    @Override
    public float ready() {
        if (dive == null) return 0;
        float around = ground.made(tree), far = beyond.made();
        return around >= 1 && far >= 1 ? 1 : Math.min(.99f, FINDING + AROUND * around + (1 - FINDING - AROUND) * far);
    }

    @Override
    public boolean failed() {
        // In this order, as it is found before the job ends.
        return tree != null && ground.failed(tree) || beyond.failed() || finding != null && finding.getStatus().isFinished() && landing == null;
    }

    @Override
    public FrameSnapshot rehearse(WorldView view, double share, float aspect) {
        beyond.show();
        return view.preview(dive.moving(), share * Dive.SECONDS, dive.centre(), FarLand.REACH, aspect);
    }

    @Override
    public void begin(WorldView view, boolean moving) {
        this.view = view;
        view.lead(new Led(new Sequence(Dive.SECONDS), moving ? dive.moving() : dive, dive.centre()), FarLand.REACH);
        beyond.show();
    }

    /** Whether it is on its way, so that nothing is to be shown over it. From any thread. */
    public boolean isPlaying() {
        WorldView view = this.view;
        return view != null && view.isLed();
    }
}
