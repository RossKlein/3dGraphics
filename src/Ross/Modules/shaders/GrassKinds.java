package Ross.Modules.shaders;

import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassPictures;
import org.lwjgl.opengl.GL20;

/** What the shaders that place grass and the one that draws it have in common, see {@code res/shaders/grass/kinds.glsl}. */
final class GrassKinds {

    // Fixed by layout qualifiers in the GLSL.
    private static final int KINDS = 0, ROWS = 9;
    static final int SECONDS = 64;

    static ShaderDefines defines() {
        return new ShaderDefines().put("KINDS", Grass.values().length).put("THINNING", (float) Grass.THINNING);
    }

    /** What {@code grass/cover.glsl} needs to know of the pictures. */
    static ShaderDefines pictures(ShaderDefines defines) {
        for (int i = 0; i < GrassPictures.STEEPNESS.length; i++) defines.put("VIEW_" + (char) ('A' + i), (float) GrassPictures.STEEPNESS[i]);
        Grass[]    kinds   = GrassPictures.KINDS;
        double[][] grows   = new double[kinds.length][], heeding = new double[kinds.length][], ends = new double[kinds.length][];
        for (int i = 0; i < kinds.length; i++) {
            grows[i]   = new double[] {kinds[i].density, kinds[i].gather, kinds[i].patch, kinds[i].patched};
            heeding[i] = new double[] {kinds[i].heeds(), kinds[i].toned() ? 1 : 0, kinds[i] == Grass.TALL ? 1 : 0, kinds[i] == Grass.COAST ? 1 : 0};
            ends[i]    = new double[] {kinds[i].range(), kinds[i].open() ? 1 : 0, 0, 0};
        }
        return defines.putRows("GRASS_GROWS", grows).putRows("GRASS_HEEDS", heeding).putRows("GRASS_ENDS", ends).put("VIEW_METRES", (float) GrassPictures.METRES).put("VIEW_WAYS", GrassPictures.WAYS);
    }

    /** Sets the numbers of every kind, for good. The shader must be started. */
    static void load() {
        float[] rows = new float[4 * ROWS * Grass.values().length];
        for (Grass kind : Grass.values()) {
            int at = ROWS * kind.ordinal();
            put(rows, at, kind.low, kind.high, kind.radius, kind.width);
            put(rows, at + 1, kind.blades, kind.lean, kind.curve, kind.sway);
            putColour(rows, at + 2, kind.root, kind.headShare);
            putColour(rows, at + 3, kind.tip, kind.head.ordinal());
            putColour(rows, at + 4, kind.dead, kind.deadShare);
            putColour(rows, at + 5, kind.headColour, kind.downwind);
            put(rows, at + 6, kind.range(), kind.density, kind.gather, kind.whole());
            putColour(rows, at + 7, kind.other, kind.otherShare);
            put(rows, at + 8, kind.patch, kind.patched, kind.heeds(), kind.toned() ? 2 : kind.laid() ? 1 : 0);
        }
        GL20.glUniform4fv(KINDS, rows);
    }

    private static void put(float[] rows, int row, double a, double b, double c, double d) {
        rows[4 * row]     = (float) a;
        rows[4 * row + 1] = (float) b;
        rows[4 * row + 2] = (float) c;
        rows[4 * row + 3] = (float) d;
    }

    private static void putColour(float[] rows, int row, int rgb, double more) {
        put(rows, row, (rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0, more);
    }

    private GrassKinds() { }
}