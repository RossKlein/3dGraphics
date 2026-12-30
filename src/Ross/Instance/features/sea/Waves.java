package Ross.Instance.features.sea;

import Ross.Modules.render.GpuScope;
import Ross.Modules.shaders.WaveShader;
import Ross.Modules.weather.Air;

import static org.lwjgl.opengl.GL46.*;

/**
 * The waves of the open sea, worked out on the graphics card in every frame: thousands of waves, as strong as the wind makes them, are added up
 * by a fast Fourier transform, for four sizes of tile that repeat and lie over each other. For {@code common/waves.glsl}.
 */
final class Waves {

    // Fixed by layout qualifiers in the GLSL.
    private static final int SHIFTS_UNIT = 12, SLOPES_UNIT = 13, WEB_UNIT = 14;

    private static final int SIDE = WaveShader.SIDE, SIZES = WaveShader.SIZES, GROUP = 8, WEB = 1024;
    private static final int LEVELS = Integer.numberOfTrailingZeros(SIDE) + 1;

    /** Metres a second of a fresh wind, which is 1 for the weather, and the least there is over the sea. */
    private static final float FRESH = 29, LEAST = 10;

    private final WaveShader spectrum, fft, assemble;
    /** After so many turns, some three hours, even the rare big waves at the shore begin again. */
    private static final int TURNS = 42;

    private final int one, two, shifts, slopes, web;
    private double seconds;
    private int    turns;

    Waves(GpuScope gpu) {
        spectrum = gpu.own(WaveShader.spectrum(), WaveShader::exit);
        fft      = gpu.own(WaveShader.fft(),      WaveShader::exit);
        assemble = gpu.own(WaveShader.assemble(), WaveShader::exit);
        one      = tiles(gpu, GL_RGBA32F, 1);
        two      = tiles(gpu, GL_RGBA32F, 1);
        shifts   = tiles(gpu, GL_RGBA16F, LEVELS);
        slopes   = tiles(gpu, GL_RGBA16F, LEVELS);
        glTextureParameterf(slopes, GL_TEXTURE_MAX_ANISOTROPY, 8);
        glClearTexImage(slopes, 0, GL_RGBA, GL_FLOAT, new float[4]);
        web      = web(gpu);
    }

    private static int tiles(GpuScope gpu, int format, int levels) {
        int id = gpu.own(glCreateTextures(GL_TEXTURE_2D_ARRAY), it -> glDeleteTextures(it));
        glTextureStorage3D(id, levels, format, SIDE, SIDE, SIZES);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, levels > 1 ? GL_LINEAR_MIPMAP_LINEAR : GL_NEAREST);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, levels > 1 ? GL_LINEAR : GL_NEAREST);
        return id;
    }

    private static int web(GpuScope gpu) {
        int id = gpu.own(glCreateTextures(GL_TEXTURE_2D), it -> glDeleteTextures(it));
        glTextureStorage2D(id, Integer.numberOfTrailingZeros(WEB) + 1, GL_R8, WEB, WEB);
        glTextureParameteri(id, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTextureParameteri(id, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameterf(id, GL_TEXTURE_MAX_ANISOTROPY, 8);
        WaveShader shader = WaveShader.web();
        shader.startShader();
        glBindImageTexture(0, id, 0, false, 0, GL_WRITE_ONLY, GL_R8);
        glDispatchCompute(WEB / GROUP, WEB / GROUP, 1);
        glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_FRAMEBUFFER_BARRIER_BIT);
        shader.exit();
        glGenerateTextureMipmap(id);
        return id;
    }

    /** Moves them on. */
    void advance(Air air, double step) {
        seconds += step;
        if (seconds >= WaveShader.TURN) {
            seconds %= WaveShader.TURN;
            turns = (turns + 1) % TURNS;
        }
        glBindImageTexture(0, one, 0, true, 0, GL_READ_WRITE, GL_RGBA32F);
        glBindImageTexture(1, two, 0, true, 0, GL_READ_WRITE, GL_RGBA32F);

        spectrum.startShader();
        spectrum.setWind((float) seconds, air.windX(), air.windZ(), Math.max(LEAST, FRESH * air.wind()));
        glDispatchCompute(SIDE / GROUP, SIDE / GROUP, SIZES);

        fft.startShader();
        for (int pass = 0; pass < 2; pass++) {
            glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
            fft.setUpward(pass == 1);
            glDispatchCompute(SIDE, SIZES, 1);
        }

        glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
        assemble.startShader();
        assemble.setStep((float) step);
        glBindImageTexture(2, shifts, 0, true, 0, GL_WRITE_ONLY, GL_RGBA16F);
        glBindImageTexture(3, slopes, 0, true, 0, GL_READ_WRITE, GL_RGBA16F);
        glDispatchCompute(SIDE / GROUP, SIDE / GROUP, SIZES);
        assemble.stopShader();
        glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT | GL_FRAMEBUFFER_BARRIER_BIT | GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
        glGenerateTextureMipmap(shifts);
        glGenerateTextureMipmap(slopes);
    }

    /** 0 to {@link WaveShader#TURN}, after which they begin again. */
    float seconds() { return (float) seconds; }

    /** How often they have begun again, itself up to {@link #TURNS}. */
    int turns() { return turns; }

    void bind() {
        glBindTextureUnit(SHIFTS_UNIT, shifts);
        glBindTextureUnit(SLOPES_UNIT, slopes);
        glBindTextureUnit(WEB_UNIT, web);
    }

    void unbind() {
        for (int unit : new int[] {SHIFTS_UNIT, SLOPES_UNIT, WEB_UNIT}) glBindTextureUnit(unit, 0);
    }
}
