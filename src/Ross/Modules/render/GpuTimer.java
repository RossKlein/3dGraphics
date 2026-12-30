package Ross.Modules.render;

import Ross.Modules.profile.Kind;
import Ross.Modules.profile.Lane;
import Ross.Modules.profile.Profiler;
import Ross.Modules.profile.Recording;

import static org.lwjgl.opengl.GL46.*;

/**
 * Scopes that are timed twice: as every other scope on the drawing thread, and on the graphics card, by having it note
 * the time as it gets there. The card's times are read a few frames later, when they can be had without waiting, and
 * go to the {@link Profiler} as a lane of their own. Only while it is {@link Profiler#detailed}.
 *
 * <p>Where the card has run out of work it waits within the scope that comes next, so a frame that the processor holds
 * back looks longer on the card than its work is.
 *
 * <p>GL thread only. Lasts as long as the {@link Renderer}.
 */
public final class GpuTimer {

    private static final int FRAMES = 6;
    /** Openings and closings in a frame; what goes beyond is not timed on the card. */
    private static final int MARKS  = 512;

    private final int[][]    queries = new int[FRAMES][MARKS];
    private final String[][] names   = new String[FRAMES][MARKS];    // null closes
    private final int[]      used    = new int[FRAMES];              // 0 once read

    private final Recording card = Profiler.record(Lane.GRAPHICS_CARD);

    private final Profiler.Scope end      = this::end;
    private final Profiler.Scope endFrame = this::endFrame;

    private int     slot;
    private int     open, leftOut;
    private boolean timing;
    /** From the card's clock to {@link System#nanoTime}. */
    private long    offset;
    private boolean ready;

    /** Round everything that a frame asks of the card. */
    public Profiler.Scope frame() {
        timing = Profiler.detailed();
        if (!timing) return endFrame;
        if (!ready) {
            for (int[] frame : queries) glCreateQueries(GL_TIMESTAMP, frame);
            offset = System.nanoTime() - glGetInteger64(GL_TIMESTAMP);
            ready  = true;
        }
        slot = (slot + 1) % FRAMES;
        // A card this far behind is not waited for; the frame goes untimed.
        timing = read(slot);
        if (timing) {
            open = leftOut = 0;
            mark(Lane.GRAPHICS_CARD.run);
        }
        return endFrame;
    }

    private void endFrame() {
        if (timing) mark(null);
        timing = false;
    }

    /** A scope on the drawing thread and on the card. */
    public Profiler.Scope scope(String name) {
        Profiler.scope(name);
        if (timing) {
            // Room is kept for closing everything that is open, and the frame.
            if (leftOut > 0 || MARKS - used[slot] < open + 3) {
                leftOut++;
            } else {
                open++;
                mark(name);
            }
        }
        return end;
    }

    private void end() {
        if (timing) {
            if (leftOut > 0) {
                leftOut--;
            } else {
                open--;
                mark(null);
            }
        }
        Profiler.end();
    }

    private void mark(String name) {
        int at = used[slot]++;
        names[slot][at] = name;
        glQueryCounter(queries[slot][at], GL_TIMESTAMP);
    }

    /** Passes on the times of an earlier frame. Returns false, changing nothing, if the card is not done with it. */
    private boolean read(int frame) {
        int count = used[frame];
        if (count == 0) return true;
        if (glGetQueryObjecti(queries[frame][count - 1], GL_QUERY_RESULT_AVAILABLE) == 0) return false;
        for (int i = 0; i < count; i++) {
            long time = glGetQueryObjectui64(queries[frame][i], GL_QUERY_RESULT) + offset;
            if (names[frame][i] == null) card.end(time);
            else                         card.begin(names[frame][i], Kind.WORK, time, 0);
        }
        used[frame] = 0;
        return true;
    }
}