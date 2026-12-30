package Ross.Modules.view;

import Ross.Modules.config.LiveSettings;
import Ross.Modules.input.InputState;
import Ross.Modules.math.Quaternion;
import Ross.Modules.math.Vec3f;
import org.lwjgl.glfw.GLFW;

/**
 * Flies as a bird does, seen through its eyes. A first sketch: all numbers here are to be tuned by flying.
 *
 * <p>Wings carry it by its speed and by how far the nose is above the way it goes, so that it glides, and gets fast in a dive. It never stalls: however the nose points, it holds its wings so that they carry it. Space
 * beats the wings, which throws it up and forward, a little less if it is only tapped. Moving the mouse to a side banks it, the more the faster the mouse, as do A and D; a banked
 * bird turns, as its wings then pull it to that side, and both also turn it a little by themselves. It levels itself
 * once A or D is let go, but only very slowly from where the mouse has banked it. Holding [ or ] makes all of it slower or faster.
 *
 * <p>With W its wings beat it forward, and without it more upwards. S raises the nose and tilts the wings back: it brakes, drifts
 * backwards, and down the longer it is held, and beating them then takes it back.
 * Looking down with S its wings are tilted back and do not dive: it goes slowly to where one looks, to land there. Moving the mouse up and down points the nose. On the ground W/S and A/D walk and the mouse only looks.
 */
final class BirdFlight implements MovementController {

    /** Metres around the eyes that are free. */
    private static final float CLEAR = (float) (0.9 * Obstacles.BIRD);

    /** Longest step that the forces are worked out for, in seconds. */
    private static final double STEP = 0.0125;

    /** Metres per second squared that it falls faster by, as whoever walks does. */
    private static final double WEIGHT = Obstacles.GRAVITY * Obstacles.GRAND;

    // ---- Wings: accelerations, in metres per second squared for each square of a metre per second
    private static final double LIFT = 0.1;
    /** How hard they pull with the nose along the way, how much harder for each radian above it, and the least and most. */
    private static final double LEVEL = 0.5, FOR_ANGLE = 4, LEAST = -0.15, MOST = 1.6;
    /** Radians between the nose and the way that count at most, as it turns its wings to the air: in a glide, and while they beat. */
    private static final double GLIDING = 0.25, BEATING = 0.15;
    /** Most that wings pull, in metres per second squared, and how much harder at most in a turn so as not to sink. */
    private static final double STRONGEST = 2.5 * WEIGHT, IN_TURNS = 2;
    /** What the air holds back: always, for the square of how hard the wings pull, and when it meets them flat. */
    private static final double DRAG = 0.0015, DRAG_OF_LIFT = 0.007, DRAG_FLAT = 0.03;
    /** The same for how much harder the wings pull in a turn, squared, less one: nothing when level, as much again at 45 degrees of bank, and three times that from 60 on. */
    private static final double DRAG_IN_TURNS = 0.0008;
    /** Metres per second from which on the air holds back only in step with the speed and not with its square, but in a dive, and the share of it while the wings beat. */
    private static final double EASES = 60, BEATING_DRAG = 0.41;
    /** Radians that the nose is down from which on it is all in a dive, in which its weight pulls it on until the air holds that. */
    private static final double TUCKED = Math.toRadians(45);

    // ---- Beats of the wings
    /** Seconds from one to the next while space is held, and of that the way down, which is what pushes. */
    private static final double BEAT = 0.42, DOWN = 0.2;
    /** How hard the rest of a beat pushes once space is let go, so that a tap is a softer one. */
    private static final double LET_GO = 0.55;
    /** Metres per second that one adds upwards, less and less towards the speed upwards at which it adds nothing. */
    private static final double UP = 15, CLIMBS = 19;
    /** How many times as hard they push at most when it falls. */
    private static final double CATCHES = 2.5;
    /** Metres per second that one adds forwards from standing, and the speed at which it would add nothing: with W the air lets it get to half of that, about 150. */
    private static final double FORWARD = 7, FASTEST = 300;
    /** Without W: how many times as much that is upwards, and forwards. */
    private static final double RISING = 1.3, RISING_FORWARD = 0.5;
    /** Radians that the nose is below level when beating them does not lift it any more, but only takes it on. */
    private static final double DIVES = Math.toRadians(40);

    // ---- W and S
    /** Radians that they turn the nose from where the mouse has pointed it, for as long as they are held, and how quickly, by the second. */
    private static final double W_NOSE = Math.toRadians(-3), S_NOSE = Math.toRadians(18), NOSE_TURNS = 4;
    /** How quickly S takes the speed forward, by the second, and metres per second at which it drifts backwards in the end. */
    private static final double BRAKES_BY = 0.9, BACKS = 5;
    /** Metres per second that one beat of the wings adds backwards with S, and the speed backwards at which it adds nothing. */
    private static final double BACKWARD = 6, FASTEST_BACK = 20;
    /** Seconds of holding S until its wings are tilted back and carry all its weight, until the bird lets itself down fully, and until neither is so once they beat. */
    private static final double TILTS = 0.4, LETS_DOWN = 3, RECOVERS = 0.5;
    /** After S: seconds for which its wings go on to carry it, while it gets to so many metres per second forward and sinks no more, and how quickly, by the second. */
    private static final double SETTLES = 1, GLIDES = 30, SETTLES_SOON = 4;
    /** Metres per second at which it drifts down then, and how quickly it gets to that, by the second. */
    private static final double DRIFTS = 10, DRIFTS_SOON = 2;
    /** Radians that one looks down from which on S goes to where one looks, and at which it does so fully; and metres per second that it goes there at. */
    private static final double AIMS_FROM = Math.toRadians(8), AIMS = Math.toRadians(22), COMES_IN = 12;

    // ---- Turning
    /** Radians of bank: at most, and what A and D go to. */
    private static final double MOST_BANK = Math.toRadians(75), KEY_BANK = Math.toRadians(55);
    /** How often as far the mouse asks for a bank as it would turn the view, less and less towards the most. */
    private static final double MOUSE_BANKS = 0.55;
    /** How quickly the bank that is asked for gets to that of a key, and back to level after one, and after the mouse, by the second. */
    private static final double KEY_ASKS = 1.5, LEVELS = 1.2, LEVELS_SLOWLY = LEVELS / 10;
    /** How quickly the bird leans to the bank that the mouse asks for, to that of A and D, and stands upright on the ground, by the second: less is softer and later. */
    private static final double LEANS = 4, KEY_LEANS = 2, RIGHTS = 8;
    /** How much of what the mouse would turn the view it turns the bird at once, and radians a second that it turns by itself at the bank of a key. */
    private static final double MOUSE_TURNS = 0.3, KEY_TURNS = Math.toRadians(22);
    /** How quickly the nose turns to where it goes, by the second, and metres per second from which on it does so fully. */
    private static final double FOLLOWS = 8, FOLLOWS_FROM = 8;

    /** Metres per second with which it begins in the air. */
    private static final double BEGINS = 32;
    /** How quickly the feet bring it to a stop, by the second, and metres per second below which it stands. */
    private static final double BRAKES = 3, RESTS = 0.3;
    /** Metres per second that it walks, how quickly it gets to that, by the second, and how fast it is pressed to the ground to follow it. */
    private static final double WALKS = 6, STARTS = 8, PRESSED = 1;
    /** Metres per second from which on it only brushes the ground and flies on, and seconds that it may lose the ground for while it walks. */
    private static final double LANDS = 10, STAYS = 0.15;

    /** How many times as fast as the numbers above say it does everything: usually, and what the player can make of it. */
    private static final float USUAL = 1, SLOWEST = 0.25f, FASTEST_PACE = 8;

    private final LiveSettings settings;
    private final Zoom         zoom;
    private final Pace         pace = new Pace(USUAL, SLOWEST, FASTEST_PACE);

    /** On its feet. Written by the update thread only, as is {@link #speed}. */
    private volatile boolean stands;
    private volatile float   speed;

    // All from here on is used by the update thread only.
    private final double[] at = new double[3];
    /** As if the pace were 1. */
    private final double[] velocity = new double[3];
    private Attitude attitude;
    /** Bank that is asked for, in radians, which the bird leans to. */
    private double   asked;
    /** After A or D, until the mouse moves to a side. */
    private boolean  levels;
    /** Radians that W or S has the nose turned by now. */
    private double   nudged;
    /** 0 to 1: how far its wings are tilted back, and how far it lets itself down. */
    private double   tilted, down;
    /** 1 to 0: how much of its weight is still carried after S. */
    private double   settles;
    /** Has landed with S, which walks backwards only once it has been let go. */
    private boolean  landed;
    /** Seconds since it touched the ground. */
    private double   aloft;
    /** Seconds since the last beat began. */
    private double   beat = BEAT;

    BirdFlight(LiveSettings settings, Zoom zoom) {
        this.settings = settings;
        this.zoom     = zoom;
    }

    /**
     * From where the camera is.
     *
     * @param level  not banked
     * @param stands whether somebody stands there now who has been walking. If not, the bird is already on its way
     */
    void begin(Camera level, boolean stands) {
        Vec3f    eyes  = level.position();
        double[] ahead = Attitude.of(level.rotation()).ahead();
        at[0] = eyes.x();
        at[1] = eyes.y() - (stands ? Walk.EYES - Obstacles.BIRD : 0);
        at[2] = eyes.z();
        for (int i = 0; i < 3; i++) velocity[i] = stands ? 0 : BEGINS * ahead[i];
        this.stands = stands;
        asked  = 0;
        levels = false;
        nudged = tilted = down = settles = 0;
        aloft  = stands ? 0 : STAYS;
        landed = false;
        beat   = BEAT;
    }

    @Override
    public Camera move(Camera camera, InputState input, double seconds, Obstacles in) {
        pace.change(input, seconds);
        attitude = look(Attitude.of(camera.rotation()), input.mouseX(), input.mouseY());
        // mostly to a side, or pointing the nose would do it too
        if (Math.abs(input.mouseX()) > Math.abs(input.mouseY())) levels = false;
        askForBank(input.mouseX());
        if (!stands) turnWay(turnedAtOnce(input.mouseX()));
        float fov = zoom.changed(camera.fov(), input);
        if (seconds <= 0) return new Camera(camera.position(), attitude.rotation(), fov, CLEAR);

        int steps = (int) Math.ceil(seconds / STEP);
        for (int i = 0; i < steps; i++) step(input, seconds / steps, in);
        speed = (float) length(velocity) * pace.speed();
        return new Camera(new Vec3f((float) at[0], (float) at[1], (float) at[2]), attitude.rotation(), fov, CLEAR);
    }

    private void step(InputState input, double seconds, Obstacles in) {
        double  rose  = velocity[1];
        boolean flaps = flaps(input, seconds), walks = stands && !flaps;
        if (flaps) rose = velocity[1];
        if (walks) {
            walk(input, seconds);
        } else {
            boolean s = input.isKeyDown(GLFW.GLFW_KEY_S), lets = s && beat >= BEAT;
            double  aims = s ? aims() : 0, soon = 1 - Math.exp(-DRIFTS_SOON * seconds);
            tilted  = Math.max(0, Math.min(1, tilted + (lets ? seconds / TILTS : -seconds / RECOVERS)));
            settles = !s ? Math.max(0, settles - seconds / SETTLES) : lets ? Math.max(settles, tilted) : 1;
            if (!s) tilted = settles;
            down   = Math.max(0, Math.min(1, down + (lets ? seconds / LETS_DOWN : -seconds / RECOVERS)));
            wings(s, seconds);
            velocity[1] -= WEIGHT * (1 - tilted) * seconds;
            if (s) {
                double[] there = attitude.ahead();
                velocity[0] += (COMES_IN * there[0] - velocity[0]) * aims * tilted * soon;
                velocity[2] += (COMES_IN * there[2] - velocity[2]) * aims * tilted * soon;
                velocity[1] += (-DRIFTS * down * (1 - aims) + COMES_IN * there[1] * aims - velocity[1]) * tilted * soon;
            } else if (settles > 0) {
                // looking down it may dive at once
                double much = lifts(false) * (1 - Math.exp(-SETTLES_SOON * seconds)), more = Math.max(0, GLIDES - ahead()) * much;
                velocity[0] += more * Math.sin(attitude.heading());
                velocity[2] -= more * Math.cos(attitude.heading());
                velocity[1] -= Math.min(0, velocity[1]) * much;
            }
            // from one push to the next the wings hold it: it never sinks for beating them
            if (beat < BEAT && velocity[1] < rose) velocity[1] += (rose - velocity[1]) * lifts(s);
            if (s) {
                double sin   = Math.sin(attitude.heading()), cos = Math.cos(attitude.heading()), gone = 1 - Math.exp(-BRAKES_BY * (1 - aims * tilted) * seconds);
                double along = ahead(), side = velocity[0] * cos + velocity[2] * sin;
                along += (-BACKS - along) * gone;
                side  -= side * gone;
                velocity[0] = along * sin + side * cos;
                velocity[2] = side * sin - along * cos;
            }
        }
        turn(input, seconds);

        double times = pace.speed();
        for (int i = 0; i < 3; i++) velocity[i] *= times;
        boolean touches = in.glide(at, velocity, seconds) && !flaps;
        for (int i = 0; i < 3; i++) velocity[i] /= times;

        aloft = touches ? 0 : aloft + seconds;
        if (touches && !walks) {
            double left = Math.exp(-BRAKES * seconds);
            velocity[0] *= left;
            velocity[2] *= left;
        }
        // over an edge it was only pressed down, which is no fall yet
        if (walks && aloft >= STAYS) velocity[1] = 0;
        stands = !flaps && aloft < STAYS && Math.hypot(velocity[0], velocity[2]) < LANDS;
        landed = stands && input.isKeyDown(GLFW.GLFW_KEY_S) && (landed || !walks);
        if (stands) tilted = down = settles = 0;
    }

    /** On its feet, along the ground as it went in the last tick. */
    private void walk(InputState input, double seconds) {
        int    ahead = pressed(input, GLFW.GLFW_KEY_W) - (landed ? 0 : pressed(input, GLFW.GLFW_KEY_S)), right = pressed(input, GLFW.GLFW_KEY_D) - pressed(input, GLFW.GLFW_KEY_A);
        double level = Math.hypot(velocity[0], velocity[2]);
        if (ahead == 0 && right == 0) {
            if (aloft == 0 && level < RESTS) {
                // only just enough to feel the ground, or it would creep down every slope
                velocity[0] = velocity[2] = 0;
                velocity[1] = -0.01;
                return;
            }
            double left = Math.exp(-BRAKES * seconds);
            for (int i = 0; i < 3; i++) velocity[i] *= left;
        } else {
            double much = WALKS / Math.hypot(ahead, right), sin = Math.sin(attitude.heading()), cos = Math.cos(attitude.heading()), soon = 1 - Math.exp(-STARTS * seconds);
            velocity[0] += (much * (ahead * sin + right * cos) - velocity[0]) * soon;
            velocity[2] += (much * (right * sin - ahead * cos) - velocity[2]) * soon;
            velocity[1] -= PRESSED;
        }
        // the ground falls away: down to it again
        if (aloft > 0) velocity[1] = -level - PRESSED;
    }

    private static int pressed(InputState input, int key) { return input.isKeyDown(key) ? 1 : 0; }
    /** Beats the wings if space is down, and goes on with a beat that has begun. @return whether they push */
    private boolean flaps(InputState input, double seconds) {
        beat += seconds;
        if (beat >= BEAT && input.isKeyDown(GLFW.GLFW_KEY_SPACE)) beat = 0;
        if (beat >= DOWN) return false;
        boolean  w = input.isKeyDown(GLFW.GLFW_KEY_W), s = input.isKeyDown(GLFW.GLFW_KEY_S);
        double   rises   = w ? 1 : RISING;
        double   up      = UP * rises * lifts(s) * Math.max(0, Math.min(CATCHES, 1 - velocity[1] / (CLIMBS * rises)));
        double   forward = s ? -BACKWARD * Math.max(0, Math.min(1, 1 + ahead() / FASTEST_BACK)) : FORWARD * (w ? 1 : RISING_FORWARD) * Math.max(0, 1 - length(velocity) / FASTEST);
        double   hard  = input.isKeyDown(GLFW.GLFW_KEY_SPACE) ? 1 : LET_GO;
        // up as if the nose were level, or raising it would push the bird backwards
        double[] back = new Attitude(attitude.heading(), 0, attitude.bank()).up(), nose = s ? new Attitude(attitude.heading(), 0, 0).ahead() : attitude.ahead();
        for (int i = 0; i < 3; i++) velocity[i] += hard * (up * back[i] + forward * nose[i]) * seconds / DOWN;
        return true;
    }

    /** Metres per second that it goes to where its nose points, seen from above; less than 0 backwards. */
    private double ahead() { return velocity[0] * Math.sin(attitude.heading()) - velocity[2] * Math.cos(attitude.heading()); }

    /** How much beating the wings lifts it, 0 to 1: not when it points down to dive. */
    private double lifts(boolean tiltedBack) { return tiltedBack ? 1 : Math.max(0, Math.min(1, 1 + attitude.pitch() / DIVES)); }

    /** 0 to 1: how much S goes to where one looks, by how far down the mouse points the nose. */
    private double aims() { return Math.max(0, Math.min(1, (nudged - attitude.pitch() - AIMS_FROM) / (AIMS - AIMS_FROM))); }

    /** What the air does to it. @param tiltedBack the wings are, wherever it looks */
    private void wings(boolean tiltedBack, double seconds) {
        double   pitch = tiltedBack ? Math.max(0, attitude.pitch()) : attitude.pitch();
        Attitude wings = new Attitude(attitude.heading(), pitch, attitude.bank());
        double speed = length(velocity);
        if (speed < 0.1) return;
        double[] back = wings.up(), nose = wings.ahead();
        double angle = Math.atan2(-dot(velocity, back), dot(velocity, nose));
        boolean beats = beat < BEAT;
        double most = beats ? BEATING : GLIDING;
        angle = Math.max(-most, Math.min(most, angle));
        double pull  = Math.max(LEAST, Math.min(MOST, LEVEL + FOR_ANGLE * angle));
        double harder = Math.min(IN_TURNS, 1 / Math.max(0.01, Math.cos(attitude.bank())));
        double lift  = LIFT * speed * speed * pull * harder;
        lift = Math.max(-STRONGEST, Math.min(STRONGEST, lift)) * (1 - tilted);

        // Across the way it goes, on the side of its back if the nose pointed along that way: in a fall that is forwards, whatever the nose does.
        double forward = ahead();
        // backwards they carry nothing by the speed
        if (tiltedBack) lift *= Math.max(0, forward) / speed;
        back = new Attitude(attitude.heading(), Math.atan2(velocity[1], Math.max(0, forward)), attitude.bank()).up();
        double   along  = dot(back, velocity) / (speed * speed);
        double[] across = new double[3];
        for (int i = 0; i < 3; i++) across[i] = back[i] - along * velocity[i];
        double much = Math.max(1e-6, length(across)), flat = Math.sin(angle);
        // no more than they really pull, or getting out of a dive would take all that it gave
        double pulls  = Math.min(Math.abs(pull), STRONGEST / (LIFT * speed * speed));
        double tucked = Math.max(0, Math.min(1, -pitch / TUCKED));
        double felt   = tucked * speed + (1 - tucked) * Math.min(speed, EASES);
        double drag   = (beats ? BEATING_DRAG : 1) * felt * (DRAG + DRAG_OF_LIFT * pulls * pulls + DRAG_IN_TURNS * (harder * harder - 1) + DRAG_FLAT * flat * flat);
        double left = 1 / (1 + drag * seconds);
        for (int i = 0; i < 3; i++) across[i] *= lift / much;
        // On a way up wings pull backwards too, which would turn all speed into height. Beating them makes up for that, and gives nothing on top if they push down.
        double ahead = across[0] * Math.sin(attitude.heading()) - across[2] * Math.cos(attitude.heading());
        if (beats && (ahead < 0 || lift < 0)) {
            across[0] -= ahead * Math.sin(attitude.heading());
            across[2] += ahead * Math.cos(attitude.heading());
        }
        for (int i = 0; i < 3; i++) velocity[i] = velocity[i] * left + across[i] * seconds;
    }

    /** By mouse movement, which counts for less the further the bank is on that side already. */
    private void askForBank(float mouseX) {
        double more = MOUSE_BANKS * inFlight(mouseX);
        double left = Math.max(0, 1 - Math.max(0, asked * Math.signum(more)) / MOST_BANK);
        asked = Math.max(-MOST_BANK, Math.min(MOST_BANK, asked + more * left));
    }

    /** Radians to the right. */
    private double turnedAtOnce(float mouseX) { return MOUSE_TURNS * inFlight(mouseX); }

    /** Radians that the mouse would turn the view in flight. */
    private double inFlight(float mouse) { return Math.toRadians(settings.now().mouseSensitivity()) * settings.now().flightSensitivity() * mouse; }

    /** Turns the way it goes to the right, so that the bird does not slip back to where it went. */
    private void turnWay(double by) {
        double x = velocity[0], z = velocity[2];
        velocity[0] = x * Math.cos(by) - z * Math.sin(by);
        velocity[2] = x * Math.sin(by) + z * Math.cos(by);
    }

    private void turn(InputState input, double seconds) {
        int    side = (input.isKeyDown(GLFW.GLFW_KEY_D) ? 1 : 0) - (input.isKeyDown(GLFW.GLFW_KEY_A) ? 1 : 0);
        double bank = attitude.bank(), heading = attitude.heading(), keys = settings.now().flightSensitivity();
        if (side != 0) levels = true;
        if (stands) asked = 0;
        else asked += (side * KEY_BANK - asked) * (1 - Math.exp(-(side != 0 ? KEY_ASKS * keys : levels ? LEVELS : LEVELS_SLOWLY) * seconds));
        bank += (asked - bank) * (1 - Math.exp(-(stands ? RIGHTS : levels ? KEY_LEANS * keys : LEANS) * seconds));
        if (!stands) {
            double by = KEY_TURNS * bank / KEY_BANK * seconds;
            turnWay(by);
            heading += by;
            // it does not turn round to go backwards
            double forward = velocity[0] * Math.sin(heading) - velocity[2] * Math.cos(heading);
            if (forward > 0.5) {
                double off = Math.IEEEremainder(Math.atan2(velocity[0], -velocity[2]) - heading, 2 * Math.PI);
                heading += off * (1 - Math.exp(-FOLLOWS * Math.min(1, forward / FOLLOWS_FROM) * seconds));
            }
        }
        int    nose = stands ? 0 : (input.isKeyDown(GLFW.GLFW_KEY_S) ? 1 : 0) - (input.isKeyDown(GLFW.GLFW_KEY_W) ? 1 : 0);
        double by   = ((nose > 0 ? S_NOSE * (1 - aims()) : nose < 0 ? W_NOSE : 0) - nudged) * (1 - Math.exp(-NOSE_TURNS * seconds));
        nudged  += by;
        attitude = new Attitude(heading, attitude.pitch(), bank).turned(0, by, 0, MOST_BANK);
    }

    @Override
    public Camera look(Camera camera, float mouseX, float mouseY) {
        Quaternion rotation = look(Attitude.of(camera.rotation()), mouseX, mouseY).rotation();
        return new Camera(camera.position(), rotation, camera.fov(), camera.clear());
    }

    /** What follows the mouse at once: the bird takes its time to lean. */
    private Attitude look(Attitude from, float mouseX, float mouseY) {
        if (!stands) return from.turned(turnedAtOnce(mouseX), -inFlight(mouseY), 0, MOST_BANK);
        double much = Math.toRadians(settings.now().mouseSensitivity());
        return from.turned(much * mouseX, -much * mouseY, 0, MOST_BANK);
    }

    private static double length(double[] a) { return Math.sqrt(dot(a, a)); }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    /** How fast it flies now, in metres per second. */
    @Override public float speed() { return speed; }

    @Override public Kind kind() { return Kind.BIRD; }
}