package Ross.Modules.profile;

/** What a scope stands for. */
public enum Kind {
    WORK,
    /** The thread did nothing but wait for something else. */
    WAIT,
    /** One job. Jobs that differ only in a place or a number count as the same. */
    JOB
}