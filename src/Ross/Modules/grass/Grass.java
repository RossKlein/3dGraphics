package Ross.Modules.grass;

/**
 * The kinds of grass. All are drawn alike, as clumps of blades that the vertex shader works out from where a clump
 * stands, see {@code res/shaders/grass}; these are the numbers that make them differ.
 */
public enum Grass {

    //            title             height     clump: apart radius blades  blade: width lean  curve  sway  downwind
    //            root,    tip          dead, share      head, colour, share             density gather  others, share  patches: metres, share
    MEADOW  ("Meadow",            2.4, 4.96,         .76,  .80,   22,           .080, .34,  1.05,  .34,  0,
            0x4B7A30, 0xA4CB5C,   0xC9BE78, .05,   Head.SPIKE,   0xD8CE96, .035,   .95, .25,  0, 0,          0, 1),
    TALL    ("Tall grass",        8.0, 15.6,         1.30, .98,   26,           .110, .20,  1.35,  .30,  0,
            0x47702F, 0x9DBB55,   0xC8B46A, .10,   Head.PLUME,   0xDDCBA0, .055,    .95, .30,  0, 0,          0, 1),
    COAST   ("Coast grass",       5.6, 10.4,         1.35, .80,   36,           .055, .36,  .85,   .30,  .30,
            0x8A9650, 0xC6CC8A,   0xD8C48A, .26,   Head.SPIKE,   0xDEC992, .08,    .92, .35,  0xDCC98C, .12, 22, .23),
    DRY     ("Dry bunch grass",   4.4, 8.8,          1.65, .78,   36,           .060, .52,  .75,   .26,  0,
            0xA58C4A, 0xE4CA7C,   0xB9925A, .22,   Head.SPIKE,   0xEAD79C, .16,    .85, .45,  0x8FB054, .13, 13, .62),
    REEDS   ("Reeds and sedge",   8.8, 19.2,         .90,  .60,   11,           .140, .09,  .34,   .12,  0,
            0x3A5F33, 0x7FA154,   0xB7A066, .10,   Head.CATTAIL, 0x5E3F28, .07,    .90, .30,  0, 0,          0, 1),
    SHADE   ("Shade grass",       2.1, 4.16,         .86,  .60,   11,           .115, .42,  1.30,  .16,  0,
            0x2C5B30, 0x5E9444,   0x8C8A4A, .06,   Head.NONE,    0,        0,      .55, .85,  0, 0,          0, 1);

    /** What some blades bear at their tip. The ordinal reaches the shader. */
    public enum Head { NONE, PLUME, SPIKE, CATTAIL }

    public final String title;
    /** Metres that blades are long, from the shortest clump's to the tallest's. */
    public final double low, high;
    /** Metres from one clump to the next, and from its middle to its rim; and its blades seen close up. */
    public final double apart, radius;
    public final int    blades;
    /** Metres across a blade; radians that it leans at its foot, and by how much more it does at its tip; and how far wind moves it. */
    public final double width, lean, curve, sway;
    /** How much it is bent by a wind that always blows. */
    public final double downwind;
    /** Colours as 0xRRGGBB: at the foot, at the tip, and of the dead blades, of which there is a share. */
    public final int    root, tip, dead;
    public final double deadShare;
    public final Head   head;
    public final int    headColour;
    /** The share of blades that are stems with a head. */
    public final double headShare;
    /** The share of the clumps that grow, and 0 to 1 how much they gather in patches with bare ground between. */
    public final double density, gather;
    /** The colour at the tip of the clumps that are not as the others, and their share. */
    public final int    other;
    public final double otherShare;
    /** Metres across the patches that it stands in, thick, with only strays between them; and the share of the ground that has them, 1 for all. */
    public final double patch, patched;

    Grass(String title, double low, double high, double apart, double radius, int blades, double width, double lean, double curve,
          double sway, double downwind, int root, int tip, int dead, double deadShare, Head head, int headColour, double headShare,
          double density, double gather, int other, double otherShare, double patch, double patched) {
        this.title      = title;
        this.low        = low;
        this.high       = high;
        this.apart      = apart;
        this.radius     = radius;
        this.blades     = blades;
        this.width      = width;
        this.lean       = lean;
        this.curve      = curve;
        this.sway       = sway;
        this.downwind   = downwind;
        this.root       = root;
        this.tip        = tip;
        this.dead       = dead;
        this.deadShare  = deadShare;
        this.head       = head;
        this.headColour = headColour;
        this.headShare  = headShare;
        this.density    = density;
        this.gather     = gather;
        this.other      = other;
        this.otherShare = otherShare;
        this.patch      = patch;
        this.patched    = patched;
    }

    // ---- With the place ----------------------------------------------------

    /**
     * 0 to 1: how much shorter and thinner it is where things grow badly, see {@code LushLayer}. Those of dunes and dry land are
     * made for that, and reeds stand in water.
     */
    public double heeds() { return this == MEADOW || this == TALL || this == SHADE ? 1 : 0; }

    /** Whether {@link GrassPictures} of it lie on the ground further off. */
    public boolean laid() { return GrassPictures.of(this); }

    /** Whether it is lighter and darker in stretches: what makes up wide fields, and not what stands in patches. */
    public boolean toned() { return this == MEADOW || this == SHADE; }

    /** Whether bare soil shows between its clumps, on which no picture of it may lie while its blades stand there. */
    public boolean open() { return this == COAST || this == DRY; }

    // ---- With the distance -------------------------------------------------

    /** Metres up to which every blade is drawn. Beyond, fewer are, and those are wider. */
    public double whole() { return 9 + 3 * high; }

    /** Metres at which the last are gone. */
    public double range() { return 330 + 20.625 * high; }

    /** By which power of the distance they get fewer, see {@code res/shaders/grass/placing.glsl}. */
    public static final double THINNING = 1.25;
}