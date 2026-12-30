package Ross.Instance.features.dive;

import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.models.Model;
import Ross.Modules.models.ModelBuilder;
import Ross.Modules.nest.Nest;
import Ross.Modules.nest.NestMesh;
import Ross.Modules.nest.NestModel;
import Ross.Modules.nest.NestSize;
import Ross.Modules.nest.NestTexture;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.render.TexturePool;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.shaders.NestShader;
import Ross.Modules.tree.TreeTexture;
import Ross.Modules.tree.V;
import Ross.Modules.view.FrameSnapshot;

import java.util.Arrays;
import java.util.function.Supplier;

import static org.lwjgl.opengl.GL33.*;

/** Draws the nest with its eggs, once it is known where that is. */
final class NestRenderer implements RenderFeature {

    /** Metres to which it is drawn, where it is a few pixels, and to which its real twigs are, where one is a small part of a pixel. */
    private static final double FAR = 500, TWIGS = 120;
    /** Metres across a texel of the shadow map up to which it casts any, and its real twigs do. */
    private static final double COARSEST = .3, FINE = .05;

    /** Both parts of a {@link NestModel}. */
    private record Parts(Model bowl, Model twigs) { }

    private final Supplier<Nest> nest;
    private final Parts[]        sizes   = new Parts[NestSize.values().length];
    private final TreeTexture[]  waiting = new TreeTexture[NestTexture.values().length];
    private int arrived;
    private GpuScope    gpu;
    private NestShader  lit, shadow;
    private TexturePool colours, slopes;

    /** @param nest gives null as long as nobody knows. Asked by the render thread */
    NestRenderer(Supplier<Nest> nest) { this.nest = nest; }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    @Override
    public void init(GpuScope gpu) {
        this.gpu = gpu;
        lit      = gpu.own(NestShader.lit(), NestShader::exit);
        shadow   = gpu.own(NestShader.shadow(), NestShader::exit);
        colours  = gpu.own(new TexturePool(NestTexture.TEXELS, waiting.length), TexturePool::dispose);
        slopes   = gpu.own(new TexturePool(NestTexture.TEXELS, waiting.length), TexturePool::dispose);
    }

    /** @param shared where the textures are kept once made */
    void load(FeatureLoader loader, MadeStore shared) {
        for (NestTexture texture : NestTexture.values()) {
            loader.load("nest:texture-" + texture, cancelled -> shared.get(texture, cancelled), made -> upload(texture, made));
        }
        for (NestSize size : NestSize.values()) {
            loader.load("nest:" + size, cancelled -> NestModel.make(size), made -> sizes[size.ordinal()] = new Parts(model(made.bowl()), model(made.twigs())));
        }
    }

    /** All go in at once, in order. */
    private void upload(NestTexture texture, TreeTexture made) {
        if (made == null) return;
        waiting[texture.ordinal()] = made;
        if (++arrived < waiting.length) return;
        for (TreeTexture one : waiting) {
            colours.add(one.colour().levels());
            slopes.add(one.slope().levels());
        }
        Arrays.fill(waiting, null);
    }

    private Model model(NestMesh mesh) {
        return gpu.own(new ModelBuilder().buildModel(mesh.positions(), mesh.indices(), mesh.colours(), mesh.normals(), mesh.places()), Model::dispose);
    }

    @Override public void draw(RenderFrame frame) { draw(lit, frame.view(), true); }

    @Override
    public void renderShadow(ShadowFrame frame) {
        if (frame.texel() <= COARSEST) draw(shadow, frame.view(), frame.texel() <= FINE);
    }

    private void draw(NestShader shader, FrameSnapshot view, boolean twigs) {
        Nest  nest  = this.nest.get();
        Parts parts = sizes[NestSize.chosen().ordinal()];
        if (nest == null || parts == null) return;
        // Here and not in the shader, so that the camera, which goes by the same, stays on the egg to the millimetre.
        Vec3f camera = view.cameraPos();
        V     from   = nest.place().plus(nest.sway(view.air())).minus(new V(camera.x(), camera.y(), camera.z()));
        if (from.length() > FAR) return;
        shader.startShader();
        shader.loadOrigin(from.x(), from.y(), from.z());
        if (shader == lit) {
            shader.loadSwings(nest.speed(view.air()));
            colours.bind(NestShader.COLOURS);
            slopes.bind(NestShader.SLOPES);
        }
        glDisable(GL_CULL_FACE);
        parts.bowl.draw();
        if (twigs && from.length() < TWIGS) parts.twigs.draw();
        glEnable(GL_CULL_FACE);
        shader.stopShader();
    }
}
