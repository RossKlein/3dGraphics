package Ross.Instance.features.rocks;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockLibrary;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.stone.StoneMaker;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.stone.StoneRecipes;
import Ross.Modules.texture.Texture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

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
        return (nearest + 1) + " " + StoneRecipes.ALL.get(nearest).name();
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
                // a worker cannot be stopped within one texture, which is a few seconds
                loader.load("stone:" + recipe.name() + ":" + part,
                        cancelled -> cancelled.getAsBoolean() ? null : mips(recipe, part),
                        mips -> renderer.uploadTexture(index, part, mips));
            }
        }
    }

    private void loadRock(FeatureLoader loader, int which, RockKind kind) {
        loader.load("stone:mesh" + which,
                cancelled -> mesh(kind, cancelled),
                mesh -> renderer.uploadMesh(which, mesh));
    }

    private static RockKind kind(RockCatalog catalog, RockSize size, RockKind.Form form) {
        return catalog.kinds(size, RockKind.Style.LAYERED).stream()
                .filter(kind -> kind.form() == form)
                .findFirst().orElseThrow();
    }

    /** One texture as the GPU takes it. */
    private static ByteBuffer[] mips(StoneRecipe recipe, StoneRecipe.Part part) {
        Texture      made = StoneMaker.make(recipe, part, STONE_SEED, StoneMaker.TEXELS);
        ByteBuffer[] out  = new ByteBuffer[made.levels().length];
        for (int i = 0; i < out.length; i++) {
            out[i] = ByteBuffer.allocateDirect(made.levels()[i].length).order(ByteOrder.nativeOrder());
            out[i].put(made.levels()[i]).flip();
        }
        return out;
    }

    /** Every level of detail of one rock, packed, or null if cancelled. */
    private static StoneGalleryRenderer.Mesh mesh(RockKind kind, BooleanSupplier cancelled) {
        RockMesh[] meshes = RockLibrary.make(kind, cancelled);
        if (meshes == null) return null;

        float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        float[] positions = meshes[0].positions();
        for (int i = 0; i < positions.length; i++) {
            min[i % 3] = Math.min(min[i % 3], positions[i]);
            max[i % 3] = Math.max(max[i % 3], positions[i]);
        }

        List<StoneGalleryRenderer.Level> levels = new ArrayList<>();
        for (RockMesh mesh : meshes) {
            levels.add(new StoneGalleryRenderer.Level(
                    RockVertices.vertices(mesh), RockVertices.indices(mesh), mesh.cell()));
        }
        return new StoneGalleryRenderer.Mesh(levels, min, max, kind.bed());
    }
}
