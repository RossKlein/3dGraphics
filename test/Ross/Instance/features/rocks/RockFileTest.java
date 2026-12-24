package Ross.Instance.features.rocks;

import Ross.Modules.Check;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockLibrary;
import Ross.Modules.rock.RockSize;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Stream;

/** The promise of kept rocks: what is read back is what was made, and a damaged file is as good as none. */
public final class RockFileTest {

    public static void main(String[] args) {
        Check.run("a rock is read back as written, and not from a damaged file", 60_000, RockFileTest::kept);
        Check.finish();
    }

    private static void kept() throws IOException {
        RockKind kind = new RockCatalog(26710).kinds().stream()
                .filter(k -> k.size() == RockSize.SMALL).findFirst().orElseThrow();
        RockRenderer.Rock made = RockRenderer.Rock.of(RockLibrary.make(kind, () -> false));

        Path folder = Files.createTempDirectory("rocks");
        try {
            RockFile files = new RockFile(folder);
            must(files.read(kind) == null, "read a rock before any was written");
            files.write(kind, made);
            same(made, files.read(kind));

            byte[] bytes = Files.readAllBytes(files.path(kind));
            byte[] flipped = bytes.clone();
            flipped[flipped.length / 2] ^= 1;
            Files.write(files.path(kind), flipped);
            must(files.read(kind) == null, "read a file with a changed byte");
            Files.write(files.path(kind), Arrays.copyOf(bytes, bytes.length - 7));
            must(files.read(kind) == null, "read a file that was cut short");
        } finally {
            try (Stream<Path> all = Files.walk(folder)) {
                all.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private static void same(RockRenderer.Rock made, RockRenderer.Rock read) {
        must(read != null, "a written rock was not read");
        must(made.radius() == read.radius() && Arrays.equals(made.centre(), read.centre()), "another sphere");
        must(made.levels().size() == read.levels().size(), "another number of levels");
        for (int i = 0; i < made.levels().size(); i++) {
            RockRenderer.Rock.Level a = made.levels().get(i), b = read.levels().get(i);
            must(a.cell() == b.cell() && a.vertices().equals(b.vertices()) && a.indices().equals(b.indices()),
                    "level " + i + " differs");
            must(b.vertices().isDirect() && b.indices().isDirect(), "not buffers that can be uploaded");
        }
    }

    private static void must(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
