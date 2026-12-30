package Ross.Instance.features.trees;

import Ross.Modules.Job;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.physics.Colliders;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.scatter.Squares;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.tree.Detail;
import Ross.Modules.tree.Species;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeGallery;
import Ross.Modules.tree.TreeSquare;
import Ross.Modules.view.Tick;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The trees of a world: grows their shapes while it loads, and draws the copies in the squares that are finished. Or a
 * square kilometre of old jungle on level ground, to see how it looks and what it costs.
 */
public final class ForestFeature implements SceneFeature {

    private final ForestRenderer renderer;
    private final Versions.Key   key = new Versions.Key();
    private final TreePhysics    physics;
    private final MadeStore      shared;
    private final boolean        level;

    /**
     * @param shared  by all worlds, which keeps the textures
     * @param squares where the trees stand
     */
    public ForestFeature(MadeStore shared, Squares squares) {
        this(shared, squares, false);
    }

    private ForestFeature(MadeStore shared, Squares squares, boolean level) {
        this.shared   = shared;
        this.renderer = new ForestRenderer(squares);
        this.physics  = new TreePhysics(squares);
        this.level    = level;
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override public PhysicsFeature<?> physics() { return physics; }

    @Override
    public List<Job> update(Tick tick) {
        key.update(tick);
        return List.of();
    }

    @Override
    public void load(FeatureLoader loader) {
        renderer.textures().load(loader, shared);
        if (level) loader.load("forest:ground", cancelled -> TreeGallery.ground(), renderer::uploadGround);
        for (int i = 0; i < Stand.SHAPES.size() && Colliders.possible(); i++) {
            int shape = i;
            loader.load("forest:solid-" + i, cancelled -> {
                physics.add(shape);
                return null;
            }, nothing -> { });
        }
        for (Detail detail : Detail.values()) {
            for (int i = 0; i < Stand.SHAPES.size(); i++) {
                int shape = i;
                loader.load("forest:" + detail + "-" + i,
                        cancelled -> ForestRenderer.Grown.of(Stand.SHAPES.get(shape).grow(detail), detail, level),
                        grown -> renderer.upload(shape, detail, grown));
            }
        }
    }

    // ---- The test forest ---------------------------------------------------

    private static final class Test {
        static final Stand STAND = new Stand(1, 1000, Stand.OLD_JUNGLE, Stand.oldJungle());

        static Squares squares() {
            Map<SquareKey, TreeSquare.Builder> builders = new HashMap<>();
            double side = TreeSquare.Trees.TREES.tile();
            int    number = 1;
            for (Stand.Tree tree : STAND.trees) {
                SquareKey key = new SquareKey(TreeSquare.Trees.TREES, (int) Math.floor(tree.x() / side), (int) Math.floor(tree.z() / side));
                Species species = Species.of(Stand.SHAPES.get(tree.shape()).habit());
                builders.computeIfAbsent(key, TreeSquare.Builder::new)
                        .add(tree.shape(), tree.x(), 0, tree.z(), tree.turn(), tree.wide(), tree.tall(), species.tone(tree.tint(), .5, .5, 1),
                                0, 0, 0, 0, 0, 1, number++);
            }
            Map<SquareKey, TreeSquare> squares = new HashMap<>();
            builders.forEach((key, builder) -> squares.put(key, builder.square()));
            return squares::get;
        }
    }

    public static ForestFeature test(MadeStore shared) { return new ForestFeature(shared, Test.squares(), true); }

    /** What the tree of the test forest nearest to a point is. */
    public static String nearest(Vec3f camera) {
        Stand.Tree best = null;
        double     least = Double.MAX_VALUE;
        for (Stand.Tree tree : Test.STAND.trees) {
            double away = Math.hypot(tree.x() - camera.x(), tree.z() - camera.z());
            if (away < least) {
                least = away;
                best  = tree;
            }
        }
        return best == null ? "" : Stand.SHAPES.get(best.shape()).habit().title;
    }
}