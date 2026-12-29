package Ross.Instance.features.grass;

import Ross.Instance.features.grass.GrassClumps.Place;
import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassGallery;
import Ross.Modules.grass.GrassGallery.Bed;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.GrassGalleryShader;
import Ross.Modules.shaders.GrassPlaceShader;
import Ross.Modules.texture.Painting;
import Ross.Modules.world.terrain.surface.GroundType;

import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/**
 * Draws the beds of a gallery, such as the {@link GrassGallery}, in tiles of a few clumps. A tile only says which clumps those are; the
 * vertex shader works out the rest. The nearer a tile, the more of its blades are drawn, and near by with more joints.
 */
public final class GrassGalleryRenderer implements RenderFeature {

    /** What dry ground goes towards, and by how much; and how much darker sodden ground is. */
    private static final int   STRAW = 0xCDB681;
    private static final float DRIED = .30f, SODDEN = .24f;

    private final GrassClumps  clumps = new GrassClumps();
    private GrassPlaceShader   placer;
    private GrassGalleryShader ground;
    private int                empty;
    private final List<Bed>    beds;

    public GrassGalleryRenderer(List<Bed> beds) { this.beds = beds; }

    @Override public RenderStage stage() { return RenderStage.SHADED; }

    /** Its ground does not say where it looks them up. */
    @Override public boolean needsAllShadows() { return true; }

    @Override
    public void init(GpuScope gpu) {
        clumps.init(gpu);
        placer = gpu.own(GrassPlaceShader.gallery(beds, GrassClumps.MOST, GrassClumps.NEAR), GrassPlaceShader::exit);
        ground = gpu.own(new GrassGalleryShader((int) beds.stream().filter(bed -> bed.ground() != null).count()), GrassGalleryShader::exit);
        empty  = gpu.own(glGenVertexArrays(), id -> glDeleteVertexArrays(id));

        ground.startShader();
        int n = 0;
        for (Bed bed : beds) {
            GroundType type = bed.ground();
            if (type != null) ground.loadBed(n++, bed.minX(), bed.minZ(), bed.maxX(), bed.maxZ(), bed.shape().ordinal(), wetted(type.colour, bed.wet()), wetted(type.second, bed.wet()), type.share, type.size,
                    bed.kind() == null ? 1 : bed.kind() == Grass.DRY || bed.kind() == Grass.COAST ? .95f : .78f);
        }
        ground.stopShader();
    }

    private static int wetted(int colour, double wet) {
        return wet < 0 ? Painting.mix(colour, STRAW, DRIED * (float) -wet) : Painting.mix(colour, 0, SODDEN * (float) wet);
    }

    @Override
    public void place(RenderFrame frame) {
        clumps.begin(frame);
        float level = -frame.view().cameraPos().y();
        for (int i = 0; i < beds.size(); i++) {
            Bed bed = beds.get(i);
            if (bed.kind() == null) continue;
            clumps.add(frame, bed.kind(), bed.apart(), new Place(bed.minX(), bed.minZ(), bed.maxX(), bed.maxZ()), level, level, i,
                    tile -> true);
        }
        clumps.place(placer);
    }

    @Override
    public void draw(RenderFrame frame) {
        clumps.draw();
        // last, as the grass hides much of it
        ground.startShader();
        glBindVertexArray(empty);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindVertexArray(0);
        ground.stopShader();
    }
}