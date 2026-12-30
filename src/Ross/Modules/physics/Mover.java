package Ross.Modules.physics;

import Ross.Modules.view.Obstacles;
import com.github.stephengold.joltjni.BodyFilter;
import com.github.stephengold.joltjni.BroadPhaseLayerFilter;
import com.github.stephengold.joltjni.CapsuleShape;
import com.github.stephengold.joltjni.CharacterVirtual;
import com.github.stephengold.joltjni.CharacterVirtualRef;
import com.github.stephengold.joltjni.CharacterVirtualSettings;
import com.github.stephengold.joltjni.ExtendedUpdateSettings;
import com.github.stephengold.joltjni.JoltPhysicsObject;
import com.github.stephengold.joltjni.ObjectLayerFilter;
import com.github.stephengold.joltjni.PhysicsSystem;
import com.github.stephengold.joltjni.Plane;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.RotatedTranslatedShape;
import com.github.stephengold.joltjni.ShapeFilter;
import com.github.stephengold.joltjni.SphereShape;
import com.github.stephengold.joltjni.TempAllocator;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EBackFaceMode;
import com.github.stephengold.joltjni.enumerate.EGroundState;
import com.github.stephengold.joltjni.readonly.ConstCharacterContact;
import com.github.stephengold.joltjni.readonly.ConstShape;

/**
 * A body that a player steers: Jolt's character, which slides along what it meets, stands on what is not too steep, and goes over small
 * steps if it has legs. It says where it wants to go and is not pushed by anything. Used by one thread at a time.
 */
final class Mover {

    /** Radians that ground may be steep to stand on it. */
    private static final float STEEPEST = (float) Math.toRadians(50);
    /** Metres that legs step up, and down without falling. */
    private static final float STEP_UP = (float) (0.4 * Obstacles.GRAND), STEP_DOWN = (float) (0.5 * Obstacles.GRAND);

    /** Metres that it keeps from everything, as if all were that much thicker. */
    private static final float MARGIN = 0.02f;
    /** Share of its way that it has to miss to be looked at whether it is stuck, and metres that it is in something then. */
    private static final double HELD = 0.5, DEEP = 0.05;
    /** Metres per second at which it is let out of what it is in. */
    private static final double LET_OUT = 3;
    /** Metres from which on something counts as touched, and how often all of that is gone through to find a way that suits each. */
    private static final double TOUCHES = 0.01;
    private static final int    ROUNDS  = 12;

    private static final Vec3 DOWN = new Vec3(0, -9.81f, 0);

    private final CharacterVirtual       body;
    private final CharacterVirtualRef    kept;
    private final ExtendedUpdateSettings how = new ExtendedUpdateSettings();
    private final TempAllocator          room;
    private final boolean                legs;

    private final BroadPhaseLayerFilter anyKind  = new BroadPhaseLayerFilter();
    private final ObjectLayerFilter     anyLayer = new ObjectLayerFilter();
    private final BodyFilter            anyBody  = new BodyFilter();
    private final ShapeFilter           anyShape = new ShapeFilter();

    private final RVec3 place = new RVec3();

    /** Somebody who walks, whose place is that of the feet. All in metres. */
    static Mover walker(double tall, double wide, PhysicsSystem system, TempAllocator room) {
        float radius = (float) (wide / 2), half = (float) (tall / 2);
        return new Mover(new RotatedTranslatedShape(new Vec3(0, half, 0), new Quat(), new CapsuleShape(half - radius, radius)), radius, true, system, room);
    }

    /** A ball, whose place is its middle. */
    static Mover ball(double radius, PhysicsSystem system, TempAllocator room) {
        return new Mover(new SphereShape((float) radius), 0, false, system, room);
    }

    /** @param holds metres above its place up to which something touched can carry it */
    private Mover(ConstShape shape, float holds, boolean legs, PhysicsSystem system, TempAllocator room) {
        this.room = room;
        this.legs = legs;
        try (CharacterVirtualSettings settings = new CharacterVirtualSettings()) {
            settings.setShape(shape);
            settings.setMaxSlopeAngle(STEEPEST);
            settings.setCharacterPadding(MARGIN);
            // so that one gets out of a rock again, as after flying into it with collisions off
            settings.setBackFaceMode(EBackFaceMode.IgnoreBackFaces);
            settings.setSupportingVolume(new Plane(0, 1, 0, -holds));
            // or it would catch on the edges between the triangles of level ground
            settings.setEnhancedInternalEdgeRemoval(true);
            body = new CharacterVirtual(settings, new RVec3(), new Quat(), 0, system);
        }
        kept = body.toRef();
        how.setWalkStairsStepUp(new Vec3(0, legs ? STEP_UP : 0, 0));
        how.setStickToFloorStepDown(new Vec3(0, legs ? -STEP_DOWN : 0, 0));
    }

    /**
     * @param at       where it is, and then where it gets to
     * @param velocity metres per second that it wants to go
     * @return whether it stands on something then
     */
    boolean move(double[] at, double[] velocity, double seconds) {
        go(at, velocity, seconds);
        double x = place.xx() - at[0], y = place.yy() - at[1], z = place.zz() - at[2];
        double held = HELD * seconds * Math.sqrt(velocity[0] * velocity[0] + velocity[1] * velocity[1] + velocity[2] * velocity[2]);
        if (x * x + y * y + z * z < held * held) {
            if (letOut(at, velocity, seconds)) return false;
            // Jolt does nothing at all for one that is pushed against two walls that nearly face each other. Legs do not carry one out there.
            if (!legs) {
                double[] along = {velocity[0] * seconds, velocity[1] * seconds, velocity[2] * seconds};
                clear(along, body.getActiveContacts(), 0);
                for (int i = 0; i < 3; i++) along[i] /= seconds;
                go(at, along, seconds);
            }
        }
        at[0] = place.xx();
        at[1] = place.yy();
        at[2] = place.zz();
        return body.getGroundState() == EGroundState.OnGround;
    }

    private void go(double[] at, double[] velocity, double seconds) {
        body.setPosition(new RVec3(at[0], at[1], at[2]));
        body.setLinearVelocity((float) velocity[0], (float) velocity[1], (float) velocity[2]);
        body.extendedUpdate((float) seconds, DOWN, how, anyKind, anyLayer, anyBody, anyShape, room);
        body.getPosition(place);
    }

    /** Turns a way aside, in metres, so that it leads into nothing that is touched, and by up to {@code out} metres out of what it is in. */
    private static void clear(double[] by, ConstCharacterContact[] touched, double out) {
        for (int round = 0; round < ROUNDS; round++) {
            for (ConstCharacterContact each : touched) {
                if (each.getDistance() > TOUCHES) continue;
                Vec3   normal = each.getContactNormal();
                double lacks  = Math.max(0, Math.min(out, -each.getDistance())) - (by[0] * normal.getX() + by[1] * normal.getY() + by[2] * normal.getZ());
                if (lacks <= 0) continue;
                by[0] += lacks * normal.getX();
                by[1] += lacks * normal.getY();
                by[2] += lacks * normal.getZ();
            }
        }
    }

    /**
     * Jolt holds a body fast that is deep in something, as when a finer shape has just taken the place of a simpler one. So it is moved by
     * hand then: out of all that it is in, and on along that.
     *
     * @return false, with nothing done, if it is not in anything
     */
    private boolean letOut(double[] at, double[] velocity, double seconds) {
        ConstCharacterContact[] touched = body.getActiveContacts();
        boolean deep = false;
        for (ConstCharacterContact each : touched) deep |= each.getDistance() < -DEEP;
        if (!deep) return false;
        double[] by = {velocity[0] * seconds, velocity[1] * seconds, velocity[2] * seconds};
        clear(by, touched, LET_OUT * seconds);
        for (int i = 0; i < 3; i++) at[i] += by[i];
        return true;
    }

    /** Before the system that it moves in is. */
    void close() {
        kept.close();
        how.close();
        for (JoltPhysicsObject filter : new JoltPhysicsObject[] {anyKind, anyLayer, anyBody, anyShape}) filter.close();
    }
}