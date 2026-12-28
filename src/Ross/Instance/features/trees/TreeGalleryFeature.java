package Ross.Instance.features.trees;

import Ross.Instance.features.trees.TreeGalleryRenderer.Cover;
import Ross.Instance.features.trees.TreeGalleryRenderer.Piece;
import Ross.Instance.features.trees.TreeGalleryRenderer.Version;
import Ross.Modules.Job;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.Detail;
import Ross.Modules.tree.Growth;
import Ross.Modules.tree.JungleTree;
import Ross.Modules.tree.Palm;
import Ross.Modules.tree.PalmTree;
import Ross.Modules.tree.Species;
import Ross.Modules.tree.TreeGallery;
import Ross.Modules.tree.TreeMesh;
import Ross.Modules.view.Tick;

import java.util.ArrayList;
import java.util.List;

/** Where trees are developed: every bark on a pole with its leaves before it, behind them whole trees of five sizes, and
 *  before them a small forest of trees of every habit, and beyond it a grove of close trees in three versions. Palms stand at the right. */
public final class TreeGalleryFeature implements SceneFeature {

    /** Metres behind the poles from which on the trees are what is looked at. */
    private static final float BEHIND = 6f;
    /** And before them from which on it is the forest. */
    private static final float FOREST = 35f;
    /** Metres to the right from which on it is the palms, and how far before and behind the poles. */
    private static final float PALMS = 40f, PALMS_DEEP = 45f;
    /** And from which on it is the grove. */
    private static final float GROVE = 170f;

    private final Versions.Key key = new Versions.Key();

    private static final Cover GROUND = new Cover(null, 0x7D7458, 0, false);
    private static final Cover TILE   = new Cover(null, 0xD8D3C6, 0, true);

    private final TreeGalleryRenderer renderer = new TreeGalleryRenderer();
    private final MadeStore shared;

    /** @param shared by all worlds, which keeps the textures */
    public TreeGalleryFeature(MadeStore shared) {
        this.shared = shared;
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public List<Job> update(Tick tick) {
        key.update(tick);
        return List.of();
    }

    /** What the pole or the tree nearest to a point is. */
    public static String nearest(Vec3f camera) {
        int nearest = 0;
        if (camera.x() > PALMS && Math.abs(camera.z()) < PALMS_DEEP) {
            List<TreeGallery.PlantedPalm> palms = TreeGallery.PALMS;
            for (int i = 1; i < palms.size(); i++) {
                if (Math.hypot(palms.get(i).x() - camera.x(), palms.get(i).z() - camera.z())
                        < Math.hypot(palms.get(nearest).x() - camera.x(), palms.get(nearest).z() - camera.z())) nearest = i;
            }
            return palms.get(nearest).palm().title;
        }
        if (camera.z() > GROVE) {
            List<TreeGallery.Neighbour> grove = TreeGallery.GROVE;
            for (int i = 1; i < grove.size(); i++) {
                if (Math.hypot(grove.get(i).x() - camera.x(), grove.get(i).z() - camera.z())
                        < Math.hypot(grove.get(nearest).x() - camera.x(), grove.get(nearest).z() - camera.z())) nearest = i;
            }
            return grove.get(nearest).habit().title;
        }
        if (camera.z() > FOREST) {
            for (int i = 1; i < TreeGallery.FOREST.size(); i++) if (off(i, camera) < off(nearest, camera)) nearest = i;
            return TreeGallery.FOREST.get(nearest).habit().title;
        }
        if (camera.z() < -BEHIND) {
            for (int i = 1; i < TreeGallery.TREES.size(); i++) if (away(i, camera) < away(nearest, camera)) nearest = i;
            return "Tree " + (nearest + 1) + " of " + TreeGallery.TREES.size() + ", size " + (nearest / 2 + 1);
        }
        for (int i = 1; i < TreeGallery.PAIRS.size(); i++) {
            if (Math.abs(TreeGallery.place(i) - camera.x()) < Math.abs(TreeGallery.place(nearest) - camera.x())) nearest = i;
        }
        return TreeGallery.PAIRS.get(nearest).title();
    }

    private static double away(int tree, Vec3f camera) {
        return Math.hypot(TreeGallery.TREES.get(tree).x() - camera.x(), TreeGallery.TREES.get(tree).z() - camera.z());
    }

    private static double off(int planted, Vec3f camera) {
        return Math.hypot(TreeGallery.FOREST.get(planted).x() - camera.x(), TreeGallery.FOREST.get(planted).z() - camera.z());
    }

    // ---- Loading (workers, then the GL thread) -----------------------------

    @Override
    public void load(FeatureLoader loader) {
        renderer.textures().load(loader, shared);
        loader.load("tree:poles", cancelled -> poles(), renderer::uploadPieces);
        for (int i = 0; i < TreeGallery.TREES.size(); i++) {
            TreeGallery.Standing one = TreeGallery.TREES.get(i);
            loader.load("tree:whole-" + (i + 1), cancelled -> whole(Species.MAHOGANY, one.growth(), one.seed(), one.x(), one.z()), renderer::uploadPieces);
        }
        for (TreeGallery.Planted one : TreeGallery.FOREST) {
            loader.load("tree:" + one.habit(), cancelled -> whole(Species.of(one.habit()), one.habit().roll(one.seed()), one.seed(), one.x(), one.z()),
                    renderer::uploadPieces);
        }
        for (int i = 0; i < TreeGallery.PALMS.size(); i++) {
            TreeGallery.PlantedPalm one = TreeGallery.PALMS.get(i);
            loader.load("tree:palm-" + (i + 1), cancelled -> palm(new PalmTree(one.palm(), one.seed()), one.palm(), one.x(), one.z()), renderer::uploadPieces);
        }
        for (int i = 0; i < TreeGallery.GROVE.size(); i++) {
            int                   which = i;
            TreeGallery.Neighbour one   = TreeGallery.GROVE.get(i);
            for (Detail detail : Detail.values()) {
                loader.load("tree:grove-" + i + "-" + detail, cancelled -> pieces(Species.of(one.habit()), new JungleTree(Species.of(one.habit()).spray, one.habit().roll(one.seed()),
                        one.seed(), TreeGallery.cell(which), detail), detail, one.x(), one.z()), renderer::uploadPieces);
            }
        }
    }

    private static List<Piece> poles() {
        List<Piece> out = new ArrayList<>();
        out.add(Piece.of(TreeGallery.ground(), GROUND));
        for (int i = 0; i < TreeGallery.PAIRS.size(); i++) {
            out.add(Piece.of(TreeGallery.pole(i), new Cover(TreeGallery.PAIRS.get(i).bark(), 0, 0, true)));
        }
        out.add(Piece.of(TreeGallery.tiles(), TILE));
        out.add(Piece.of(TreeGallery.leaves(), null));
        return out;
    }

    private static List<Piece> palm(PalmTree tree, Palm kind, double x, double z) {
        return List.of(Piece.of(tree.wood, new Cover(kind.bark, 0, .1f, true)).at(x, z), Piece.of(tree.leaves, null).at(x, z));
    }

    private static List<Piece> whole(Species species, Growth growth, long seed, double x, double z) {
        return pieces(species, new JungleTree(species.spray, growth, seed, 0, 0), null, 0, 0).stream().map(piece -> piece.at(x, z)).toList();
    }

    /** @param detail null for a tree that has no versions */
    private static List<Piece> pieces(Species species, JungleTree tree, Detail detail, double x, double z) {
        Version version = detail == null ? null : new Version(detail, x, z, false);
        Version vines   = detail == null ? null : new Version(detail, x, z, true);
        List<Piece> out = new ArrayList<>();
        for (TreeMesh mesh : tree.wood)   out.add(Piece.of(mesh, new Cover(species.bark, 0, .9f, true), version));
        for (TreeMesh mesh : tree.lianas) out.add(Piece.of(mesh, new Cover(Bark.BUTTRESS, 0, .6f, true), vines));
        for (TreeMesh mesh : tree.leaves) out.add(Piece.of(mesh, null, version));
        for (TreeMesh mesh : tree.litter) out.add(Piece.of(mesh, null, version));
        return out;
    }
}