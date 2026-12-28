package Ross.Instance.features.trees;

import Ross.Instance.features.trees.Versions.Share;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.ShadowFrame;
import Ross.Modules.render.Sight;
import Ross.Modules.shaders.TreeShader;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.Detail;
import Ross.Modules.tree.TreeMesh;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.lwjgl.opengl.GL33.*;

/** Draws the tree gallery: some pieces of wood, each with one bark or a plain colour, and some of leaves. */
final class TreeGalleryRenderer implements RenderFeature {

    /**
     * What a piece is covered with.
     *
     * @param bark  null for the colour {@code plain}, {@code 0xRRGGBB}
     * @param moss  0 to 1
     * @param casts whether it throws a shadow
     */
    record Cover(Bark bark, int plain, float moss, boolean casts) { }

    /**
     * Which of the versions of a tree a piece is part of, and where that tree stands.
     *
     * @param vines whether it is those, which only the finest version has
     */
    record Version(Detail detail, double x, double z, boolean vines) { }

    /**
     * A piece of the gallery, not yet on the GPU. {@code cover} is null for leaves, {@code version} if there is but one.
     *
     * @param x where its origin stands, as is {@code z}: the middle of its tree, or the wind would take all of it for the end of a branch
     */
    record Piece(ByteBuffer vertices, ByteBuffer indices, Cover cover, Version version, double x, double z) {
        static Piece of(TreeMesh mesh, Cover cover) { return of(mesh, cover, null); }

        static Piece of(TreeMesh mesh, Cover cover, Version version) {
            return new Piece(mesh.vertices(), mesh.indices(), cover, version, 0, 0);
        }

        Piece at(double x, double z) { return new Piece(vertices, indices, cover, version, x, z); }
    }

    private record Shown(MeshPool.Range mesh, Cover cover, Version version, float x, float z) {
        Share share(Vec3f camera) {
            return version == null ? Share.ALL : Versions.share(version.detail, version.x, version.z, camera);
        }

        /** Whether it is of what its tree casts a shadow with, into a layer of the shadow map. */
        boolean casts(ShadowFrame shadow, Vec3f camera) {
            if (version == null || version.detail == Versions.casting(shadow.radius())) return true;
            // Vines hang by themselves, so their shadows are missed, up close.
            return version.vines && shadow.layer() == 0 && share(camera).all();
        }
    }

    /** Metres up to about the middle of a crown. */
    private static final float CROWN = 25;

    /** Of a vertex of a {@link TreeMesh}. */
    static final List<MeshPool.Attribute> LAYOUT = List.of(
            new MeshPool.Attribute(0, 3, GL_FLOAT, false, 0),
            new MeshPool.Attribute(1, 4, GL_INT_2_10_10_10_REV, true, 12),
            new MeshPool.Attribute(2, 2, GL_FLOAT, false, 16),
            new MeshPool.Attribute(3, 3, GL_FLOAT, false, 24));

    private final List<Shown> wood = new ArrayList<>(), leaves = new ArrayList<>();
    private final TreeTextures textures = new TreeTextures();

    private TreeShader  woodShader, fadingWoodShader, leafShader, woodShadow, leafShadow;
    private MeshPool    pool;

    TreeTextures textures() { return textures; }

    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Initialisation and uploads (GL thread) ----------------------------

    @Override
    public void init(GpuScope gpu) {
        woodShader = gpu.own(TreeShader.wood(false), TreeShader::exit);
        fadingWoodShader = gpu.own(TreeShader.fadingWood(false), TreeShader::exit);
        leafShader = gpu.own(TreeShader.leaves(false), TreeShader::exit);
        woodShadow = gpu.own(TreeShader.woodShadow(false), TreeShader::exit);
        leafShadow = gpu.own(TreeShader.leavesShadow(false, true), TreeShader::exit);
        pool          = gpu.own(new MeshPool(TreeMesh.STRIDE, LAYOUT), MeshPool::dispose);
        textures.init(gpu);
    }

    void uploadPieces(List<Piece> pieces) {
        if (pieces == null) return;
        for (Piece piece : pieces) {
            (piece.cover() == null ? leaves : wood).add(new Shown(pool.add(piece.vertices(), piece.indices()), piece.cover(), piece.version(), (float) piece.x(), (float) piece.z()));
        }
    }

    // ---- Draw (GL thread) -------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        textures.bind();
        Vec3f camera = frame.view().cameraPos();
        Sight sight  = frame.sight();
        begin();

        drawWood(woodShader, camera, sight, false);
        drawWood(fadingWoodShader, camera, sight, true);

        leafShader.startShader();
        for (Shown piece : leaves) {
            Share share = piece.share(camera);
            if (share.none()) continue;
            leafShader.loadShare(share.from(), share.to());
            draw(leafShader, piece, camera, sight);
        }
        leafShader.stopShader();
        end();
    }

    @Override
    public void renderShadow(ShadowFrame shadow) {
        Vec3f camera = shadow.view().cameraPos();
        Sight sight  = shadow.sight();
        begin();

        woodShadow.startShader();
        for (Shown piece : wood) if (piece.cover().casts() && piece.casts(shadow, camera)) draw(woodShadow, piece, camera, sight);
        woodShadow.stopShader();

        leafShadow.startShader();
        leafShadow.loadShare(0, 1);
        for (Shown piece : leaves) {
            if (!piece.casts(shadow, camera)) continue;
            Version of = piece.version();
            // the widest layer is too coarse for spots of light
            if (of == null || shadow.layer() == ShadowFrame.LAYERS - 1) leafShadow.loadNoCrown();
            else leafShadow.loadCrown((float) of.x() - camera.x(), CROWN - camera.y(), (float) of.z() - camera.z(),
                    1 + (Objects.hash(of.x(), of.z()) & 0xFFFF));
            draw(leafShadow, piece, camera, sight);
        }
        leafShadow.stopShader();
        end();
    }

    private void begin() {
        pool.bind();
        textures.bindForShadow();
        // leaves have no back, and tubes are open at their ends
        glDisable(GL_CULL_FACE);
    }

    private static void end() {
        glEnable(GL_CULL_FACE);
        glBindVertexArray(0);
    }

    /** @param fading whether to draw what is partly there, or what is all there: throwing pixels away slows down the rest */
    private void drawWood(TreeShader shader, Vec3f camera, Sight sight, boolean fading) {
        shader.startShader();
        for (Shown piece : wood) {
            Cover cover = piece.cover();
            Share share = piece.share(camera);
            if (share.none() || share.all() == fading) continue;
            if (fading) shader.loadShare(share.from(), share.to());
            shader.loadBark(cover.bark() == null ? -1 : textures.layer(cover.bark()), cover.plain(), cover.moss());
            draw(shader, piece, camera, sight);
        }
        shader.stopShader();
    }

    /** Positions are relative to the camera, so the pieces move instead of the view. */
    private void draw(TreeShader shader, Shown piece, Vec3f camera, Sight sight) {
        float x = piece.x() - camera.x(), y = -camera.y(), z = piece.z() - camera.z();
        shader.loadOrigin(x, y, z);
        pool.draw(piece.mesh(), sight, x, y, z, 1);
    }
}