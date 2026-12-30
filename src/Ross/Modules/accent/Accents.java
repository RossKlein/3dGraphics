package Ross.Modules.accent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every {@link Accent} there is, and the pictures they use. Each sort has a class of its own that describes them. */
public final class Accents {

    public static final List<Accent> ALL = concat(List.of(
            Mosses.ALL, Undergrowth.ALL, Deadwood.ALL, Thickets.ALL, DryShrubs.ALL, Bushes.ALL));

    /** The place in the list is the picture's layer in the texture. */
    public static final List<Picture> PICTURES = concat(List.of(
            Mosses.PICTURES, Undergrowth.PICTURES, Deadwood.PICTURES, Thickets.PICTURES, DryShrubs.PICTURES, Bushes.PICTURES));

    private static final Map<String, Integer> LAYERS = layers();

    private Accents() { }

    static int layer(Picture picture) {
        Integer layer = LAYERS.get(picture.name());
        if (layer == null) throw new IllegalArgumentException("The picture " + picture.name() + " is in no list");
        return layer;
    }

    private static Map<String, Integer> layers() {
        Map<String, Integer> out = new HashMap<>();
        for (Picture picture : PICTURES) {
            if (out.put(picture.name(), out.size()) != null) throw new IllegalStateException("Two pictures " + picture.name());
        }
        return out;
    }

    private static <T> List<T> concat(List<List<T>> all) {
        List<T> out = new ArrayList<>();
        for (List<T> one : all) out.addAll(one);
        return List.copyOf(out);
    }
}
