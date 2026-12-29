package Ross.Modules.render;

import Ross.Modules.math.Vec3f;
import Ross.Modules.shaders.HidingShader;
import Ross.Modules.view.FrameSnapshot;
import org.lwjgl.system.MemoryUtil;

import java.util.Arrays;

import static org.lwjgl.opengl.GL45.*;

/**
 * Leaves out those of one feature's things that are hidden behind others of them, on the graphics card and within the frame, so that
 * nothing ever shows late. It takes two rounds: {@link #first} finds what could be seen by the last frame's depth, which is then drawn;
 * {@link #second} looks again at all the rest, by the depth of that. A command draws all that is seen of one bucket,
 * and each thing is in two of them, as parts of it may be drawn together with those of more others than the rest.
 *
 * <p>That goes by boxes, and through a gap between leaves one sees many boxes but few of the things. So for what is drawn twice, first
 * its depth and then its colours, there is {@link #shown}: of all those, only the ones that are in front at some pixel.
 *
 * <p>For the shadow map there is {@link #needed} instead, which leaves out what casts only where nobody looks.
 *
 * <p>A thing's shader finds its record by a detour: at {@link #SEEN} is a list of numbers, and those that a command draws have the
 * places from its first instance on.
 *
 * <p>GL thread only, but for {@link #box}.
 */
public final class Hiding {

    /** Binding point of the storage block with the numbers of what is seen. */
    public static final int SEEN = 1;

    /** Which commands {@link #commands} is to draw: what the first round found, what the second did, both, or what {@link #shown} did. */
    public enum Lot { FIRST, SECOND, BOTH, SHOWN }

    /** Bytes of a thing in {@code hiding/test.glsl}. */
    private static final int THING = 32;
    /** Numbers of a kind there: for its leaves, its wood and its vines four each, of which the last is not used. */
    public static final int KIND = 12;
    /** Numbers of a part there. */
    private static final int PART = 8;

    /** Metres that a thing may leave its box, as the wind bends it. */
    private static final float SWAY = 0.5f;

    private HidingShader finest, coarser, test, testAgain, testParts, testPartsAgain, write, writeAgain, mark, listMarked, writeShown, needed, neededParts;

    /**
     * Things, commands, places in the list of what is seen and parts that there is room for from the start, about twice as many as the densest
     * jungle has. Making room for more takes the driver some 40 ms, which shows in flight.
     */
    private static final int THINGS = 1 << 16, COMMANDS = 1 << 16, PLACES = 1 << 18, PARTS = 1 << 18;
    /** The same of all shapes together. */
    private static final int SHAPED = 1 << 17;

    /** Storage of the card's own, which grows if it has to. */
    private static final class Store {
        private int  buffer;
        private long bytes;

        int of(long needed) {
            if (needed > bytes) {
                glDeleteBuffers(buffer);
                bytes  = Math.max(needed, 2 * bytes);
                buffer = glCreateBuffers();
                glNamedBufferStorage(buffer, bytes, 0);
            }
            return buffer;
        }

        void dispose() { glDeleteBuffers(buffer); }
    }
    private final Store seen = new Store(), buckets = new Store(), left = new Store(), commands = new Store(), marks = new Store(), shown = new Store(), owners = new Store(), queue = new Store(), again = new Store();
    /** The parts of all shapes; as numbers until the card has them. */
    private float[] parts = new float[1024 * PART];
    private int     partCount, partsSent, partRoom, partBuffer;

    // The depth, and the picture and camera that it is of; no picture yet if the view is null.
    private int           furthest, across, up, width, height;
    private FrameSnapshot sawIt;

    /**
     * What it needs to know of the things in one picture or layer of the shadow map, good for one frame.
     *
     * @param count    of things
     * @param parts    of all things together
     * @param places   in the list of what is seen
     * @param commands how many there are
     */
    public record Boxes(FrameList.Section things, FrameList.Section kinds, int count, int parts, int places, int commands) { }

    public void init(GpuScope gpu) {
        finest     = gpu.own(HidingShader.depths(true), HidingShader::exit);
        coarser    = gpu.own(HidingShader.depths(false), HidingShader::exit);
        test       = gpu.own(HidingShader.test(false, false), HidingShader::exit);
        testAgain  = gpu.own(HidingShader.test(true, false), HidingShader::exit);
        testParts  = gpu.own(HidingShader.test(false, true), HidingShader::exit);
        testPartsAgain = gpu.own(HidingShader.test(true, true), HidingShader::exit);
        write      = gpu.own(HidingShader.commands(false), HidingShader::exit);
        writeAgain = gpu.own(HidingShader.commands(true), HidingShader::exit);
        mark       = gpu.own(HidingShader.marks(), HidingShader::exit);
        listMarked = gpu.own(HidingShader.marked(), HidingShader::exit);
        writeShown = gpu.own(HidingShader.shownCommands(), HidingShader::exit);
        needed      = gpu.own(HidingShader.needed(false), HidingShader::exit);
        neededParts = gpu.own(HidingShader.needed(true), HidingShader::exit);
        for (Store store : new Store[] {seen, buckets, left, commands, marks, shown, owners, queue, again}) gpu.own(store, Store::dispose);
        for (Store store : new Store[] {seen, owners, marks, shown}) store.of(4L * PLACES);
        for (Store store : new Store[] {queue, again}) store.of(16 + 16L * PARTS);
        left.of(4L * THINGS);
        buckets.of(4L * COMMANDS);
        commands.of(bytes(Lot.values().length, COMMANDS));
        roomForParts(SHAPED);
        gpu.own(this, hiding -> {
            glDeleteTextures(hiding.furthest);
            glDeleteBuffers(hiding.partBuffer);
        });
    }

    // ---- While the frame's list is filled -----------------------------------

    /** Adds a part of some shape: the box round it, as {@code TreeMesh.Part} has it. Returns its number; those of one mesh follow each other. */
    public int part(float[] box) {
        if ((partCount + 1) * PART > parts.length) parts = Arrays.copyOf(parts, 2 * parts.length);
        for (int axis = 0; axis < 3; axis++) {
            parts[partCount * PART + axis]     = .5f * (box[axis] + box[axis + 3]);
            parts[partCount * PART + 4 + axis] = .5f * (box[axis + 3] - box[axis]);
        }
        return partCount++;
    }

    public int parts() { return partCount; }

    /**
     * Makes room for the boxes of all things of one picture, to be written by {@link #box}.
     *
     * @param kinds    {@link #KIND} numbers each
     * @param parts    of all things together, but for those that are the only one of their material
     * @param places   in the list of what is seen, of all commands together
     */
    public Boxes begin(FrameList list, int things, int[] kinds, int kindCount, int parts, int places, int commands) {
        FrameList.Section of = list.add(KIND * Integer.BYTES, kindCount, 0);
        for (int i = 0; i < kindCount * KIND; i++) MemoryUtil.memPutInt(of.records() + 4L * i, kinds[i]);
        FrameList.Section boxes = list.add(THING, things, 0);
        return new Boxes(boxes, of, things, parts, places, commands);
    }

    /**
     * Writes the box of one thing, by the number of its record: two corners from the camera, metres. On any thread.
     *
     * @param boxes where those of the picture are, the {@link FrameList.Section#records} of {@link Boxes#things}
     * @param first of its parts among those of all things
     */
    public static void box(long boxes, int thing, int kind, int first, float x0, float y0, float z0, float x1, float y1, float z1) {
        long to = boxes + (long) THING * thing;
        MemoryUtil.memPutFloat(to,      0.5f * (x0 + x1));
        MemoryUtil.memPutFloat(to + 4,  0.5f * (y0 + y1));
        MemoryUtil.memPutFloat(to + 8,  0.5f * (z0 + z1));
        MemoryUtil.memPutInt(to + 12,   kind);
        MemoryUtil.memPutFloat(to + 16, 0.5f * (x1 - x0) + SWAY);
        MemoryUtil.memPutFloat(to + 20, 0.5f * (y1 - y0) + SWAY);
        MemoryUtil.memPutFloat(to + 24, 0.5f * (z1 - z0) + SWAY);
        MemoryUtil.memPutInt(to + 28,   first);
    }

    private void sendParts() {
        if (partsSent == partCount) return;
        if (partCount > partRoom) roomForParts(2 * partCount);
        // Only the new ones: they come shape by shape, while one flies.
        glNamedBufferSubData(partBuffer, 4L * partsSent * PART, Arrays.copyOfRange(parts, partsSent * PART, partCount * PART));
        partsSent = partCount;
    }

    private void roomForParts(int count) {
        glDeleteBuffers(partBuffer);
        partBuffer = glCreateBuffers();
        glNamedBufferStorage(partBuffer, 4L * count * PART, GL_DYNAMIC_STORAGE_BIT);
        partRoom  = count;
        partsSent = 0;
    }

    // ---- While it is drawn --------------------------------------------------

    /** The first round. Leaves other storage blocks and another texture at unit 0 bound. */
    public void first(RenderFrame frame, FrameList.Section records, Boxes boxes) {
        sendParts();
        fit(frame.width(), frame.height());
        clear(buckets, boxes.commands);
        empty(queue, boxes);
        empty(again, boxes);
        look(test, testParts, queue, write, frame, records, boxes);
    }

    /** The second round, by what is drawn by now. */
    public void second(RenderFrame frame, FrameList.Section records, Boxes boxes) {
        measure(frame);
        look(testAgain, testPartsAgain, again, writeAgain, frame, records, boxes);
    }

    /**
     * For a layer of the shadow map, in place of both rounds: finds what casts where a shadow is needed, see {@link ShadowMarks}. That is in
     * {@link Lot#FIRST}. Leaves other storage blocks and another texture at unit 0 bound.
     */
    public void needed(ShadowFrame layer, FrameList.Section records, Boxes boxes) {
        sendParts();
        clear(buckets, boxes.commands);
        empty(queue, boxes);
        bind(queue, records, boxes);
        glBindTextureUnit(0, layer.marks().needed());
        for (HidingShader find : new HidingShader[] {needed, neededParts}) {
            find.startShader();
            find.loadLayer(layer.rows(), 2 * layer.radius() / layer.texel() / ShadowMarks.PIECE, layer.layer(), layer.marks().all());
            dispatch(find, find == needed ? boxes.count : boxes.parts);
        }
        command(write, records, boxes);
    }

    /**
     * Lets shaders write the number of each thing, and depth, but nothing else, or all again. That is what {@link #shown} goes by, see
     * {@code writeNumber} in {@code common/surface.glsl}.
     */
    public static void onlyNumbers(boolean on) {
        for (int target = 0; target < 2; target++) glColorMaski(target, !on, !on, !on, !on);
    }

    /**
     * Finds which things are in front at some pixel, once the depth and the numbers of all are drawn. Their commands are only right for what
     * goes by the first bucket of a thing. Leaves other storage blocks and another texture at unit 0 bound.
     */
    public void shown(RenderFrame frame, FrameList.Section records, Boxes boxes) {
        int places = boxes.places;
        clear(marks, places);
        clear(buckets, boxes.commands);
        // The texture is still being drawn to. After this it may be read.
        glTextureBarrier();
        mark.startShader();
        glBindTextureUnit(0, frame.kinds().getAsInt());
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, marks.buffer);
        glDispatchCompute(groups(frame.width(), HidingShader.GROUP), groups(frame.height(), HidingShader.GROUP), 1);
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);

        listMarked.startShader();
        listMarked.loadNumber(places);
        records.bindCommands(0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, shown.of(4L * places));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, buckets.buffer);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, marks.buffer);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 4, seen.buffer);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 5, owners.buffer);
        glDispatchCompute(groups(places, HidingShader.MANY), 1, 1);
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
        command(writeShown, records, boxes);
        glBindTextureUnit(0, 0);
    }

    /** Sets the first so many numbers of a store to 0. */
    private static void clear(Store store, int numbers) {
        glClearNamedBufferSubData(store.of(4L * numbers), GL_R32UI, 0, 4L * numbers, GL_RED_INTEGER, GL_UNSIGNED_INT, (int[]) null);
    }

    /** Makes a queue of parts have none. It begins with how many there are. */
    private void empty(Store queue, Boxes boxes) {
        queue.of(16 + 16L * boxes.parts);
        clear(queue, 4);
    }

    /** What both steps of a round go by, but for the queue that they leave for the next. */
    private void bind(Store queue, FrameList.Section records, Boxes boxes) {
        boxes.things.bind(0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, seen.of(4L * boxes.places));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, buckets.of(4L * boxes.commands));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, queue.buffer);
        records.bind(4);
        boxes.kinds.bind(5);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 6, partBuffer);
        records.bindCommands(7);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 8, owners.of(4L * boxes.places));
    }

    /**
     * Runs a started shader once for each of so many things or parts. For parts these are as many as there can be, not as many as the card has
     * counted: a wrong count once kept it busy for good. Those too many end at once.
     */
    private static void dispatch(HidingShader find, int count) {
        find.loadNumber(count);
        glDispatchCompute(groups(count, HidingShader.MANY), 1, 1);
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
    }

    private void look(HidingShader find, HidingShader findParts, Store queue, HidingShader write, RenderFrame frame, FrameList.Section records,
                      Boxes boxes) {
        Vec3f now = frame.view().cameraPos(), then = sawIt == null ? now : sawIt.cameraPos();
        FrameSnapshot eye = sawIt == null ? frame.view() : sawIt;
        bind(queue, records, boxes);
        glBindTextureUnit(0, furthest);
        find.startShader();
        find.loadCamera(eye.view(), eye.projection(), now.x() - then.x(), now.y() - then.y(), now.z() - then.z(), width, height);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 9, left.of(4L * boxes.count));
        dispatch(find, boxes.count);
        findParts.startShader();
        findParts.loadCamera(eye.view(), eye.projection(), now.x() - then.x(), now.y() - then.y(), now.z() - then.z(), width, height);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 9, again.buffer);
        dispatch(findParts, boxes.parts);
        command(write, records, boxes);
    }

    /** Writes how many of each bucket there are into the commands. */
    private void command(HidingShader write, FrameList.Section records, Boxes boxes) {
        write.startShader();
        write.loadNumber(boxes.commands);
        records.bindCommands(0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, commands.of(bytes(Lot.values().length, boxes.commands)));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, buckets.buffer);
        glDispatchCompute(groups(boxes.commands, HidingShader.MANY), 1, 1);
        write.stopShader();
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT | GL_COMMAND_BARRIER_BIT | GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    /**
     * Binds the list of what is seen, and the commands as the source of indirect draws. The records are for the caller to bind before.
     *
     * @return the offset of the first command of the lot, for the draw call
     */
    public long commands(Lot lot, Boxes boxes) {
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, SEEN, (lot == Lot.SHOWN ? shown : seen).buffer);
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, commands.buffer);
        return bytes(lot.ordinal(), boxes.commands);
    }

    private static long bytes(int lots, int commands) { return (long) lots * commands * FrameList.COMMAND_BYTES; }

    // ---- The depth ----------------------------------------------------------

    private void measure(RenderFrame frame) {
        int picture = frame.depthNow().getAsInt();
        for (int level = 0; level < HidingShader.LEVELS; level++) {
            HidingShader make = level == 0 ? finest : coarser;
            make.startShader();
            make.loadNumber(level);
            glBindTextureUnit(0, level == 0 ? picture : furthest);
            glBindImageTexture(0, furthest, level, false, 0, GL_WRITE_ONLY, GL_R32F);
            glDispatchCompute(groups(across >> level, HidingShader.GROUP), groups(up >> level, HidingShader.GROUP), 1);
            glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT | GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
        }
        sawIt = frame.view();
    }

    /** As many pieces as halve evenly down to the coarsest level. */
    private void fit(int width, int height) {
        if (this.width == width && this.height == height) return;
        this.width  = width;
        this.height = height;
        int whole = HidingShader.TILE << HidingShader.LEVELS - 1;
        across = (width + whole - 1) / whole * (whole / HidingShader.TILE);
        up     = (height + whole - 1) / whole * (whole / HidingShader.TILE);
        glDeleteTextures(furthest);
        furthest = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(furthest, HidingShader.LEVELS, GL_R32F, across, up);
        glTextureParameteri(furthest, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_NEAREST);
        glTextureParameteri(furthest, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        // nothing is in the way of anything
        for (int level = 0; level < HidingShader.LEVELS; level++) glClearTexImage(furthest, level, GL_RED, GL_FLOAT, new float[] {1});
        sawIt = null;
    }

    private static int groups(int number, int of) { return (number + of - 1) / of; }
}