package Ross.Modules;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/** Tests for {@link LoadRecipe}. The case timeout bounds every wait. */
public final class LoadRecipeTest {

    private static final JobScheduler scheduler = new JobScheduler(3, 2);
    private static final AtomicReference<WeakReference<Object>> loaded = new AtomicReference<>();
    private static final List<String> steps = new CopyOnWriteArrayList<>();

    public static void main(String[] args) {
        Check.run("needs, cpu, upload in order, result released", LoadRecipeTest::order);
        Check.run("throwing load and late cancel skip upload",
                () -> Check.quietly(LoadRecipeTest::skippedUpload));
        Check.finish();
    }

    private static void order() throws Throwable {
        Job need = new Job() {
            @Override public void code() { steps.add("need"); }
        };
        scheduler.submit(need);
        LoadRecipe.Handle<Object> h = LoadRecipe.cpu("order", c -> load())
                .needs(need).thenUpload(data -> steps.add("upload")).submit(scheduler);
        awaitQueuedUpload(h);
        Check.equal(List.of("need", "load"), steps, "upload must wait for drainGl");
        drain(h);
        Check.equal(List.of("need", "load", "upload"), steps, "order");
        Check.that(h.isDone(), "done");
        assertReleased(h);
    }

    private static void skippedUpload() throws Throwable {
        steps.clear();
        LoadRecipe.Handle<Object> failing = LoadRecipe.<Object>cpu("throws", c -> {
            throw new java.io.IOException("expected");
        }).thenUpload(data -> steps.add("upload")).submit(scheduler);
        drain(failing);
        Check.equal(Job.Status.FAILED, failing.cpuJob().getStatus(), "cpu");
        Check.that(failing.result() == null, "no result");

        LoadRecipe.Handle<Object> late = LoadRecipe.cpu("late", c -> load())
                .thenUpload(data -> steps.add("upload")).submit(scheduler);
        awaitQueuedUpload(late);
        late.cancel();
        drain(late);
        assertReleased(late);
        Check.equal(Job.Status.CANCELLED, late.lastJob().getStatus(), "upload");
        Check.equal(List.of("load"), steps, "uploads skipped");
    }

    // ---- Helpers ----------------------------------------------------------

    private static Object load() {
        steps.add("load");
        Object value = new int[1024];
        loaded.set(new WeakReference<>(value));
        return value;
    }

    private static void awaitQueuedUpload(LoadRecipe.Handle<?> h) throws InterruptedException {
        h.cpuJob().await();
        while (scheduler.queuedGl() == 0) Thread.sleep(1);
    }

    private static void drain(LoadRecipe.Handle<?> h) throws InterruptedException {
        while (!h.lastJob().getStatus().isFinished()) {
            scheduler.drainGl(2);
            Thread.sleep(1);
        }
    }

    private static void assertReleased(LoadRecipe.Handle<?> h) throws InterruptedException {
        Check.that(h.result() == null, "result released");
        for (int i = 0; i < 200 && loaded.get().get() != null; i++) {
            System.gc();
            Thread.sleep(5);
        }
        Check.that(loaded.get().get() == null, "result is still reachable");
    }
}
