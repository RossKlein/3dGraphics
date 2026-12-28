package Ross.Instance.features.terrain;

import Ross.Modules.shaders.GroundShareShader;
import Ross.Modules.world.World;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL45.*;

/**
 * How much of the ground is of each kind at every place, blended: the finished surface that the pixels of the ground, of rocks and
 * of corals read. The graphics card works it out from the kinds of the points around, and only where those are new.
 *
 * <p>Only the rings from {@link #FIRST} on have it, as nearer ones are drawn with that one's. GL thread only.
 */
final class GroundShares {

    /** The finest ring that has shares: FADE_RING in {@code common/soil.glsl}. */
    private static final int FIRST = 2;

    /** Rings coarser from which what grows takes its shares, and so runs into its like over a longer way. */
    private static final int WIDER = 2;

    /** Points beyond a new one whose surroundings it belongs to; and beyond the window's side, where they were cut short. */
    private static final int AROUND = 3;

    private static final int NV     = World.RING_VERTS;
    private static final int LAYERS = 4;    // to a ring, for 16 kinds

    /** Stretches of a ring that are new, in its steps, with exclusive ends. More than this many are taken as all of it. */
    private record Stretch(int x0, int z0, int x1, int z1) {
        private static final int MOST = 24;

        long size() { return (long) (x1 - x0) * (z1 - z0); }

        Stretch with(Stretch o) {
            return new Stretch(Math.min(x0, o.x0), Math.min(z0, o.z0), Math.max(x1, o.x1), Math.max(z1, o.z1));
        }
    }

    private final List<List<Stretch>> fresh = new ArrayList<>();
    private GroundShareShader shader;
    private int texture;

    void init() {
        for (int ring = 0; ring < World.LOD_COUNT; ring++) fresh.add(new ArrayList<>());
        shader  = new GroundShareShader(FIRST, WIDER);
        texture = glCreateTextures(GL_TEXTURE_2D_ARRAY);
        glTextureStorage3D(texture, 1, GL_RGBA8, 2 * NV, 2 * NV, LAYERS * (World.LOD_COUNT - FIRST));
        glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_REPEAT);
    }

    int texture() { return texture; }

    /** Notes that a rectangle of a ring has new kinds of ground, in its steps with exclusive ends. */
    void changed(int lod, int x0, int z0, int x1, int z1) {
        if (lod >= FIRST) add(lod, new Stretch(x0 - AROUND, z0 - AROUND, x1 + AROUND, z1 + AROUND));
        for (int ring = FIRST; ring < lod; ring++) {
            if (Math.min(ring + WIDER, World.LOD_COUNT - 1) != lod) continue;
            int finer = lod - ring;
            add(ring, new Stretch(x0 - AROUND << finer, z0 - AROUND << finer, x1 + AROUND << finer, z1 + AROUND << finer));
        }
    }

    /** Joins those that lie side by side, as the tiles of a strip do. */
    private void add(int ring, Stretch added) {
        List<Stretch> all = fresh.get(ring);
        for (int i = 0; i < all.size(); i++) {
            Stretch both = all.get(i).with(added);
            if (both.size() > all.get(i).size() + added.size()) continue;
            all.remove(i);
            add(ring, both);
            return;
        }
        all.add(added);
    }

    /** Works out what is new. The ground has to be bound, with the rings where they are in this frame. */
    void update(TerrainRing[] rings) {
        boolean started = false;
        for (int ring = FIRST; ring < World.LOD_COUNT; ring++) {
            List<Stretch> all = fresh.get(ring);
            if (all.isEmpty()) continue;
            int x = rings[ring].originStepX(), z = rings[ring].originStepZ();
            Stretch window = new Stretch(x, z, x + NV, z + NV);
            if (all.size() > Stretch.MOST) {
                all.clear();
                all.add(window);
            }
            for (Stretch one : all) {
                int x0 = Math.max(one.x0, window.x0), x1 = Math.min(one.x1, window.x1);
                int z0 = Math.max(one.z0, window.z0), z1 = Math.min(one.z1, window.z1);
                if (x0 >= x1 || z0 >= z1) continue;
                if (!started) {
                    started = true;
                    shader.startShader();
                    glBindImageTexture(0, texture, 0, true, 0, GL_WRITE_ONLY, GL_RGBA8);
                }
                shader.load(ring, 2 * x0, 2 * z0, 2 * x1, 2 * z1);
                glDispatchCompute(groups(2 * (x1 - x0)), groups(2 * (z1 - z0)), 1);
            }
            all.clear();
        }
        if (!started) return;
        shader.stopShader();
        glMemoryBarrier(GL_TEXTURE_FETCH_BARRIER_BIT | GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
    }

    private static int groups(int texels) { return (texels + GroundShareShader.GROUP - 1) / GroundShareShader.GROUP; }

    void dispose() {
        shader.exit();
        glDeleteTextures(texture);
    }
}