# v4 Trees

Status: **tentative plan.** Textures are painted, and ten near trees (`JungleTree`, two of each of five sizes, 14 to 65 m, shaped by `Growth`) stand in the tree gallery (F7), and on the other side of the poles a small forest of 16, one of each `Habit`: a range for every number in `Growth`, from which a seed picks. Each is one whole mesh of 76,000 to 1.1 million triangles, not yet assembled from shared parts, without distance levels, and not in the worlds. Numbers marked "guess" are not measured. When something here turns out wrong, change
it here and say why.

The goal is dense jungle, often covering about 70% of the picture, seen from the ground and from the air.

## The idea

A tree is not one mesh. It is a **plan**: which trunk, and where each limb sits, how it is turned and scaled, and how large its
leaf clump is. The plan is put together from a small kit of parts by rules, from the seed alone.

- **Parts** are generated once and used many times: about 5 trunks and 30 branches to a kind of tree (guess), leaf clumps, crown
  clumps. Each can be looked at by itself in a gallery, and the ugly ones thrown out, as with the stones.
- **Every distance has its own rules** for drawing the same plan, from fewer and larger parts the further away. All of them come
  from the one plan, so that the outline stays the same.
- Nearly every tree can be unique, and only the parts and the plans take memory.

### Placing branches

The main reason for the kit: limbs must not run through each other.

- Each branch carries a rough outline of the space it fills, one for its wood and one for its leaves.
- For each spot on the trunk, try several branches, turns and scales. Keep the one that overlaps least and fills the crown's
  shape best.
- Large limbs never cross. Leaves should overlap a little, or the crown looks sparse.
- The joint is the hard part, or a branch looks stuck on: widen its base into a collar and blend it into the bark.

### Leaves

Single leaves are never drawn one by one: each costs triangles and there are thousands to a tree. They are painted once and
built up in three sizes, each made from the one before, so that a kind of tree looks the same in all of them:

| Size | What | Used for |
|---|---|---|
| Spray (`Spray`) | one twig with its leaves, 0.6 to 1.6 m | saplings, undergrowth, the ground, a few loose ones where a crown can be touched |
| Bunch (`Clump`) | some 20 to 40 varied copies of three sprays in one picture, 1.4 to 3.7 m | nearly all of a crown |
| Solid crown clump | a lumpy shape without holes, painted with bunches | far away |

- **Two sorts of bunch:** round ones seen from the front fill the crown; branch ends make its outline. About 3 of each to a kind
  (guess), turned, mirrored, scaled and tinted.
- **A bunch must not look like a flat card.** It is put on a slightly domed piece of mesh, two or three of them crossing, and lit
  as if it were part of a round crown.
- **Holes cost pixels.** The mesh is cut to the bunch's outline, not a square: a round bunch covers only about 40% of its square.

## What is drawn at which distance

| Distance | Drawn | Copies per tree (guess) |
|---|---|---|
| Near | trunk, every branch, leaves | 40 |
| Middle | trunk and large leaf clumps; no branches, the leaves hide them | 10 |
| Far | simple trunk and a few solid crown clumps | 3 |
| Very far | one shape of a set shared by all trees, then one shape for a clump of 5 to 10 trees | 1 or fewer |
| Horizon | treetop colour and bumps on the ground itself | 0 |

- **Fewer clumps have to be larger ones,** so that the crown stays equally full. Otherwise trees go thin with distance.
- **Distant leaves blur into one even green,** as the gaps in their pictures are smaller than a pixel. `farSpots` in `tree/leaf.glsl` gives them
  lighter and darker spots instead, in sizes of a few pixels, fixed to the tree. `FAR_CONTRAST` is how strong.
- **Spots of sun under a crown** come from a picture that `SunSpots` paints while loading (30 by 30 m, 1 MB), which each tree reads from another place.
  Leaves lie a dozen deep in the shadow map, so working the noise out for each cost about a millisecond a layer. The widest layer has a shader
  without spots, as it is too coarse to show them.
- **Near sprays bend in 2 and 3 pieces,** not in 5 (`SPRAY_BENDS`, `END_BENDS` in `JungleTree`): 84 triangles to a bunch and not 148, with all leaves
  still there. Saves 0.3 to 0.5 ms below the canopy.
- **Do not shorten the dissolves** to save time, though trees between two versions have most of the leaf triangles: that they are not noticed matters more.
- **Distant clumps are solid,** not pictures with holes: overlapping holes have the same pixels worked on many times, and pixels
  are what the graphics card is short of.
- **The shared shapes:** 10 to 20, stretched and tinted to the tree's height, width of crown and colour. Nobody can tell which
  tree it is at that size.
- Changes between distances dissolve, as with the rocks.
- The distances themselves are found by looking and measuring.

50 near trees, 300 in the middle and 2,000 far ones would be about 11,000 copies. All 2,000 at 40 parts would be 80,000.

### Shadows by distance

Built for the grove in the gallery: into the nearest shadow layer a tree casts with its middle version, into the other two
with its far one, however it is drawn itself. Standing in the grove that took drawing the shadows from 1.5 ms to 0.4 ms; what is
lost are the thin shadows of twigs. Vines cast up close all the same, as theirs are missed. The rest of this part is not built or measured.

Shadows cost twice: drawing the trees into the shadow pictures, and looking the shadow up for every pixel
on the screen, which is 9 reads (18 where two pictures blend) at any distance. The pictures reach 60, 300 and 1,500 m, and a
texel of the widest is about 1.5 m, so it cannot show leaves anyway.

| Distance | Trees cast | Trees receive |
|---|---|---|
| Near | wood and leaves, no twigs | full lookup |
| Middle | trunk and solid clumps | 1 read |
| Far | one solid crown, or nothing | looked up per vertex, not per pixel, which keeps the shade of hills |
| Very far | nothing | none; darker low in the crown, painted into the shape, and darker ground under forest |
## Steps

1. **One jungle tree, in a gallery world.** Suggested: a giant with a tall bare trunk, buttress roots and a wide umbrella crown.
   It has few, large limbs, which tests the placing well. Detailed enough to stand beside.
   1. A trunk and a few bare branches.
   2. Putting them together without crossing limbs, still bare, to judge the shape.
   3. Leaves.
2. **The rules for middle and far,** judged against the near tree.
3. **A dense patch, measured,** before there are many kinds. This decides whether drawing from parts holds up.
4. **Into the world:** a `Scatter` for trees, see "Something new on the ground" in [architecture.md](architecture.md).
   `ScatterRenderer` draws one copy to a thing so far and has to learn that one tree is several, with one test of whether it is
   in view for the whole tree.
5. **More kinds of trees.** To be discussed.

## If it goes wrong

| Problem | Try |
|---|---|
| Too many copies, processor busy | test groups of trees before single ones; share the work among the workers, which are mostly idle; have the graphics card lay out the parts from the plan |
| Too many triangles or copies at one distance | make whole meshes from 100 to 200 plans while loading, and use them for that distance only. A whole mesh can be simplified as one thing; parts each have a least size. About 60 MB for 150 trees (guess) |
| Too many pixels | draw trunks and solid crowns before the ground, which then costs only where it shows: measured at about a third with 70% covered. Leaves with holes last |
| Leaves cost too much | cut-out holes or the dither, never blending, so that nothing needs sorting; fewer and larger clumps; solid ones sooner |
| Shadows cost too much | simpler trees in the shadow pictures than on the screen; no small branches there |
| Trees change shape on the way in | derive the clumps from the plan's leaf outlines; a longer dissolve |
| Repeats can be seen | more branches in the kit, more bend and scale, tint |
| Trees hidden behind hills cost time | measured: hills hide at most 1% of the leaf triangles. Crowns hide more, see [gpu-plan.md](gpu-plan.md), step 4 |
| Making the plans is slow | keep them on disk (`MadeStore`), or a set of plans that trees share |
| Outlines on ridges look crude | flat pictures for lone trees against the sky |

**Shapes or flat pictures far away?** Shapes first. Flat pictures look wrong from above unless there is one for each of many
angles, and the light in them does not follow the sun. Shapes take light and shadow as they are, at 50 to 100 triangles each
(guess). Worth trying both.

## Also wanted

- **Wind** (built, see [weather](weather.md)) in the vertex shader: a slow wave over the world, times how high the vertex is on
  the tree, along the direction of the wind. The shadows have to sway with it. Parts of one tree must agree where they meet.
- **Where trees stand:** spread evenly at random (Poisson disk), then thinned out by the kind of ground, slope and height.
- Lianas, moss on bark, fallen trunks.

## Open questions

- Which kinds of trees, and which grow where? Planned in [forests.md](forests.md).
- Is the near tree good enough from parts, or do the joints show?
- One plan for every tree in the world, or a few hundred that are shared?
