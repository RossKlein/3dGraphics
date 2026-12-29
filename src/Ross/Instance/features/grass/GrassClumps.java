package Ross.Instance.features.grass;

import Ross.Modules.grass.Grass;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GpuScope;
import Ross.Modules.render.RenderFrame;
import Ross.Modules.shaders.GrassPlaceShader;
import Ross.Modules.shaders.GrassShader;

import java.util.Arrays;
import java.util.function.Predicate;

import static org.lwjgl.opengl.GL45.*;

/**
 * The clumps of grass of one frame, which only the graphics card ever sees. The tiles in which some may stand are listed
 * here; a {@link GrassPlaceShader} works out which clumps really do and what each stands on; another, once there are shadows, how much sun
 * it has; and then all are drawn at once, by a command for each {@link #MOST bin} of clumps with about as many blades.
 */
final class GrassClumps {

    /**
     * Blades that each bin draws of a clump: the first {@link #NEAR} near by, with all of their joints, the others
     * further off. No clump has more than the last of each.
     */
    static final int[] MOST = {12, 18, 26, 40, 2, 3, 5, 8, 12, 22};
    static final int   NEAR = 4;
    /** Clumps that there is room for in each bin of either sort. Any more are left out. */
    private static final int NEAR_ROOM = 1 << 14, FAR_ROOM = 1 << 18;

    /** Rows of a blade that are joined up near by, and those further off. */
    private static final int[][] JOINTS = {{0, 1, 2, 3, 4, 5, 6}, {0, 2, 4, 6}};

    /** Tiles along each side of a block, which is tried as a whole first. */
    private static final int BLOCK = 4;

    /** Metres that blades reach out over the tile they stand in, by their length and beside that. */
    private static final float OVER = 1.2f, ASIDE = 2f;

    // As the shaders' storage blocks have them.
    private static final int CLUMP_BYTES = 32, TILE_INTS = 4, COMMAND_INTS = 5;
    private static final int CLUMPS = 0, COMMANDS = 1, TILES = 2;
    /** The most groups that any graphics card is sure to run at once. */
    private static final int MOST_TILES = 65535;

    /** Seconds after which the wind begins again, before its numbers get too coarse. */
    private static final double AGAIN = 4096;

    private GrassShader shader;
    private GrassPlaceShader light;
    private int         vao, order, clumps, commands, tileBuffer;
    /** The commands as they are before any clump is counted. */
    private int[]       none;
    private int[]       tiles = new int[TILE_INTS * 4096];
    private int         count;
    private double      seconds;

    void init(GpuScope gpu) {
        shader     = gpu.own(new GrassShader(), GrassShader::exit);
        light      = gpu.own(GrassPlaceShader.light(MOST.length), GrassPlaceShader::exit);
        vao        = gpu.own(glCreateVertexArrays(), id -> glDeleteVertexArrays(id));
        order      = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        clumps     = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        commands   = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));
        tileBuffer = gpu.own(glCreateBuffers(), id -> glDeleteBuffers(id));

        glNamedBufferData(order, order(), GL_STATIC_DRAW);
        glVertexArrayElementBuffer(vao, order);
        none = commands();
        glNamedBufferData(commands, none, GL_DYNAMIC_DRAW);
        // Room for as many as there may ever be, as the driver may stop for some 40 ms when it is asked for more in flight.
        glNamedBufferStorage(tileBuffer, (long) MOST_TILES * TILE_INTS * Integer.BYTES, GL_DYNAMIC_STORAGE_BIT);
        glNamedBufferData(clumps, (long) none[none.length - 1] * CLUMP_BYTES, GL_DYNAMIC_COPY);
    }

    /** For each way of joining the rows all blades one after the other, so that fewer blades are the first part of it. */
    private static short[] order() {
        short[] out = new short[(perBlade(0) + perBlade(1)) * blades()];
        int     n   = 0;
        for (int[] rows : JOINTS) {
            for (int blade = 0; blade < blades(); blade++) {
                for (int i = 1; i < rows.length; i++) {
                    int a = 2 * (blade * GrassShader.ROWS + rows[i - 1]), b = 2 * (blade * GrassShader.ROWS + rows[i]);
                    for (int corner : new int[] {a, a + 1, b, b, a + 1, b + 1}) out[n++] = (short) corner;
                }
            }
        }
        return out;
    }

    private static int blades() { return Arrays.stream(MOST).max().orElseThrow(); }

    private static int perBlade(int joints) { return 6 * (JOINTS[joints].length - 1); }

    /** One for each bin, and one more that only says where the last one's clumps end. */
    private static int[] commands() {
        int[] out = new int[COMMAND_INTS * (MOST.length + 1)];
        int   first = 0;
        for (int bin = 0; bin <= MOST.length; bin++) {
            int at = COMMAND_INTS * bin, joints = bin < NEAR ? 0 : 1;
            if (bin < MOST.length) out[at] = perBlade(joints) * MOST[bin];
            out[at + 2] = joints * perBlade(0) * blades();
            out[at + 4] = first;
            first += bin < NEAR ? NEAR_ROOM : FAR_ROOM;
        }
        return out;
    }

    // ---- A frame -----------------------------------------------------------

    /** A rectangle of the ground, in metres of the world. */
    record Place(float minX, float minZ, float maxX, float maxZ) { }

    /** Forgets the last frame's tiles. */
    void begin(RenderFrame frame) {
        seconds = (seconds + frame.seconds()) % AGAIN;
        count   = 0;
    }

    /**
     * Lists the tiles of one kind that are near enough and in view.
     *
     * @param within the ground it may stand on
     * @param low    the least height of that ground, seen from the camera, and {@code high} the greatest
     * @param more   what the shader is told with each tile
     * @param grows  whether any may stand in a tile
     */
    void add(RenderFrame frame, Grass kind, double apart, Place within, float low, float high, int more, Predicate<Place> grows) {
        Vec3f  camera = frame.view().cameraPos();
        double side   = apart * GrassPlaceShader.TILE, range = kind.range();
        float  over   = (float) (OVER * kind.high) + ASIDE;
        double minX   = Math.max(within.minX, camera.x() - range), maxX = Math.min(within.maxX, camera.x() + range);
        double minZ   = Math.max(within.minZ, camera.z() - range), maxZ = Math.min(within.maxZ, camera.z() + range);
        if (minX >= maxX || minZ >= maxZ) return;
        int x0 = (int) Math.floor(minX / side), x1 = (int) Math.ceil(maxX / side);
        int z0 = (int) Math.floor(minZ / side), z1 = (int) Math.ceil(maxZ / side);
        for (int bz = z0; bz < z1; bz += BLOCK) {
            for (int bx = x0; bx < x1; bx += BLOCK) {
                if (!may(frame, bx * side, bz * side, BLOCK * side, low, high, range, over, grows)) continue;
                for (int z = bz; z < Math.min(bz + BLOCK, z1); z++) {
                    for (int x = bx; x < Math.min(bx + BLOCK, x1); x++) {
                        if (!may(frame, x * side, z * side, side, low, high, range, over, grows)) continue;
                        if (count == MOST_TILES) return;
                        if (TILE_INTS * (count + 1) > tiles.length) tiles = Arrays.copyOf(tiles, 2 * tiles.length);
                        int at = TILE_INTS * count++;
                        tiles[at]     = x * GrassPlaceShader.TILE;
                        tiles[at + 1] = z * GrassPlaceShader.TILE;
                        tiles[at + 2] = kind.ordinal();
                        tiles[at + 3] = more;
                    }
                }
            }
        }
    }

    /** Whether there may be grass to see in a square of the world, over which blades reach out. */
    private static boolean may(RenderFrame frame, double x, double z, double side, float low, float high, double range, float over,
                               Predicate<Place> grows) {
        Vec3f camera = frame.view().cameraPos();
        float x0 = (float) (x - camera.x()) - over, x1 = x0 + (float) side + 2 * over;
        float z0 = (float) (z - camera.z()) - over, z1 = z0 + (float) side + 2 * over;
        return squared(x0, x1) + squared(z0, z1) + squared(low, high + over) < range * range
                && frame.sight().box(x0, low, z0, x1, high + over, z1)
                && grows.test(new Place(x0 + camera.x(), z0 + camera.z(), x1 + camera.x(), z1 + camera.z()));
    }
    /** Of the distance from 0 to what lies between two numbers. */
    private static double squared(double low, double high) {
        double away = Math.max(0, Math.max(low, -high));
        return away * away;
    }

    /** Works out the clumps of all tiles that were added, and marks where they need shadows. Whatever the shader reads beside them must be bound. */
    void place(GrassPlaceShader placer) {
        if (count == 0) return;
        glNamedBufferSubData(tileBuffer, 0, Arrays.copyOf(tiles, TILE_INTS * count));
        glNamedBufferSubData(commands, 0, none);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, CLUMPS, clumps);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, COMMANDS, commands);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, TILES, tileBuffer);
        placer.startShader();
        glDispatchCompute(count, 1, 1);
        placer.stopShader();
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT | GL_COMMAND_BARRIER_BIT);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, COMMANDS, 0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, TILES, 0);
    }

    /** Draws them, once there are shadows. */
    void draw() {
        if (count == 0) return;
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, CLUMPS, clumps);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, COMMANDS, commands);
        light.startShader();
        for (int bin = 0; bin < MOST.length; bin++) {
            light.loadBin(bin);
            glDispatchCompute((bin < NEAR ? NEAR_ROOM : FAR_ROOM) / GrassPlaceShader.LIT, 1, 1);
        }
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, COMMANDS, 0);

        glDisable(GL_CULL_FACE);     // a blade has no back
        shader.startShader();
        shader.loadSeconds(seconds);
        glBindVertexArray(vao);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, CLUMPS, clumps);
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, commands);
        glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_SHORT, 0L, MOST.length, 0);
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, 0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, CLUMPS, 0);
        glBindVertexArray(0);
        shader.stopShader();
        glEnable(GL_CULL_FACE);
    }
}