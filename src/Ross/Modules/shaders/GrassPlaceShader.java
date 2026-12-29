package Ross.Modules.shaders;

import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassGallery;
import Ross.Modules.grass.GrassGallery.Bed;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;
import org.lwjgl.opengl.GL20;

import java.util.List;

/**
 * Works out on the graphics card which clumps of grass stand where, and how many blades of each are to be drawn: once a
 * frame for each clump, and not again for each of its vertices. See {@code res/shaders/grass/placing.glsl}. And then, once the shadows are
 * drawn, by {@link #light}, how much sun each gets.
 */
public final class GrassPlaceShader extends Shader {

    /** Clumps in a group of {@link #light}. */
    public static final int LIT = 64;

    /** Clumps along each side of a tile, which is a group of the shader. */
    public static final int TILE = 16;

    /** Metres that grass strays at most over the border to other ground. */
    public static final float STRAYS = 7;

    // Fixed by layout qualifiers in the GLSL.
    private static final int MOST = 200, GROWS = 70, BEDS = 70, MORES = 130, MOST_BEDS = 60, BIN = 200;

    private GrassPlaceShader(String file, ShaderDefines defines, int[] most) {
        super(file, defines);
        startShader();
        GrassKinds.load();
        GL20.glUniform1iv(MOST, most);
    }

    private GrassPlaceShader(ShaderDefines defines) {
        super("/shaders/grass/light.glsl", defines);
        startShader();
        GrassKinds.load();
        stopShader();
    }

    /** Looks up the shadows for clumps that are placed, one bin after the other, see {@link #loadBin}. @param bins how many there are */
    public static GrassPlaceShader light(int bins) { return new GrassPlaceShader(GrassKinds.defines().put("BINS", bins)); }

    /** Which bin is next. Only for {@link #light}, which must be started. */
    public void loadBin(int bin) { GL20.glUniform1i(BIN, bin); }

    /**
     * For the ground of a world, which must be bound.
     *
     * @param most blades that each bin draws of a clump, the bins of what is near first and each of both sorts going up
     * @param near how many bins those are
     */
    public static GrassPlaceShader world(int[] most, int near) {
        Grass[] kinds = Grass.values();
        GrassPlaceShader shader = new GrassPlaceShader("/shaders/grass/place.glsl", defines(most, near)
                .put("RING_VERTS", World.RING_VERTS).put("LOD_COUNT", World.LOD_COUNT)
                .put("REEDS", Grass.REEDS.ordinal()).put("TALL", Grass.TALL.ordinal())
                .put("COAST", Grass.COAST.ordinal()).put("STRAYS", STRAYS), most);
        float[] grows = new float[GroundType.values().length * kinds.length];
        for (GroundType ground : GroundType.values()) {
            for (Grass kind : kinds) grows[ground.ordinal() * kinds.length + kind.ordinal()] = ground.grows(kind);
        }
        GL20.glUniform1fv(GROWS, grows);
        shader.stopShader();
        return shader;
    }

    /** For the beds of a gallery, such as the {@link GrassGallery}, at most {@link #MOST_BEDS}, with the other parameters as above. */
    public static GrassPlaceShader gallery(List<Bed> all, int[] most, int near) {
        int beds = all.size();
        if (beds > MOST_BEDS) throw new IllegalArgumentException(beds + " beds");
        GrassPlaceShader shader = new GrassPlaceShader("/shaders/grass/gallery_place.glsl",
                defines(most, near).put("GRASS_BEDS", beds), most);
        for (int i = 0; i < beds; i++) {
            Bed bed = all.get(i);
            GL20.glUniform4f(BEDS + i, bed.minX(), bed.minZ(), bed.maxX(), bed.maxZ());
            GL20.glUniform4f(MORES + i, (float) bed.apart(), bed.shape().ordinal(),
                    (bed.ground() == null ? GroundType.GRASSLAND : bed.ground()).colour, 0);
        }
        shader.stopShader();
        return shader;
    }

    private static ShaderDefines defines(int[] most, int near) {
        return GrassKinds.defines().put("TILE", TILE).put("BINS", most.length).put("NEAR_BINS", near);
    }

    @Override
    protected void bindAttributes() {
        // There are none.
    }
}