package Ross.Instance.overlay;

import Ross.Modules.profile.Profile;

import java.util.List;

/** One lane of a profile laid out as boxes in rows, for the {@link ProfilerPanel}. */
interface Graph {

    /**
     * What can be pointed at.
     *
     * @param path from the lane's first scope to this one
     * @param x    pixels from the left of the graph
     * @param row  0 at the top
     * @param own  pixels of its width that are the scope's own time
     */
    record Box(List<Profile.Node> path, int x, int row, int width, double own) {
        Profile.Node node() { return path.get(path.size() - 1); }
    }

    List<Box> boxes();

    int rows();

    /**
     * @param runs   to divide times by
     * @param height pixels from one row to the next
     */
    String rml(long runs, int height);

    /** What there is to say about a place in a box besides what its scope says, or "". */
    default String note(Box box, int x) { return ""; }

    /** The box at a place in the graph, or null. */
    default Box at(int x, int row) {
        for (Box box : boxes()) {
            if (box.row == row && x >= box.x && x < box.x + box.width) return box;
        }
        return null;
    }
}
