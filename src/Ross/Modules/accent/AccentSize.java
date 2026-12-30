package Ross.Modules.accent;

import Ross.Modules.scatter.Layer;

/** The {@link Accent}s by how large they are, which decides from how far they are seen. */
public enum AccentSize implements Layer {
    /** Big bushes. */
    LARGE (12, 1200, 256),
    /** Low thickets, dry shrubs and dead wood. */
    MIDDLE(8,   500, 128),
    /** Undergrowth and moss. */
    SMALL (5,   160,  64);

    private final double metres;
    private final int    reach, tile;

    AccentSize(double metres, int reach, int tile) {
        this.metres = metres;
        this.reach  = reach;
        this.tile   = tile;
    }

    public static AccentSize of(Accent accent) {
        return switch (accent.sort()) {
            case BUSH                   -> LARGE;
            case THICKET, DRY, DEADWOOD -> MIDDLE;
            case UNDERGROWTH, MOSS      -> SMALL;
        };
    }

    @Override public int    reach()  { return reach; }
    @Override public int    tile()   { return tile; }
    @Override public double metres() { return metres; }
}
