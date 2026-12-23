package Ross.Instance.features.rocks;

import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockGenerator;
import Ross.Modules.rock.RockMesh;
import Ross.Modules.rock.RockSettings;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Generated rocks standing in rows, to judge their look. */
public final class RockGalleryFeature implements SceneFeature {

    private final List<RockSettings>  rocks;
    private final RockGalleryRenderer renderer;

    public RockGalleryFeature(List<RockSettings> rocks) {
        this.rocks    = List.copyOf(rocks);
        this.renderer = new RockGalleryRenderer(this.rocks.size());
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        for (int i = 0; i < rocks.size(); i++) {
            int          index    = i;
            RockSettings settings = rocks.get(i);
            loader.load("gallery:rock" + i,
                    cancelled -> generate(settings, cancelled),
                    rock -> renderer.upload(index, rock));
        }
    }

    /** Every level of detail of one rock, packed, or null if cancelled. */
    private static RockGalleryRenderer.Rock generate(RockSettings settings, BooleanSupplier cancelled) {
        List<RockGalleryRenderer.Level> levels = new ArrayList<>();
        float[] min = null;
        float[] max = null;
        for (int resolution : RockGenerator.LEVELS) {
            RockMesh mesh = RockGenerator.generate(settings, resolution, cancelled);
            if (mesh == null) return null;
            if (min == null) {
                // Of the finest level, which the others stay close to.
                min = new float[] { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
                max = new float[] { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
                float[] positions = mesh.positions();
                for (int i = 0; i < positions.length; i++) {
                    min[i % 3] = Math.min(min[i % 3], positions[i]);
                    max[i % 3] = Math.max(max[i % 3], positions[i]);
                }
            }
            ByteBuffer vertices = RockVertices.vertices(mesh);
            ByteBuffer indices  = RockVertices.indices(mesh);
            levels.add(new RockGalleryRenderer.Level(vertices, indices, mesh.cell()));
        }
        return new RockGalleryRenderer.Rock(levels, min, max);
    }
}
