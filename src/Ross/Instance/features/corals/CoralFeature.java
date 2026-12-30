package Ross.Instance.features.corals;

import Ross.Modules.coral.CoralKind;
import Ross.Modules.made.MadeStore;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scatter.Squares;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

/** The corals of a world: has their meshes made while it loads, once for all worlds, and draws the copies in the squares that are finished. */
public final class CoralFeature implements SceneFeature {

    private final MadeStore     shared;
    private final CoralRenderer renderer;

    /** @param shared by all worlds, which keeps the meshes */
    public CoralFeature(MadeStore shared, Squares squares, DrawnGround ground) {
        this.shared   = shared;
        this.renderer = new CoralRenderer(squares, ground);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        for (CoralKind kind : CoralKind.ALL) {
            loader.load("coral:" + kind.id(),
                    cancelled -> shared.get(new CoralRecipe(kind), cancelled),
                    model -> renderer.upload(kind, model));
        }
    }
}
