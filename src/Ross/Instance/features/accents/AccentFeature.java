package Ross.Instance.features.accents;

import Ross.Modules.accent.Accent;
import Ross.Modules.accent.Accents;
import Ross.Modules.made.MadeStore;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.Squares;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

import java.util.ArrayList;
import java.util.List;

/** The bushes, moss and dead wood of a world: builds their shapes while it loads, and draws the copies in the squares that are finished. */
public final class AccentFeature implements SceneFeature {

    private final MadeStore      shared;
    private final AccentRenderer renderer;

    /**
     * @param shared  by all worlds, which keeps the textures
     * @param squares where they stand
     */
    public AccentFeature(MadeStore shared, Squares squares) {
        this.shared   = shared;
        this.renderer = new AccentRenderer(squares);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        renderer.textures().load(loader, shared);
        for (int i = 0; i < Accents.ALL.size(); i++) {
            int    number = i;
            Accent accent = Accents.ALL.get(i);
            loader.load("accent:" + accent.title(), cancelled -> variants(accent), made -> renderer.upload(number, made));
        }
    }

    static List<ScatterModel> variants(Accent accent) {
        List<ScatterModel> out = new ArrayList<>();
        for (int i = 0; i < Accent.VARIANTS; i++) out.add(accent.build(i));
        return out;
    }
}
