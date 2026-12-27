package Ross.Modules.scatter;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Something of which any number of copies may be strewn over the ground, packed and not yet on the GPU.
 *
 * @param levels of detail, finest first
 * @param centre of a sphere that holds every level, from the model's origin
 * @param min    corner of the box round the finest level, from the model's origin
 * @param max    the opposite corner
 */
public record ScatterModel(List<Level> levels, float[] centre, float radius, float[] min, float[] max) {

    /**
     * One level of detail.
     *
     * @param cell metres of the grid it was made on, or whatever else says how coarse it is
     */
    public record Level(ByteBuffer vertices, ByteBuffer indices, double cell) { }
}
