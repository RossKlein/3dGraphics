package Ross.Modules.scatter;

/** Where finished squares of strewn things can be looked up. Safe from any thread and never waits. */
public interface Squares {

    /** The square, or null if it is not ready. */
    Square square(SquareKey key);
}
