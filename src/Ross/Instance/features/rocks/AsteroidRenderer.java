package Ross.Instance.features.rocks;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.MeshPool;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.TexturePool;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.shaders.AsteroidShader;
import Ross.Modules.space.Asteroids;
import Ross.Modules.space.Body;
import Ross.Modules.stone.StoneMaker;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;
import Ross.Modules.tree.V;
import Ross.Modules.view.Sequence;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.opengl.GL46.*;

/**
 * Draws the {@link Asteroids}. All that is told of a rock goes to the graphics card once; each frame only picks those in sight and how fine each
 * is to be.
 */
final class AsteroidRenderer implements RenderFeature {

    /** A model on the graphics card, each level of detail with the metres of the grid it was made on. */
    private record Model(MeshPool.Range[] levels, double[] cells, float[] centre, float radius) { }

    /** Half as wide as a rock has to be seen, in pixels, to be drawn. */
    private static final double LEAST_PIXELS = 0.4;

    private final Sequence             sequence;
    private final List<Asteroids.Rock> rocks = Asteroids.rocks(RockSize.SMALL.metres, RockSize.MEDIUM.metres);
    private final int                  small;
    /** The small ones, then those of medium size. */
    private final Model[]              models;
    /** Of each rock: x, y and z of its middle, its radius and its scale. */
    private final float[]              places = new float[5 * rocks.size()];
    private final int[]                layers = new int[StoneRecipe.Part.values().length];

    private GpuScope       gpu;
    private AsteroidShader shader;
    private MeshPool       pool;
    private TexturePool    textures;
    private int            records;

    /** @param small how many models there are of small rocks, as {@code medium} is of those of medium size */
    AsteroidRenderer(Sequence sequence, int small, int medium) {
        this.sequence = sequence;
        this.small    = small;
        this.models   = new Model[small + medium];
    }

    /** They light themselves, but like all that is solid they leave their depth, by which the smoothing over time finds them again. */
    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    // ---- Uploads (GL thread) -----------------------------------------------

    @Override
    public void init(GpuScope gpu) {
        this.gpu = gpu;
        shader   = gpu.own(new AsteroidShader(), AsteroidShader::exit);
        pool     = gpu.own(new MeshPool(RockVertices.STRIDE, RockVertices.LAYOUT), MeshPool::dispose);
        textures = gpu.own(new TexturePool(StoneMaker.TEXELS, StoneRecipe.Part.values().length), TexturePool::dispose);
        Arrays.fill(layers, -1);
    }

    void upload(int index, ScatterModel rock) {
        if (rock == null) return;
        MeshPool.Range[] levels = new MeshPool.Range[rock.levels().size()];
        double[]         cells  = new double[levels.length];
        for (int i = 0; i < levels.length; i++) {
            levels[i] = pool.add(rock.levels().get(i).vertices(), rock.levels().get(i).indices());
            cells[i]  = rock.levels().get(i).cell();
        }
        models[index] = new Model(levels, cells, rock.centre(), rock.radius());
    }

    void upload(StoneRecipe.Part part, Texture texture) {
        if (texture != null) layers[part.ordinal()] = textures.add(texture.levels());
    }

    private Model modelOf(Asteroids.Rock rock) {
        return rock.small() ? models[(int) (rock.which() * small)] : models[small + (int) (rock.which() * (models.length - small))];
    }

    /** Once all models are there, as where the middle of each is belongs to it. As {@link AsteroidShader#ROCKS} is laid out. */
    private void sendRocks() {
        ByteBuffer out = ByteBuffer.allocateDirect(rocks.size() * AsteroidShader.ROCK_BYTES).order(ByteOrder.nativeOrder());
        for (int i = 0; i < rocks.size(); i++) {
            Asteroids.Rock rock  = rocks.get(i);
            Model          model = modelOf(rock);
            float[]        c     = model.centre();
            put(out, rock.place(), rock.scale());
            put(out, rock.axis(), rock.turn());
            put(out, new V(c[0], c[1], c[2]), rock.spin());
            put(out, new V(rock.shade(), 0, 0), 0);
            places[5 * i]     = (float) rock.place().x();
            places[5 * i + 1] = (float) rock.place().y();
            places[5 * i + 2] = (float) rock.place().z();
            places[5 * i + 3] = (float) (model.radius() * rock.scale());
            places[5 * i + 4] = (float) rock.scale();
        }
        records = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        glNamedBufferStorage(records, out.flip(), 0);
    }

    private static void put(ByteBuffer out, V v, double w) {
        out.putFloat((float) v.x()).putFloat((float) v.y()).putFloat((float) v.z()).putFloat((float) w);
    }

    // ---- Drawing (GL thread) -----------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        if (records == 0) sendRocks();
        Vec3f   camera = frame.view().cameraPos();
        float   zoom   = frame.view().projection().m11();
        boolean begun  = false;
        for (int i = 0; i < rocks.size(); i++) {
            float  x = places[5 * i] - camera.x(), y = places[5 * i + 1] - camera.y(), z = places[5 * i + 2] - camera.z();
            float  radius = places[5 * i + 3];
            double away   = Math.sqrt(x * x + y * y + z * z);
            // From far off they are only dust, and what is far smaller than a pixel would flicker.
            if (radius / away * zoom * frame.height() / 2 < LEAST_PIXELS || !frame.sight().sphere(x, y, z, radius)) continue;
            if (!begun) {
                begin(camera);
                begun = true;
            }
            Model model = modelOf(rocks.get(i));
            // As if it were nearer by as much as it is smaller: what counts is how many pixels a cell of the grid has.
            double near = Math.max(away - radius, 0) / places[5 * i + 4];
            pool.draw(model.levels()[RockGalleryRenderer.level(near, model.cells(), frame.height(), zoom)], i);
        }
        if (!begun) return;
        glBindVertexArray(0);
        shader.stopShader();
    }

    private void begin(Vec3f camera) {
        int fine = layers[StoneRecipe.Part.DETAIL.ordinal()], across = layers[StoneRecipe.Part.ACROSS.ordinal()];
        shader.startShader();
        V sun = Body.SUN.place();
        shader.load((float) sequence.shown(), (float) (sun.x() - camera.x()), (float) (sun.y() - camera.y()), (float) (sun.z() - camera.z()), fine, across < 0 ? fine : across, layers[StoneRecipe.Part.LARGE.ordinal()]);
        textures.bind(AsteroidShader.TEXTURES);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, AsteroidShader.ROCKS, records);
        pool.bind();
    }
}