package Ross.Modules.render;

import Ross.Modules.Check;

import java.util.List;
import java.util.stream.IntStream;

public final class FrameHelpersTest {

    public static void main(String[] args) {
        FrameHelpers helpers = new FrameHelpers();
        Check.run("each task is done once, and all of them and one's own before it returns", 20_000, () -> {
            for (int round = 0; round < 50_000; round++) {
                int[]         done  = new int[round % 20];        // not safe for threads, so it also shows that what they wrote is seen
                boolean[]     own   = {false};
                List<Integer> tasks = IntStream.range(0, done.length).boxed().toList();
                helpers.run(() -> own[0] = true, tasks, task -> "task", task -> done[task]++);
                if (!own[0]) throw new AssertionError("own work left out in round " + round);
                for (int times : done) if (times != 1) throw new AssertionError("done " + times + " times in round " + round);
            }
        });
        Check.run("when one task fails the others are still done, and so is the next frame", 20_000, () -> {
            for (int round = 0; round < 1_000; round++) {
                int[] done = new int[8];
                boolean failed = false;
                try {
                    helpers.run(() -> { }, IntStream.range(0, 8).boxed().toList(), task -> "task", task -> {
                        if (task == 3) throw new IllegalArgumentException();
                        done[task]++;
                    });
                } catch (IllegalStateException e) {
                    failed = e.getCause() instanceof IllegalArgumentException;
                }
                if (!failed) throw new AssertionError("nobody was told");
                for (int i = 0; i < 8; i++) if (done[i] != (i == 3 ? 0 : 1)) throw new AssertionError("task " + i + " done " + done[i] + " times");
                helpers.run(() -> { }, List.of(3), task -> "task", task -> done[task]++);
                if (done[3] != 1) throw new AssertionError("the next frame was not done");
            }
        });
        Check.finish();
    }
}