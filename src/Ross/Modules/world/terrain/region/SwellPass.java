package Ross.Modules.world.terrain.region;

import java.util.Arrays;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * Where the waves at the shore go, and how much of them there is. They run towards the nearest land, but not towards a small island that lies near
 * larger land: they pass that on their way in. Nor do they follow every bend of the coast, but a coarser one, so that they come to the real one at a
 * slight angle and break along it. And they need open water before them, so there are none behind an island or in a narrow sound.
 */
public final class SwellPass implements RegionPass {

    /** Cells up to which land is a small island: about 450 m across. And metres up to which larger land is near. */
    private static final int    SMALL = 800;
    private static final double NEAR  = 1300;

    /** Cells to each side that the distance is averaged over, twice, for the coarser coast, the share of that, and the parts of a metre it counts in. */
    private static final int    COARSE = 8, COARSE_STEPS = 4;
    private static final double COARSER = .7;

    /** Metres from the shore up to which it is worked out how open it is, in the water and on land. */
    private static final double OUT = 740, IN = 208;
    /** Radians from the way out to sea to the last that is looked along to each side, and how many those are to a side. */
    private static final double WIDE = Math.toRadians(54);
    private static final int    SIDE = 3;
    /** Metres of water along one of them that no waves come over, and that they come over in full. */
    private static final double SHUT = 500, OPEN = 2000;
    /** The longest step along it, metres. */
    private static final double STEP = 600;
    /** Cells to each side for the slope of the distance, and those that the result is averaged over, twice. */
    private static final int REACH = 3, EVENED = 2;

    private static final int SIZE = RegionWork.SIZE, CELL = RegionCoord.CELL_SIZE;

    @Override
    public void run(RegionWork work, LandRules rules) {
        boolean[] main = withoutIslands(work.land);
        if (main == work.land) {
            System.arraycopy(work.shore, 0, work.swell, 0, work.shore.length);
        } else {
            int[] nearest = GridDistance.nearest(main, true, SIZE, (int) Math.ceil(RegionWork.MAX_SHORE / CELL));
            for (int i = 0; i < nearest.length; i++) {
                work.swell[i] = main[i] ? work.shore[i] : (float) Math.min(RegionWork.MAX_SHORE, metres(i, nearest[i]));
            }
        }
        for (int i = 0; i < main.length; i++) if (!main[i]) work.swell[i] = -work.swell[i];

        // whole numbers from 0 on, as the average asks for
        int[] steps = new int[SIZE * SIZE];
        for (int i = 0; i < steps.length; i++) steps[i] = Math.round((work.swell[i] + RegionWork.MAX_SHORE) * COARSE_STEPS);
        int[] coarse = GridDistance.smooth(steps, SIZE, COARSE);
        for (int i = 0; i < steps.length; i++) {
            work.swell[i] += (float) COARSER * (coarse[i] / (float) COARSE_STEPS - RegionWork.MAX_SHORE - work.swell[i]);
        }

        int[] open = new int[SIZE * SIZE];
        int first = RegionWork.PADDING - 2 * EVENED - 1, end = SIZE - first;
        for (int z = first; z < end; z++) {
            for (int x = first; x < end; x++) {
                int i = work.index(x, z);
                if (work.shore[i] > (work.land[i] ? IN : OUT)) open[i] = work.land[i] ? 0 : 255;
                else open[i] = (int) Math.round(255 * open(work, x, z));
            }
        }
        int[] even = GridDistance.smooth(open, SIZE, EVENED);
        for (int i = 0; i < even.length; i++) work.open[i] = even[i] / 255f;
    }

    // ---- Islands ----------------------------------------------------------

    /** The land without small islands near larger land; the same array if there are none. */
    private static boolean[] withoutIslands(boolean[] land) {
        int[] island = new int[SIZE * SIZE];     // its number, from 1, or 0 for water and larger land
        int[] stack  = new int[1024];
        boolean[] seen = new boolean[island.length], large = land.clone();
        int islands = 0;
        for (int start = 0; start < land.length; start++) {
            if (!land[start] || seen[start]) continue;
            // All that is joined to it; what goes on beyond this area counts as large
            int count = 0;
            boolean cut = false;
            stack[count++] = start;
            seen[start] = true;
            for (int next = 0; next < count; next++) {
                int x = stack[next] % SIZE, z = stack[next] / SIZE;
                cut |= x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
                if (count + 4 > stack.length) stack = Arrays.copyOf(stack, 2 * stack.length);
                if (x > 0        && land[stack[next] - 1]    && !seen[stack[next] - 1])    seen[stack[count++] = stack[next] - 1] = true;
                if (x < SIZE - 1 && land[stack[next] + 1]    && !seen[stack[next] + 1])    seen[stack[count++] = stack[next] + 1] = true;
                if (z > 0        && land[stack[next] - SIZE] && !seen[stack[next] - SIZE]) seen[stack[count++] = stack[next] - SIZE] = true;
                if (z < SIZE - 1 && land[stack[next] + SIZE] && !seen[stack[next] + SIZE]) seen[stack[count++] = stack[next] + SIZE] = true;
            }
            if (cut || count > SMALL) continue;
            islands++;
            for (int n = 0; n < count; n++) {
                island[stack[n]] = islands;
                large[stack[n]]  = false;
            }
        }
        if (islands == 0) return land;

        int[] nearest = GridDistance.nearest(large, true, SIZE, (int) Math.ceil(NEAR / CELL));
        boolean[] passed = new boolean[islands + 1];
        boolean any = false;
        for (int i = 0; i < island.length; i++) if (island[i] > 0 && nearest[i] != GridDistance.NONE) any = passed[island[i]] = true;
        if (!any) return land;
        boolean[] main = land.clone();
        for (int i = 0; i < main.length; i++) if (passed[island[i]]) main[i] = false;
        return main;
    }

    private static double metres(int from, int to) {
        if (to == GridDistance.NONE) return RegionWork.MAX_SHORE;
        return CELL * Math.hypot(to % SIZE - from % SIZE, to / SIZE - from / SIZE);
    }

    // ---- Open water -------------------------------------------------------

    /** 0 to 1: how much open water lies before a cell, where the waves come from. */
    private static double open(RegionWork work, int x, int z) {
        double outX = work.swell[work.index(x - REACH, z)] - work.swell[work.index(x + REACH, z)];
        double outZ = work.swell[work.index(x, z - REACH)] - work.swell[work.index(x, z + REACH)];
        if (outX == 0 && outZ == 0) return 0;
        double middle = Math.atan2(outZ, outX), sum = 0, whole = 0;
        for (int side = -SIDE; side <= SIDE; side++) {
            double aside = WIDE * side / SIDE, weight = Math.cos(aside) * Math.cos(aside);
            sum   += weight * smoothstep(SHUT, OPEN, water(work, x, z, Math.cos(middle + aside), Math.sin(middle + aside)));
            whole += weight;
        }
        return sum / whole;
    }

    /** Metres from a cell to the next land one way, no more than {@link #OPEN}. The beach that the cell may lie on does not count. */
    private static double water(RegionWork work, int x, int z, double wayX, double wayZ) {
        boolean afloat = false;
        double  far = 0;
        while (far < OPEN) {
            int i = work.index((int) Math.round(x + wayX * far / CELL), (int) Math.round(z + wayZ * far / CELL));
            if (work.land[i]) {
                if (afloat || far > IN) return far;
                far += CELL;
            } else {
                afloat = true;
                // no land is nearer than that
                far += Math.max(CELL, Math.min(STEP, work.shore[i] - CELL));
            }
        }
        return OPEN;
    }
}