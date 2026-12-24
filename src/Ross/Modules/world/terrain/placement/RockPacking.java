package Ross.Modules.world.terrain.placement;

/**
 * The words of {@link RockTile#look}, which the rock vertex shader unpacks:
 * <ol start="0">
 * <li>turn from the mesh to the world as a quaternion, x and y: two signed normalised 16-bit numbers, x low
 * <li>its z and w, likewise
 * <li>normal of the ground under the rock, x and z likewise; y is positive and follows from them.
 *     For a plate instead its number among those of the square, see {@link PlateLie}
 * <li>metres above sea level of the ground under the mesh's origin, a float
 * <li>soil colour as red, green, blue from the lowest byte up, then in the highest how much soil lies on and creeps up
 *     the rock: 0 for bare rock with a hard line at its foot, as on sand
 * <li>in the low twelve bits how damp the climate is where it lies, 0 to 1, which decides the colour of its stone; in
 *     the next four which of the world's stones that is, and in the upper half how many centimetres its undersides are
 *     let down, see {@link Dropped}
 * </ol>
 */
public final class RockPacking {

    private RockPacking() { }

    public static int pair(double a, double b) {
        return (signed(a) & 0xFFFF) | signed(b) << 16;
    }

    /** @param rgb 0xRRGGBB */
    public static int soil(int rgb, double amount) {
        int share = (int) Math.round(Math.max(0, Math.min(1, amount)) * 255);
        return share << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF;
    }

    static int stone(double damp, int slot, double dropped) {
        return (int) Math.round(Math.max(0, Math.min(1, damp)) * 4095) | slot << 12 | (int) Math.round(dropped * 100) << 16;
    }

    /** Metres that the undersides of a rock are let down, from the last word of its look. */
    public static float dropped(int stone) { return (stone >>> 16) * 0.01f; }

    private static int signed(double v) {
        return (int) Math.round(Math.max(-1, Math.min(1, v)) * 32767);
    }
}
