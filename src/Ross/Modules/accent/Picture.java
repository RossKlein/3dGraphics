package Ross.Modules.accent;

import Ross.Modules.texture.Painting;
import Ross.Modules.tree.Spray;

import java.util.function.Consumer;

/**
 * Leaves, twigs, thorns or flowers painted flat with nothing round them, to be laid on small pieces of mesh. What grows does
 * so from the middle of the lower edge. The canvas does not repeat, and where nothing lies its height is {@link Spray#NOTHING},
 * as it is all over when the painter gets it.
 *
 * @param name    a plain one that no other picture has, in small letters with dashes
 * @param version to be raised whenever the painter changes, as pictures are kept on disk once made
 * @param metres  across the square, in the life size that accents are built at
 */
public record Picture(String name, int version, float metres, Consumer<Painting> painter) { }
