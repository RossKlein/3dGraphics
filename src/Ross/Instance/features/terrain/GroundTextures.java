package Ross.Instance.features.terrain;

import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL33.*;

/**
 * What {@code common/ground.glsl} reads: two array textures with a layer for each ring, heights with the climate's
 * dampness ({@code RG32F}) and kinds of ground with rock ({@code RGBA8}: red the kind, alpha the rock), and a uniform
 * block that says where each ring lies relative to the camera. With them go the table of the kinds of ground and a small
 * texture of random numbers for the noise of the soil.
 */
final class GroundTextures {

    // Fixed by layout qualifiers in the GLSL.
    private static final int HEIGHT_UNIT  = 0;
    private static final int COLOUR_UNIT  = 1;
    private static final int RINGS_BLOCK  = 1;
    private static final int KINDS_BLOCK  = 3;
    private static final int LATTICE_UNIT = 2;

    /** As many kinds of ground as {@code common/ground.glsl} has room for. */
    private static final int KINDS = 16;

    /** Texels along each side of the random numbers that {@code common/soil.glsl} makes its noise from. */
    private static final int LATTICE = 256;

    /** A {@code vec4} and an {@code ivec4} for each ring, the first all together before the second. */
    private static final int RING_BYTES = 16;

    private int        heightTex;
    private int        colourTex;
    private int        latticeTex;
    private int        kindBuffer;
    private int        ringBuffer;
    private ByteBuffer rings;

    void init() {
        heightTex  = createTexture(GL_RG32F, GL_RG, GL_FLOAT);
        colourTex  = createTexture(GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE);
        latticeTex = createLattice();
        kindBuffer = createKinds();
        rings      = MemoryUtil.memCalloc(2 * World.LOD_COUNT * RING_BYTES);
        ringBuffer = glGenBuffers();
        glBindBuffer(GL_UNIFORM_BUFFER, ringBuffer);
        glBufferData(GL_UNIFORM_BUFFER, rings, GL_DYNAMIC_DRAW);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    /** An uninitialised texture with a ring to a layer; {@code GL_REPEAT} does the wrapping. */
    private static int createTexture(int internalFormat, int format, int type) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D_ARRAY, id);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, internalFormat, World.RING_VERTS, World.RING_VERTS, World.LOD_COUNT, 0,
                format, type, (ByteBuffer) null);
        glBindTexture(GL_TEXTURE_2D_ARRAY, 0);
        return id;
    }

    /** The table of {@link GroundType}s, which never changes. */
    private static int createKinds() {
        ByteBuffer table = MemoryUtil.memCalloc((3 * KINDS + 3) * 16);
        for (GroundType type : GroundType.values()) {
            int at = type.ordinal() * 16;
            putColour(table, at, type.colour, type.share);
            putColour(table, KINDS * 16 + at, type.second, type.size);
            table.putFloat(2 * KINDS * 16 + at, type.relief);
            table.putFloat(2 * KINDS * 16 + at + 4, type.style.ordinal());
            table.putFloat(2 * KINDS * 16 + at + 8, type.loose ? 1 : 0);
        }
        int rest = 3 * KINDS * 16;
        putColour(table, rest, GroundType.SHINGLE_DAMP, GroundType.ROCKY_BEACH.ordinal());
        putColour(table, rest + 16, GroundType.SHINGLE_DAMP_SECOND, 0);
        table.putFloat(rest + 32, GroundType.DRY_UP_TO);
        table.putFloat(rest + 36, GroundType.DAMP_FROM);

        int id = glGenBuffers();
        glBindBuffer(GL_UNIFORM_BUFFER, id);
        glBufferData(GL_UNIFORM_BUFFER, table, GL_STATIC_DRAW);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
        MemoryUtil.memFree(table);
        return id;
    }

    /** A {@code vec4} of a colour written as {@code 0xRRGGBB} and one number more. */
    private static void putColour(ByteBuffer into, int at, int rgb, float w) {
        into.putFloat(at, (rgb >> 16 & 0xFF) / 255f);
        into.putFloat(at + 4, (rgb >> 8 & 0xFF) / 255f);
        into.putFloat(at + 8, (rgb & 0xFF) / 255f);
        into.putFloat(at + 12, w);
    }

    /** Four random bytes to a texel, the same on every run, so that the ground looks the same. */
    private static int createLattice() {
        ByteBuffer texels = MemoryUtil.memAlloc(LATTICE * LATTICE * 4);
        for (int i = 0; i < LATTICE * LATTICE; i++) texels.putInt(hash(i));
        texels.flip();
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, LATTICE, LATTICE, 0, GL_RGBA, GL_UNSIGNED_BYTE, texels);
        glBindTexture(GL_TEXTURE_2D, 0);
        MemoryUtil.memFree(texels);
        return id;
    }

    /** The PCG hash: all of its bits are good, which the four channels need. */
    private static int hash(int value) {
        int s = value * 747796405 + (int) 2891336453L;
        int w = (s >>> (s >>> 28) + 4 ^ s) * 277803737;
        return w >>> 22 ^ w;
    }

    int heightTex() { return heightTex; }

    int colourTex() { return colourTex; }

    /** Says where the rings are now, seen from the camera. */
    void place(TerrainRing[] placed, float camX, float camZ) {
        for (int lod = 0; lod < placed.length; lod++) {
            TerrainRing ring = placed[lod];
            int at = lod * RING_BYTES;
            rings.putFloat(at, ring.camRelCenterX(camX));
            rings.putFloat(at + 4, ring.camRelCenterZ(camZ));
            rings.putFloat(at + 8, ring.step);
            at += World.LOD_COUNT * RING_BYTES;
            rings.putInt(at, ring.originStepX());
            rings.putInt(at + 4, ring.originStepZ());
        }
        glBindBuffer(GL_UNIFORM_BUFFER, ringBuffer);
        glBufferSubData(GL_UNIFORM_BUFFER, 0, rings);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    /** Binds what the shader reads. */
    void bind() {
        textures(heightTex, colourTex, latticeTex);
        glBindBufferBase(GL_UNIFORM_BUFFER, RINGS_BLOCK, ringBuffer);
        glBindBufferBase(GL_UNIFORM_BUFFER, KINDS_BLOCK, kindBuffer);
    }

    void unbind() {
        textures(0, 0, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, RINGS_BLOCK, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, KINDS_BLOCK, 0);
    }

    /** Leaves unit 0 active. */
    private static void textures(int height, int colour, int lattice) {
        glActiveTexture(GL_TEXTURE0 + LATTICE_UNIT);
        glBindTexture(GL_TEXTURE_2D, lattice);
        glActiveTexture(GL_TEXTURE0 + COLOUR_UNIT);
        glBindTexture(GL_TEXTURE_2D_ARRAY, colour);
        glActiveTexture(GL_TEXTURE0 + HEIGHT_UNIT);
        glBindTexture(GL_TEXTURE_2D_ARRAY, height);
        glActiveTexture(GL_TEXTURE0);
    }

    void dispose() {
        glDeleteTextures(heightTex);
        glDeleteTextures(colourTex);
        glDeleteTextures(latticeTex);
        glDeleteBuffers(ringBuffer);
        glDeleteBuffers(kindBuffer);
        MemoryUtil.memFree(rings);
    }
}
