package Ross.Modules.weather;

/** Kinds of weather to choose from. The numbers are those of {@link Air}. */
public enum Sky {

    /** Goes from one to another by slow noise. */
    BY_ITSELF("By itself",       0,    0,    0,    0,    0),
    CLEAR    ("Clear",           0,    0,    .12f, 0,    .35f),
    FLUFFY   ("Cumulus",         .26f, .06f, .10f, 0,    .60f),
    TALL     ("Towering cumulus", .32f, 1,   .10f, 0,    1.0f),
    WISPY    ("Cirrus",          .05f, 0,    .95f, 0,    .50f),
    WAVES    ("Mackerel sky",    .04f, 0,    .10f, .95f, .50f),
    GREY     ("Overcast",        .97f, .10f, 0,    0,    .85f);

    /** What it is called on screen. */
    public final String title;
    final float[] air;

    Sky(String title, float cover, float tall, float wisps, float waves, float wind) {
        this.title = title;
        this.air   = new float[] {cover, tall, wisps, waves, wind};
    }
}
