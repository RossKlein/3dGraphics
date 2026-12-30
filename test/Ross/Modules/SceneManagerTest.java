package Ross.Modules;

import Ross.Modules.config.SceneConfig;
import Ross.Modules.config.LiveSettings;
import Ross.Modules.config.UserSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.render.RenderStage;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.scene.SceneManager;
import Ross.Modules.view.Tick;

import java.util.List;
import java.util.concurrent.CountDownLatch;

/** Loading, swapping and freeing worlds through {@link SceneManager}. The test thread is both update and GL thread. */
public final class SceneManagerTest {

    private static final float ASPECT = 1.5f;

    public static void main(String[] args) {
        Check.run("a replaced world is freed once it is not drawn and its jobs have ended",
                SceneManagerTest::swap);
        Check.run("a second request drops the world that is still loading", SceneManagerTest::secondRequest);
        Check.finish();
    }

    private static void swap() throws Exception {
        JobScheduler scheduler = new JobScheduler(3, 2);
        SceneManager scenes = new SceneManager(scheduler, LiveSettings.of(UserSettings.DEFAULT));
        Fake old = new Fake();
        Fake next = new Fake();

        scenes.request(world("old", old));
        scenes.start(ASPECT);

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Job running = new Job() {
            @Override public void code() {
                started.countDown();
                hold(release);
            }
        };
        running.background = true;
        old.nextJob = running;
        tick(scenes);
        Check.await(started, "the background job to start");

        scenes.request(world("next", next));
        tick(scenes);
        scenes.freeRetired();
        Check.equal("old", drawn(scenes), "drawn while the next world loads");
        Check.equal(0, old.frees, "frees while still drawn");

        scheduler.drainGl(Double.MAX_VALUE);
        tick(scenes);
        Check.equal("next", drawn(scenes), "drawn after the swap");
        scenes.freeRetired();
        Check.equal(0, old.frees, "frees while its job runs");

        release.countDown();
        running.await();
        scenes.freeRetired();
        scenes.freeRetired();
        Check.equal(1, old.frees, "frees of the old world");
        Check.equal(0, next.frees, "frees of the new world");
        scheduler.shutdown();
    }

    private static void secondRequest() throws Exception {
        JobScheduler scheduler = new JobScheduler(3, 2);
        SceneManager scenes = new SceneManager(scheduler, LiveSettings.of(UserSettings.DEFAULT));
        Fake first = new Fake();
        Fake second = new Fake();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        first.started = started;
        first.release = release;

        scenes.request(world("start", new Fake()));
        scenes.start(ASPECT);

        scenes.request(world("first", first));
        tick(scenes);
        scheduler.drainGl(Double.MAX_VALUE);
        Check.await(started, "the first world's load to start");

        scenes.request(world("second", second));
        tick(scenes);
        scenes.freeRetired();
        Check.equal("start", drawn(scenes), "drawn while the second world loads");
        Check.equal(0, first.frees, "frees while its load runs");

        release.countDown();
        // The load job is the manager's own, so there is nothing to await.
        while (first.frees == 0) {
            scenes.freeRetired();
            Thread.onSpinWait();
        }

        scheduler.drainGl(Double.MAX_VALUE);
        tick(scenes);
        scenes.freeRetired();
        Check.equal("second", drawn(scenes), "drawn once loaded");
        Check.equal(1, first.inits, "inits of the dropped world");
        Check.equal(1, first.frees, "frees of the dropped world");
        Check.equal(0, first.uploads, "uploads of the dropped world");
        Check.equal(0, second.frees, "frees of the second world");
        scheduler.shutdown();
    }

    // ---- Helpers ----------------------------------------------------------

    private static SceneDefinition world(String name, Fake feature) {
        return new SceneDefinition(name, SceneConfig.OVERWORLD,
                settings -> (camera, input, seconds) -> camera,
                () -> List.of(feature),
                List::of);
    }

    private static void tick(SceneManager scenes) {
        scenes.update(new InputState(new boolean[0], 0f, 0f, 0f), 0.01, ASPECT);
    }

    private static String drawn(SceneManager scenes) {
        return scenes.drawn().scene().name();
    }

    private static void hold(CountDownLatch latch) {
        try {
            Check.await(latch, "the job to be released");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    /** A feature and its renderer, counting what is done to them. */
    private static final class Fake implements SceneFeature, RenderFeature {

        int inits, frees, uploads;

        /** Returned by the next update only. */
        Job nextJob;

        /** If set, the world has a load that reports here and then waits for {@link #release}. */
        CountDownLatch started, release;

        @Override public RenderFeature renderer() { return this; }

        @Override public void load(FeatureLoader loader) {
            if (started == null) return;
            loader.load("held", cancelled -> {
                started.countDown();
                hold(release);
                return "data";
            }, data -> uploads++);
        }

        @Override public List<Job> update(Tick tick) {
            Job job = nextJob;
            nextJob = null;
            return job == null ? List.of() : List.of(job);
        }

        @Override public RenderStage stage() { return RenderStage.OPAQUE; }

        @Override public void init(GpuScope gpu) {
            inits++;
            gpu.own(this, fake -> fake.frees++);
        }

        @Override public void draw(RenderFrame frame) { }
    }
}
