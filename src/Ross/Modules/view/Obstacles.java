package Ross.Modules.view;

import Ross.Modules.math.Vec3f;

/** What stands in the way of whoever moves. Update thread. */
public interface Obstacles {

    /** Metres per second squared. */
    double GRAVITY = 9.81;

    /**
     * How many times as large as a person whoever walks is, and how many times as fast they fall, so that they fit the world:
     * as many as its grass is larger than real grass, so that a meadow reaches up to their shins.
     */
    double GRAND = 8;

    /** Of somebody who walks, and around the middle of a bird, in metres. */
    double TALL = 1.85 * GRAND, WIDE = 0.8 * GRAND, BIRD = 0.6;

    /** Nothing at all, not even ground. */
    Obstacles NONE = new Obstacles() {
        @Override public boolean hasGround() { return false; }

        @Override public Vec3f way(Vec3f from, Vec3f to, double seconds) { return to; }

        @Override public boolean walk(double[] feet, double[] velocity, double seconds) { return goes(feet, velocity, seconds); }

        @Override public boolean glide(double[] at, double[] velocity, double seconds) { return goes(at, velocity, seconds); }

        private boolean goes(double[] at, double[] velocity, double seconds) {
            for (int i = 0; i < 3; i++) at[i] += velocity[i] * seconds;
            return false;
        }
    };

    /** Whether there is any ground, or whoever has weight would fall for ever. */
    boolean hasGround();

    /**
     * Where the camera gets to that flies freely.
     *
     * @param to      where it would be if there were nothing in its way
     * @param seconds that it takes for that, more than 0
     */
    Vec3f way(Vec3f from, Vec3f to, double seconds);

    /**
     * Moves somebody who walks, up and down what is not too steep and over small steps.
     *
     * @param feet     where they are, in the world, and then where they get to
     * @param velocity metres per second that they want to go, and then that they went
     * @param seconds  that it takes, more than 0
     * @return whether they stand on something then
     */
    boolean walk(double[] feet, double[] velocity, double seconds);

    /** Moves a bird, as {@link #walk} does, but by its middle and without steps. What it runs into takes speed from it and never adds any. */
    boolean glide(double[] at, double[] velocity, double seconds);
}