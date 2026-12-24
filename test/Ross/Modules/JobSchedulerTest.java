package Ross.Modules;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** The high-risk parts of {@link JobScheduler}: lane limits, waiting, the GL lane and shutdown. */
public class JobSchedulerTest {

    public static void main(String[] args) {
        Check.run("frame jobs finish while capped streaming jobs block", JobSchedulerTest::lanes);
        Check.run("runAndWait waits for subtasks, not streaming", JobSchedulerTest::waitScope);
        Check.run("GL jobs run in drainGl; a cancelled one releases dependents", JobSchedulerTest::glLane);
        Check.run("shutdown releases runAndWait and cancels queued jobs", JobSchedulerTest::shutdown);
        Check.finish();
    }

    private static void lanes() throws Exception {
        JobScheduler s = new JobScheduler(3, 2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            for (int i = 0; i < 6; i++) s.submit(background(job(() -> quiet(() -> gate.await(10, TimeUnit.SECONDS)))));
            until(() -> s.runningStreaming() == 2);
            // No helping caller, so only the spare worker can run this.
            Job tick = job(() -> { });
            s.submit(tick);
            tick.await();
            Check.equal(2, s.runningStreaming(), "streaming jobs running");
            Check.equal(4, s.queuedStreaming(), "streaming jobs queued");
        } finally {
            gate.countDown();
            s.shutdown();
        }
    }

    private static void waitScope() {
        JobScheduler s = new JobScheduler(3, 2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            AtomicInteger subtasks = new AtomicInteger();
            Job slow = background(job(() -> quiet(() -> gate.await(10, TimeUnit.SECONDS))));
            Job parent = new Job() {
                @Override public void code() {
                    for (int i = 0; i < 8; i++) {
                        addSubtask(job(() -> {
                            quiet(() -> Thread.sleep(5));
                            subtasks.incrementAndGet();
                        }));
                    }
                }
            };
            s.runAndWait(List.of(slow, parent));
            Check.equal(Job.Status.DONE, parent.getStatus(), "parent");
            Check.equal(8, subtasks.get(), "subtasks run");
            Check.that(!slow.getStatus().isFinished(), "waited for the streaming job");
        } finally {
            gate.countDown();
            s.shutdown();
        }
    }

    private static void glLane() throws Exception {
        JobScheduler s = new JobScheduler(3, 2);
        try {
            Thread[] ranOn = new Thread[1];
            Job tile   = background(job(() -> { }));
            Job upload = gl(job(() -> ranOn[0] = Thread.currentThread()));
            upload.dependsOn.add(tile);
            s.submit(tile);
            s.submit(upload);
            until(() -> s.queuedGl() == 1);
            Check.equal(Job.Status.QUEUED, upload.getStatus(), "before drain");
            Check.equal(1, s.drainGl(1_000), "jobs run");
            Check.that(ranOn[0] == Thread.currentThread(), "GL job ran on another thread");

            Job cancelled = gl(job(() -> { }));
            cancelled.cancelToken = new CancelToken();
            Job after = job(() -> { });
            after.dependsOn.add(cancelled);
            s.submit(cancelled);
            s.submit(after);
            cancelled.cancelToken.cancel();
            Check.equal(0, s.drainGl(1_000), "cancelled jobs are not counted");
            Check.equal(Job.Status.CANCELLED, cancelled.getStatus(), "GL job");
            Check.equal(Job.Status.CANCELLED, after.getStatus(), "dependent");
        } finally {
            s.shutdown();
        }
    }

    private static void shutdown() throws Exception {
        JobScheduler s = new JobScheduler(2, 1);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            s.submit(background(job(() -> quiet(() -> gate.await(10, TimeUnit.SECONDS)))));
            until(() -> s.runningStreaming() == 1);
            Job queued = background(job(() -> { }));
            s.submit(queued);

            // Nobody drains the GL lane, so the waiter is stuck until shutdown.
            Job upload  = gl(job(() -> { }));
            Job waiting = job(() -> { });
            waiting.dependsOn.add(upload);
            Thread waiter = new Thread(() -> s.runAndWait(List.of(upload, waiting)));
            waiter.setDaemon(true);
            waiter.start();
            until(() -> s.queuedGl() == 1 && waiting.getStatus() == Job.Status.WAITING);

            s.shutdown();
            waiter.join(2_000);
            Check.that(!waiter.isAlive(), "runAndWait was not released");
            for (Job j : List.of(queued, upload, waiting)) {
                Check.equal(Job.Status.CANCELLED, j.getStatus(), "after shutdown");
            }
        } finally {
            gate.countDown();
            s.shutdown();
        }
    }

    // ---- Helpers ----------------------------------------------------------

    private interface Blocking { void run() throws InterruptedException; }

    private static Job job(Runnable body) {
        return new Job() {
            @Override public void code() { body.run(); }
        };
    }

    private static Job background(Job j) { j.background = true; return j; }

    private static Job gl(Job j) { j.glThread = true; return j; }

    private static void quiet(Blocking wait) {
        try { wait.run(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private static void until(BooleanSupplier condition) {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (!condition.getAsBoolean()) {
            Check.that(System.nanoTime() < end, "condition not reached in time");
            quiet(() -> Thread.sleep(1));
        }
    }
}
