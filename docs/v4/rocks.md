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

`RockCharacter` gives a world two stones: a pale grey for arid places and a slate for humid ones. The shader mixes them by the
dampness of the climate, so ground and rocks change together.

## Generator

`RockGenerator` samples a density on a grid: `RockShape` gives the big form, `RockRelief` pushes beds, blocks and cracks in and
out. `SurfaceNets` finds the surface and `Openness` says how enclosed each vertex is.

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
| `SteepRule` | walls of upright rock on steep coasts, outcrops along gentler banks; not on mountains |
| `MountainRule` | all rock of mountains |
| `RimRule` | broken rims and outcrops set back behind them |
| `RubbleRule` | fallen rock below steep ground, and where a wall runs out |
| `ShoreRule` | groups of boulders along the water |
| `StackRule` | sea stacks off some headlands |
| `FieldRule` | rare lone boulders and small groups on hills and meadows |

On mountains:
- **Plates** go on steep faces, one column to a cell of `COLUMN` (85 m), one plate for each `COURSE` (58 m) of height, each turned
  to the plane of the ground under it and scaled 1.6 to 1.95. Where the ground is too rugged for that plane, a smaller one is tried.
- **Summits and sharp ridges** get broad rocks sunk into the crest.
- **Fallen rock** (large to small) lies only low down, in groups.

`Laying` is what the rules share: picking a kind (style changes over stretches of hundreds of metres), turning, seating and soil.

## Drawing

`RockRenderer` draws everything in one indirect multi-draw. Each frame it looks up the squares within reach, culls every rock
against the view, picks a level by how large its cell would be on screen, and dithers away the last 15% of the reach. An
instance is 40 bytes; a negative size marks a plate.

The rocks are bent and blended in the shaders, against the ground exactly as it is drawn (`DrawnGround`,
`common/ground.glsl`), so rocks are drawn after the terrain.

- **Ordinary rocks:** the foot flows out into the ground. Stones, and rocks on sand, shingle, water and beach cliff floors, keep
  their shape.
- **Plates:** every vertex is laid onto the ground, keeping its distance out of the plate's plane. Where the ground is gentle the
  front goes under it, so the clad area follows the shape of the mountain.
- **Calm areas:** plates flatten most of their relief in wide patches of the world, and part of it far away, so that large faces
  read as one piece.
- **Meeting the ground** (`rock/fragment.glsl`): ground material comes a ragged way up a rock, coloured and lit by the same code
  as the terrain (`common/landscape.glsl`); soil lies on ledges and tops; rock darkens near the ground.
- **Chips** (`rockDetail` in `common/rock.glsl`, shared with bare ground): steep surfaces are broken into small flat faces, with
  thin sheets and cracks close by. They come in patches, with quiet surface between, and fade with distance.

## Constants to turn for the look

In `res/shaders/rock/instanced.glsl` (no rebuild of the meshes needed):

| Constant | Now | Turns |
|---|---|---|
| `CALM` | 0.28 | share of its relief a plate keeps where calm; 1 is no calm areas |
| `CALM_FAR` | 0.55 | share left far away |
| `BAND` | 0.2 | how high ground flows up a rock, as a share of its size (at most `BAND_MOST`, 8 m) |
| `CLAD_FROM` | 42 degrees | gentler than this a plate is out of sight |
| `CLAD_WHOLE` | 52 degrees | from this steep it stands out fully |

In the Java code:

| Constant | Where | Turns |
|---|---|---|
| `COLUMN`, `COURSE` | `MountainRule` | spacing of plates: smaller is denser and costs more |
| `SMALLEST_PLATE`, `LARGEST_PLATE` | `MountainRule` | scale of a plate |
| `metres`, `spacing`, `reach` | `RockSize` | size of rocks, how close they lie, how far they show |

Chips are `CHIP_*` and `SHEET_*` in `common/rock.glsl`.

## Looking at rocks

F3 opens the rock gallery.
