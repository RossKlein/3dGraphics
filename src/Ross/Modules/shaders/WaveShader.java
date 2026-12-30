package Ross.Modules.shaders;

import org.lwjgl.opengl.GL20;

/** One step of working out the waves of the open sea, see {@code res/shaders/waves/}. */
public final class WaveShader extends Shader {

    /** Points along a side of each tile, a power of two. */
    public static final int SIDE = 256;
    /** Seconds after which the sea begins again, without a jump. */
    public static final float TURN = 256;

    /**
     * To each size of tile: metres across it, and radians a metre from which on and up to which it has waves. Each begins where the one before
     * ends, at six waves to its own tile. No size is a multiple of another, so that they do not repeat together.
     */
    private static final double[][] BANDS = bands(3989, 797, 151, 23);
    public  static final int        SIZES = BANDS.length;

    // Fixed by layout qualifiers in the GLSL.
    private static final int FIRST = 0, SECOND = 1;

    private WaveShader(String file) { super("/shaders/waves/" + file, defines()); }

    public static WaveShader spectrum() { return new WaveShader("spectrum.glsl"); }
    public static WaveShader fft()      { return new WaveShader("fft.glsl"); }
    public static WaveShader assemble() { return new WaveShader("assemble.glsl"); }
    /** The picture of foam. */
    public static WaveShader web()      { return new WaveShader("web.glsl"); }

    static ShaderDefines defines() {
        return new ShaderDefines().put("SIDE", SIDE).put("STAGES", Integer.numberOfTrailingZeros(SIDE)).put("TURN", TURN).putRows("WAVE_BANDS", BANDS);
    }

    private static double[][] bands(double... across) {
        double[][] rows = new double[across.length][];
        for (int i = 0; i < rows.length; i++) {
            double from = i == 0 ? 0 : 12 * Math.PI / across[i];
            double to   = i + 1 < rows.length ? 12 * Math.PI / across[i + 1] : 1e6;
            rows[i] = new double[] {across[i], from, to, 0};
        }
        return rows;
    }

    /**
     * For {@link #spectrum}. The shader has to be started, as for the others.
     *
     * @param seconds 0 to {@link #TURN}
     * @param x       where the wind blows to, with {@code z} of length 1
     * @param speed   metres a second
     */
    public void setWind(float seconds, float x, float z, float speed) {
        GL20.glUniform1f(FIRST, seconds);
        GL20.glUniform3f(SECOND, x, z, speed);
    }

    /** For {@link #fft}: along columns, or else rows. */
    public void setUpward(boolean upward) { GL20.glUniform1i(FIRST, upward ? 1 : 0); }

    /** For {@link #assemble}: seconds since the last time. */
    public void setStep(float seconds) { GL20.glUniform1f(FIRST, seconds); }

    @Override protected void bindAttributes() { }
}
