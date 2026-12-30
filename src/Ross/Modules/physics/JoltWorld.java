package Ross.Modules.physics;

import com.github.stephengold.joltjni.AllHitCastShapeCollector;
import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BroadPhaseLayerInterfaceTable;
import com.github.stephengold.joltjni.JobSystem;
import com.github.stephengold.joltjni.JobSystemSingleThreaded;
import com.github.stephengold.joltjni.Jolt;
import com.github.stephengold.joltjni.JoltPhysicsObject;
import com.github.stephengold.joltjni.ObjectLayerPairFilterTable;
import com.github.stephengold.joltjni.ObjectVsBroadPhaseLayerFilterTable;
import com.github.stephengold.joltjni.PhysicsSystem;
import com.github.stephengold.joltjni.RMat44;
import com.github.stephengold.joltjni.RShapeCast;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.ShapeCastResult;
import com.github.stephengold.joltjni.ShapeCastSettings;
import com.github.stephengold.joltjni.SphereShape;
import com.github.stephengold.joltjni.TempAllocator;
import com.github.stephengold.joltjni.TempAllocatorImpl;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EMotionType;

import java.util.ArrayList;
import java.util.List;

/** One world of the Jolt library: all that is needed of it so far. Made on any thread, then used by one at a time. */
final class JoltWorld {

    private static final int STILL = 0, MOVING = 1, LAYERS = 2;
    private static final int MOST_BODIES = 8192, MOST_PAIRS = 4096;
    /** Bytes that a step may use for itself. */
    private static final int ROOM = 4 << 20;

    /** Metres that is kept from what was touched, or the next step would begin inside it. */
    private static final double APART = 0.01;
    /** How often in one step the way may be turned aside. */
    private static final int TURNS = 4;
    /** How often all that is touched is gone through to find a way that suits each. */
    private static final int ROUNDS = 6;

    private static Boolean loaded;

    private final ObjectLayerPairFilterTable         pairs  = new ObjectLayerPairFilterTable(LAYERS);
    private final BroadPhaseLayerInterfaceTable      layers = new BroadPhaseLayerInterfaceTable(LAYERS, LAYERS);
    private final ObjectVsBroadPhaseLayerFilterTable versus;
    private final PhysicsSystem system = new PhysicsSystem();
    private final BodyInterface bodies;
    private final TempAllocator room   = new TempAllocatorImpl(ROOM);
    private final JobSystem     alone  = new JobSystemSingleThreaded(2048);

    private final ShapeCastSettings        how  = new ShapeCastSettings();
    private final AllHitCastShapeCollector hits = new AllHitCastShapeCollector();
    private final SphereShape ball;
    private final double      radius;
    private final List<Mover> movers = new ArrayList<>();

    /** @return null if the library is not there, which is said once */
    static JoltWorld make(double radius) { return load() ? new JoltWorld(radius) : null; }

    /** Whether the library is there, which it has to be before any shape is made. */
    static synchronized boolean load() {
        if (loaded != null) return loaded;
        try {
            System.loadLibrary("joltjni");
            JoltPhysicsObject.startCleaner();
            Jolt.registerDefaultAllocator();
            Jolt.installDefaultAssertCallback();
            Jolt.installDefaultTraceCallback();
            Jolt.newFactory();
            Jolt.registerTypes();
            loaded = true;
        } catch (LinkageError e) {
            System.err.println("[Physics] No collisions but with the ground: " + e);
            System.err.println("[Physics] joltjni.dll belongs in natives/, and that in java.library.path");
            loaded = false;
        }
        return loaded;
    }

    private JoltWorld(double radius) {
        this.radius = radius;
        this.ball   = new SphereShape((float) radius);
        pairs.enableCollision(MOVING, MOVING);
        pairs.enableCollision(MOVING, STILL);
        layers.mapObjectToBroadPhaseLayer(STILL, STILL);
        layers.mapObjectToBroadPhaseLayer(MOVING, MOVING);
        versus = new ObjectVsBroadPhaseLayerFilterTable(layers, LAYERS, pairs, LAYERS);
        system.init(MOST_BODIES, 0, MOST_PAIRS, MOST_PAIRS, layers, versus, pairs);
        bodies = system.getBodyInterface();
        how.setReturnDeepestPoint(true);
    }

    /** Adds something that stands still. @return its number, for {@link #remove} */
    int add(Collider collider) {
        try (BodyCreationSettings settings = new BodyCreationSettings(collider.shape(), new RVec3(collider.x(), collider.y(), collider.z()),
                collider.turn(), EMotionType.Static, STILL)) {
            return bodies.createAndAddBody(settings, EActivation.DontActivate);
        }
    }

    void remove(int body) {
        bodies.removeBody(body);
        bodies.destroyBody(body);
    }

    /** Somebody who walks, see {@link Mover#walker}. */
    Mover walker(double tall, double wide) { return kept(Mover.walker(tall, wide, system, room)); }

    /** Something round that a player steers, see {@link Mover#ball}. */
    Mover ball(double radius) { return kept(Mover.ball(radius, system, room)); }

    private Mover kept(Mover mover) {
        movers.add(mover);
        return mover;
    }

    /** Has to be called at every tick even if nothing moves: Jolt puts its lists of bodies in order then. */
    void step(double seconds) { system.update((float) seconds, 1, room, alone); }

    /**
     * Moves the ball, along what it touches. What it is leaving never holds it.
     *
     * @param at   where it is, and then where it gets to
     * @param by   metres to move; is changed
     */
    void slide(double[] at, double[] by) {
        List<double[]> touched = new ArrayList<>();
        for (int turn = 0; turn < TURNS && by[0] * by[0] + by[1] * by[1] + by[2] * by[2] > 1e-10; turn++) {
            cast(at, by);
            // inside already, as in a hollow that is narrower than the ball, or when a finer shape has taken the place of a simpler one
            if (turn == 0 && pushedOut(at)) cast(at, by);

            double   part = 1;
            double[] away = null;
            for (ShapeCastResult hit : hits.getHits()) {
                double[] normal = normal(hit);
                if (hit.getFraction() >= part || normal == null || dot(normal, by) >= 0) continue;
                part = hit.getFraction();
                away = normal;
            }
            for (int i = 0; i < 3; i++) {
                at[i] += by[i] * part + (away != null && part > 0 ? away[i] * APART : 0);
                by[i] *= 1 - part;
            }
            if (away == null) return;
            touched.add(away);
            // along all of them at once, or it would go to and fro between two walls
            for (int round = 0; round < ROUNDS; round++) {
                for (double[] normal : touched) {
                    double into = dot(normal, by);
                    if (into < 0) for (int i = 0; i < 3; i++) by[i] -= into * normal[i];
                }
            }
        }
    }

    /** Finds all that the ball meets on a way. */
    private void cast(double[] at, double[] by) {
        hits.reset();
        RVec3 from = new RVec3(at[0], at[1], at[2]);
        try (RMat44 start = RMat44.sTranslation(from);
             RShapeCast cast = RShapeCast.sFromWorldTransform(ball, new Vec3(1, 1, 1), start, new Vec3((float) by[0], (float) by[1], (float) by[2]))) {
            system.getNarrowPhaseQuery().castShape(cast, how, from, hits);
        }
    }

    /** Moves the ball out of all that it is in at the beginning of the way last looked at. @return whether it was in anything */
    private boolean pushedOut(double[] at) {
        List<double[]> normals = new ArrayList<>();
        List<Double>   depths  = new ArrayList<>();
        for (ShapeCastResult hit : hits.getHits()) {
            double[] normal = normal(hit);
            if (hit.getFraction() > 0 || hit.getPenetrationDepth() <= 0 || normal == null) continue;
            normals.add(normal);
            depths.add(Math.min(radius, hit.getPenetrationDepth()) + APART);
        }
        if (normals.isEmpty()) return false;
        double[] push = new double[3];
        for (int round = 0; round < ROUNDS; round++) {
            for (int k = 0; k < normals.size(); k++) {
                double[] normal = normals.get(k);
                double   lacks  = depths.get(k) - dot(normal, push);
                if (lacks > 0) for (int i = 0; i < 3; i++) push[i] += lacks * normal[i];
            }
        }
        // between two walls that all but face each other it would be very far
        double much = Math.min(1, radius / Math.max(1e-9, Math.sqrt(dot(push, push))));
        for (int i = 0; i < 3; i++) at[i] += push[i] * much;
        return true;
    }

    /** From what was hit towards the ball, of length 1, or null if that is not known. */
    private static double[] normal(ShapeCastResult hit) {
        Vec3   axis   = hit.getPenetrationAxis();
        double length = axis.length();
        return length < 1e-9 ? null : new double[] {-axis.getX() / length, -axis.getY() / length, -axis.getZ() / length};
    }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    void close() {
        for (Mover mover : movers) mover.close();
        system.destroyAllBodies();
        system.forgetMe();
        for (JoltPhysicsObject it : new JoltPhysicsObject[] {hits, how, system, versus, layers, pairs, alone, room}) it.close();
    }
}
