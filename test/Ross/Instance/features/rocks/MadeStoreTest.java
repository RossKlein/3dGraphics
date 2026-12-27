package Ross.Instance.features.rocks;

import Ross.Modules.Check;
import Ross.Modules.made.MadeStore;
import Ross.Modules.made.TextureRecipe;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.ScatterModel;
import Ross.Modules.texture.Texture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Stream;

/** The promise of kept things: what is read back is what was made, and a damaged file is as good as none. */
public final class MadeStoreTest {

    public static void main(String[] args) {
        Check.run("a rock and a texture are read back as written, and not from a damaged file", 60_000,
                MadeStoreTest::kept);
        Check.finish();
    }

    private static void kept() throws IOException {
        RockRecipe recipe = new RockRecipe(new RockCatalog(26710).kinds().stream()
                .filter(k -> k.size() == RockSize.SMALL).findFirst().orElseThrow());
        ScatterModel made = recipe.make(() -> false);

        Path folder = Files.createTempDirectory("made");
        try {
            MadeStore store = new MadeStore(folder);
            must(store.read(recipe) == null, "read a rock before any was written");
            store.write(recipe, made);
            same(made, store.read(recipe));

            // two bytes to a texel: the store knows of no other size
            ByteBuffer[] levels = { ByteBuffer.allocateDirect(8).put(0, (byte) 7), ByteBuffer.allocateDirect(2) };
            TextureRecipe texture = new TextureRecipe("t", "1", 1, "any", cancelled ->
                    new Texture(2, 1f, 2f, 3f, 4f, levels));
            store.get(texture, () -> false);
            Texture read = store.read(texture);
            must(read != null && read.highest() == 4f && Arrays.equals(read.levels(), levels), "another texture");
            must(read.levels()[0].isDirect(), "not buffers that can be uploaded");

            byte[] bytes = Files.readAllBytes(store.path(recipe));
            byte[] flipped = bytes.clone();
            flipped[flipped.length / 2] ^= 1;
            Files.write(store.path(recipe), flipped);
            must(store.read(recipe) == null, "read a file with a changed byte");
            Files.write(store.path(recipe), Arrays.copyOf(bytes, bytes.length - 7));
            must(store.read(recipe) == null, "read a file that was cut short");
        } finally {
            try (Stream<Path> all = Files.walk(folder)) {
                all.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private static void same(ScatterModel made, ScatterModel read) {
        must(read != null, "a written rock was not read");
        must(made.radius() == read.radius() && Arrays.equals(made.centre(), read.centre()), "another sphere");
        must(Arrays.equals(made.min(), read.min()) && Arrays.equals(made.max(), read.max()), "another box");
        must(made.levels().size() == read.levels().size(), "another number of levels");
        for (int i = 0; i < made.levels().size(); i++) {
            ScatterModel.Level a = made.levels().get(i), b = read.levels().get(i);
            must(a.cell() == b.cell() && a.vertices().equals(b.vertices()) && a.indices().equals(b.indices()),
                    "level " + i + " differs");
            must(b.vertices().isDirect() && b.indices().isDirect(), "not buffers that can be uploaded");
        }
    }

    private static void must(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
