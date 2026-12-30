package Ross.Modules.view;

import Ross.Modules.input.InputState;
import Ross.Modules.math.Vec3f;
import Ross.Modules.tree.V;

import java.util.function.DoubleFunction;

/** A camera that a {@link Sequence} leads, so that the player only looks on. */
public final class Led implements MovementController {

    /** Where the camera is at each second of a sequence. Asked from two threads at once. */
    @FunctionalInterface
    public interface Path {
        /** @param before the camera of the tick before, for whatever the path leaves as it is */
        Camera at(double seconds, Camera before);
    }

    private final Sequence sequence;
    private final Path     path;
    private final Vec3f    around;

    /** Within a world that is drawn around the camera. */
    public Led(Sequence sequence, Path path) { this(sequence, path, null); }

    /** @param around the place that the world is drawn around instead, so that all that is there can be seen from the start, or null */
    public Led(Sequence sequence, Path path, Vec3f around) {
        this.sequence = sequence;
        this.path     = path;
        this.around   = around;
    }

    /**
     * One with level wings.
     *
     * @param from  where it is at each second of the sequence
     * @param ahead and which way it looks
     */
    public static Led flying(Sequence sequence, DoubleFunction<V> from, DoubleFunction<V> ahead) {
        return new Led(sequence, (seconds, before) -> {
            V at = from.apply(seconds);
            return new Camera(new Vec3f((float) at.x(), (float) at.y(), (float) at.z()), looking(ahead.apply(seconds)).rotation(), before.fov(), before.clear());
        });
    }

    /** With level wings. */
    static Attitude looking(V ahead) {
        V way = ahead.unit();
        return new Attitude(Math.atan2(way.x(), -way.z()), Math.asin(way.y()), 0);
    }

    @Override
    public Camera move(Camera camera, InputState input, double seconds, Obstacles in) {
        long now = System.nanoTime();
        sequence.advance(input, now);
        return path.at(sequence.at(now), camera);
    }

    /**
     * Where a frame shows the camera, which does not wait for the ticks. Render thread, once a frame.
     *
     * @param camera of the newest tick
     * @param now    {@link System#nanoTime}
     */
    Camera show(Camera camera, long now) { return path.at(sequence.show(now), camera); }

    /** The place that the world is drawn around while the camera is there. */
    Vec3f around(Camera camera) { return around == null ? camera.position() : around; }

    Sequence sequence() { return sequence; }

    @Override public Led led() { return this; }

    @Override public Kind kind() { return Kind.LED; }
}