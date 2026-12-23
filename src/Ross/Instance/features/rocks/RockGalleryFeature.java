package Ross.Instance.features.rocks;

import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockLibrary;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Generated rocks standing in rows by size, to judge their look. */
public final class RockGalleryFeature implements SceneFeature {

    private final List<RockKind>      rocks;
    private final RockGalleryRenderer renderer;

    /** @param rocks in the order they are to stand in, those of one size together */
    public RockGalleryFeature(List<RockKind> rocks) {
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
                    cancelled -> generate(kind, cancelled),
                    rock -> renderer.upload(index, rock));
        }
    }

    /** Every level of detail of one rock, packed, or null if cancelled. */
    private static RockGalleryRenderer.Rock generate(RockKind kind, BooleanSupplier cancelled) {
        RockMesh[] meshes = RockLibrary.make(kind, cancelled);
        if (meshes == null) return null;

        // Of the finest level, which the others stay close to.
        float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        float[] positions = meshes[0].positions();
        for (int i = 0; i < positions.length; i++) {
            min[i % 3] = Math.min(min[i % 3], positions[i]);
            max[i % 3] = Math.max(max[i % 3], positions[i]);
        }

        List<RockGalleryRenderer.Level> levels = new ArrayList<>();
        for (RockMesh mesh : meshes) {
            ByteBuffer vertices = RockVertices.vertices(mesh);
            ByteBuffer indices  = RockVertices.indices(mesh);
            levels.add(new RockGalleryRenderer.Level(vertices, indices, mesh.cell()));
        }
        return new RockGalleryRenderer.Rock(levels, min, max);
    }
}
