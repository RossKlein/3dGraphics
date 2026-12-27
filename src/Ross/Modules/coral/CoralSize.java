package Ross.Modules.coral;

import Ross.Modules.scatter.Layer;

/** The size classes of coral. The two largest are rock that corals have grown and build a reef up; the others stand on them and between them. */
public enum CoralSize implements Layer {

    REEF  (34,  19,  3600, 256),
    HEAD  (15,  11,  1800, 256),
    COLONY(6,   7,    800, 128),
    SMALL (2.8, 3.6,  350,  64);

    /** Whether others stand on it. */
    public boolean rock() { return this == REEF || this == HEAD; }

    /** Metres across, about, before a placed copy is scaled. */
    public final double metres;
    /** Metres from one spot to the next. */
    public final double spacing;
    private final int reach, tile;

    CoralSize(double metres, double spacing, int reach, int tile) {
        this.metres  = metres;
        this.spacing = spacing;
        this.reach   = reach;
        this.tile    = tile;
    }

    @Override public int    reach()  { return reach; }
    @Override public int    tile()   { return tile; }
    @Override public double metres() { return metres; }
}
