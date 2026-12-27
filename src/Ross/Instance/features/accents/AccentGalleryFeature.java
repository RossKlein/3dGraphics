package Ross.Instance.features.accents;

import Ross.Modules.accent.Accent;
import Ross.Modules.accent.AccentGallery;
import Ross.Modules.accent.Accents;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

/** Where bushes, moss, dead wood and the like are developed. Its ground and grass are drawn by a feature of their own. */
public final class AccentGalleryFeature implements SceneFeature {

    private final AccentGalleryRenderer renderer = new AccentGalleryRenderer();
    private final MadeStore             shared;

    /** @param shared by all worlds, which keeps the textures */
    public AccentGalleryFeature(MadeStore shared) { this.shared = shared; }

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        renderer.textures().load(loader, shared);
        for (Accent accent : Accents.ALL) {
            loader.load("accent:" + accent.title(), cancelled -> AccentFeature.variants(accent), made -> renderer.upload(accent, made));
        }
    }

    /** What the thing nearest to a point is, and the bed that the point is in. */
    public static String nearest(Vec3f camera) { return AccentGallery.nearest(camera.x(), camera.z()); }

    public static String place(Vec3f camera) { return AccentGallery.place(camera.x(), camera.z()); }
}
