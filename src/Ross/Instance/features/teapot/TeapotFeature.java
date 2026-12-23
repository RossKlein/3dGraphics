package Ross.Instance.features.teapot;

import Ross.Modules.math.Vec4f;
import Ross.Modules.models.OBJloader;
import Ross.Modules.models.OBJobject;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;

/** The Utah teapot, a test model standing at the origin. */
public final class TeapotFeature implements SceneFeature {

    private final TeapotRenderer renderer = new TeapotRenderer();

    @Override public RenderFeature renderer() { return renderer; }

    @Override
    public void load(FeatureLoader loader) {
        loader.load("teapot:model", cancelled -> parse(), renderer::upload);
    }

    private static TeapotRenderer.Mesh parse() {
        OBJloader obj      = new OBJloader("res/test/utah-teapot.obj");
        OBJobject objModel = obj.returnOBJobject();
        return new TeapotRenderer.Mesh(
                objModel.getVertices(),
                objModel.getIndices(),
                obj.genColor(new Vec4f(0.2f, 0.7f, 0.3f, 1f)),
                objModel.getNormals());
    }
}
