package Ross.Instance.features.accents;

import Ross.Modules.accent.Accent;
import Ross.Modules.accent.AccentGallery;
import Ross.Modules.accent.AccentGallery.Stand;
import Ross.Modules.accent.AccentMesh;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.render.Sight;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.shaders.AccentShader;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL33.*;

/** Draws the {@link AccentGallery}, one thing at a time and all of them in full detail. */
final class AccentGalleryRenderer implements RenderFeature {

    /** Of a vertex of an {@link AccentMesh}. */
    static final List<MeshPool.Attribute> LAYOUT = List.of(
            new MeshPool.Attribute(0, 3, GL_FLOAT, false, 0),
            new MeshPool.Attribute(1, 4, GL_INT_2_10_10_10_REV, true, 12),
            new MeshPool.Attribute(2, 2, GL_FLOAT, false, 16),
            new MeshPool.Attribute(3, 4, GL_UNSIGNED_BYTE, true, 24),
            new MeshPool.Attribute(4, 4, GL_UNSIGNED_BYTE, false, 28));

    /** Times its own width, how far off a thing is still drawn. */
    private static final double SEEN = 110;

    private final AccentTextures textures = new AccentTextures();
    private final Map<Accent, MeshPool.Range[]> meshes = new HashMap<>();

    private AccentShader lit, shadow;
    private MeshPool     pool;

    AccentTextures textures() { return textures; }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    @Override
    public void init(GpuScope gpu) {
        lit    = gpu.own(AccentShader.lit(), AccentShader::exit);
        shadow = gpu.own(AccentShader.shadow(), AccentShader::exit);
        pool   = gpu.own(new MeshPool(AccentMesh.STRIDE, LAYOUT), MeshPool::dispose);
        textures.init(gpu);
    }

    void upload(Accent accent, List<ScatterModel> variants) {
        if (variants == null) return;
        MeshPool.Range[] all = new MeshPool.Range[variants.size()];
        for (int i = 0; i < all.length; i++) {
            ScatterModel.Level level = variants.get(i).levels().get(0);
            all[i] = turnable(pool.add(level.vertices(), level.indices()));
        }
        meshes.put(accent, all);
    }

    /** With a box that holds the mesh however it is turned. */
    private static MeshPool.Range turnable(MeshPool.Range mesh) {
        MeshPool.Box b = mesh.box();
        float far = (float) Math.hypot(Math.max(-b.x0(), b.x1()), Math.max(-b.z0(), b.z1()));
        return new MeshPool.Range(mesh.baseVertex(), mesh.firstIndex(), mesh.indexCount(), new MeshPool.Box(-far, b.y0(), -far, far, b.y1(), far));
    }

    @Override
    public void draw(RenderFrame frame) {
        textures.bind();
        draw(lit, frame.view().cameraPos(), frame.sight(), true);
    }

    @Override
    public void renderShadow(ShadowFrame frame) {
        textures.bindForShadow();
        draw(shadow, frame.view().cameraPos(), frame.sight(), false);
    }

    private void draw(AccentShader shader, Vec3f camera, Sight sight, boolean damp) {
        pool.bind();
        glDisable(GL_CULL_FACE);     // leaves have no back
        shader.startShader();
        for (Stand one : AccentGallery.STANDS) {
            MeshPool.Range[] mesh = meshes.get(one.accent());
            float x = (float) one.x() - camera.x(), z = (float) one.z() - camera.z(), size = (float) one.size();
            if (mesh == null || Math.hypot(x, z) > SEEN * one.accent().metres()) continue;
            shader.loadPlace(x, -camera.y(), z, size, one.turn());
            if (damp) shader.loadDamp((float) one.damp());
            pool.draw(mesh[one.variant()], sight, x, -camera.y(), z, size);
        }
        shader.stopShader();
        glEnable(GL_CULL_FACE);
        glBindVertexArray(0);
    }
}
