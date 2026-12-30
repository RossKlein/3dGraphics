package Ross.Modules.tree;

/**
 * How far a jungle tree has grown and into what shape: every number that its rules leave open. {@link Habit} rolls them.
 * A small tree is not a large one shrunk: its leaves are as large, so it has fewer of everything, and hardly any
 * buttresses.
 */
public final class Growth {

    /** Metres to where the trunk of a tree of size 1 goes over into its topmost limb. */
    static final double TRUNK = 40.5;

    /** Share of the trunk above the lowest branch that has branches: the others are close together at its top. */
    private static final double CROWNED = .8;
    /** How much thicker trunks and roots are for so tall a tree. */
    private static final double STURDY = 1.25;
    /** How much longer limbs are, so that crowns meet, and what the trunk goes on as. */
    private static final double WIDE = 1.3, TOPPED = 1.12;
    /** How much longer the stems of a trunk that parts are. */
    private static final double DRAWN_UP = 1.35;

    /** The trunk's height as a share of {@link #TRUNK}. */
    final double size;
    /** How wide the crown is for its size, 1 for usual. */
    double spread;
    /** Share of the trunk below the lowest branch, before {@link #CROWNED}. */
    double bare;

    /** Whether it is old in spite of a short trunk, and has all that a large tree has. */
    boolean mature;

    // ---- Trunk: 1 is usual where nothing else is said
    /** How crooked it is. */
    double bend;
    double thick = 1, buttress = 1, furrows = 1;
    /** Its thickness at the top. */
    double top = 1;
    /** Metres that it leans over for each of its height. */
    double lean;
    /** Radians that it is twisted from foot to top. */
    double twist = 1.1;
    /** Stems that it parts into at the top, their length in metres and how steeply they set out, radians. */
    int    stems = 1;
    double stem = 6.5, steep = 1.15;

    // ---- Limbs
    double many = 1, stout = 1, crooked = 1;
    /** Metres of the lowest and of the highest, and how much longer than in between those half way up are, as a share. */
    double low = 14.5, high = 6.5, belly;
    /** Radians up from level of the lowest and of the highest, and by how much they turn up at the end. */
    double lowUp = .16, highUp = .78, turnUp = .30;
    /** Radians up from level at the foot. */
    double start = 1.25;
    /** Storeys that they stand in, or 0 for evenly spread. */
    int    storeys;
    /** 0 to 1: how much they keep to the side that the trunk leans to. */
    double sided;
    /** Share of them that are broken off. */
    double broken;

    // ---- Boughs, twigs and leaves
    double boughs = 1, bough = .47;
    /** Share of a limb before its first bough. */
    double naked = .30;
    /** 0 to 1: how far boughs and twigs hang down. */
    double hang;
    /** Metres of the longest strands of leaves that hang from twigs. */
    double strands;
    double leaf = 1;
    /** Up to 1: share of the twigs that have leaves. */
    double dense = 1;
    /** How much bunches face the sky rather than outward. */
    double skyward = .5;
    double tint;
    double lianas = 1;
    /** How many vines with leaves hang from its limbs, and how many leaves climb its trunk. */
    int    vines, climbing;
    /** Times the usual number of ferns in its forks. */
    double ferns = 1;

    Growth(double size, double spread, double bare, double bend) {
        this.size   = size;
        this.spread = spread;
        this.bare   = bare;
        this.bend   = bend;
    }

    double height() { return TRUNK * size; }

    /** Metres up to the lowest branch. */
    double lowest() { return height() * (1 - (1 - bare) * CROWNED); }

    /** Metres that the trunk, or each of its stems, goes on for at the top. */
    double onward() { return stem * reach() * TOPPED * (stems > 1 ? DRAWN_UP : 1); }

    int branches() { return Math.max(3, (int) Math.round(20 * Math.pow(size, .6) * many)); }

    /** Scale of the trunk's radius: young ones are slim. */
    double girth() { return Math.pow(size, size < 1 ? 1.25 : .9) * thick * STURDY; }

    /** Scale of buttresses and roots. */
    double foot() { return Math.pow(size, size < 1 ? 1.5 : .8) * buttress * STURDY; }

    /** Scale of the limbs' length. */
    double reach() { return Math.pow(size, .85); }

    /** The same, spread and all. */
    double crown() { return reach() * spread * WIDE; }

    /** 1, or less for what a young tree has less or smaller of. */
    double young() { return mature ? 1 : Math.min(1, size); }
}