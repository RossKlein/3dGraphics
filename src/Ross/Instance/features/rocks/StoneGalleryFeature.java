package Ross.Instance.features.rocks;

import Ross.Modules.made.MadeStore;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.stone.StoneFiles;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.stone.StoneRecipes;

import java.util.List;

/**
 * Every stone there is on the same pieces of rock, to choose between: two rows of ten, each stone with a wall behind and
 * before it a boulder and two panes.
 */
public final class StoneGalleryFeature implements SceneFeature {

    /** Which of this world's rocks stand in the gallery. */
    private static final long MESH_SEED = 12345;

    private static final int   PER_ROW   = 10;
    /** Metres between two stones of a row, and between the rows. */
    private static final float APART     = 21f;
    private static final float ROWS      = 40f;

    private final StoneGalleryRenderer renderer = new StoneGalleryRenderer(StoneRecipes.ALL);

    private final MadeStore store, shared;

    /**
     * @param store  keeps the rocks
     * @param shared by all worlds, which keeps the textures of the stones
     */
    public StoneGalleryFeature(MadeStore store, MadeStore shared) {
        this.store  = store;
        this.shared = shared;
    }

    @Override public RenderFeature renderer() { return renderer; }

    /** Where a stone's group stands: x and z of its middle. The first is on the left of the near row. */
    static float[] place(int stone) {
        return new float[] {(stone % PER_ROW - (PER_ROW - 1) / 2f) * APART, -(stone / PER_ROW) * ROWS};
    }

    /** Number and name of the stone that stands nearest to a point. */
    public static String nearest(Vec3f camera) {
        int    nearest = 0;
        double least   = Double.MAX_VALUE;
        for (int i = 0; i < StoneRecipes.ALL.size(); i++) {
            float[] at = place(i);
            double dx = camera.x() - at[0], dz = camera.z() - (at[1] + StoneGalleryRenderer.FRONT / 2);
            if (dx * dx + dz * dz < least) {
                least   = dx * dx + dz * dz;
                nearest = i;
            }
        }
        StoneRecipe stone = StoneRecipes.ALL.get(nearest);
        return stone.number() + " " + stone.name();
    }

    // ---- Loading (workers, then the GL thread) -----------------------------

    @Override
    public void load(FeatureLoader loader) {
        RockCatalog catalog = new RockCatalog(MESH_SEED);
        loadRock(loader, StoneGalleryRenderer.BOULDER, kind(catalog, RockSize.MEDIUM, RockKind.Form.BOULDER));
        loadRock(loader, StoneGalleryRenderer.WALL, kind(catalog, RockSize.HUGE, RockKind.Form.FACE));

        for (int i = 0; i < StoneRecipes.ALL.size(); i++) {
            int         index  = i;
            StoneRecipe recipe = StoneRecipes.ALL.get(i);
            for (StoneRecipe.Part part : StoneRecipe.Part.values()) {
                if (part == StoneRecipe.Part.ACROSS && recipe.across() == null) continue;
                TextureRecipe texture = StoneFiles.texture(recipe, part);
                loader.load("stone:" + texture.id(),
                        cancelled -> shared.get(texture, cancelled),
                        made -> renderer.uploadTexture(index, part, made));
            }
        }
    }

    private void loadRock(FeatureLoader loader, int which, RockKind kind) {
        loader.load("stone:mesh" + which,
                cancelled -> mesh(store.get(new RockRecipe(kind), cancelled), kind.bed()),
                mesh -> renderer.uploadMesh(which, mesh));
    }

    private static RockKind kind(RockCatalog catalog, RockSize size, RockKind.Form form) {
        return catalog.kinds(size, RockKind.Style.LAYERED).stream()
                .filter(kind -> kind.form() == form)
                .findFirst().orElseThrow();
    }

    /** The rock as this gallery takes it, or null if there is none. */
    private static StoneGalleryRenderer.Mesh mesh(ScatterModel rock, float[] bed) {
        if (rock == null) return null;
        List<StoneGalleryRenderer.Level> levels = rock.levels().stream()
                .map(level -> new StoneGalleryRenderer.Level(level.vertices(), level.indices(), level.cell()))
                .toList();
        return new StoneGalleryRenderer.Mesh(levels, rock.min(), rock.max(), bed);
    }
}
