package Ross.Modules.nest;

import Ross.Modules.tree.V;
import Ross.Modules.weather.Air;
import Ross.Modules.weather.Wind;

/**
 * Where a nest is: on a limb of a tree, with which it sways.
 *
 * @param foot  of the tree, in the world
 * @param perch the place on the limb, metres from that foot before the tree is turned and stretched
 * @param still metres from the foot to the same place in the world, without wind
 * @param own   the tree's own number, 0 to 1
 */
public record Nest(V foot, V perch, V still, double own) {

    /** Without wind, in the world. */
    public V place() { return foot.plus(still); }

    /** Metres that the wind has moved it. */
    public V sway(Air air) { return Wind.sway(air, foot, perch, still.y(), own); }

    /** About how fast that goes, metres a second. */
    public double speed(Air air) { return Wind.speed(air, perch); }
}