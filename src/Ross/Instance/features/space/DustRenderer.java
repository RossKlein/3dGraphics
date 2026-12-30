package Ross.Instance.features.space;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.DustShader;
import Ross.Modules.space.Asteroids;
import Ross.Modules.space.Body;

import java.util.List;

import static org.lwjgl.opengl.GL46.*;

/** The dust of the {@link Asteroids}, which the sun lights. It lies before whatever is far behind it, and hardly before what is near. */
public final class DustRenderer implements RenderFeature {

    private final List<Asteroids.Cloud> dust   = Asteroids.dust();
    private final float[]               clouds = new float[4 * dust.size()];

    private DustShader     shader;
    private FullscreenQuad quad;

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        shader = gpu.own(new DustShader(), DustShader::exit);
        quad   = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
    }

    @Override
    public void draw(RenderFrame frame) {
        Vec3f camera = frame.view().cameraPos();
        for (int i = 0; i < dust.size(); i++) {
            Asteroids.Cloud cloud = dust.get(i);
            clouds[4 * i]     = (float) (cloud.place().x() - camera.x());
            clouds[4 * i + 1] = (float) (cloud.place().y() - camera.y());
            clouds[4 * i + 2] = (float) (cloud.place().z() - camera.z());
            clouds[4 * i + 3] = (float) cloud.radius();
        }
        shader.startShader();
        shader.load((float) (Body.SUN.place().x() - camera.x()), (float) (Body.SUN.place().y() - camera.y()), (float) (Body.SUN.place().z() - camera.z()), clouds);
        glBindTextureUnit(0, frame.depthTexture());
        quad.draw();
        glBindTextureUnit(0, 0);
        shader.stopShader();
    }
}