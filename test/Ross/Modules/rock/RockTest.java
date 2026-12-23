package Ross.Modules.rock;

import Ross.Modules.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The promises of a generated rock: it has no holes, and its settings decide it. */
public final class RockTest {

    private static final int[] SEEDS = {26710, 3};

    private record Case(RockSettings settings, int resolution) { }

    public static void main(String[] args) {
        Check.run("every shape, preset and level of detail is closed", 60_000, RockTest::closed);
        Check.run("the same settings give the same mesh", 60_000, RockTest::repeatable);
        Check.finish();
    }

    private static void closed() {
        List<Case> cases = new ArrayList<>();
        for (RockSettings preset : List.of(RockSettings.LAYERED, RockSettings.WORN, RockSettings.COLUMNS)) {
            for (RockSettings.Shape shape : RockSettings.Shape.values()) {
                for (int resolution : RockGenerator.LEVELS) {
                    for (int seed : SEEDS) cases.add(new Case(preset.withShape(shape).withSeed(seed), resolution));
                }
            }
        }
        cases.parallelStream().forEach(RockTest::mustBeClosed);
    }

    /** Every edge is shared by an even number of triangles. */
    private static void mustBeClosed(Case c) {
        RockMesh mesh = generate(c);
        int[] indices = mesh.indices();
        Map<Long, Integer> uses = new HashMap<>();
        for (int t = 0; t < indices.length; t += 3) {
            for (int e = 0; e < 3; e++) {
                int a = indices[t + e], b = indices[t + (e + 1) % 3];
                uses.merge((long) Math.min(a, b) << 32 | Math.max(a, b), 1, Integer::sum);
            }
        }
        long holes = uses.values().stream().filter(n -> n % 2 != 0).count();
        if (indices.length == 0 || holes != 0) throw new AssertionError(holes + " open edges in " + c);
    }

    private static void repeatable() {
        List<Case> cases = new ArrayList<>();
        for (RockSettings.Shape shape : RockSettings.Shape.values()) {
            cases.add(new Case(RockSettings.LAYERED.withShape(shape), RockGenerator.LEVELS[1]));
        }
        // side by side as well as twice over, as workers make rocks at the same time
        cases.parallelStream().forEach(c -> {
            RockMesh first = generate(c), second = generate(c);
            boolean same = Arrays.equals(first.positions(), second.positions())
                    && Arrays.equals(first.normals(), second.normals())
                    && Arrays.equals(first.tone(), second.tone())
                    && Arrays.equals(first.crack(), second.crack())
                    && Arrays.equals(first.open(), second.open())
                    && Arrays.equals(first.indices(), second.indices());
            if (!same) throw new AssertionError("two different meshes from " + c);
        });
    }

    private static RockMesh generate(Case c) {
        return RockGenerator.generate(c.settings(), c.resolution(), () -> false);
    }
}
