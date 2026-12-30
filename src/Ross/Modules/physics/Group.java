package Ross.Modules.physics;

/** How things are treated by physics. See {@code docs/v4/collisions-and-changes.md}, which also has the groups still to come. */
public enum Group {

    /** What everything else lies on. Comes first. */
    GROUND,

    /** What stands fast on it: rocks, trunks and limbs. */
    SOLID
}
