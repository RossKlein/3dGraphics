package Ross.Instance.features.grass;

import Ross.Modules.grass.GrassGallery;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.SceneFeature;

/** Where grass is developed: a bed of every kind, and a wide meadow behind them. */
public final class GrassGalleryFeature implements SceneFeature {

    private final GrassGalleryRenderer renderer = new GrassGalleryRenderer(GrassGallery.BEDS);

    @Override public RenderFeature renderer() { return renderer; }

    /** What the grass nearest to a point is. */
    public static String nearest(Vec3f camera) { return GrassGallery.nearest(camera.x(), camera.z()); }
}