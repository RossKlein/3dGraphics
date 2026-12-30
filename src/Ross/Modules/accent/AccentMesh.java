package Ross.Modules.accent;

import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.tree.V;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The triangles of one {@link Accent} while they are put together. Wood, leaves and all else are in the same mesh, so that
 * it is drawn at once. A vertex is {@link #STRIDE} bytes: position as three floats, the unit normal in a signed 10-10-10-2
 * word, two floats of texture coordinates, then in bytes the colour of its {@link Skin} and how open to the sky it is, and
 * the skin's kind, layer, moss and roughness.
 *
 * <p>All of it is made of grids: a tube of wood, a bent card with leaves on it, a mound. The coarser versions for further off
 * leave out rows and columns of them, wood that has become too thin to see, and most of the cards, and make the rest of those
 * larger so that a bush stays as full. What has no cards keeps its largest pieces.
 */
public final class AccentMesh {

    public static final int STRIDE = 32;

    /** Unsigned shorts tell no more apart. */
    static final int MOST = 1 << 16;

    /**
     * A version for further off.
     *
     * @param off   how far its surface may stray, as a share of how large the whole thing is
     * @param cards share of the cards that are left, and {@code fewest} how many at least, if there were as many
     */
    private record Coarser(double off, double cards, int fewest) { }

    private static final List<Coarser> COARSER = List.of(
            new Coarser(.012, .50, 24), new Coarser(.040, .22, 14), new Coarser(.110, .08, 9), new Coarser(.300, .03, 6));
    /** The most that a card is enlarged, and as a share of the radius of the whole the most that it is then across. */
    private static final double LARGEST = 3.2, WIDEST = .9;
    /** Wood is left out that is thinner than how far the surface may stray, times this. */
    private static final double THIN = .25;

    /** A grid of vertices: {@code rows} of them, each of {@code row}. An {@code underside} is only in the finest version. */
    private record Grid(int first, int rows, int row, boolean underside) { }

    private ByteBuffer vertices = buffer(STRIDE * 1024);
    private int        vertexCount;
    private final List<Grid> grids = new ArrayList<>();
    private final float[] min = {1e9f, 1e9f, 1e9f}, max = {-1e9f, -1e9f, -1e9f};

    /** @return its number */
    int vertex(V at, V normal, double u, double v, double open, Skin skin) {
        if (vertexCount == MOST) throw new IllegalStateException("More than " + MOST + " vertices");
        if (vertices.remaining() < STRIDE) {
            ByteBuffer larger = buffer(2 * vertices.capacity());
            larger.put(vertices.flip());
            vertices = larger;
        }
        float[] p = {(float) at.x(), (float) at.y(), (float) at.z()};
        for (int k = 0; k < 3; k++) {
            if (!Float.isFinite(p[k])) throw new IllegalStateException("A vertex at " + at);
            min[k] = Math.min(min[k], p[k]);
            max[k] = Math.max(max[k], p[k]);
            vertices.putFloat(p[k]);
        }
        vertices.putInt(snorm10(normal.x()) | snorm10(normal.y()) << 10 | snorm10(normal.z()) << 20);
        vertices.putFloat((float) u).putFloat((float) v);
        int c = skin.colour();
        vertices.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put(unorm(open));
        vertices.put((byte) skin.kind().ordinal()).put((byte) skin.layer()).put(unorm(skin.moss())).put(unorm(skin.rough()));
        return vertexCount++;
    }

    /** Joins the last vertices, from {@code first} on, to a surface: {@code rows} of them, each of {@code row}. */
    void grid(int first, int rows, int row) {
        if (first + rows * row != vertexCount) throw new IllegalArgumentException("A grid must be made of all vertices since " + first);
        grids.add(new Grid(first, rows, row, false));
    }

    /**
     * Makes the last grid the underside of the card before it. The versions for further off leave it out: they thin out the
     * cards one by one, and might otherwise keep the underside and not the leaf.
     */
    void underside() {
        Grid last = grids.remove(grids.size() - 1);
        grids.add(new Grid(last.first, last.rows, last.row, true));
    }

    int vertexCount() { return vertexCount; }

    /** @param fine metres of the smallest things that the finest version shows */
    ScatterModel model(double fine) {
        float[] centre = new float[3];
        double  far = 0;
        for (int k = 0; k < 3; k++) {
            centre[k] = (min[k] + max[k]) / 2;
            far += Math.pow((max[k] - min[k]) / 2, 2);
        }
        double radius = Math.sqrt(far);
        List<ScatterModel.Level> levels = new ArrayList<>();
        levels.add(level(fine, 0, new Coarser(0, 1, 0), centre, radius));
        for (Coarser one : COARSER) levels.add(level(one.off * 2 * radius, one.off * 2 * radius, one, centre, radius));
        return new ScatterModel(levels, centre, (float) radius, min, max);
    }

    // ---- Versions -----------------------------------------------------------

    private float at(int vertex, int axis) { return vertices.getFloat(vertex * STRIDE + 4 * axis); }

    private double between(int a, int b) { return Math.sqrt(sq(at(a, 0) - at(b, 0)) + sq(at(a, 1) - at(b, 1)) + sq(at(a, 2) - at(b, 2))); }

    private static double sq(double v) { return v * v; }

    private boolean card(Grid grid) { return vertices.get(grid.first * STRIDE + 28) == Skin.Kind.PICTURE.ordinal(); }

    /**
     * @param cell   what the level is to say of itself
     * @param off    metres that its surface may stray, 0 for all of it
     * @param centre of the whole, and its {@code radius}
     */
    private ScatterModel.Level level(double cell, double off, Coarser how, float[] centre, double radius) {
        int cards = 0;
        for (Grid grid : grids) if (card(grid) && !grid.underside) cards++;
        boolean[] shown = cards > 0 || off == 0 ? null : largest(how, off);
        double left = Math.min(1, Math.max(how.cards, how.fewest / (double) Math.max(1, cards))), most = Math.min(LARGEST, Math.sqrt(1 / left));
        ByteBuffer out = buffer(vertexCount * STRIDE);
        int[] order = new int[0];
        int   used = 0, count = 0, card = 0;
        for (int g = 0; g < grids.size(); g++) {
            Grid    grid = grids.get(g);
            if (off > 0 && grid.underside) continue;
            boolean thinned = off > 0 && card(grid);
            if (shown != null ? !shown[g] : off > 0 && !thinned && thick(grid) < THIN * off) continue;
            // evenly from those in a row, which mostly go round what they are on
            if (thinned && (int) Math.floor((card + 1) * left + 1e-9) == (int) Math.floor(card++ * left + 1e-9)) continue;
            int[] rows = off == 0 ? all(grid.rows) : kept(grid, true, off), columns = off == 0 ? all(grid.row) : kept(grid, false, off);
            float[] middle = middle(grid), put = middle;
            double  larger = 1;
            if (thinned && most > 1) {
                double across = 0, in;
                for (int v = grid.first; v < grid.first + grid.rows * grid.row; v++) across = Math.max(across, 2 * Math.sqrt(sq(at(v, 0) - middle[0]) + sq(at(v, 1) - middle[1]) + sq(at(v, 2) - middle[2])));
                larger = Math.max(1, Math.min(most, WIDEST * radius / across));
                // and further in, or the whole would grow
                in  = Math.max(.5, 1 - (larger - 1) * .3 * across / radius);
                put = new float[3];
                for (int a = 0; a < 3; a++) put[a] = (float) (centre[a] + in * (middle[a] - centre[a]));
            }
            for (int j : rows) {
                for (int i : columns) {
                    int from = (grid.first + j * grid.row + i) * STRIDE, to = out.position();
                    out.put(vertices.slice(from, STRIDE));
                    if (larger > 1) for (int a = 0; a < 3; a++) out.putFloat(to + 4 * a, (float) (put[a] + larger * (vertices.getFloat(from + 4 * a) - middle[a])));
                }
            }
            int wide = columns.length;
            if (count + 6 * rows.length * wide > order.length) order = Arrays.copyOf(order, 2 * order.length + 6 * rows.length * wide);
            for (int j = 0; j < rows.length - 1; j++) {
                for (int i = 0; i < wide - 1; i++) {
                    int a = used + j * wide + i;
                    for (int corner : new int[] {a, a + 1, a + wide + 1, a, a + wide + 1, a + wide}) order[count++] = corner;
                }
            }
            used += rows.length * wide;
        }
        ByteBuffer indices = buffer(count * Short.BYTES);
        for (int i = 0; i < count; i++) indices.putShort((short) order[i]);
        return new ScatterModel.Level(buffer(out.position()).put(out.flip()).flip(), indices.flip(), cell);
    }

    /** Which pieces are left of something without cards. */
    private boolean[] largest(Coarser how, double off) {
        double[] size = new double[grids.size()];
        Integer[] order = new Integer[size.length];
        int       seen = 0;
        for (int g = 0; g < size.length; g++) {
            Grid   grid = grids.get(g);
            double thick = thick(grid);
            size[g]  = thick * between(grid.first, grid.first + (grid.rows - 1) * grid.row + grid.row / 2);
            order[g] = g;
            if (thick >= THIN * off) seen++;
        }
        Arrays.sort(order, (a, b) -> Double.compare(size[b], size[a]));
        int       count = (int) Math.max(how.fewest, Math.min(seen, Math.ceil(Math.sqrt(how.cards) * size.length)));
        boolean[] out = new boolean[size.length];
        for (int n = 0; n < Math.min(count, size.length); n++) out[order[n]] = true;
        return out;
    }

    private static int[] all(int count) {
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = i;
        return out;
    }

    /** Metres that a grid is across at its widest: a tube from one side to the other, something flat along its shorter side. */
    private double thick(Grid grid) {
        double wide = 0, along = 0;
        for (int j = 0; j < grid.rows; j++) {
            int a = grid.first + j * grid.row;
            for (int i = 1; i < grid.row; i++) wide = Math.max(wide, between(a, a + i));
            along = Math.max(along, between(grid.first, a + grid.row / 2));
        }
        return Math.min(wide, along);
    }

    private float[] middle(Grid grid) {
        float[] out = new float[3];
        int     n   = grid.rows * grid.row;
        for (int v = grid.first; v < grid.first + n; v++) for (int a = 0; a < 3; a++) out[a] += at(v, a) / n;
        return out;
    }

    /** Which rows, or columns, are enough for the surface to stray no more than {@code off}: the first, the last and some between. */
    private int[] kept(Grid grid, boolean rows, double off) {
        int   count = rows ? grid.rows : grid.row, other = rows ? grid.row : grid.rows, next = rows ? grid.row : 1, side = rows ? 1 : grid.row;
        int[] out = new int[count];
        int   n = 1;
        for (int from = 0; from < count - 1; ) {
            int to = from + 1;
            while (to + 1 < count && straight(grid, from, to + 1, next, other, side, off)) to++;
            out[n++] = from = to;
        }
        // a ring that is not to fall flat
        boolean ring = !rows && count > 4 && between(grid.first, grid.first + count - 1) < 1e-4 && between(grid.first + grid.row * (grid.rows / 2), grid.first + grid.row * (grid.rows / 2) + count - 1) < 1e-4;
        if (ring && count > 6 && n < 5) return new int[] {0, count / 4, count / 2, count - 1 - count / 4, count - 1};
        if (ring && n < 4) return new int[] {0, count / 3, count - 1 - count / 3, count - 1};
        out = Arrays.copyOf(out, n);
        return rows ? withWidest(grid, out) : out;
    }

    /** What is round and closed at its ends would be nothing without its widest row. */
    private int[] withWidest(Grid grid, int[] rows) {
        int    widest = 0;
        double most = 0, ends = 0;
        for (int j = 0; j < grid.rows; j++) {
            double wide = 0;
            for (int i = 1; i < grid.row; i++) wide = Math.max(wide, between(grid.first + j * grid.row, grid.first + j * grid.row + i));
            if (wide > most * 1.0001) {
                most   = wide;
                widest = j;
            }
            if (j == 0 || j == grid.rows - 1) ends = Math.max(ends, wide);
        }
        if (most < 1.5 * ends) return rows;
        for (int row : rows) if (row == widest) return rows;
        int[] out = Arrays.copyOf(rows, rows.length + 1);
        out[rows.length] = widest;
        Arrays.sort(out);
        return out;
    }

    private boolean straight(Grid grid, int from, int to, int next, int other, int side, double off) {
        for (int s = 0; s < other; s++) {
            int a = grid.first + s * side + from * next, b = grid.first + s * side + to * next;
            for (int k = from + 1; k < to; k++) {
                int    v = grid.first + s * side + k * next;
                double t = (k - from) / (double) (to - from), sum = 0;
                for (int axis = 0; axis < 3; axis++) sum += sq(at(a, axis) + t * (at(b, axis) - at(a, axis)) - at(v, axis));
                if (sum > off * off) return false;
            }
        }
        return true;
    }

    private static ByteBuffer buffer(int bytes) { return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()); }

    private static int snorm10(double value) { return (int) Math.round(Math.max(-1, Math.min(1, value)) * 511) & 0x3FF; }

    private static byte unorm(double value) { return (byte) Math.round(Math.max(0, Math.min(1, value)) * 255); }
}
