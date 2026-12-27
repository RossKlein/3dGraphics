package Ross.Modules.coral;

import java.util.ArrayList;
import java.util.List;

/**
 * One coral, of which any number of copies may be placed. All worlds have the same ones.
 *
 * @param id   index in {@link #ALL}
 * @param seed tells it from others of its form
 */
public record CoralKind(int id, CoralSize size, Form form, int seed) {

    /** What the surface is like from close by. The ordinal reaches the shader. */
    public enum Skin { POLYPS, MAZE, PLAIN, REEF }

    /** What rocks are grown over with, each with one of these all over: of the first five there are twice as many. */
    private static final class Grown {
        static final int[] COLOURS = {
                0xCFA872, 0xE6C898,  0xD29A4C, 0xEFC67E,  0xE0A688, 0xF4CBB2,  0xA08262, 0xC8AC88,  0xA8A062, 0xD0CA90,
                0xCFA872, 0xE6C898,  0xD29A4C, 0xEFC67E,  0xE0A688, 0xF4CBB2,  0xA08262, 0xC8AC88,  0xA8A062, 0xD0CA90,
                0x9A6EAC, 0xC4A2D2,  0xCC6488, 0xEBA2B8,  0xB48A92, 0xD8B8BC,  0xE0CCA0, 0xF4E8CA};
    }

    /** How it grows, and its colours: for each choice that of its body and that of its tips and rims. */
    public enum Form {
        /** A boulder of many corals grown together, wider above than at its foot. */
        BOULDER (Skin.REEF, Grown.COLOURS),
        /** Thick ledges one above the other that hang out to one side. */
        LEDGES  (Skin.REEF, Grown.COLOURS),
        /** A long back. */
        RIDGE   (Skin.REEF, Grown.COLOURS),
        /** Low and flat with a hollow in its middle, as where the water is shallow. */
        FLAT    (Skin.REEF, Grown.COLOURS),
        /** Higher than wide. */
        TOWER   (Skin.REEF, Grown.COLOURS),
        /** A thicket of thin branches, with pale tips. */
        STAGHORN(Skin.PLAIN,  0xC08A3E, 0xF6E3B4,  0x6B74C8, 0xD6DCFA,  0xB8566E, 0xF7CDD2,  0x6F9A5A, 0xE4F0BC),
        /** Flat plates on a stalk, one above the other. */
        TABLE   (Skin.POLYPS, 0xA88A5A, 0xE6D2A0,  0x5E9A90, 0xBCE4D4,  0x9A6A9C, 0xE2BFE4,  0xB87850, 0xF0C8A0),
        /** A dome with winding grooves. */
        BRAIN   (Skin.MAZE,   0x9AA248, 0xD2D486,  0xB89048, 0xE6CC84,  0x8E8A5C, 0xC8C494,  0xB46E5C, 0xE8B09A),
        /** Upright blunt columns. */
        PILLAR  (Skin.POLYPS, 0xC09A4A, 0xEAD08A,  0x9A7CB0, 0xD0B8E0,  0xC47A58, 0xF2B894),
        /** Whorls of thin leaves. */
        LETTUCE (Skin.PLAIN,  0xC86A78, 0xF4B8B8,  0x8AA050, 0xD8E49A,  0xB88A4C, 0xF0D49A),
        /** Flat fans across the current. */
        FAN     (Skin.PLAIN,  0x9A48B8, 0xD09AE8,  0xD0553C, 0xF6A27C,  0xD89A30, 0xF8D888),
        /** Upright hollow tubes. */
        TUBES   (Skin.PLAIN,  0xD8B030, 0xF8E48C,  0xB850A0, 0xF0A8DC,  0xE07A34, 0xFAC08C);

        public final Skin skin;
        private final int[] colours;

        Form(Skin skin, int... colours) {
            this.skin    = skin;
            this.colours = colours;
        }

        public int choices()        { return colours.length / 2; }
        public int body(int choice) { return colours[2 * choice]; }
        public int tips(int choice) { return colours[2 * choice + 1]; }
    }

    public static final List<CoralKind> ALL;

    static {
        List<CoralKind> all = new ArrayList<>();
        add(all, CoralSize.REEF,   Form.BOULDER, 3, Form.LEDGES, 3, Form.RIDGE, 2, Form.FLAT, 2);
        add(all, CoralSize.HEAD,   Form.BOULDER, 3, Form.LEDGES, 2, Form.TOWER, 2, Form.FLAT, 2);
        add(all, CoralSize.COLONY, Form.STAGHORN, 4, Form.TABLE, 3, Form.BRAIN, 1, Form.PILLAR, 1, Form.LETTUCE, 2, Form.FAN, 1);
        add(all, CoralSize.SMALL,  Form.STAGHORN, 3, Form.BRAIN, 1, Form.PILLAR, 2, Form.LETTUCE, 1, Form.FAN, 2, Form.TUBES, 2);
        ALL = List.copyOf(all);
    }

    /** @param counts a form and how many there are of it, any number of times */
    private static void add(List<CoralKind> all, CoralSize size, Object... counts) {
        for (int i = 0; i < counts.length; i += 2) {
            for (int n = 0; n < (Integer) counts[i + 1]; n++) all.add(new CoralKind(all.size(), size, (Form) counts[i], 100 * all.size() + 7));
        }
    }

    /** What it is shaped like, in units of half its width. */
    public CoralShape shape() { return Shapes.OF[id]; }

    /** Metres to a unit of its shape. */
    public double unit() { return size.metres / 2; }

    private static final class Shapes {
        static final CoralShape[] OF = ALL.stream().map(CoralShape::new).toArray(CoralShape[]::new);
    }
}
