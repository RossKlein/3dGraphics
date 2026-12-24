package Ross.Instance.features.rocks;

import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockLibrary;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.world.terrain.placement.RockTiles;

import java.util.function.BooleanSupplier;

/**
 * The rocks that lie about a world. The meshes of its library are made on workers while the world loads, or read back
 * from {@link RockFile} if the world has been visited before; where the copies go is looked up every frame in whatever
 * {@link RockTiles} has finished.
 */
public final class RockFeature implements SceneFeature {

    private final RockCatalog  catalog;
    private final RockRenderer renderer;
    private final RockFile     files;

    /** @param seed of the world, which names where its rocks are kept */
    public RockFeature(long seed, RockCatalog catalog, RockTiles tiles, DrawnGround ground) {
        this.files    = RockFile.of(seed);
        this.catalog  = catalog;
        this.renderer = new RockRenderer(catalog, tiles, ground);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        // One load per rock, so that the loading bar moves.
        for (RockKind kind : catalog.kinds()) {
            loader.load("rocks:" + kind.id(),
                    cancelled -> make(kind, cancelled),
                    rock -> renderer.upload(kind, rock));
        }
    }

    /** Every level of detail of one rock, packed, or null if cancelled. */
    private RockRenderer.Rock make(RockKind kind, BooleanSupplier cancelled) {
        RockRenderer.Rock kept = files.read(kind);
        if (kept != null) return kept;

        RockMesh[] meshes = RockLibrary.make(kind, cancelled);
        if (meshes == null) return null;
        RockRenderer.Rock rock = RockRenderer.Rock.of(meshes);
        if (!cancelled.getAsBoolean()) files.write(kind, rock);
        return rock;
    }
}
