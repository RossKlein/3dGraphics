package Ross.Modules.world.terrain.far;

import Ross.Modules.world.terrain.region.RegionCoord;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * All the land around a place out to some 30 km, put together from {@link FarPiece}s. They may come from several threads at once and in any
 * order; whoever brings the last one gets it finished.
 */
public final class FarLand {

    /** Regions along a side, and points. */
    private static final int REGIONS = 8;
    public static final int  SIDE    = REGIONS * FarPiece.SIDE;

    /** Metres from the place in the middle to which there is land on all sides at least. */
    public static final float REACH = (REGIONS - 1) / 2f * RegionCoord.CELLS * RegionCoord.CELL_SIZE;

    /** The coordinates of its first region. */
    private final int firstX, firstZ;

    /** A float, metres above the sea, and four bytes each, as {@link FarPiece} has them; ready for the graphics card. */
    private final ByteBuffer heights = floats(), colours = floats(), looks = floats();

    private final AtomicInteger missing = new AtomicInteger(REGIONS * REGIONS);

    /** Around a place in metres. */
    public FarLand(double x, double z) {
        firstX = first(x);
        firstZ = first(z);
    }

    private static int first(double at) { return (int) Math.round(at / (RegionCoord.CELLS * RegionCoord.CELL_SIZE)) - REGIONS / 2; }

    private static ByteBuffer floats() { return ByteBuffer.allocateDirect(SIDE * SIDE * 4).order(ByteOrder.nativeOrder()); }

    /** The regions that it needs. */
    public List<RegionCoord> regions() {
        List<RegionCoord> all = new ArrayList<>();
        for (int z = 0; z < REGIONS; z++) for (int x = 0; x < REGIONS; x++) all.add(new RegionCoord(firstX + x, firstZ + z));
        return all;
    }

    /** The point at its corner with the least x and z, in steps of {@link FarPiece#SPACING}. */
    public int firstStepX() { return firstX * FarPiece.SIDE; }
    public int firstStepZ() { return firstZ * FarPiece.SIDE; }

    public ByteBuffer heights() { return heights; }
    public ByteBuffer colours() { return colours; }
    public ByteBuffer looks()   { return looks; }

    /** @return whether that was the last one, so that all of it may be used now */
    public boolean put(RegionCoord where, FarPiece piece) {
        int side = FarPiece.SIDE, edge = FarPiece.EDGE;
        int atX  = (where.x() - firstX) * side, atZ = (where.z() - firstZ) * side;
        for (int j = edge; j < side - edge; j++) {
            for (int i = edge; i < side - edge; i++) {
                int from = j * side + i, to = 4 * ((atZ + j) * SIDE + atX + i);
                heights.putFloat(to, piece.heights()[from] / (float) FarPiece.HEIGHT_STEPS);
                colours.putInt(to, piece.colours()[from]);
                looks.putInt(to, piece.looks()[from]);
            }
        }
        if (missing.decrementAndGet() > 0) return false;
        for (int line = 0; line < SIDE; line++) bridge(line * SIDE, 1);
        for (int line = 0; line < SIDE; line++) bridge(line, SIDE);
        return true;
    }

    /** Fills what is missing along a line at the borders of the pieces, evenly from the one side to the other. */
    private void bridge(int start, int step) {
        int edge = FarPiece.EDGE;
        for (int border = 0; border <= SIDE; border += FarPiece.SIDE) {
            int before = border - edge - 1, behind = border + edge;
            for (int i = Math.max(0, before + 1); i < Math.min(SIDE, behind); i++) {
                // At the very ends there is only the one side.
                float t = before < 0 ? 1 : behind >= SIDE ? 0 : (i - before) / (float) (behind - before);
                int   a = 4 * (start + Math.max(before, 0) * step), b = 4 * (start + Math.min(behind, SIDE - 1) * step), to = 4 * (start + i * step);
                if (before < 0) a = b;
                if (behind >= SIDE) b = a;
                heights.putFloat(to, heights.getFloat(a) + (heights.getFloat(b) - heights.getFloat(a)) * t);
                for (int c = 0; c < 4; c++) {
                    colours.put(to + c, mix(colours.get(a + c), colours.get(b + c), t));
                    looks.put(to + c, mix(looks.get(a + c), looks.get(b + c), t));
                }
            }
        }
    }

    private static byte mix(byte a, byte b, float t) { return (byte) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t); }
}
