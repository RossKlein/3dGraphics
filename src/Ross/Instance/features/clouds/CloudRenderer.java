package Ross.Instance.features.clouds;

import Ross.Modules.math.Vec3f;
import Ross.Modules.render.FullscreenQuad;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.render.SunShade;
import Ross.Modules.shaders.CloudShader;
import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.weather.Air;
import Ross.Modules.weather.WeatherMap;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL45.*;

/**
 * Clouds that can be flown through. A compute shader goes along the view rays of a picture with a quarter of the pixels, which is
 * blended with those before it and laid over the world.
 *
 * <p>They shade the land around by a map of how much sun gets through them. As that drifts along with them, a few rows of
 * it a frame keep it up to date. A small copy comes back to the processor some frames later, for {@link #dark}.
 *
 * <p>Water mirrors them from a small picture of the whole sky, seen from the sea below the camera, see
 * {@code common/cloudmirror.glsl}. There are two: one is shown while the next is drawn, over a few frames.
 */
public final class CloudRenderer implements RenderFeature, SunShade {

    // As res/shaders/common/cloudshade.glsl has them.
    private static final float BASE = 1500, PERIOD = 25600, LOWEST_SUN = .15f, DARK = .18f;
    private static final int   SHADE_UNIT = 10;
    // As res/shaders/common/cloudmirror.glsl has them.
    private static final int   MIRROR_UNIT = 18, MIRROR_BLOCK = 5, MIRROR_LEVELS = 6;

    /** Texels along a side of the picture that water mirrors, how much of it is new each time, and metres to jump after which all is. */
    private static final int   MIRROR = 512;
    private static final float MIRROR_NEW = .20f, MIRROR_JUMP = 1000;

    private static final int SHAPE = 128, DETAIL = 64, GROUP = 8;
    /** Texels of the map of shade along a side, and rows of it that are drawn in a frame: many while the light changes. */
    private static final int SHADES = 1024, ROWS = 16, ROWS_CHANGING = 128;
    private static final int BLOCKS = SHADES / CloudShader.BLOCK;
    private static final float BLOCK = PERIOD / BLOCKS;
    /** Metres around something within which there must be no sun either. */
    private static final float MARGIN = 35;
    /** By how much sun or cover may differ from what the map was drawn for, and by how many metres its middle. */
    private static final float CHANGED = .01f, MOVED = 4000;

    private final byte[] lit = new byte[BLOCKS * BLOCKS];    // the most sun in each block

    private GpuScope       gpu;
    private CloudShader    shade, lightest, march, blend, show, mirrored;
    private FullscreenQuad quad;
    private int  shape, detail, weather;     // textures; weather is 0 until uploaded
    private int  shades, small, readback;
    private long coming;                     // a fence behind the copy, or 0
    private int  row;                        // the next to be drawn
    private int  wrong;                      // rows that are still of a light that was very different
    private Air  drawnFor;                   // the weather that the others are drawn for, as is drawnSun
    private Vec3f drawnSun;
    private float drawnX, drawnZ;            // its middle then

    private final int[] mirrors = new int[2];
    private int   mirrorBlock, mirrorsDrawn, mirrorPart;    // the picture that is shown is the one drawn last
    private float mirrorX, mirrorZ, nextX, nextZ;           // metres in the air where it is seen from, and the same of the next

    private int   width, height, rough, away, frames;
    private final int[] blends = new int[2];
    private FrameSnapshot before;

    // of the frame
    private float originX, originY, originZ, slantX, slantZ, widen;

    @Override public RenderStage stage() { return RenderStage.TRANSPARENT; }

    @Override
    public void init(GpuScope gpu) {
        this.gpu = gpu;
        shade    = gpu.own(CloudShader.shade(), CloudShader::exit);
        lightest = gpu.own(CloudShader.lightest(), CloudShader::exit);
        march    = gpu.own(CloudShader.march(), CloudShader::exit);
        blend    = gpu.own(CloudShader.blend(), CloudShader::exit);
        show     = gpu.own(CloudShader.show(), CloudShader::exit);
        mirrored = gpu.own(CloudShader.mirrored(), CloudShader::exit);
        quad     = gpu.own(new FullscreenQuad(), FullscreenQuad::dispose);
        shape    = noise(CloudShader.shape(), SHAPE);
        detail   = noise(CloudShader.detail(), DETAIL);
        shades   = gpu.own(texture(GL_R8, SHADES, SHADES, GL_LINEAR, GL_REPEAT), id -> glDeleteTextures(id));
        small    = gpu.own(texture(GL_R8, BLOCKS, BLOCKS, GL_NEAREST, GL_REPEAT), id -> glDeleteTextures(id));
        readback = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        glNamedBufferStorage(readback, lit.length, GL_MAP_READ_BIT);
        for (int i = 0; i < mirrors.length; i++) {
            mirrors[i] = gpu.own(glCreateTextures(GL_TEXTURE_2D), id -> glDeleteTextures(id));
            glTextureStorage2D(mirrors[i], MIRROR_LEVELS, GL_RGBA16F, MIRROR, MIRROR);
            glTextureParameteri(mirrors[i], GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTextureParameteri(mirrors[i], GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTextureParameteri(mirrors[i], GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTextureParameteri(mirrors[i], GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            // no cloud and all of the sky, until there is one
            glClearTexImage(mirrors[i], 0, GL_RGBA, GL_FLOAT, new float[] {0, 0, 0, 1});
            glGenerateTextureMipmap(mirrors[i]);
        }
        mirrorBlock = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        glNamedBufferStorage(mirrorBlock, new float[4], GL_DYNAMIC_STORAGE_BIT);
        // The pictures are replaced when the window changes its size, and the fence with every copy.
        gpu.own(this, CloudRenderer::disposePictures);
        gpu.own(this, CloudRenderer::disposeFence);
        java.util.Arrays.fill(lit, (byte) 255);
    }

    private int noise(CloudShader shader, int side) {
        int texture = gpu.own(glCreateTextures(GL_TEXTURE_3D), id -> glDeleteTextures(id));
        glTextureStorage3D(texture, Integer.numberOfTrailingZeros(side) - 1, GL_R8, side, side, side);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        repeat(texture);
        shader.startShader();
        glBindImageTexture(0, texture, 0, true, 0, GL_WRITE_ONLY, GL_R8);
        glDispatchCompute(side / GROUP, side / GROUP, side / GROUP);
        glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_FRAMEBUFFER_BARRIER_BIT);
        shader.exit();
        glGenerateTextureMipmap(texture);
        return texture;
    }

    private static void repeat(int texture) {
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_R, GL_REPEAT);
    }

    private static int texture(int format, int width, int height, int filter, int wrap) {
        int texture = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(texture, 1, format, width, height);
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, filter);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, filter);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, wrap);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, wrap);
        return texture;
    }

    void upload(ByteBuffer map) {
        weather = gpu.own(glCreateTextures(GL_TEXTURE_3D), id -> glDeleteTextures(id));
        glTextureStorage3D(weather, 1, GL_RGBA8, WeatherMap.SIDE, WeatherMap.SIDE, WeatherMap.TIMES);
        glTextureSubImage3D(weather, 0, 0, 0, 0, WeatherMap.SIDE, WeatherMap.SIDE, WeatherMap.TIMES, GL_RGBA, GL_UNSIGNED_BYTE, map);
        glTextureParameteri(weather, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(weather, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        repeat(weather);
    }

    // ---- Shade -------------------------------------------------------------

    @Override public SunShade shade() { return weather == 0 ? null : this; }

    @Override
    public void prepare(RenderFrame frame) {
        glBindBufferBase(GL_UNIFORM_BUFFER, MIRROR_BLOCK, mirrorBlock);
        glBindTextureUnit(MIRROR_UNIT, mirrors[mirrorsDrawn & 1]);
        if (weather == 0) return;
        FrameSnapshot view = frame.view();
        Air   air = view.air();
        Vec3f sun = view.sunDir(), eye = view.cameraPos();
        float up  = Math.max(sun.y(), LOWEST_SUN);
        slantX    = sun.x() / up;
        slantZ    = sun.z() / up;
        widen     = (float) Math.sqrt(1 + slantX * slantX + slantZ * slantZ);
        originX   = eye.x() - air.driftX();
        originY   = BASE - eye.y();
        originZ   = eye.z() - air.driftZ();

        bindFields();
        boolean first = drawnFor == null;
        float middleX = originX + slantX * originY, middleZ = originZ + slantZ * originY;
        if (first || Math.abs(middleX - drawnX) > MOVED || Math.abs(middleZ - drawnZ) > MOVED || differs(sun.x(), drawnSun.x()) || differs(sun.y(), drawnSun.y())
                || differs(air.cover(), drawnFor.cover()) || differs(air.tall(), drawnFor.tall())) {
            wrong    = SHADES;
            drawnFor = air;
            drawnSun = sun;
            drawnX   = middleX;
            drawnZ   = middleZ;
        }
        int rows = Math.min(first ? SHADES : wrong > 0 ? ROWS_CHANGING : ROWS, SHADES - row);
        wrong = Math.max(0, wrong - rows);
        shade.startShader();
        shade.setFirst(row);
        glBindImageTexture(0, shades, 0, false, 0, GL_WRITE_ONLY, GL_R8);
        glDispatchCompute(SHADES / GROUP, rows / GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);
        row = (row + rows) % SHADES;
        fetch();
        if (row == 0) send();
        shade.stopShader();
        glBindTextureUnit(SHADE_UNIT, shades);
        drawMirror();
    }

    private static boolean differs(float a, float b) { return Math.abs(a - b) > CHANGED; }

    private void bindFields() {
        glBindTextureUnit(0, shape);
        glBindTextureUnit(1, detail);
        glBindTextureUnit(2, weather);
    }

    /** Has the small copy sent to the processor, unless one is on its way. */
    private void send() {
        if (coming != 0) return;
        lightest.startShader();
        glBindTextureUnit(0, shades);
        glBindImageTexture(0, small, 0, false, 0, GL_WRITE_ONLY, GL_R8);
        glDispatchCompute(BLOCKS / GROUP, BLOCKS / GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_PIXEL_BUFFER_BARRIER_BIT);
        glBindBuffer(GL_PIXEL_PACK_BUFFER, readback);
        glGetTextureImage(small, 0, GL_RED, GL_UNSIGNED_BYTE, lit.length, 0L);
        glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
        coming = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
    }

    /** Takes it once it is there. */
    private void fetch() {
        if (coming == 0 || glClientWaitSync(coming, 0, 0) == GL_TIMEOUT_EXPIRED) return;
        ByteBuffer mapped = glMapNamedBufferRange(readback, 0, lit.length, GL_MAP_READ_BIT);
        if (mapped != null) {
            mapped.get(lit);
            glUnmapNamedBuffer(readback);
        }
        disposeFence();
    }

    private void disposeFence() {
        if (coming != 0) glDeleteSync(coming);
        coming = 0;
    }

    /** Along the way to the sun, so that all that something would cast its shadow on is as dark as it is itself. */
    @Override
    public boolean dark(float x, float y, float z, float radius) {
        float up = originY - y;
        if (up <= 0) return false;
        float reach = radius * widen + MARGIN, atX = originX + x + slantX * up, atZ = originZ + z + slantZ * up;
        int toX = (int) Math.floor((atX + reach) / BLOCK), toZ = (int) Math.floor((atZ + reach) / BLOCK);
        for (int j = (int) Math.floor((atZ - reach) / BLOCK); j <= toZ; j++) {
            for (int i = (int) Math.floor((atX - reach) / BLOCK); i <= toX; i++) {
                if ((lit[(j & BLOCKS - 1) * BLOCKS + (i & BLOCKS - 1)] & 255) >= DARK * 255) return false;
            }
        }
        return true;
    }

    // ---- What water mirrors ------------------------------------------------

    /** Draws the next part of the next picture, or all of it if the one that is shown is of somewhere else, and shows it once it is done. */
    private void drawMirror() {
        boolean first = mirrorsDrawn == 0 || Math.abs(originX - mirrorX) > MIRROR_JUMP || Math.abs(originZ - mirrorZ) > MIRROR_JUMP;
        if (first) mirrorPart = 0;
        if (mirrorPart == 0) {
            nextX = originX;
            nextZ = originZ;
        }
        bindFields();
        mirrored.startShader();
        mirrored.setFirst(mirrorsDrawn % 64);
        mirrored.setMirror(nextX, nextZ, nextX - mirrorX, nextZ - mirrorZ, first ? 1 : MIRROR_NEW);
        int next = mirrors[~mirrorsDrawn & 1];
        glBindImageTexture(0, next, 0, false, 0, GL_WRITE_ONLY, GL_RGBA16F);
        for (int parts = first ? CloudShader.MIRROR_PARTS : 1; parts > 0; parts--) {
            mirrored.setPart(mirrorPart++);
            glDispatchCompute(MIRROR / GROUP, MIRROR / GROUP / CloudShader.MIRROR_PARTS, 1);
        }
        mirrored.stopShader();
        if (mirrorPart == CloudShader.MIRROR_PARTS) {
            glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_FRAMEBUFFER_BARRIER_BIT);
            glGenerateTextureMipmap(next);
            glBindTextureUnit(MIRROR_UNIT, next);
            mirrorX    = nextX;
            mirrorZ    = nextZ;
            mirrorPart = 0;
            mirrorsDrawn++;
        }
        glNamedBufferSubData(mirrorBlock, 0, new float[] {originX - mirrorX, originZ - mirrorZ});
    }

    // ---- The clouds --------------------------------------------------------

    @Override
    public void draw(RenderFrame frame) {
        Air air = frame.view().air();
        if (weather == 0 || air.cover() < .01f && air.wisps() < .01f && air.waves() < .01f) return;
        resize((frame.width() + 1) / 2, (frame.height() + 1) / 2);
        int across = (width + GROUP - 1) / GROUP, down = (height + GROUP - 1) / GROUP;

        bindFields();
        glBindTextureUnit(3, frame.depthTexture());
        march.startShader();
        march.setFirst(frames % 64);
        glBindImageTexture(0, rough, 0, false, 0, GL_WRITE_ONLY, GL_RGBA16F);
        glBindImageTexture(1, away, 0, false, 0, GL_WRITE_ONLY, GL_R32F);
        glDispatchCompute(across, down, 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);

        blend.startShader();
        setBefore(frame.view());
        glBindTextureUnit(0, rough);
        glBindTextureUnit(1, away);
        glBindTextureUnit(2, blends[~frames & 1]);
        glBindImageTexture(0, blends[frames & 1], 0, false, 0, GL_WRITE_ONLY, GL_RGBA16F);
        glDispatchCompute(across, down, 1);
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT);

        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_ONE, GL_SRC_ALPHA, GL_ZERO, GL_ONE);
        glBindTextureUnit(0, blends[frames & 1]);
        glBindTextureUnit(1, frame.depthTexture());
        show.startShader();
        quad.draw();
        show.stopShader();
        for (int unit = 0; unit < 4; unit++) glBindTextureUnit(unit, 0);
        frames++;
    }

    private void setBefore(FrameSnapshot now) {
        if (before == null) {
            blend.setNoneBefore();
        } else {
            Vec3f a = before.cameraPos(), b = now.cameraPos();
            Air   c = before.air(), d = now.air();
            blend.setBefore(before.view(), before.projection(), b.x() - a.x() - (d.driftX() - c.driftX()), b.y() - a.y(),
                    b.z() - a.z() - (d.driftZ() - c.driftZ()));
        }
        before = now;
    }

    private void resize(int width, int height) {
        if (this.width == width && this.height == height) return;
        disposePictures();
        this.width  = width;
        this.height = height;
        rough     = texture(GL_RGBA16F, width, height, GL_NEAREST, GL_CLAMP_TO_EDGE);
        away      = texture(GL_R32F, width, height, GL_NEAREST, GL_CLAMP_TO_EDGE);
        blends[0] = texture(GL_RGBA16F, width, height, GL_LINEAR, GL_CLAMP_TO_EDGE);
        blends[1] = texture(GL_RGBA16F, width, height, GL_LINEAR, GL_CLAMP_TO_EDGE);
        before    = null;
    }

    private void disposePictures() {
        glDeleteTextures(new int[] {rough, away, blends[0], blends[1]});    // ignores 0
    }
}
