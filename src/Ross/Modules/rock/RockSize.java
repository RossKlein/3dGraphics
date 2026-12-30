package Ross.Modules.rock;

import Ross.Modules.scatter.Layer;

/**
 * The size classes of rock. Together they cover steep ground at every distance: huge ones give a cliff its outline from
 * far away, and each smaller class fills the gaps of the one above, only as far out as it can be made out.
 */
public enum RockSize implements Layer {

    COLOSSAL(90, 96, 55,   4096, 1024),
    HUGE  (36,   64, 22,   4096, 1024),
    LARGE (16,   40, 10,   1536,  256),
    MEDIUM(7,    32,  4.5,  448,  128),
    SMALL (2.4,  20,  1.8,  144,   64);

    /** Metres across, about, before a placed copy is scaled. */
    public final double metres;
    /** Grid cells along the longest side at the finest level of detail; each further level has half as many. */
    public final int    resolution;
    /** Least metres between the middles of two rocks of this class. */
    public final double spacing;
    /** Metres from the camera out to which they are drawn. */
    public final int    reach;
    /** Side in metres of the squares they are placed in. */
    public final int    tile;

    RockSize(double metres, int resolution, double spacing, int reach, int tile) {
        this.metres     = metres;
        this.resolution = resolution;
        this.spacing    = spacing;
        this.reach      = reach;
        this.tile       = tile;
    }

    @Override public int    reach()  { return reach; }
    @Override public int    tile()   { return tile; }
    @Override public double metres() { return metres; }
}
