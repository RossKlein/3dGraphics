package Ross.Modules.tree;

/**
 * Kinds of palms. They grow no branches, so they have neither a {@link Habit} nor a {@link Growth}: see {@link PalmTree}. Their sizes are
 * those of the shapes of {@link Stand}, which the worlds draw 1.35 times as wide and 1.6 times as tall.
 */
public enum Palm {

    /** One bare trunk that leans and then rises, with a great round head. */
    COCONUT("Coconut palm", Bark.PALM, Spray.COCONUT_FROND),
    /** Many thin golden stems from one foot, green down to the ground. */
    CANE("Cane palm", Bark.CANE, Spray.CANE_FROND);

    public final String title;
    public final Bark   bark;
    final Spray frond;

    Palm(String title, Bark bark, Spray frond) {
        this.title = title;
        this.bark  = bark;
        this.frond = frond;
    }
}
