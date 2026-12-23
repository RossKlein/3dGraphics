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
 * The rocks that lie about a world. The meshes of its library are made on workers while the world loads; where the
 * copies go is looked up every frame in whatever {@link RockTiles} has finished.
 */
public final class RockFeature implements SceneFeature {

    private final RockCatalog  catalog;
    private final RockRenderer renderer;

    public RockFeature(RockCatalog catalog, RockTiles tiles, DrawnGround ground) {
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
    private static RockRenderer.Rock make(RockKind kind, BooleanSupplier cancelled) {
        RockMesh[] meshes = RockLibrary.make(kind, cancelled);
        return meshes == null ? null : RockRenderer.Rock.of(meshes);
    }
}
