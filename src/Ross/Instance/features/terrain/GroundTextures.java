package Ross.Instance.features.terrain;

import Ross.Instance.features.grass.GrassViews;
import Ross.Modules.grass.Grass;
import Ross.Modules.grass.GrassPictures;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.TexturePool;
import Ross.Modules.soil.Soil;
import Ross.Modules.soil.SoilRecipe;
import Ross.Modules.soil.SoilTextures;
import Ross.Modules.stone.StoneMaker;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.texture.Texture;
import Ross.Modules.world.World;
import Ross.Modules.world.terrain.surface.GroundType;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.opengl.GL45.glBindTextureUnit;

/**
 * What {@code common/ground.glsl} reads: two array textures with a layer for each ring, heights with the climate's
 * dampness, the distance to the water and how well things grow ({@code RGBA32F}) and kinds of ground with rock ({@code RGBA8}: red the kind,
 * green the stone and how white it is, blue the direction of the water, alpha the rock), and a uniform block that says where each ring lies relative to the camera. With them go the table of the kinds of ground and a small
 * texture of random numbers for the noise of the soil, the kinds blended into each other, see {@link GroundShares}, and what {@code common/stone.glsl} reads: the textures of the
 * world's stones and a table of which are whose.
 */
final class GroundTextures {

    // Fixed by layout qualifiers in the GLSL.
    private static final int HEIGHT_UNIT  = 0;
    private static final int COLOUR_UNIT  = 1;
    private static final int RINGS_BLOCK  = 1;
    private static final int KINDS_BLOCK  = 3;
    private static final int LATTICE_UNIT = 2;
    private static final int STONES_UNIT  = 3;
    private static final int STONES_BLOCK = 4;
    private static final int SOILS_UNIT   = 4;
    private static final int WATER_UNIT   = 8;
    private static final int GRASS_UNIT   = 9;
    private static final int SWELL_UNIT   = 11;
    private static final int SHARES_UNIT  = 17;

    /** As many stones as {@code common/stone.glsl} has room for, four numbers each. */
    private static final int STONES = 8;

    /** As many kinds of ground as {@code common/ground.glsl} has room for. */
    private static final int KINDS = 16;

    /** Where the block of the kinds says how far off the last trees are: the last number of the fifth row after its three tables. */
    private static final int TREES_END_AT = (3 * KINDS + 4) * 16 + 12;

    /** Where the layers of the soils begin in it: after three tables and five single rows. */
    private static final int SOILS_AT = (3 * KINDS + 5) * 16;

    /** Where the densities of grass begin in it, two rows to each kind of ground. */
    private static final int GRASS_AT = SOILS_AT + Soil.values().length * 16;

    /** Where the beds of streams begin in it: two tables. */
    private static final int BEDS_AT = GRASS_AT + 2 * KINDS * 16;

    /** Where the floors of dead leaves begin in it: after those, one more table. */
    private static final int LITTER_AT = BEDS_AT + 2 * KINDS * 16;

    /** Texels along each side of the random numbers that {@code common/soil.glsl} makes its noise from. */
    private static final int LATTICE = 256;

    /** A {@code vec4} and an {@code ivec4} for each ring, the first all together before the second. */
    private static final int RING_BYTES = 16;
    /** Behind them, where the place is that the rings lie around. */
    private static final int MIDDLE_AT = 2 * World.LOD_COUNT * RING_BYTES;
    /** And then where the map of the far land is. */
    private static final int FAR_AT = MIDDLE_AT + 16;
    /** Fixed by a layout qualifier in the GLSL. */
    private static final int FAR_UNIT = 25;

    // Of the map of the far land: its heights, or 0 if there is none, its corner in the world and metres along its side.
    private int    farTex;
    private double farX, farZ, farSide;

    private int        heightTex;
    private int        colourTex;
    private int        waterTex;
    private int        swellTex;
    private int        latticeTex;
    private int        kindBuffer;
    private float      treesEnd;
    private int        ringBuffer;
    private ByteBuffer rings;
    private int        stoneBuffer;
    private final GrassViews grass = new GrassViews();
    private final GroundShares shares = new GroundShares();
    private TexturePool soils;
    private TexturePool stones;     // null until there are any
    private final int[] stoneTable = new int[4 * STONES];

    void init() {
        heightTex  = createTexture(GL_RGBA32F, GL_RGBA, GL_FLOAT);
        colourTex  = createTexture(GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE);
        waterTex   = createTexture(GL_RGBA16F, GL_RGBA, GL_FLOAT);
        swellTex   = createTexture(GL_RGB32F, GL_RGB, GL_FLOAT);
        latticeTex = createLattice();
        kindBuffer = createKinds();
        soils      = new TexturePool(SoilRecipe.TEXELS, 2 * Soil.values().length);
        grass.init();
        shares.init();
        stoneBuffer = glGenBuffers();
        for (int i = 0; i < stoneTable.length; i++) stoneTable[i] = i % 4 == 3 ? 0 : -1;
        writeStones();
        rings      = MemoryUtil.memCalloc(FAR_AT + 16);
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
        if (GroundType.values().length > KINDS - 2) throw new IllegalStateException("too many kinds: the last two shares are taken, see shares.glsl");
        ByteBuffer table = MemoryUtil.memCalloc(LITTER_AT + KINDS * 16);
        for (GroundType type : GroundType.values()) {
            int at = type.ordinal() * 16;
            putColour(table, at, type.colour, type.share);
            putColour(table, KINDS * 16 + at, type.second, type.size);
            table.putFloat(2 * KINDS * 16 + at, type.relief);
            table.putFloat(2 * KINDS * 16 + at + 4, type.style.ordinal());
            table.putFloat(2 * KINDS * 16 + at + 8, type.loose ? 1 : 0);
            table.putFloat(2 * KINDS * 16 + at + 12, type == GroundType.DUNES ? GroundType.STRAW : type.withers());
        }
        int rest = 3 * KINDS * 16;
        putColour(table, rest, GroundType.SHINGLE_DAMP, GroundType.ROCKY_BEACH.ordinal());
        putColour(table, rest + 16, GroundType.SHINGLE_DAMP_SECOND, GroundType.SANDY);
        table.putFloat(rest + 32, GroundType.DRY_UP_TO);
        table.putFloat(rest + 36, GroundType.DAMP_FROM);
        table.putFloat(rest + 40, GroundType.MUD.ordinal());
        putColour(table, rest + 48, GroundType.WITHERED, GroundType.GREEN_FROM);
        putColour(table, rest + 64, GroundType.WITHERED_SECOND, 0);
        for (int at = SOILS_AT; at < GRASS_AT; at += Integer.BYTES) table.putInt(at, -1);
        for (GroundType type : GroundType.values()) {
            Grass[] laid = GrassPictures.KINDS;
            for (int i = 0; i < laid.length; i++) table.putFloat(GRASS_AT + type.ordinal() * 32 + 4 * i, type.grows(laid[i]));
            GroundType.Litter litter = type.litter();
            putColour(table, LITTER_AT + type.ordinal() * 16, litter == null ? 0 : litter.canopy(), litter == null ? -1 : (float) litter.rotted());
            GroundType.Bed bed = type.bed();
            int at = BEDS_AT + type.ordinal() * 16;
            putColour(table, at, bed == null ? 0 : bed.colour(), bed == null ? -1 : (float) bed.stones());
            putColour(table, at + KINDS * 16, bed == null ? 0 : bed.second(), bed == null ? 0 : (float) bed.litter());
        }

        int id = glGenBuffers();
        glBindBuffer(GL_UNIFORM_BUFFER, id);
        glBufferData(GL_UNIFORM_BUFFER, table, GL_DYNAMIC_DRAW);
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

    /** Sets how many metres along the ground from the camera the last trees are. Far off the ground takes the colour of the forest by it. */
    void treesEnd(float metres) {
        if (metres == treesEnd) return;
        treesEnd = metres;
        glBindBuffer(GL_UNIFORM_BUFFER, kindBuffer);
        glBufferSubData(GL_UNIFORM_BUFFER, TREES_END_AT, new float[] {metres});
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    // ---- Soils ------------------------------------------------------------

    void upload(Soil soil, SoilTextures textures) {
        int[] layers = {soils.add(textures.colour().levels()), soils.add(textures.slope().levels())};
        glBindBuffer(GL_UNIFORM_BUFFER, kindBuffer);
        glBufferSubData(GL_UNIFORM_BUFFER, SOILS_AT + soil.ordinal() * 16L, layers);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    // ---- Stones -----------------------------------------------------------

    void use(List<StoneRecipe> which) {
        int layers = 0;
        for (int slot = 0; slot < which.size(); slot++) {
            layers += which.get(slot).across() == null ? 2 : 3;
            StoneRecipe stone = which.get(slot);
            stoneTable[4 * slot + 3] = stone.directed() ? 1 : 0;
        }
        if (stones != null) stones.dispose();
        stones = new TexturePool(StoneMaker.TEXELS, layers);
    }

    void upload(int slot, StoneRecipe.Part part, Texture texture) {
        int layer = stones.add(texture.levels()), at = 4 * slot;
        switch (part) {
            case DETAIL -> {
                stoneTable[at] = layer;
                // it does for the faces across the beds until there is one for them, if ever
                if (stoneTable[at + 1] < 0) stoneTable[at + 1] = layer;
            }
            case ACROSS -> stoneTable[at + 1] = layer;
            case LARGE  -> stoneTable[at + 2] = layer;
        }
        writeStones();
    }

    private void writeStones() {
        glBindBuffer(GL_UNIFORM_BUFFER, stoneBuffer);
        glBufferData(GL_UNIFORM_BUFFER, stoneTable, GL_STATIC_DRAW);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    int heightTex() { return heightTex; }

    int colourTex() { return colourTex; }

    /** Water of streams and ponds: metres above the ground, and metres a second that it flows in x and z. */
    int waterTex() { return waterTex; }

    /** Metres to the land that waves run towards, negative before it, how much open water they come over, and how much rougher high land makes the sea. */
    int swellTex() { return swellTex; }

    /**
     * Says where the rings are now, seen from the camera.
     *
     * @param centre that they lie around, in the world
     * @param shaded how much the shadows of all trees count, 0 to 1
     */
    void place(TerrainRing[] placed, float camX, float camZ, Vec3f centre, float shaded) {
        rings.putFloat(MIDDLE_AT, centre.x() - camX);
        rings.putFloat(MIDDLE_AT + 4, centre.z() - camZ);
        if (farTex != 0) {
            rings.putFloat(FAR_AT, (float) (farX - camX));
            rings.putFloat(FAR_AT + 4, (float) (farZ - camZ));
            rings.putFloat(FAR_AT + 8, (float) (1 / farSide));
            rings.putFloat(FAR_AT + 12, shaded);
        }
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

    /**
     * Has the ground go on beyond its rings.
     *
     * @param heights the texture of {@code common/farland.glsl}, which stays the caller's
     * @param x       of its corner in the world, as is {@code z}
     * @param side    metres along it
     */
    void goOn(int heights, double x, double z, double side) {
        farTex  = heights;
        farX    = x;
        farZ    = z;
        farSide = side;
    }

    /** From now on it takes the colours of forests from high up where its trees end, as the land beyond has them. */
    void seenFromAbove() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer colour = stack.malloc(16);
            for (GroundType type : GroundType.values()) {
                if (type.litter() == null) continue;
                putColour(colour, 0, type.fromAbove(0, 0), (float) type.litter().rotted());
                glBindBuffer(GL_UNIFORM_BUFFER, kindBuffer);
                glBufferSubData(GL_UNIFORM_BUFFER, LITTER_AT + type.ordinal() * 16, colour);
            }
            glBindBuffer(GL_UNIFORM_BUFFER, 0);
        }
    }

    /** Notes that a rectangle of a ring has new kinds of ground, in its steps with exclusive ends. */
    void changed(int lod, int x0, int z0, int x1, int z1) { shares.changed(lod, x0, z0, x1, z1); }

    /** Blends the kinds of ground where they are new. After {@link #place}. */
    void blend(TerrainRing[] placed) {
        bind();
        shares.update(placed);
        unbind();
    }

    /** Binds what the shader reads. */
    void bind() {
        textures(heightTex, colourTex, latticeTex);
        glBindTextureUnit(WATER_UNIT, waterTex);
        glBindTextureUnit(SWELL_UNIT, swellTex);
        glBindTextureUnit(SHARES_UNIT, shares.texture());
        glBindTextureUnit(FAR_UNIT, farTex);
        glBindBufferBase(GL_UNIFORM_BUFFER, RINGS_BLOCK, ringBuffer);
        glBindBufferBase(GL_UNIFORM_BUFFER, KINDS_BLOCK, kindBuffer);
        glBindBufferBase(GL_UNIFORM_BUFFER, STONES_BLOCK, stoneBuffer);
        if (stones != null) stones.bind(STONES_UNIT);
        soils.bind(SOILS_UNIT);
        grass.bind(GRASS_UNIT);
    }

    void unbind() {
        textures(0, 0, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, RINGS_BLOCK, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, KINDS_BLOCK, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, STONES_BLOCK, 0);
        glBindTextureUnit(STONES_UNIT, 0);
        glBindTextureUnit(SOILS_UNIT, 0);
        glBindTextureUnit(GRASS_UNIT, 0);
        glBindTextureUnit(WATER_UNIT, 0);
        glBindTextureUnit(SWELL_UNIT, 0);
        glBindTextureUnit(SHARES_UNIT, 0);
        glBindTextureUnit(FAR_UNIT, 0);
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
        glDeleteTextures(waterTex);
        glDeleteTextures(swellTex);
        glDeleteTextures(latticeTex);
        glDeleteBuffers(ringBuffer);
        glDeleteBuffers(kindBuffer);
        glDeleteBuffers(stoneBuffer);
        if (stones != null) stones.dispose();
        soils.dispose();
        grass.dispose();
        shares.dispose();
        MemoryUtil.memFree(rings);
    }
}
