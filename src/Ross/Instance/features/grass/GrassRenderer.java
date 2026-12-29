package Ross.Instance.features.grass;

import Ross.Instance.features.grass.GrassClumps.Place;
import Ross.Modules.grass.Grass;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.GrassPlaceShader;
import Ross.Modules.world.terrain.surface.GroundType;

import static Ross.Modules.shaders.GrassPlaceShader.STRAYS;
import static org.lwjgl.opengl.GL45.glBindTextureUnit;

/**
 * The grass of a world. What grows where follows from the kind of ground, see {@link GroundType#grows}, and from its
 * slope, rock and water, all of which the shader reads from the {@link DrawnGround}: nothing is stored or streamed.
 */
public final class GrassRenderer implements RenderFeature {

    /** Fixed by a layout qualifier in the GLSL. */
    private static final int WATER_UNIT = 8;

    private static final Place ANYWHERE = new Place(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY,
            Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);

    private final DrawnGround ground;
    private final GrassClumps clumps = new GrassClumps();
    private GrassPlaceShader  placer;

    public GrassRenderer(DrawnGround ground) { this.ground = ground; }

    @Override public RenderStage stage() { return RenderStage.SHADED; }

    @Override
    public void init(GpuScope gpu) {
        clumps.init(gpu);
        placer = gpu.own(GrassPlaceShader.world(GrassClumps.MOST, GrassClumps.NEAR), GrassPlaceShader::exit);
    }

    @Override
    public void place(RenderFrame frame) {
        clumps.begin(frame);
        for (Grass kind : Grass.values()) {
            int   on    = GroundType.where(kind);
            // how high the ground is only the shader finds out
            float range = (float) kind.range();
            clumps.add(frame, kind, kind.apart, ANYWHERE, -range, range, Float.floatToRawIntBits((float) kind.apart),
                    at -> (ground.kinds(at.minX() - STRAYS, at.minZ() - STRAYS, at.maxX() + STRAYS, at.maxZ() + STRAYS) & on) != 0
                            && (kind != Grass.REEDS || ground.wet(at.minX(), at.minZ(), at.maxX(), at.maxZ())));
        }
        ground.bind();
        glBindTextureUnit(WATER_UNIT, ground.waterTexture());
        clumps.place(placer);
        glBindTextureUnit(WATER_UNIT, 0);
        ground.unbind();
    }

    @Override public void draw(RenderFrame frame) { clumps.draw(); }
}