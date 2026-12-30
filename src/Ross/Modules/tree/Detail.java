package Ross.Modules.tree;

/** How much of a tree is made, for how far away it is seen from. Trunk and limbs are in the same places in all of them. */
public enum Detail {

    /** All of it, with leaves on real twigs. */
    NEAR("Near: real twigs"),
    /** Trunk, limbs and boughs, and bunches of leaves where noise puts them round the boughs. */
    MIDDLE("Middle: noise leaves"),
    /** Trunk and limbs, and fewer and larger bunches. */
    FAR("Far: large noise leaves"),
    /** The same bunches as single flat pictures, a plain trunk and limbs. */
    DISTANT("Distant: flat pictures"),
    /** The bunches of {@link #DISTANT} again, several of them drawn as one picture, and a trunk without limbs. */
    FURTHEST("Furthest: one picture for several bunches");

    public final String title;

    Detail(String title) { this.title = title; }
}
