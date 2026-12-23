package Ross.Modules;

import org.lwjgl.glfw.GLFW;

public class Engine {

    public volatile boolean run = false;
    public Engine (JobModule jobModule) {
        jobModule.setEngine(this);
    }

    protected Runnable updateLoop(JobModule jobModule) {
        return () -> {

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

                jobModule.updateJobs(deltaTime);

                sleep( sleepTime);
            }
        };
    }
    protected void renderLoop(JobModule jobModule) {

        final long TIME_PER_TICK = (long) (1e9 / jobModule.settings.maxFps());
        long lastTime, thisTime, elapsedTime, sleepTime = 0;
        double deltaTime;
        lastTime = System.nanoTime();


        while(run) {
            thisTime = System.nanoTime();
            elapsedTime = thisTime-lastTime;
            deltaTime = elapsedTime / 1e9;
            sleepTime += TIME_PER_TICK - elapsedTime;
            lastTime = thisTime;


            jobModule.renderJobs(deltaTime);

            jobModule.getWindow().update();



            run = !jobModule.getWindow().isClosed();


            sleep( sleepTime);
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
