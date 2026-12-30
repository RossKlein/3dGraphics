package Ross.Instance.features.rocks;

import Ross.Modules.made.MadeStore;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.stone.StoneFiles;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.view.Sequence;

import java.util.ArrayList;
import java.util.List;

/** The rocks that the opening flies among: some of those that lie about in the world it leads to, so that they are made once for both. */
public final class AsteroidFeature implements SceneFeature {

    /** How many of each size there are, of which each is seen again and again, turned another way. */
    private static final int KINDS_SMALL = 5, KINDS_MEDIUM = 8;

    private final MadeStore        store, shared;
    private final List<RockKind>   small, medium;
    private final StoneRecipe      stone;
    private final AsteroidRenderer renderer;

    /**
     * @param store   of the world, which keeps its rocks
     * @param shared  by all worlds, which keeps the textures of the stones
     * @param catalog of the same world
     */
    public AsteroidFeature(MadeStore store, MadeStore shared, RockCatalog catalog, Sequence sequence) {
        this.store    = store;
        this.shared   = shared;
        this.small    = kinds(catalog, RockSize.SMALL, KINDS_SMALL);
        this.medium   = kinds(catalog, RockSize.MEDIUM, KINDS_MEDIUM);
        this.stone    = catalog.character().stones().get(0);
        this.renderer = new AsteroidRenderer(sequence, small.size(), medium.size());
    }

    /** Lumps and splinters only: a slab or a pillar looks as if it had stood somewhere. */
    private static List<RockKind> kinds(RockCatalog catalog, RockSize size, int most) {
        List<RockKind> kinds = new ArrayList<>();
        for (RockKind kind : catalog.kinds()) {
            boolean lump = switch (kind.form()) {
                case BOULDER, BROKEN, CLUSTER -> true;
                default                       -> false;
            };
            if (kind.size() == size && lump) kinds.add(kind);
        }
        // From all over the list, as those of one style come one after another.
        List<RockKind> taken = new ArrayList<>();
        for (int i = 0; i < Math.min(most, kinds.size()); i++) taken.add(kinds.get(i * kinds.size() / Math.min(most, kinds.size())));
        return taken;
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        load(loader, small, 0);
        load(loader, medium, small.size());
        for (StoneRecipe.Part part : StoneRecipe.Part.values()) {
            if (part == StoneRecipe.Part.ACROSS && stone.across() == null) continue;
            TextureRecipe texture = StoneFiles.texture(stone, part);
            loader.load("asteroids:" + texture.id(), cancelled -> shared.get(texture, cancelled), made -> renderer.upload(part, made));
        }
    }

    private void load(FeatureLoader loader, List<RockKind> kinds, int first) {
        for (int i = 0; i < kinds.size(); i++) {
            RockKind kind  = kinds.get(i);
            int      index = first + i;
            loader.load("asteroids:" + kind.id(), cancelled -> store.get(new RockRecipe(kind), cancelled), rock -> renderer.upload(index, rock));
        }
    }
}