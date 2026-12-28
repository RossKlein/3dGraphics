package Ross.Modules.tree;

import java.util.List;

/** What a tree is made of: wood with its own bark, lianas, leaves, and fallen ones that lie on level ground; each mesh short enough for 16-bit indices. */
public record TreeParts(List<TreeMesh> wood, List<TreeMesh> lianas, List<TreeMesh> leaves, List<TreeMesh> litter) {

    static TreeParts of(JungleTree tree) { return new TreeParts(tree.wood, tree.lianas, tree.leaves, tree.litter); }

    static TreeParts of(PalmTree palm) { return new TreeParts(List.of(palm.wood), List.of(), List.of(palm.leaves), List.of()); }
}