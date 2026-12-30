package Ross.Instance.features.rocks;

import Ross.Modules.made.MadeStore;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.physics.Colliders;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.render.DrawnGround;
import Ross.Modules.render.RenderFeature;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.scatter.Squares;
import Ross.Modules.scene.FeatureLoader;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.stone.StoneFiles;
import Ross.Modules.stone.StoneRecipe;
import Ross.Modules.world.terrain.stream.LandBelow;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/**
 * The rocks that lie about a world, and the textures of its stones. The meshes of its library are made on workers while
 * the world loads, or read back from the world's {@link MadeStore} if it has been visited before; where the copies go is
 * looked up every frame in the {@link Squares} that are finished.
 */
public final class RockFeature implements SceneFeature {

    /** How the files began that rocks were kept in before there was a {@link MadeStore}. */
    private static final int OLD_MAGIC = 0x524F434B;

    private final MadeStore    store, shared;
    private final RockCatalog  catalog;
    private final RockRenderer renderer;
    private final RockPhysics  physics;

    /**
     * @param store  of the world, which keeps its rocks
     * @param shared by all worlds, which keeps the textures of the stones: each is the same wherever it is used
     * @param land   the same ground as is drawn, one for each that asks
     */
    public RockFeature(MadeStore store, MadeStore shared, RockCatalog catalog, Squares squares, DrawnGround ground, Supplier<LandBelow> land) {
        this.store    = store;
        this.shared   = shared;
        this.catalog  = catalog;
        this.renderer = new RockRenderer(catalog, squares, ground);
        this.physics  = new RockPhysics(catalog, squares, land);
    }

    @Override public RenderFeature renderer() { return renderer; }

    @Override public PhysicsFeature<?> physics() { return physics; }

    @Override
    public void load(FeatureLoader loader) {
        loader.load("rocks:old", cancelled -> {
            deleteOldFiles(store.world().resolve("rocks"));
            return null;
        }, nothing -> { });

        // One load per rock, so that the loading bar moves.
        for (RockKind kind : catalog.kinds()) {
            loader.load("rocks:" + kind.id(),
                    cancelled -> {
                        ScatterModel rock = store.get(new RockRecipe(kind), cancelled);
                        if (rock != null && Colliders.possible()) physics.add(kind, rock);
                        return rock;
                    },
                    rock -> renderer.upload(kind, rock));
        }

        List<StoneRecipe> stones = catalog.character().stones();
        for (int i = 0; i < stones.size(); i++) {
            int slot = i;
            for (StoneRecipe.Part part : StoneRecipe.Part.values()) {
                if (part == StoneRecipe.Part.ACROSS && stones.get(i).across() == null) continue;
                TextureRecipe texture = StoneFiles.texture(stones.get(i), part);
                loader.load("stone:" + texture.id(),
                        cancelled -> shared.get(texture, cancelled),
                        made -> renderer.upload(slot, part, made));
            }
        }
    }

    /** Only the files that are known by how they begin, and the folder only if nothing else is in it. */
    private static void deleteOldFiles(Path folder) {
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.bin")) {
            for (Path file : files) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                byte[] start;
                try (InputStream in = Files.newInputStream(file)) {
                    start = in.readNBytes(Integer.BYTES);
                }
                if (start.length == Integer.BYTES
                        && ByteBuffer.wrap(start).order(ByteOrder.LITTLE_ENDIAN).getInt() == OLD_MAGIC) {
                    Files.delete(file);
                }
            }
            // Fails, and rightly, if anything is left in it.
            Files.delete(folder);
        } catch (IOException | RuntimeException e) {
            // What stays only takes up room.
        }
    }
}
