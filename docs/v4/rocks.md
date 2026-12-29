# v4 Rocks

Status: **implemented**. The cliffs, mountain sides, fallen rock and boulders are copies of a few hundred meshes laid on the
smooth ground.

| Part | Where |
|---|---|
| Which rocks a world has, and their meshes | `Modules/rock` |
| Where the copies lie | `Modules/world/terrain/placement` |
| Drawing | `Instance/features/rocks`, `res/shaders/rock` |

## Catalogue

`RockCatalog` follows from the seed alone and takes no time, so rocks can be placed while their meshes are still being made.
Every rock has a size, a style (`LAYERED`, `WORN`, `COLUMNS`) and a form (`BOULDER`, `SLAB`, `TALL`, `BROKEN`, `CLUSTER`,
`FACE`, `PLATE`). A world has one lead style with twice as many rocks as either other.

| Size | Metres across | Drawn to | Placed in squares of | Kinds |
|---|---|---|---|---|
| `COLOSSAL` | 90 | 4,096 m | 1,024 m | 20 |
| `HUGE` | 36 | 4,096 m | 1,024 m | 32 |
| `LARGE` | 16 | 1,536 m | 256 m | 96 |
| `MEDIUM` | 7 | 448 m | 128 m | 96 |
| `SMALL` | 2.4 | 144 m | 64 m | 48 |

The first two `COLOSSAL` rocks of each style are plates.

**All rock is sandstone, half of it red and half white** (`WorldStones`, `StoneMap`). Each of the 21 stone textures has one of the
two colours (`StoneRecipe.Colour`: 10 red, 11 white); its cracks and pits are its own. A world has eight of them: a red one and a
white one for mountains, for sea cliffs, for dry places and for humid ones. One noise pattern (`StoneMap.TURNS`, 1,000 m) says where
which is, for ground and rocks alike. Between them the colour goes over within some tens of metres (`MIXED`), and the border wanders
(`WANDER`): next to its stone each point and each rock stores how white it is. Measured over 400 km2 of the first world: 53% red, 47% white. A stone's name is part of the
seed of its texture, so renaming one changes its cracks.
## Generator

`RockGenerator` samples a density on a grid: `RockShape` gives the big form, `RockRelief` pushes beds, blocks and cracks in and
out. `SurfaceNets` finds the surface and `Brokenness` says how broken it is at each vertex. How enclosed a vertex is was once kept too,
but it smeared into blotches between vertices that lie far apart; what is dark in hollows is now up to the textures.

**Plates** (`PlateShape`) are thin sheets of bedded rock with a flat back, about 104 m wide before scaling. Their sides sink
below the ground along a ragged outline, so that plates which overlap run into each other.

**Levels.** `RockLibrary` samples finer than it needs and lets `MeshSimplifier` bring the mesh down to the triangles of its
size (finest: 8,000 colossal, 9,000 plate, 6,000 huge, 2,000 large, 1,000 medium, 400 small). Each further level has a quarter
as many and twice the cell. Sharp edges get their own normals.

**Kept on disk.** Packed meshes are written to `worlds/<seed in hex>/made/rocks/` under the working directory and read back on
the next visit (`MadeStore` with `RockRecipe`, see [generated-data.md](generated-data.md)). A changed setting is noticed by
itself. A change to how rocks are made or packed is not: raise `RockRecipe.VERSION`.

## Placement

`RockPlacer` fills one square of one size at a time, from single points of the surface. A square follows from the seed and its
key alone. Spots lie on a jittered grid, with more of them on steep ground, and each `RockRule` decides what goes on a spot. A
rule may also lay by cells of its own.

| Rule | Puts |
|---|---|
| `SteepRule` | walls of upright rock on steep coasts, a `Formation` to each stretch of cliff, none on the treads of a stepped one; on mountains only in a `Crag`. A rock that would stand up out of the hill behind it is let down into it |
| `FlatTopRule` | broad slabs with level tops let into coastal cliffs: the hill runs out onto them and their fronts jut out |
| `MountainRule` | all rock of mountains |
| `RimRule` | broken rims and outcrops set back behind them, nothing huge |
| `RubbleRule` | fallen rock below steep ground, and where a wall runs out |
| `ShoreRule` | groups of boulders along the water |
| `ShingleRule` | heaps of boulders with smaller rocks around on gravel beaches and in the shallows before them, and single ones between |
| `StackRule` | sea stacks off some headlands |
| `FieldRule` | rare lone boulders and small groups on hills and meadows |

Medium and small rocks lie on shallow slopes only (`Spot.shallow`), whichever rule wants them.

On mountains:
- **Plates** go on steep faces, one column to a cell of `COLUMN` (115 m), one plate for each `COURSE` (78 m) of height, each turned
  to the plane of the ground under it and scaled 1.6 to 1.95. Where the ground is too rugged for that plane, each quarter gets a
  smaller one. Steep ground that no course crosses, or that faces another way than its cell, gets smaller ones as well.
- **Summits and sharp ridges** get broad rocks sunk into the crest.
- **Fallen rock** (large to small) lies only low down, in groups.
- **Crags** (`Crag`) are rare patches, about a fortieth of the steep faces, where rocks of the sea cliffs are added to all of
  the above: the same formations and flat tops, with fewer large rocks between the huge ones.

**Let down undersides** (`Dropped`). Patches of the sea cliffs are calmer than the rest: the undersides of huge and large rocks
there sink by up to 6 and 3 m onto what is below, which closes the gaps. In crags and on sheer and stepped cliffs all of them do, by 1.8 times as much. Tops and
fronts stay where they are. The placement only says by how many metres; the vertex shader moves them.

`Laying` is what the rules share: picking a kind (style changes over stretches of hundreds of metres), turning, seating and soil.

## Drawing

`RockRenderer` draws everything in one indirect multi-draw. All but its shaders, the record of a rock and the plates is in
`ScatterRenderer`, which is meant for whatever else is strewn over the ground. Each frame it looks up the squares within reach, culls every rock
against the view and picks a level by how large its cell would be on screen. An instance is 44 bytes; a negative size marks a
plate. A vertex is 20 bytes and has two normals: its own, and a broad one that is the same on both sides of a sharp edge.
The broad one decides where soil lies and which vertices are an underside, so no crack opens along an edge.

Rocks dissolve in an ordered dither of 8 × 8 pixels (`common/dither.glsl`), and all of it follows from the distance: it goes as
fast as the camera flies and stands still with it. They thin out over the last 20% of the reach (`FADE_SHARE`). A coarser level
takes over from the finer one over a stretch of 30% (`CHANGE_SHARE`), both drawn with the pixels divided between them. Only rocks
whose square arrives late appear in time, within 0.7 s.

A rock casts a shadow only while all of it is there, or the ground seen between its pixels would be dark. Between two levels the
nearer one to being whole casts for both, a little further from the sun, so that neither lies in the shadow of the other.

The rocks are bent and blended in the shaders, against the ground exactly as it is drawn (`DrawnGround`,
`common/ground.glsl`), so rocks are drawn after the terrain.

- **Ordinary rocks:** the foot flows out into the ground. Stones, and rocks on sand, shingle, water and beach cliff floors, keep
  their shape.
- **Plates:** every vertex is laid onto the ground, keeping its distance out of the plate's plane. Where the ground is gentle,
  grown over or turned away from the plate, the front goes under it. That is settled once, when the plate is placed, from the
  finest ground (`PlateLie`, a grid of 32 × 32 points for each plate), and every level of detail and the shadows use it: a plate
  shows the same parts at any distance. Only its height follows the ground as drawn. It has to change slowly against the size of a
  plate's triangles: where one corner stands out and the next is sunk, the rock is torn into shards.
- **Calm areas:** plates flatten most of their relief in wide patches of the world, so that large faces read as one piece.
- **Meeting the ground** (`rock/fragment.glsl`): ground material comes a ragged way up a rock, coloured and lit by the same code
  as the terrain (`common/landscape.glsl`); soil lies on ledges and tops; rock darkens near the ground.
- **Chips** (`rockDetail` in `common/rock.glsl`, shared with bare ground): steep surfaces are broken into small flat faces, with
  thin sheets and cracks close by. They come in patches, with quiet surface between, and fade with distance.

- **Colours** (`common/sandstone.glsl`) follow from the place in the world, so beds run on from ground to rock and nothing repeats;
  the texture only tears their edges. Just above the sea rock is wet and dark (`common/wetrock.glsl`): up to about 1 m on a calm coast and
up to 11 m where the waves are roughest. It asks the same `roughness` as the waves do (`common/roughsea.glsl`), and counts less where no open water lies before the shore.
  - **Red**: pale cream and grey, some ochre beds, a faint red tint in places, a few thin rust streaks along the beds, rust and dark
    ones down walls. Light and shade after photographs of Chiribiquete. More red (streaks between most beds, strong washes) was tried
    and not wanted.
  - **White**: a warm white with a breath of rose along some beds (`WHITE_LIGHT`, `WHITE_ROSE`). It took the place of the pale grey and
    the blue slate, which looked too blue, most of all in shade.
  - Weathering of the white (patches of other tones, streaks of water, pale tops) was tried on the old grey and not wanted.
- **Where two stones meet** (`groundRock` in `common/landscape.glsl`): the ground says its stone at its cells only, so each pixel looks
  a little aside (`ROCK_STRAY`) and takes the one that weighs most there, both within a narrow seam (`ROCK_SEAM`). Taking the
  stone of the triangle instead showed the cells as steps. Plates do the same as the ground.
- **Relief** (`common/stone.glsl`): the large texture is drawn steeper than it is, or its shape is lost some way off. Darkening its hollows
  as well was tried: from afar they repeat as a pattern of spots.

## Constants to turn for the look

In `res/shaders/common/stone.glsl` (no rebuild of the meshes needed):

| Constant | Now | Turns |
|---|---|---|
| `STONE_RELIEF` | 1.45 | how strong the relief is from some way off |

In `res/shaders/common/sandstone.glsl`: the colours (`SAND_CREAM`, `SAND_RUST`, …) and how strong each part is:

| Constant | Now | Turns |
|---|---|---|
| `SAND_RED` | 0.75 | how red the thin streaks are |
| `SAND_RARE` | 0.48, 0.66 | how rare those along the beds are; higher is fewer |
| `SAND_TINT` | 0.25 | how strong the red tint of whole beds is |
| `SAND_LEVEL` | 0.40 | how rosy level ground is |
| `SAND_RUNS` | 0.50 | how strong the dark streaks down a wall are |

In `res/shaders/rock/instanced.glsl` (no rebuild of the meshes needed):

| Constant | Now | Turns |
|---|---|---|
| `CALM` | 0.28 | share of its relief a plate keeps where calm; 1 is no calm areas |
| `UNDERSIDE` | 0.15, 0.8 | how far down a surface has to face to be let down, not at all and fully |
| `TUCKED` | 0.35 | metres that an underside goes inwards for each metre down |
| `BAND` | 0.2 | how high ground flows up a rock, as a share of its size (at most `BAND_MOST`, 8 m) |

In the Java code:

| Constant | Where | Turns |
|---|---|---|
| `COLUMN`, `COURSE` | `MountainRule` | spacing of plates: smaller is denser and costs more |
| `SMALLEST_PLATE`, `LARGEST_PLATE` | `MountainRule` | scale of a plate |
| `PATCH`, `FROM`, `FULL` | `Dropped` | size and share of the calm patches of sea cliffs |
| `HUGE`, `LARGE`, `CRAG` | `Dropped` | metres that undersides are let down, and the factor in crags and on sheer and stepped cliffs |
| `ABOVE_HILL` | `SteepRule` | how far a rock of a coast may stand above the hill behind it, in half heights of the rock |
| `SIZE`, `FROM` | `Crag` | size and share of the crags; a higher `FROM` makes them fewer and smaller |
| `BEFORE_PLATES`, `CRAG_LARGE` | `SteepRule` | how far crags stand out, and how many of the smaller rocks they have |
| `SOIL_FROM`, `SOIL_WHOLE` | `PlateLie` | 44, 56 degrees: on soil, gentler than the first a plate is out of sight, from the second it stands out fully |
| `ROCK_FROM`, `ROCK_WHOLE` | `PlateLie` | 26, 35 degrees: the same on bare rock |
| `metres`, `spacing`, `reach` | `RockSize` | size of rocks, how close they lie, how far they show |

Chips are `CHIP_*` and `SHEET_*` in `common/rock.glsl`.

## Looking at rocks

F3 opens the rock gallery.
