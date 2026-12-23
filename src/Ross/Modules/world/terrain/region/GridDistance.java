package Ross.Modules.world.terrain.region;

import java.util.Arrays;

/**
 * Distances and counts over a square grid of cells, indexed {@code z * size + x}.
 *
 * <p>All of it is whole-number arithmetic, and equal distances are settled by position. The answer for a cell is
 * therefore the same whichever grid it is computed in, as long as that grid reaches far enough around it.
 */
final class GridDistance {

    /** In {@link #nearest}: no target within reach. */
    static final int NONE = -1;

    private static final int STRAIGHT_STEP = 10;
    private static final int DIAGONAL_STEP = 14;

    private GridDistance() { }

    /**
     * For every cell, the index of the nearest cell where {@code target} is {@code wanted} (straight-line distance; the
     * cell itself if it matches), or {@link #NONE} if there is none within {@code reach} cells. Of equally near cells the
     * one with the lowest x wins, then the one with the lowest z.
     */
    static int[] nearest(boolean[] target, boolean wanted, int size, int reach) {
        int[] row = matchingRows(target, wanted, size);
        int[] result = new int[size * size];
        long reachSquared = (long) reach * reach;

        // Each column with a match is a parabola along x; their lower envelope gives the nearest one for every cell
        int[] column = new int[size];   // columns on the envelope, left to right
        int[] from = new int[size];     // first x at which each of them is the lowest
        long[] height = new long[size]; // squared distance along z, by column
        for (int z = 0; z < size; z++) {
            int last = -1;
            for (int x = 0; x < size; x++) {
                int match = row[z * size + x];
                if (match == NONE || Math.abs(match - z) > reach) continue;

                height[x] = (long) (match - z) * (match - z);
                long start = 0;
                while (last >= 0) {
                    int left = column[last];
                    // Strictly beyond the crossing, so that the column with the lower x keeps a tie
                    long crossing = (long) x * x + height[x] - (long) left * left - height[left];
                    start = Math.floorDiv(crossing, 2L * (x - left)) + 1;
                    if (start > from[last]) break;
                    last--;
                }
                if (last < 0) start = 0;
                if (start < size) {
                    last++;
                    column[last] = x;
                    from[last] = (int) start;
                }
            }

            int k = 0;
            for (int x = 0; x < size; x++) {
                int cell = z * size + x;
                result[cell] = NONE;
                if (last < 0) continue;
                while (k < last && from[k + 1] <= x) k++;
                int best = column[k];
                long distance = (long) (x - best) * (x - best) + height[best];
                if (distance <= reachSquared) result[cell] = row[z * size + best] * size + best;
            }
        }
        return result;
    }

    /**
     * Shortest path length from any cell in {@code start}, moving only through cells where {@code open} is true.
     * A straight step costs 10 and a diagonal step 14.
     *
     * @param limit paths longer than this are not followed
     * @return path lengths, or {@code Integer.MAX_VALUE} where no path within {@code limit} exists
     */
    static int[] pathLength(boolean[] start, boolean[] open, int size, int limit) {
        int[] length = new int[size * size];
        Arrays.fill(length, Integer.MAX_VALUE);
        if (limit < 0) return length;

        // Dial's algorithm: no step is longer than 14, so 15 buckets used in a circle hold everything pending
        int[][] bucket = new int[DIAGONAL_STEP + 1][16];
        int[] count = new int[bucket.length];
        int pending = 0;
        for (int cell = 0; cell < length.length; cell++) {
            if (start[cell] && open[cell]) {
                length[cell] = 0;
                push(bucket, count, 0, cell);
                pending++;
            }
        }

        for (int reached = 0; pending > 0; reached++) {
            int slot = reached % bucket.length;
            // Every step is at least 10, so nothing is added to this bucket while it is emptied
            for (int n = 0; n < count[slot]; n++) {
                int cell = bucket[slot][n];
                if (length[cell] != reached) continue; // found a shorter way since it was queued

                int x = cell % size;
                int z = cell / size;
                for (int nz = Math.max(0, z - 1); nz <= Math.min(size - 1, z + 1); nz++) {
                    for (int nx = Math.max(0, x - 1); nx <= Math.min(size - 1, x + 1); nx++) {
                        int next = nz * size + nx;
                        int step = nx != x && nz != z ? DIAGONAL_STEP : STRAIGHT_STEP;
                        if (!open[next] || step > limit - reached || reached + step >= length[next]) continue;

                        length[next] = reached + step;
                        push(bucket, count, (reached + step) % bucket.length, next);
                        pending++;
                    }
                }
            }
            pending -= count[slot];
            count[slot] = 0;
        }
        return length;
    }

    /**
     * For every cell, how many cells are true in the square reaching {@code radius} cells to each side. Cells outside
     * the grid count as false.
     */
    static int[] countAround(boolean[] cells, int size, int radius) {
        // sum[z * stride + x] counts the true cells in the rectangle before column x and row z
        int stride = size + 1;
        int[] sum = new int[stride * stride];
        for (int z = 0; z < size; z++) {
            int inRow = 0;
            for (int x = 0; x < size; x++) {
                if (cells[z * size + x]) inRow++;
                sum[(z + 1) * stride + x + 1] = sum[z * stride + x + 1] + inRow;
            }
        }

        int[] result = new int[size * size];
        for (int z = 0; z < size; z++) {
            int top = Math.max(0, z - radius) * stride;
            int bottom = Math.min(size, z + radius + 1) * stride;
            for (int x = 0; x < size; x++) {
                int left = Math.max(0, x - radius);
                int right = Math.min(size, x + radius + 1);
                result[z * size + x] = sum[bottom + right] - sum[bottom + left] - sum[top + right] + sum[top + left];
            }
        }
        return result;
    }

    /**
     * Averages over the square reaching {@code radius} cells to each side, then does so again, and rounds. Cells
     * outside the grid count as zero, so values within {@code 2 * radius} of the edge are too low. The largest value
     * times the fourth power of the square's width must fit in an {@code int}.
     */
    static int[] smooth(int[] values, int size, int radius) {
        // The boxes are separable and nothing is divided until the end, so their order does not matter
        int[] sums = sumAlongZ(sumAlongZ(sumAlongX(sumAlongX(values, size, radius), size, radius), size, radius),
                size, radius);
        int width = 2 * radius + 1;
        int weight = width * width * width * width;
        for (int i = 0; i < sums.length; i++) sums[i] = (sums[i] + weight / 2) / weight;
        return sums;
    }

    // ---- Helpers ----------------------------------------------------------

    /**
     * For every cell, the row of the nearest matching cell in its own column, the lower z of two equally near ones, or
     * {@link #NONE}. Walks row by row rather than column by column to stay in the cache.
     */
    private static int[] matchingRows(boolean[] target, boolean wanted, int size) {
        int[] row = new int[size * size];
        int[] latest = new int[size];

        Arrays.fill(latest, NONE);
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                if (target[z * size + x] == wanted) latest[x] = z;
                row[z * size + x] = latest[x];
            }
        }

        Arrays.fill(latest, NONE);
        for (int z = size - 1; z >= 0; z--) {
            for (int x = 0; x < size; x++) {
                if (target[z * size + x] == wanted) latest[x] = z;
                int above = row[z * size + x];
                if (latest[x] != NONE && (above == NONE || latest[x] - z < z - above)) row[z * size + x] = latest[x];
            }
        }
        return row;
    }

    /** For every cell, the sum of the values up to {@code radius} cells away in its row. */
    private static int[] sumAlongX(int[] values, int size, int radius) {
        int[] result = new int[size * size];
        for (int z = 0; z < size; z++) {
            int row = z * size;
            int sum = 0;
            for (int x = 0; x < Math.min(size, radius); x++) sum += values[row + x];
            for (int x = 0; x < size; x++) {
                if (x + radius < size) sum += values[row + x + radius];
                if (x - radius > 0) sum -= values[row + x - radius - 1];
                result[row + x] = sum;
            }
        }
        return result;
    }

    /** As {@link #sumAlongX} for columns, a whole row at a time to stay in the cache. */
    private static int[] sumAlongZ(int[] values, int size, int radius) {
        int[] result = new int[size * size];
        int[] sum = new int[size];
        for (int z = 0; z < Math.min(size, radius); z++) {
            for (int x = 0; x < size; x++) sum[x] += values[z * size + x];
        }
        for (int z = 0; z < size; z++) {
            if (z + radius < size) {
                for (int x = 0; x < size; x++) sum[x] += values[(z + radius) * size + x];
            }
            if (z - radius > 0) {
                for (int x = 0; x < size; x++) sum[x] -= values[(z - radius - 1) * size + x];
            }
            System.arraycopy(sum, 0, result, z * size, size);
        }
        return result;
    }

    private static void push(int[][] bucket, int[] count, int slot, int cell) {
        if (count[slot] == bucket[slot].length) bucket[slot] = Arrays.copyOf(bucket[slot], count[slot] * 2);
        bucket[slot][count[slot]++] = cell;
    }
}
