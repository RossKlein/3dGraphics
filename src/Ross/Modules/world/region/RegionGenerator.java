package Ross.Modules.world.region;

import java.util.function.BooleanSupplier;

/** Computes regions from a seed. Holds no other state, so any number of threads may use one at once. */
public final class RegionGenerator {

    private final LandRules rules;

    public RegionGenerator(long seed) {
        rules = new LandRules(new HashNoise(seed));
    }

    /**
     * Takes a good fraction of a second, so run it as a background job.
     *
     * @param cancelled checked between passes
     * @return the region, or null if cancelled
     */
    public Region generate(RegionCoord coord, BooleanSupplier cancelled) {
        return generate(coord.firstCellX(), coord.firstCellZ(), cancelled);
    }

    /** As above for a region starting at any world cell, which lets a test compare overlapping ones. */
    Region generate(int firstCellX, int firstCellZ, BooleanSupplier cancelled) {
        RegionWork work = new RegionWork(firstCellX, firstCellZ);
        CoastPass.run(work, rules);
        if (cancelled.getAsBoolean()) return null;
        CliffPass.run(work, rules);
        if (cancelled.getAsBoolean()) return null;
        BiomePass.run(work, rules);
        if (cancelled.getAsBoolean()) return null;
        DepthPass.run(work, rules);
        return new Region(work);
    }
}
