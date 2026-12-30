# Accents: bushes, moss, dead wood

What dresses the land between the grass and the trees. Status: they stand in the **shrub gallery (F10)** and, first version, in
all biomes of the overworld. 66 kinds of three variants each, with 45 pictures; the meshes take 26 MB, and all beds together hold 7.1 million
triangles.

## Kinds

An `Accent` has a sort, the biomes it grows in, dry or wet ground or both, how warm it likes it, and three variants. Each sort has
a class of its own in `Modules/accent` with all of its kinds and the pictures they use:

| Sort | Class | Times life size | Triangles, at most |
|---|---|---|---|
| Moss and other low covers | `Mosses` | 3 | 3,000 |
| Undergrowth | `Undergrowth` | 3.6 | 3,500 |
| Dead wood | `Deadwood` | 2.2 | 3,500 |
| Low thicket | `Thickets` | 4 | 6,500 |
| Dry shrub | `DryShrubs` | 4 | 6,500 |
| Big bush | `Bushes` | 4 | 7,000 |

They are described in the metres of life. Grass in the worlds is four times as large as in life and trees are twice, so the size of
each sort is one number, in `Accent.Sort`.

The warmth is only written down and shown on screen. The worlds know how wet a place is but not how warm; the biome has to
stand for it until they do.

## How one is made

`Maker` is the toolkit: wood that grows and forks, pictures on bent pieces, crowns full of leaves, lumps, mats, turned solids, logs.
Everything ends up in one mesh whose vertices say what they are covered with (`Skin`), so a bush with its wood and leaves is one
draw, and later one kind of `ScatterRenderer`, as a coral is. Meshes are made anew at every start, in a few milliseconds each.

A `Picture` is painted once and kept in `worlds/shared/made/accents`. **Raise its version when its painter changes**, or the old one
stays. The barks are those of the trees. Moss is no picture: the shader makes it from noise, and puts it on wood and stones too.

A new kind is one more entry in `ALL` of its class; the gallery finds a place for it by itself.

## Gallery

An avenue with a slot for every biome from the beach (left) to the cloud forest (right). On one side its dry ground, on the
other the wet. Next to the avenue all kinds stand in rows, the lowest in front, their three variants side by side; behind them
they are strewn about in the biome's grass. Kinds that grow on both grounds look parched on the dry one and lush on the wet.

## In the worlds

`AccentPlacer` is a `Scatter`, drawn by `AccentRenderer`. **How many stand in a square of each size, by biome, is one table,
`AccentPlacer.count`**: large ones (big bushes) to 256 m squares, seen 1,200 m far; middle ones (thickets, dry shrubs, dead wood) to
128 m, 500 m far; small ones (undergrowth, moss) to 64 m, 160 m far and without shadows. It is set so that a view adds some 100,000 to
200,000 vertices, shadows not counted.

They come in groups that all sizes share, and in every 60 m or so one kind of a size is more common. A few kinds belong in one place
(`Accent.Place`): the strand, the waterside, or bent alike by the wind. Nothing stands in rocks; tree trunks are not looked at.

**Open sand and gravel** of beaches and dunes has a short list of its own, `Accent.OnSand`, whatever biomes a kind names: dry wood
(bleached log, stick pile, dead shrub, tumbleweed), bramble and thorn tangle, saltbush and beach heather; sea grape and beach morning
glory seldom, and only from 60 m off the sea (`FAR_BACK`, `SELDOM`). Driftwood and seaweed lie along the strand as before, lichened stones
only on gravel. All other bushes looked wrong on a beach and are not wanted there. On dunes they stand only in the patches of coast grass,
which `GrassPatches` finds by the same sums as the shader (`patchField` in `grass/noise.glsl`): **change both together**. The gallery still
shows every kind that names the beach.

**Levels of detail** are cut from the finished mesh by `AccentMesh`: fewer rows and columns, no thin wood, fewer and larger cards. Undersides of leaves in a colour of their own (calathea) are only in the finest. A
bush of 5,000 vertices goes down to about 1,900, 500, 200 and 90.

## Still to do

- By how lush it is and the light under trees; near the sea first low plants, then shrubs, then forest.
- The barks are on the graphics card twice, for these and for the trees.
