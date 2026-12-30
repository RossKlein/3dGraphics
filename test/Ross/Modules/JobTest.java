package Ross.Modules;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import Ross.Modules.Job.Status;

/** The race-prone and failure paths of {@link Job}. */
public final class JobTest {

    private static final int ITERATIONS = 20_000;

    public static void main(String[] args) {
        Check.run("two dependencies finishing together", () -> race(true));
        Check.run("dependency finishing during submit", () -> race(false));
        Check.run("subtasks racing the parent's return", JobTest::subtaskRace);
        Check.run("failure and cancellation propagate", JobTest::propagation);
        Check.run("reused job", JobTest::reusedJob);
        Check.finish();
    }

    private static class Probe extends Job {
        final AtomicInteger runs  = new AtomicInteger();
        final AtomicInteger posts = new AtomicInteger();
        Runnable body = () -> { };

        @Override public void code()     { runs.incrementAndGet(); body.run(); }
        @Override public void postCode() { posts.incrementAndGet(); }
    }

    /** Keeps dispatched jobs so the test decides when, and where, they run. */
    private static final class Held implements JobDispatcher {
        final List<Job> jobs = new ArrayList<>();

        @Override public synchronized void dispatch(Job job) { jobs.add(job); }
    }

    private static void submit(Job job, JobDispatcher d) {
        Check.that(job.submitTo(d), "submitTo refused an idle job");
    }

    /**
     * Overlaps two operations that can release a dependent: either its two
     * dependencies finishing, or its only dependency finishing and its submit.
     */
    private static void race(boolean twoDependencies) throws Exception {
        ExecutorService other = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "racer");
            t.setDaemon(true);
            return t;
        });
        CyclicBarrier barrier = new CyclicBarrier(2);
        for (int i = 0; i < ITERATIONS; i++) {
            Held held = new Held();
            Held released = new Held();
            Probe a = new Probe();
            Probe b = new Probe();
            Probe dependent = new Probe();
            dependent.dependsOn.add(a);
            submit(a, held);
            if (twoDependencies) {
                dependent.dependsOn.add(b);
                submit(b, held);
                submit(dependent, released);
            }

            var side = other.submit(() -> {
                barrier.await(Check.TIMEOUT_MS, TimeUnit.MILLISECONDS);
                a.execute();
                return null;
            });
            barrier.await(Check.TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (twoDependencies) b.execute(); else submit(dependent, released);
            side.get(Check.TIMEOUT_MS, TimeUnit.MILLISECONDS);

            Check.equal(1, released.jobs.size(), "dispatches, iteration " + i);
        }
    }

    private static void subtaskRace() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "test-worker");
            t.setDaemon(true);
            return t;
        });
        JobDispatcher pooled = job -> pool.execute(job::execute);
        List<Probe> parents = new ArrayList<>(ITERATIONS);
        for (int i = 0; i < ITERATIONS; i++) {
            Probe parent = new Probe();
            parent.body = () -> {
                for (int c = 0; c < 3; c++) parent.addSubtask(new Probe());
            };
            submit(parent, pooled);
            parent.await();
            Check.equal(Status.DONE, parent.getStatus(), "parent, iteration " + i);
            parents.add(parent);
        }
        pool.shutdown();
        Check.that(pool.awaitTermination(Check.TIMEOUT_MS, TimeUnit.MILLISECONDS), "pool did not drain");
        // Counted after the pool has drained, so a late second completion shows up.
        for (Probe parent : parents) Check.equal(1, parent.posts.get(), "postCode calls");
    }

    private static void propagation() throws Throwable {
        Held held = new Held();
        Probe failing = new Probe();
        failing.body = () -> { throw new IllegalStateException("expected by test"); };
        Probe cancelled = new Probe();
        cancelled.cancelToken = new CancelToken();
        cancelled.cancelToken.cancel();

        for (Probe head : List.of(failing, cancelled)) {
            Probe middle = new Probe();
            Probe tail = new Probe();
            middle.dependsOn.add(head);
            tail.dependsOn.add(middle);
            submit(head, held);
            submit(middle, held);
            submit(tail, held);
            Check.quietly(() -> { for (Job j : List.copyOf(held.jobs)) j.execute(); });
            held.jobs.clear();

            Check.equal(head == failing ? Status.FAILED : Status.CANCELLED, head.getStatus(), "head");
            Check.equal(Status.CANCELLED, middle.getStatus(), "middle");
            Check.equal(Status.CANCELLED, tail.getStatus(), "tail");
            Check.equal(0, middle.runs.get() + tail.runs.get(), "runs behind the head");
        }
    }

    private static void reusedJob() {
        Held held = new Held();
        Probe job = new Probe();
        submit(job, held);
        job.execute();

        submit(job, held);
        Probe dependent = new Probe();
        dependent.dependsOn.add(job);
        submit(dependent, held);
        Check.equal(Status.WAITING, dependent.getStatus(), "dependent before the second run");

        job.execute();
        Check.equal(Status.QUEUED, dependent.getStatus(), "dependent after the second run");
    }
}
