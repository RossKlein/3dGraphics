package Ross.Instance.features.terrain;

import Ross.Modules.world.World;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL33.*;

/**
 * What {@code common/ground.glsl} reads: two array textures with a layer for each ring, heights with the climate's
 * dampness ({@code RG32F}) and soil colours with rock ({@code RGBA8}), and a uniform block that says where each ring
 * lies relative to the camera.
 */
final class GroundTextures {

    // Fixed by layout qualifiers in the GLSL.
    private static final int HEIGHT_UNIT  = 0;
    private static final int COLOUR_UNIT  = 1;
    private static final int RINGS_BLOCK  = 1;

    /** A {@code vec4} and an {@code ivec4} for each ring, the first all together before the second. */
    private static final int RING_BYTES = 16;

    private int        heightTex;
    private int        colourTex;
    private int        ringBuffer;
    private ByteBuffer rings;

    void init() {
        heightTex  = createTexture(GL_RG32F, GL_RG, GL_FLOAT);
        colourTex  = createTexture(GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE);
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
        textures(heightTex, colourTex);
        glBindBufferBase(GL_UNIFORM_BUFFER, RINGS_BLOCK, ringBuffer);
    }

    void unbind() {
        textures(0, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, RINGS_BLOCK, 0);
    }

    /** Leaves unit 0 active. */
    private static void textures(int height, int colour) {
        glActiveTexture(GL_TEXTURE0 + COLOUR_UNIT);
        glBindTexture(GL_TEXTURE_2D_ARRAY, colour);
        glActiveTexture(GL_TEXTURE0 + HEIGHT_UNIT);
        glBindTexture(GL_TEXTURE_2D_ARRAY, height);
        glActiveTexture(GL_TEXTURE0);
    }

    void dispose() {
        glDeleteTextures(heightTex);
        glDeleteTextures(colourTex);
        glDeleteBuffers(ringBuffer);
        MemoryUtil.memFree(rings);
    }
}
