package Ross.Modules;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** In-flight counting of {@link JobGroup} under concurrency. */
public final class JobGroupTest {

    private static final int JOBS = 20_000;

    public static void main(String[] args) {
        Check.run("cancel midway with subtasks and failures",
                () -> Check.quietly(JobGroupTest::cancelMidway));
        Check.finish();
    }

    private static void cancelMidway() throws Exception {
        JobGroup group = new JobGroup("scene");
        List<Job> jobs = new ArrayList<>(JOBS);
        AtomicInteger runs = new AtomicInteger();
        AtomicInteger lateRuns = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "test-worker");
            t.setDaemon(true);
            return t;
        });
        JobDispatcher dispatcher = job -> pool.execute(job::execute);

        for (int i = 0; i < JOBS; i++) {
            if (i == JOBS / 2) group.cancel();
            final int n = i;
            Job job = new Job() {
                @Override public void code() {
                    runs.incrementAndGet();
                    if (n >= JOBS / 2) lateRuns.incrementAndGet();
                    if (n % 7 == 0) {
                        addSubtask(new Job() {
                            @Override public void code() { runs.incrementAndGet(); }
                        });
                    }
                    if (n % 11 == 0) throw new IllegalStateException("expected by test");
                }
            };
            job.group = group;
            if (i % 3 != 0) job.dependsOn.add(jobs.get(i - 1));
            job.submitTo(dispatcher);
            jobs.add(job);
        }

        group.awaitIdle();

        int runsWhenIdle = runs.get();
        Check.equal(0, group.inFlight(), "in flight");
        for (Job job : jobs) Check.that(job.getStatus().isFinished(), "idle with an unfinished job");

        pool.shutdown();
        Check.that(pool.awaitTermination(2, TimeUnit.SECONDS), "pool did not drain");
        Check.equal(runsWhenIdle, runs.get(), "runs after the group was idle");
        Check.equal(0, lateRuns.get(), "runs of jobs submitted after cancel");
        Check.equal(0, group.inFlight(), "in flight after the pool drained");
    }
}
