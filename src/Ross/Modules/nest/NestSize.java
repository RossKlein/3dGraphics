package Ross.Modules.nest;

/** How large the nest is. The eggs are the same in each, and lie at the same place. */
public enum NestSize {

    /** 1.2 m across. */
    SMALL(1),
    /** A third wider and deeper, with more twigs and not thicker ones. */
    LARGE(1.33);

    /** That the bowl is wider and deeper by than the small one. */
    public final double times;

    NestSize(double times) { this.times = times; }

    /** What is drawn, in every world. */
    private static volatile NestSize chosen = SMALL;

    public static NestSize chosen() { return chosen; }

    /** Goes on to the next one. Update thread. */
    public static void change() { chosen = values()[(chosen.ordinal() + 1) % values().length]; }
}
