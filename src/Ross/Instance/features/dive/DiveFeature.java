package Ross.Instance.features.dive;

import Ross.Instance.features.terrain.FarLandFeature;
import Ross.Instance.features.terrain.TerrainFeature;
import Ross.Modules.Job;
import Ross.Modules.made.MadeStore;
import Ross.Modules.nest.Nest;
import Ross.Modules.nest.NestSize;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.Staged;
import Ross.Modules.view.Arrival;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.view.Led;
import Ross.Modules.view.Sequence;
import Ross.Modules.view.Tick;
import Ross.Modules.view.WorldView;
import Ross.Modules.world.terrain.LandingPlace;
import Ross.Modules.world.terrain.far.FarLand;
import Ross.Modules.world.terrain.stream.Anchor;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * The way down from the edge of space to the nest and into an egg, which any overworld can play. It takes the tree with the nest, all the land
 * around it, which then stays loaded, and the land beyond. What of these is there already is not made again. The nest is there from then on.
 */
public final class DiveFeature implements SceneFeature, Staged {

    /** Shares of the whole that finding the nest counts for, and the land around it. The land beyond is the rest. */
    private static final float FINDING = .05f, AROUND = .55f;

    private final MadeStore                               shared;
    private final TerrainFeature                          ground;
    private final FarLandFeature                          beyond;
    private final Function<BooleanSupplier, LandingPlace> find;
    private final NestRenderer                            nest = new NestRenderer(this::nest);

    /** Written by the job that finds it. */
    private volatile LandingPlace landing;
    private Job  finding;
    // null until its land is asked for
    private Arrival dive;
    private Anchor  tree;
    /** Where it was played, or null if it never was. */
    private volatile WorldView view;
    private boolean wasDown;

    /**
     * @param shared  by all worlds, which keeps the textures
     * @param landing where it leads to, or null if that is not known yet
     * @param find    looks for that on a worker, given what turns true once it is no longer wanted
     */
    public DiveFeature(MadeStore shared, TerrainFeature ground, FarLandFeature beyond, LandingPlace landing, Function<BooleanSupplier, LandingPlace> find) {
        this.shared  = shared;
        this.ground  = ground;
        this.beyond  = beyond;
        this.landing = landing;
        this.find    = find;
    }

    @Override public Staged staged() { return this; }

    @Override public RenderFeature renderer() { return nest; }

    @Override public void load(FeatureLoader loader) { nest.load(loader, shared); }

    /** B changes how large the nest is. */
    @Override
    public List<Job> update(Tick tick) {
        boolean down = tick.input().isKeyDown(GLFW.GLFW_KEY_B);
        if (down && !wasDown) NestSize.change();
        wasDown = down;
        return List.of();
    }

    private Nest nest() {
        LandingPlace landing = this.landing;
        return landing == null ? null : landing.nest();
    }

    @Override
    public List<Job> getReady() {
        if (dive != null) return List.of();
        LandingPlace place = landing;
        if (place != null) {
            dive = new Arrival(place.nest(), place.seaward());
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
        finding.name       = "dive:find a nest";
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
        return view.preview(dive.moving(), share * Arrival.SECONDS, dive.centre(), FarLand.REACH, aspect);
    }

    @Override
    public void begin(WorldView view, boolean moving) {
        this.view = view;
        view.lead(new Led(new Sequence(Arrival.SECONDS), moving ? dive.moving() : dive, dive.centre()), FarLand.REACH);
        beyond.show();
    }

    /** How black the picture is to be now, 0 to 1. From any thread. */
    public double black() {
        WorldView view     = this.view;
        Sequence  sequence = view == null ? null : view.sequence();
        return sequence == null ? 0 : Arrival.black(sequence.shown());
    }

    /** Whether it is on its way, so that nothing is to be shown over it. From any thread. */
    public boolean isPlaying() {
        WorldView view = this.view;
        return view != null && view.isLed();
    }
}
