package Ross.Modules.world.terrain.region;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Computes regions by running its passes in order. Holds no other state, so any number of threads may use one at once. */
public final class RegionGenerator {

    private final LandRules        rules;
    private final List<RegionPass> passes;

    public RegionGenerator(LandRules rules, List<RegionPass> passes) {
        this.rules  = rules;
        this.passes = List.copyOf(passes);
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
        for (int i = 0; i < passes.size(); i++) {
            if (i > 0 && cancelled.getAsBoolean()) return null;
            passes.get(i).run(work, rules);
        }
        return new Region(work);
    }
}
