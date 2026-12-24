package Ross.Instance.features.minimap;

import Ross.Modules.math.Mat4f;
import Ross.Modules.math.Vec4f;
import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.shaders.MinimapShader;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.world.terrain.region.RegionCoord;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.lwjgl.opengl.GL46.*;

/**
 * Draws the map from one texture of {@link #SLOTS} by {@link #SLOTS} regions, in which a region always has the same
 * place and the texture repeats. So nothing moves as the camera does, and a new region replaces one far behind.
 */
final class MinimapRenderer implements RenderFeature {

    /** Metres from the camera that the largest map reaches, which is as far as there is sure to be ground. */
    static final double REACH = 5000;

    /** Regions along a side, a power of two. More than {@link #REACH} can touch, or two would want the same place. */
    private static final int SLOTS  = 4;
    private static final int TEXELS = SLOTS * RegionCoord.CELLS;

    /** Of the small map: metres that it reaches, its side as a share of the window's height, and pixels to the edge. */
    private static final double SMALL_REACH  = 2500;
    private static final float  SMALL_SHARE  = 0.28f, LARGE_SHARE = 0.84f;
    private static final float  SMALL_MARGIN = 14f;

    private enum Size { SMALL, LARGE, NONE }

    private record Picture(RegionCoord which, int[] pixels) { }

    private final Queue<Picture> arrived = new ConcurrentLinkedQueue<>();
    /** Which region is in each place, null for none. */
    private final RegionCoord[]  held    = new RegionCoord[SLOTS * SLOTS];

    private volatile Size size = Size.SMALL;

    private MinimapShader  shader;
    private FullscreenQuad quad;
    private int            texture;

    @Override public RenderStage stage() { return RenderStage.UI; }

    /** From any thread, as is {@link #show}. */
    void nextSize() {
        size = Size.values()[(size.ordinal() + 1) % Size.values().length];
    }

    /** @param pixels as {@code MapPainter.paint} gives them */
    void show(RegionCoord which, int[] pixels) {
        arrived.add(new Picture(which, pixels));
    }

    @Override
    public void init(GpuScope gpu) {
        shader  = gpu.own(new MinimapShader(), MinimapShader::exit);
        quad    = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        texture = gpu.own(glCreateTextures(GL_TEXTURE_2D), id -> glDeleteTextures(id));
        // Some mip levels only: the large map is about one cell to a pixel, and less on a small window.
        glTextureStorage2D(texture, 4, GL_RGBA8, TEXELS, TEXELS);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glClearTexImage(texture, 0, GL_RGBA, GL_UNSIGNED_BYTE, (int[]) null);
        glGenerateTextureMipmap(texture);
    }

    @Override
    public void draw(RenderFrame frame) {
        FrameSnapshot view = frame.view();
        double x = view.cameraPos().x(), z = view.cameraPos().z();
        fill(x, z);

        Size now = size;
        if (now == Size.NONE) return;
        boolean small = now == Size.SMALL;
        float half = Math.min(frame.width(), frame.height()) * (small ? SMALL_SHARE : LARGE_SHARE) / 2;
        float centreX = small ? frame.width() - SMALL_MARGIN - half : frame.width() / 2f;
        float centreY = small ? SMALL_MARGIN + half : frame.height() / 2f;

        // Where the world's north and east come out in the camera's space says which way it looks.
        Mat4f  matrix  = view.view();
        float  east    = -matrix.matrixVecMult(matrix, new Vec4f(1, 0, 0, 0)).z;
        float  south   = -matrix.matrixVecMult(matrix, new Vec4f(0, 0, 1, 0)).z;
        double heading = Math.atan2(east, -south);

        shader.startShader();
        shader.loadPlace(2 * centreX / frame.width() - 1, 2 * centreY / frame.height() - 1,
                2 * half / frame.width(), 2 * half / frame.height(), half);
        // Within the texture, as a cell far from the origin is too large a number for a shader's floats.
        shader.loadMap((float) (cell(x) / TEXELS), (float) (cell(z) / TEXELS),
                (float) ((small ? SMALL_REACH : REACH) / RegionCoord.CELL_SIZE / TEXELS));
        shader.loadHeading((float) Math.sin(heading), (float) Math.cos(heading));
        glBindTextureUnit(0, texture);
        quad.draw();
        glBindTextureUnit(0, 0);
        shader.stopShader();
    }

    /** A position as a place in the texture, in texels; a cell lies at the middle of its texel. */
    private static double cell(double metres) {
        double cell = metres / RegionCoord.CELL_SIZE + 0.5;
        return cell - Math.floor(cell / TEXELS) * TEXELS;
    }

    /** Copies in what has been painted, and empties places that still hold a region from elsewhere. */
    private void fill(double x, double z) {
        boolean changed = false;
        for (Picture picture = arrived.poll(); picture != null; picture = arrived.poll()) {
            int sx = Math.floorMod(picture.which.x(), SLOTS), sz = Math.floorMod(picture.which.z(), SLOTS);
            glTextureSubImage2D(texture, 0, sx * RegionCoord.CELLS, sz * RegionCoord.CELLS,
                    RegionCoord.CELLS, RegionCoord.CELLS, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, picture.pixels);
            held[sz * SLOTS + sx] = picture.which;
            changed = true;
        }

        RegionCoord from = RegionCoord.at(x - REACH, z - REACH), to = RegionCoord.at(x + REACH, z + REACH);
        for (int rz = from.z(); rz <= to.z(); rz++) {
            for (int rx = from.x(); rx <= to.x(); rx++) {
                int sx = Math.floorMod(rx, SLOTS), sz = Math.floorMod(rz, SLOTS);
                RegionCoord there = held[sz * SLOTS + sx];
                if (there == null || there.x() == rx && there.z() == rz) continue;
                glClearTexSubImage(texture, 0, sx * RegionCoord.CELLS, sz * RegionCoord.CELLS, 0,
                        RegionCoord.CELLS, RegionCoord.CELLS, 1, GL_RGBA, GL_UNSIGNED_BYTE, (int[]) null);
                held[sz * SLOTS + sx] = null;
                changed = true;
            }
        }
        if (changed) glGenerateTextureMipmap(texture);
    }
}
