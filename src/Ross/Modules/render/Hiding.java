package Ross.Modules.render;

import Ross.Modules.math.Vec3f;
import Ross.Modules.shaders.HidingShader;
import Ross.Modules.view.FrameSnapshot;
import org.lwjgl.system.MemoryUtil;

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
 * <p>A thing's shader finds its record by a detour: at {@link #SEEN} is a list of numbers, and those that a command draws have the
 * places from its first instance on.
 *
 * <p>GL thread only.
 */
public final class Hiding {

    /** Binding point of the storage block with the numbers of what is seen. */
    public static final int SEEN = 1;

    /** Which commands {@link #commands} is to draw: what the first round found, what the second did, both, or what {@link #shown} did. */
    public enum Lot { FIRST, SECOND, BOTH, SHOWN }

    /** Bytes of a thing in {@code hiding/test.glsl}. */
    private static final int THING = 48;

    /** Metres that a thing may leave its box, as the wind bends it. */
    private static final float SWAY = 0.5f;

    private HidingShader finest, coarser, test, testAgain, write, writeAgain, mark, listMarked, writeShown;

    /** Storage of the card's own, which grows. */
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
    private final Store seen = new Store(), buckets = new Store(), left = new Store(), commands = new Store(), marks = new Store(), shown = new Store();

    // The depth, and the picture and camera that it is of; no picture yet if the view is null.
    private int           furthest, across, up, width, height;
    private FrameSnapshot sawIt;

    // Of this frame.
    private FrameList.Section boxes;
    private long              box;
    private int               things, bucketCount, commandCount;

    public void init(GpuScope gpu) {
        finest     = gpu.own(HidingShader.depths(true), HidingShader::exit);
        coarser    = gpu.own(HidingShader.depths(false), HidingShader::exit);
        test       = gpu.own(HidingShader.test(false), HidingShader::exit);
        testAgain  = gpu.own(HidingShader.test(true), HidingShader::exit);
        write      = gpu.own(HidingShader.commands(false), HidingShader::exit);
        writeAgain = gpu.own(HidingShader.commands(true), HidingShader::exit);
        mark       = gpu.own(HidingShader.marks(), HidingShader::exit);
        listMarked = gpu.own(HidingShader.marked(), HidingShader::exit);
        writeShown = gpu.own(HidingShader.shownCommands(), HidingShader::exit);
        for (Store store : new Store[] {seen, buckets, left, commands, marks, shown}) gpu.own(store, Store::dispose);
        gpu.own(this, hiding -> glDeleteTextures(hiding.furthest));
    }

    // ---- While the frame's list is filled -----------------------------------

    /**
     * Makes room for the boxes of all things. The list of what is seen has two places for each, the second ones after all the first. In the commands of the section with their records the number of the bucket has to stand in place of
     * the number of copies.
     */
    public void begin(FrameList list, int things, int buckets, int commands) {
        this.things  = things;
        bucketCount  = buckets;
        commandCount = commands;
        boxes        = list.add(THING, things, 0);
        box          = boxes.records();
    }

    /**
     * The box of one thing, by the number of its record: two corners from the camera, metres.
     *
     * @param bucket that it is in, and {@code other} the second one
     * @param start  place in the list where that begins, as is {@code otherStart}
     */
    public void box(int thing, int bucket, int start, int other, int otherStart, float x0, float y0, float z0, float x1, float y1, float z1) {
        long to = box + (long) THING * thing;
        MemoryUtil.memPutFloat(to,      0.5f * (x0 + x1));
        MemoryUtil.memPutFloat(to + 4,  0.5f * (y0 + y1));
        MemoryUtil.memPutFloat(to + 8,  0.5f * (z0 + z1));
        MemoryUtil.memPutFloat(to + 16, 0.5f * (x1 - x0) + SWAY);
        MemoryUtil.memPutFloat(to + 20, 0.5f * (y1 - y0) + SWAY);
        MemoryUtil.memPutFloat(to + 24, 0.5f * (z1 - z0) + SWAY);
        MemoryUtil.memPutInt(to + 32,   bucket);
        MemoryUtil.memPutInt(to + 36,   other);
        MemoryUtil.memPutInt(to + 40,   start);
        MemoryUtil.memPutInt(to + 44,   otherStart);
    }

    // ---- While it is drawn --------------------------------------------------

    /** The first round. Leaves other storage blocks and another texture at unit 0 bound. */
    public void first(RenderFrame frame, FrameList.Section records) {
        fit(frame.width(), frame.height());
        clear(buckets, bucketCount);
        look(test, write, frame, records);
    }

    /** The second round, by what is drawn by now. */
    public void second(RenderFrame frame, FrameList.Section records) {
        measure(frame);
        look(testAgain, writeAgain, frame, records);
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
    public void shown(RenderFrame frame, FrameList.Section records) {
        clear(marks, things);
        clear(buckets, bucketCount);
        // The texture is still being drawn to. After this it may be read.
        glTextureBarrier();
        mark.startShader();
        glBindTextureUnit(0, frame.kinds().getAsInt());
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, marks.buffer);
        glDispatchCompute(groups(frame.width(), HidingShader.GROUP), groups(frame.height(), HidingShader.GROUP), 1);
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);

        listMarked.startShader();
        listMarked.loadNumber(things);
        boxes.bind(0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, shown.of(4L * things));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, buckets.buffer);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, marks.buffer);
        glDispatchCompute(groups(things, HidingShader.MANY), 1, 1);
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
        command(writeShown, records);
        glBindTextureUnit(0, 0);
    }

    /** Sets the first so many numbers of a store to 0. */
    private static void clear(Store store, int numbers) {
        glClearNamedBufferSubData(store.of(4L * numbers), GL_R32UI, 0, 4L * numbers, GL_RED_INTEGER, GL_UNSIGNED_INT, (int[]) null);
    }

    private void look(HidingShader find, HidingShader write, RenderFrame frame, FrameList.Section records) {
        Vec3f now = frame.view().cameraPos(), then = sawIt == null ? now : sawIt.cameraPos();
        FrameSnapshot eye = sawIt == null ? frame.view() : sawIt;
        find.startShader();
        find.loadNumber(things);
        find.loadCamera(eye.view(), eye.projection(), now.x() - then.x(), now.y() - then.y(), now.z() - then.z(), width, height);
        glBindTextureUnit(0, furthest);
        boxes.bind(0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, seen.of(2 * 4L * things));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, buckets.of(4L * bucketCount));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, left.of(4L * things));
        glDispatchCompute(groups(things, HidingShader.MANY), 1, 1);
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
        command(write, records);
    }

    /** Writes how many of each bucket there are into the commands. */
    private void command(HidingShader write, FrameList.Section records) {
        write.startShader();
        write.loadNumber(commandCount);
        records.bindCommands(0);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, commands.of(bytes(Lot.values().length)));
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, buckets.buffer);
        glDispatchCompute(groups(commandCount, HidingShader.MANY), 1, 1);
        write.stopShader();
        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT | GL_COMMAND_BARRIER_BIT | GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    /**
     * Binds the list of what is seen, and the commands as the source of indirect draws. The records are for the caller to bind before.
     *
     * @return the offset of the first command of the lot, for the draw call
     */
    public long commands(Lot lot) {
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, SEEN, (lot == Lot.SHOWN ? shown : seen).buffer);
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, commands.buffer);
        return bytes(lot.ordinal());
    }

    private long bytes(int lots) { return (long) lots * commandCount * FrameList.COMMAND_BYTES; }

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