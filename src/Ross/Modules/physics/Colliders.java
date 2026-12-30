package Ross.Modules.physics;

import Ross.Modules.CancelToken;
import Ross.Modules.Job;
import Ross.Modules.math.Vec3f;
import Ross.Modules.profile.Profiler;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.view.Obstacles;
import Ross.Modules.view.Tick;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * What can be touched in a world: keeps colliders around the camera, for as long as there is nothing else that moves, and keeps
 * the camera, whoever walks and the bird out of them. A scene adds one if any of its features has a {@link PhysicsFeature}.
 *
 * <p>Colliders are made by one worker at a time, a few milliseconds at once, so that they never keep the ground and the trees from being
 * made. Nothing ever waits for them: what is not there yet is flown through, but for the ground, whose height is always known.
 *
 * <p>C switches collisions off and on, V shows the colliders. Update thread, but for {@link #shown}, {@link #reach} and {@link #title}.
 */
public final class Colliders implements SceneFeature, Obstacles {

    /** Metres around the camera that are kept free. The picture begins a metre before it, and further off in its corners. */
    private static final double BALL = 1.8;

    /** Metres that the camera moves until it is looked again what is needed, the change in speed that asks for it too, and seconds after which it is anyway. */
    private static final double MOVED = 5, FASTER = 10, LATEST = 0.25;
    /** So many times as far as they are needed colliders are kept. */
    private static final double KEPT = 1.5;
    /** Nanoseconds after which a job leaves the rest to the next one. */
    private static final long AT_ONCE = 4_000_000;

    /** Metres between places on a way at which the height of the ground is asked for. */
    private static final double LOOKED_AT = 1;
    /** Metres that the camera is lifted over the ground for each that it moves; before anything steeper it stops. */
    private static final double CLIMBS = 3, STEP = 0.3;
    /**
     * Metres that whoever has weight may be under the height of the ground before they are lifted. It is there for ground whose collider is late:
     * on one that is there they stand by themselves, which tells what is too steep for that.
     */
    private static final double SUNK = 0.15;
    /** Metres per second that something has to lose to have run into anything. */
    private static final double BLOCKED = 0.05;
    /** Metres under the ground from which on the camera is left alone until it comes out, as after flying there with collisions off. */
    private static final double BURIED = 12;

    private static volatile boolean on = true, seen;
    private static volatile int     count;

    private record Piece(PhysicsFeature<Object> of, Object key) { }

    private record Built(Collider collider, int body) { }

    private record Made(Piece piece, Collider collider) { }

    private final List<PhysicsFeature<Object>> features;
    private final JoltWorld                    jolt;
    /** Null if there is no {@link #jolt}. */
    private final Mover                        walker, bird;
    private final RenderFeature                view = new ColliderView(this);

    private final Map<Piece, Built> built    = new HashMap<>();
    private final Queue<Made>       finished = new ConcurrentLinkedQueue<>();

    /** The most urgent first. */
    private Set<Piece>  wanted = Set.of();
    private Job         job;

    private double vx, vy, vz;
    private Reach  looked;
    private double sinceLooked;

    private boolean cWasDown, vWasDown;

    private volatile List<Collider> shown = List.of();
    private volatile Reach          reach;

    @SuppressWarnings("unchecked")
    public Colliders(List<PhysicsFeature<?>> features) {
        List<PhysicsFeature<Object>> all = new ArrayList<>();
        // each is only ever given keys of its own
        for (PhysicsFeature<?> feature : features) all.add((PhysicsFeature<Object>) feature);
        all.sort((a, b) -> a.group().compareTo(b.group()));
        this.features = List.copyOf(all);
        this.jolt     = JoltWorld.make(BALL);
        this.walker   = jolt == null ? null : jolt.walker(TALL, WIDE);
        this.bird     = jolt == null ? null : jolt.ball(BIRD);
    }

    /** Whether there can be any. Asked for once a world has one of these. */
    public static boolean possible() { return JoltWorld.load(); }

    /** For the player. */
    public static String title() { return !on ? "Off" : "On, " + count + (seen ? " shown" : ""); }

    static boolean seen() { return seen; }

    /** The colliders there are. From any thread. */
    List<Collider> shown() { return shown; }

    /** Where they are needed, or null at first. From any thread. */
    Reach reach() { return reach; }

    @Override public RenderFeature renderer() { return view; }

    // ---- Which there are ----------------------------------------------------

    @Override
    public List<Job> update(Tick tick) {
        keys(tick);
        try (Profiler.Scope s = Profiler.scope("colliders")) {
            return keep(tick);
        }
    }

    private List<Job> keep(Tick tick) {
        if (jolt == null || tick.seconds() <= 0) return List.of();
        if (!on) {
            // so that flying without them tells what they cost
            if (!built.isEmpty()) forgetAll();
            finished.clear();
            wanted = Set.of();
            looked = null;
            return List.of();
        }
        boolean changed = takeFinished();

        Vec3f at  = tick.camera().position();
        Reach now = Reach.of(at.x(), at.y(), at.z(), vx, vy, vz);
        reach = now;
        sinceLooked += tick.seconds();
        if (looked == null || sinceLooked > LATEST || differs(now, looked)) {
            looked      = now;
            sinceLooked = 0;
            wanted      = wanted(now);
            changed     = true;
        }
        if (changed) {
            drop(now.times(KEPT));
            List<Collider> all = new ArrayList<>();
            for (Built each : built.values()) all.add(each.collider);
            shown = all;
            count = all.size();
        }
        jolt.step(tick.seconds());

        if (job != null && !job.getStatus().isFinished()) return List.of();
        List<Piece> missing = new ArrayList<>();
        for (Piece piece : wanted) if (!built.containsKey(piece)) missing.add(piece);
        if (missing.isEmpty()) return List.of();
        job = making(missing);
        return List.of(job);
    }

    private void keys(Tick tick) {
        boolean c = tick.input().isKeyDown(GLFW.GLFW_KEY_C), v = tick.input().isKeyDown(GLFW.GLFW_KEY_V);
        if (c && !cWasDown) on = !on;
        if (v && !vWasDown) seen = !seen;
        cWasDown = c;
        vWasDown = v;
    }

    private static boolean differs(Reach a, Reach b) {
        return length(a.x() - b.x(), a.y() - b.y(), a.z() - b.z()) > MOVED || Math.abs(a.speed() - b.speed()) > FASTER
                || length(a.alongX() - b.alongX(), a.alongY() - b.alongY(), a.alongZ() - b.alongZ()) > Math.max(FASTER, a.speed() * 0.1);
    }

    private Set<Piece> wanted(Reach reach) {
        Set<Piece> all = new LinkedHashSet<>();
        for (PhysicsFeature<Object> feature : features) {
            for (Object key : feature.near(reach, key -> built.containsKey(new Piece(feature, key)))) all.add(new Piece(feature, key));
        }
        return all;
    }

    private boolean takeFinished() {
        boolean any = false;
        for (Made made; (made = finished.poll()) != null; ) {
            if (wanted.contains(made.piece) && !built.containsKey(made.piece)) {
                built.put(made.piece, new Built(made.collider, jolt.add(made.collider)));
                any = true;
            } else {
                made.collider.shape().close();
            }
        }
        return any;
    }

    /** Takes away what is far off, and what others stand for by now. */
    private void drop(Reach kept) {
        for (Iterator<Map.Entry<Piece, Built>> i = built.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<Piece, Built> entry = i.next();
            Piece piece = entry.getKey();
            if (wanted.contains(piece)) continue;
            if (piece.of.away(kept, piece.key) <= 0 && !replaced(piece)) continue;
            forget(entry.getValue());
            i.remove();
        }
    }

    /** Whether there is all that is wanted in place of a piece. */
    private boolean replaced(Piece piece) {
        boolean any = false;
        for (Piece other : wanted) {
            if (other.of != piece.of || !piece.of.same(other.key, piece.key)) continue;
            if (!built.containsKey(other)) return false;
            any = true;
        }
        return any;
    }

    private void forget(Built each) {
        jolt.remove(each.body);
        each.collider.shape().close();
    }

    private void forgetAll() {
        for (Built each : built.values()) forget(each);
        built.clear();
        shown = List.of();
        count = 0;
    }

    private Job making(List<Piece> missing) {
        Job making = new Job() {
            @Override
            public void code() {
                long end = System.nanoTime() + AT_ONCE;
                for (Piece piece : missing) {
                    if (isCancelled()) return;
                    Collider collider = piece.of.make(piece.key);
                    if (collider != null) finished.add(new Made(piece, collider));
                    if (System.nanoTime() > end) return;
                }
            }
        };
        making.name        = "physics:colliders";
        making.priority    = Job.Priority.HIGH;
        making.background  = true;
        making.cancelToken = new CancelToken();
        return making;
    }

    /** Frees all of it. Only once nothing else is going to be called, and no job of the world is left. */
    public void close() {
        if (jolt == null) return;
        for (Made made; (made = finished.poll()) != null; ) made.collider.shape().close();
        jolt.close();
        for (Built each : built.values()) each.collider.shape().close();
        for (PhysicsFeature<?> feature : features) feature.close();
    }

    // ---- Keeping out of them -------------------------------------------------

    @Override
    public Vec3f way(Vec3f from, Vec3f to, double seconds) {
        Vec3f at = to;
        if (on) {
            try (Profiler.Scope s = Profiler.scope("slide")) {
                at = kept(from, to);
            }
        }
        vx = (at.x() - from.x()) / seconds;
        vy = (at.y() - from.y()) / seconds;
        vz = (at.z() - from.z()) / seconds;
        return at;
    }

    private Vec3f kept(Vec3f from, Vec3f to) {
        double under = lowest(from.x(), from.z(), BALL) - from.y();
        if (under > BURIED) return to;
        double[] start = {from.x(), from.y(), from.z()};
        double[] at    = start.clone();
        if (jolt == null) {
            at = new double[] {to.x(), to.y(), to.z()};
        } else {
            jolt.slide(at, new double[] {to.x() - from.x(), to.y() - from.y(), to.z() - from.z()});
        }
        aboveGround(start, at, BALL);
        return new Vec3f((float) at[0], (float) at[1], (float) at[2]);
    }

    @Override public boolean hasGround() { return true; }

    @Override
    public boolean walk(double[] feet, double[] velocity, double seconds) { return moved(walker, 0, feet, velocity, seconds); }

    @Override
    public boolean glide(double[] at, double[] velocity, double seconds) {
        double wantX = velocity[0], wantY = velocity[1], wantZ = velocity[2], wanted = length(wantX, wantY, wantZ);
        boolean stands = moved(bird, BIRD, at, velocity, seconds);
        double  went   = length(velocity[0], velocity[1], velocity[2]);
        // also so that rounding of places does not wear on its speed
        boolean free = length(velocity[0] - wantX, velocity[1] - wantY, velocity[2] - wantZ) < BLOCKED && !stands;
        for (int i = 0; i < 3; i++) {
            if (free) velocity[i] = i == 0 ? wantX : i == 1 ? wantY : wantZ;
            else if (went > wanted) velocity[i] *= wanted / went;
        }
        return stands;
    }

    /**
     * Moves whoever has weight. With collisions off only the ground carries them.
     *
     * @param clear metres that their place is above what they stand on
     * @return whether they stand on something then
     */
    private boolean moved(Mover mover, double clear, double[] at, double[] velocity, double seconds) {
        double[] from   = at.clone();
        boolean  stands = false;
        try (Profiler.Scope s = Profiler.scope("slide")) {
            if (on && mover != null) stands = mover.move(at, velocity, seconds);
            else for (int i = 0; i < 3; i++) at[i] += velocity[i] * seconds;
            stands |= aboveGround(from, at, clear - SUNK);
        }
        velocity[0] = vx = (at[0] - from[0]) / seconds;
        velocity[1] = vy = (at[1] - from[1]) / seconds;
        velocity[2] = vz = (at[2] - from[2]) / seconds;
        return stands;
    }

    /**
     * Goes along the way once more, lifted wherever it is under the ground, and up to where that would take a leap.
     *
     * @param clear metres that it has to be above the ground
     * @return whether it was lifted at its end
     */
    private boolean aboveGround(double[] from, double[] to, double clear) {
        double dx = to[0] - from[0], dy = to[1] - from[1], dz = to[2] - from[2], length = length(dx, dy, dz);
        double lift = Math.max(0, lowest(from[0], from[2], clear) - from[1]);
        boolean lifted = false;
        int    steps = Math.max(1, (int) Math.ceil(length / LOOKED_AT));
        double x = from[0], y = from[1] + lift, z = from[2];
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps, nextX = from[0] + dx * t, nextY = from[1] + dy * t + lift, nextZ = from[2] + dz * t;
            double under = lowest(nextX, nextZ, clear) - nextY;
            if (under > CLIMBS * length / steps + STEP) break;
            lifted = under > 0;
            if (lifted) {
                lift  += under;
                nextY += under;
            }
            x = nextX;
            y = nextY;
            z = nextZ;
        }
        to[0] = x;
        to[1] = y;
        to[2] = z;
        return lifted;
    }

    /** Metres above the sea of what is so far above the ground, very many below where that is not known. */
    private double lowest(double x, double z, double clear) {
        double most = Double.NEGATIVE_INFINITY;
        for (PhysicsFeature<Object> feature : features) {
            double floor = feature.floor(x, z);
            if (!Double.isNaN(floor)) most = Math.max(most, floor);
        }
        return most + clear;
    }

    private static double length(double x, double y, double z) { return Math.sqrt(x * x + y * y + z * z); }
}
