package Ross.Instance.features.rocks;

import Ross.Modules.made.MadeStore;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.stone.StoneMaker;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.stone.StoneRecipes;

import java.util.List;
import java.util.Locale;

/**
 * Every stone there is on the same pieces of rock, to choose between: two rows of ten, each stone with a wall behind and
 * before it a boulder and two panes.
 */
public final class StoneGalleryFeature implements SceneFeature {

    /** Another seed gives other pieces of the same stones. */
    private static final int STONE_SEED = 12;
    /** Which of this world's rocks stand in the gallery. */
    private static final long MESH_SEED = 12345;

    private static final int   PER_ROW   = 10;
    /** Metres between two stones of a row, and between the rows. */
    private static final float APART     = 21f;
    private static final float ROWS      = 40f;

    private final StoneGalleryRenderer renderer = new StoneGalleryRenderer(StoneRecipes.ALL);

    private final MadeStore store;

    public StoneGalleryFeature(MadeStore store) {
        this.store = store;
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
                TextureRecipe texture = texture(index, part);
                loader.load("stone:" + texture.id(),
                        cancelled -> store.get(texture, cancelled),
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

    private static TextureRecipe texture(int stone, StoneRecipe.Part part) {
        StoneRecipe recipe = StoneRecipes.ALL.get(stone);
        // Named by their values: the recipe itself holds functions, which spell out differently in every run.
        return new TextureRecipe("stone", recipe.number() + "-" + part.name().toLowerCase(Locale.ROOT),
                StoneMaker.VERSION, List.of(recipe.name(), part, STONE_SEED, StoneMaker.TEXELS),
                // a worker cannot be stopped within one texture, which is a few seconds
                cancelled -> cancelled.getAsBoolean() ? null
                        : StoneMaker.make(recipe, part, STONE_SEED, StoneMaker.TEXELS));
    }

    /** The rock as this gallery takes it, or null if there is none. */
    private static StoneGalleryRenderer.Mesh mesh(RockRenderer.Rock rock, float[] bed) {
        if (rock == null) return null;
        List<StoneGalleryRenderer.Level> levels = rock.levels().stream()
                .map(level -> new StoneGalleryRenderer.Level(level.vertices(), level.indices(), level.cell()))
                .toList();
        return new StoneGalleryRenderer.Mesh(levels, rock.min(), rock.max(), bed);
    }
}
