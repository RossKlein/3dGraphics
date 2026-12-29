package Ross.Modules;

import Ross.Modules.profile.Lane;
import Ross.Modules.profile.Profile;
import Ross.Modules.profile.Profiler;

public class Engine {

    public volatile boolean run = false;
    public Engine (JobModule jobModule) {
        jobModule.setEngine(this);
    }

    protected Runnable updateLoop(JobModule jobModule) {
        return () -> {
            Profiler.join(Lane.TICK);

            final long TIME_PER_TICK = (long) (1e9 / jobModule.config.ticksPerSecond());
            long lastTime, thisTime, elapsedTime, sleepTime = 0;
            double deltaTime;
            lastTime = System.nanoTime();



            while(run) {
                thisTime = System.nanoTime();
                elapsedTime = thisTime-lastTime;
                deltaTime = elapsedTime / 1e9;
                sleepTime += TIME_PER_TICK - elapsedTime;
                lastTime = thisTime;

                try (Profiler.Scope tick = Profiler.scope(Lane.TICK.run)) {
                    jobModule.updateJobs(deltaTime);
                }
                // Not part of the tick, or the sleep would hide its work.
                sleep( sleepTime);
            }
        };
    }
    protected void renderLoop(JobModule jobModule) {
        Profiler.join(Lane.FRAME);

        double maxFps = 0;
        long timePerFrame = 0;
        long lastTime, thisTime, elapsedTime, sleepTime = 0;
        double deltaTime;
        lastTime = System.nanoTime();


        while(run) {
            thisTime = System.nanoTime();
            elapsedTime = thisTime-lastTime;
            deltaTime = elapsedTime / 1e9;
            if (jobModule.settings.now().maxFps() != maxFps) {
                maxFps       = jobModule.settings.now().maxFps();
                timePerFrame = maxFps > 0 ? (long) (1e9 / maxFps) : 0;
                sleepTime    = 0;    // the time that is owed was counted with the old limit
            }
            sleepTime += timePerFrame - elapsedTime;
            lastTime = thisTime;

            try (Profiler.Scope frame = Profiler.scope(Lane.FRAME.run)) {
                // After the wait for the screen and the frame rate pause, or the mouse would be as old as they are long.
                jobModule.getWindow().readEvents();
                jobModule.inputHandler.readMouse();
                jobModule.renderJobs(deltaTime);
                jobModule.getWindow().show();
                run = !jobModule.getWindow().isClosed();
                try (Profiler.Scope s = Profiler.waiting(Profile.FRAME_RATE_PAUSE)) {
                    sleep( sleepTime);
                }
            }
        }
        // The update thread may be waiting on a tick; shutdown releases it.
        jobModule.scheduler.shutdown();
    }

    private void sleep(long time) {
        if(time<=0) {
            return;
        }
        long millis = (long) (time/1e6);
        int nanos = (int) (time-millis*1e6);
        try {
            Thread.sleep(millis, nanos);
        } catch( InterruptedException e){
            System.err.println("Error in game loop . . .");
            e.printStackTrace();
        }
    }
}
