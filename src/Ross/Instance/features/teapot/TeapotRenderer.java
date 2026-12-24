package Ross.Instance.features.teapot;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec3f;
import Ross.Modules.models.Model;
import Ross.Modules.models.ModelBuilder;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.StaticShader;

/** Draws the teapot at the world origin. */
public final class TeapotRenderer implements RenderFeature {

    /** The parsed model, not yet on the GPU. */
    record Mesh(float[] vertices, int[] indices, float[] colors, float[] normals) { }

    private GpuScope     gpu;
    private StaticShader shader;
    private Model        teapot;

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    @Override
    public void init(GpuScope gpu) {
        this.gpu = gpu;
        shader   = gpu.own(new StaticShader(), StaticShader::exit);
    }

    void upload(Mesh mesh) {
        teapot = gpu.own(
                new ModelBuilder().buildModel(mesh.vertices(), mesh.indices(), mesh.colors(), mesh.normals()),
                Model::dispose);
    }

    @Override
    public void draw(RenderFrame frame) {
        // Positions are relative to the camera, so the model moves instead of the view.
        Vec3f camera = frame.view().cameraPos();

        shader.startShader();
        shader.loadModel(new Mat4f().translation(-camera.x(), -camera.y(), -camera.z()));
        teapot.draw();
        shader.stopShader();
    }
}
