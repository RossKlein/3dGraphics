package Ross.Instance.features.rocks;

import Ross.Modules.made.MadeStore;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockKind;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

import java.util.List;

/** Generated rocks standing in rows by size, to judge their look. */
public final class RockGalleryFeature implements SceneFeature {

    private final MadeStore           store;
    private final List<RockKind>      rocks;
    private final RockGalleryRenderer renderer;

    /** @param rocks in the order they are to stand in, those of one size together */
    public RockGalleryFeature(MadeStore store, List<RockKind> rocks) {
        this.store    = store;
        this.rocks    = List.copyOf(rocks);
        this.renderer = new RockGalleryRenderer(this.rocks.stream().map(RockKind::size).toList());
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        for (int i = 0; i < rocks.size(); i++) {
            int      index = i;
            RockKind kind  = rocks.get(i);
            loader.load("gallery:rock" + i,
                    cancelled -> shown(store.get(new RockRecipe(kind), cancelled)),
                    rock -> renderer.upload(index, rock));
        }
    }

    /** The rock as this gallery takes it, or null if there is none. */
    private static RockGalleryRenderer.Rock shown(ScatterModel rock) {
        if (rock == null) return null;
        List<RockGalleryRenderer.Level> levels = rock.levels().stream()
                .map(level -> new RockGalleryRenderer.Level(level.vertices(), level.indices(), level.cell()))
                .toList();
        return new RockGalleryRenderer.Rock(levels, rock.min(), rock.max());
    }
}
