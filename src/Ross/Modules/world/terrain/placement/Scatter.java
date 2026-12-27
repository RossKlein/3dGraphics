package Ross.Modules.world.terrain.placement;

import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.terrain.region.Regions;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Places one kind of thing on the ground, such as the rocks. Given to the {@code TerrainPipeline}, its squares are made
 * around the camera as it moves. Holds nothing but what follows from the seed, so any number of threads may use it.
 */
public interface Scatter {

    /** What its jobs are called. */
    String name();

    /** Most important first. No two scatters may share one. */
    List<? extends Layer> layers();

    /** Metres round a square within which it may ask for regions. */
    double margin();

    /**
     * @param near      has every region within {@link #margin} of the square
     * @param cancelled checked now and then
     * @return the square, or null if cancelled
     */
    Square place(SquareKey which, Regions near, BooleanSupplier cancelled);
}
