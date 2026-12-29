package Ross.Modules.world.terrain.region;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Where the sea is rough because high land stands near it: cliffs, high hills and mountains. */
public final class RoughPass implements RegionPass {

    /** Metres that the land around is high on average for none of it, and for all. */
    private static final double LOW = 14, HIGH = 42;
    /** The share of land around from which on that counts, and in full: it gets less further out. */
    private static final double FAR = .03, NEAR = .25;

    /**
     * Only every other cell each way is looked at. So many of those to each side are averaged over, twice, which is some 1300 m with the nearest
     * counting most, and no land counts as higher than this, or the sums would not fit.
     */
    private static final int EVERY = 2, AROUND = 20, HIGHEST = 700;
    /** Parts that a share is counted in. */
    private static final int PARTS = 500;

    @Override
    public void run(RegionWork work, LandRules rules) {
        int size = RegionWork.SIZE / EVERY;
        int[] heights = new int[size * size], land = new int[size * size];
        // as far beyond the region as the averages and the blending between cells reach
        int first = RegionWork.PADDING / EVERY - 2 * AROUND - 2, end = size - first;
        for (int z = first; z < end; z++) {
            for (int x = first; x < end; x++) {
                int i = work.index(x * EVERY, z * EVERY);
                if (!work.land[i]) continue;
                double wx = work.worldX(x * EVERY), wz = work.worldZ(z * EVERY), shore = work.shore[i];
                double height = rules.roughHeight(wx, wz, shore, rules.mountain(wx, wz, shore), work.cliff[i])
                        + work.backed[i] * rules.tableland(wx, wz, shore);
                heights[z * size + x] = (int) Math.min(HIGHEST, Math.round(height));
                land[z * size + x] = PARTS;
            }
        }
        heights = GridDistance.smooth(heights, size, AROUND);
        land = GridDistance.smooth(land, size, AROUND);

        float[] rough = new float[size * size];
        for (int i = 0; i < rough.length; i++) {
            double share = land[i] / (double) PARTS;
            if (share > FAR) rough[i] = (float) (smoothstep(LOW, HIGH, heights[i] / share) * smoothstep(FAR, NEAR, share));
        }
        for (int z = RegionWork.PADDING - 1; z <= RegionWork.SIZE - RegionWork.PADDING; z++) {
            for (int x = RegionWork.PADDING - 1; x <= RegionWork.SIZE - RegionWork.PADDING; x++) {
                int   at = z / EVERY * size + x / EVERY;
                float fx = x % EVERY / (float) EVERY, fz = z % EVERY / (float) EVERY;
                work.rough[work.index(x, z)] = (rough[at] * (1 - fx) + rough[at + 1] * fx) * (1 - fz)
                        + (rough[at + size] * (1 - fx) + rough[at + size + 1] * fx) * fz;
            }
        }
    }
}