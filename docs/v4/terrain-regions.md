# v4 Terrain Regions

Status: **implemented** in `src/Ross/Modules/world/terrain/`. Sections marked "planned" describe later steps of
[architecture.md](architecture.md).

The world is endless and warm: sea cliffs, beaches, reefs, jungle, mountains. The rules come from the terrain generation spec.
One world unit is one metre.

## The pipeline

`TerrainPipeline` is the place to start reading: its constructor lists every step in order.

| Stage | Question it answers | Makes | Runs | Per LOD level? |
|---|---|---|---|---|
| 1. Region | *What* is here? Coast, cliffs, biomes, depth | `Region` | worker, about 240 ms | no, shared by all |
| 2. Surface | What *shape and colour* is it exactly? | height, soil and rock at a point | inside stage 3 | yes |
| 3. Tile | Which points do we need? | `TerrainTile` | worker, up to 8 ms | yes |
| 4. Stream | What is needed *now*? | jobs, and the `TerrainStore` | update thread | all levels |
| 5. Draw | How does it reach the screen? | rings, shader | render thread | one ring each |

Where a new feature goes:
- It has to look *around* itself (distances, flow, spreading): a `RegionPass`, stage 1.
- It only needs its own spot: a `SurfaceLayer`, stage 2.
- Rivers need both: a pass for their course, a layer to cut the bed, between mountains and cliffs.

Rules:
- Each stage has its own package: `region`, `surface`, `tile`, `stream`; stage 5 is `Instance/features/terrain`. `noise` holds the tools
  they share and knows no terrain rules.
- A stage uses only earlier ones, and only stage 5 touches OpenGL. `TerrainPipeline` sits between tile and stream.
- Passes and layers hold no state, because workers share them. Scratch space goes in `RegionWork` or `SurfacePoint`.

## Why two levels

What a cell is depends on land up to 3.6 km away. Water depth depends on the nearest shore, which depends on whether that shore is a
cliff, which depends on land further along. A small tile cannot work that out alone.

```
Region (8,192 m, 16 m cells)    what the terrain is     about 3 MB
   -> Tile (64 x 64 samples)    its exact surface       `Surface` fills it
      -> Rings on the GPU       what is drawn           copied from tiles
```

Cell `i` lies at exactly `16 * i` metres.

## How a region is computed

`RegionGenerator` runs the passes over a `RegionWork`, an area with 225 extra cells on every side, then keeps the middle.

| Pass | Fills in |
|---|---|
| `CoastPass` | land and water, shore distance, share of water nearby, humidity, which coast can be green |
| `CliffPass` | where coastal cliffs start, how far they spread, sea cliff or beach cliff; `coastCliff`, which carries on under beach and water |
| `BiomePass` | biomes, wetness, rough height, mountains added to the cliff strength |
| `DepthPass` | water depth, and coral, which raises the sea floor to 2 m |

`LandRules` holds the rules that need only a position and a shore distance. They work at any grid spacing, so the river maps can use them too.
A region takes about 240 ms on one worker of the cloud machine, over half of it finding the coast. With all four cores busy making
regions it is about 550 ms each.

## Rules for changing it

Regions are computed separately and must fit together exactly:
- Take positions from `RegionWork.worldX` and `worldZ` only.
- Never add up decimals across cells: the total would depend on where the region starts. Use whole numbers, as `GridDistance` does.
- Settle equal distances by world position.
- If a rule looks further than before, check that `PADDING` still covers the longest chain of lookups.
- Add noise layers at the end of `NoiseLayer`. Any other order changes every world.
- Limits such as `humidity < 0.27` only mean something for noise with a standard deviation of 0.537. Do not change `HashNoise.SCALE`.

`RegionTest` catches the first four.

## The surface

`Surface.fill` works out height and soil colour at any point, by running these layers on it:

| Layer | Does |
|---|---|
| `HillLayer` | hills, flatter near the sea |
| `MountainLayer` | ridges as chains of summits, side ridges and gullies on top |
| `SeaFloorLayer` | the sea bed and reefs, where there is no land |
| `CliffLayer` | the banks of the coastal cliffs, and where rock is bare |
| `SoilLayer` | colour, from biome, height and cliffs |

Tiles of one level always meet: the result does not depend on which tile asks. `SurfaceTest` checks that.

### Detail per level

Each level computes its own version of the ground, with nothing in it finer than its points can show. A 3 m wall between points 16 m
apart would be hit or missed by chance, which looks like saw teeth. Smoothing afterwards is too late: the teeth are in the data by then.

`Detail` is made from the spacing, and every noise and layer asks it:

| Question | Answer |
|---|---|
| How much of a feature this size still shows? | all of it from 4 points across, nothing below 2 |
| How wide must a wall be? | at least 2 points |
| How round is a crest? | about 3 points |

- Whatever fades must fade to its **average**, not to zero, or cliffs and mountains shrink with distance.
- A new layer has to use `Detail` for anything finer than about 128 m.
- Physics and placing props must always use level 0. The other levels differ from it by metres near cliffs.

Computing a place once per level costs little: every tile has 64 x 64 points, and each level up covers four times the ground. All levels
together are at most a third more work than the finest alone.

**The grid only carries shapes it can hold.** A height grid cannot show a wall or a sharp edge without turning it into
saw teeth, and has one height per spot. So the ground is smooth at 1 m, at most about 70 degrees but for small spots,
with rounded crests. Rocks placed on it are to make the cliffs, the rubble and everything else finer than about 40 m.
`SurfaceProbe`, from `Surface.probe`, tells whoever places them about single points.

**Cliffs** (`CliffLayer`) are a line, not a height to blend: 16 m cells would turn them into a ramp. Each point gets its
distance behind the foot of the cliff. In front of it nothing is raised; behind it rises an S-shaped bank with a rounded
foot and rim.
- The line runs at the water for sea cliffs, at the back of the beach for beach cliffs, and curves from one to the other.
- Four characters change gradually along the coast: sheer, ribbed, stepped with two ledges, craggy slope.
- Height goes up to 78 m, less on craggy slopes and where the cliff runs out. Headlands, buttresses, ribs and gullies
  shape the line, and the top stands higher or lower from block to block.
- The shore distance and cliff strength are splines over the cells, or every cell border would fold the bank.

**Shapes come from `RockNoise`**, whose edges are as sharp as points can hold:

| Noise | Shape | Used for |
|---|---|---|
| `crease` | `1 - abs(n)` with a rounded crest; small ones sit mostly on big ones | ribs, gullies, mountain ridges and spurs |
| `blocks` | irregular blocks that slope into each other | headlands, buttresses |

To tune cliffs, change the numbers in `CliffLayer`: each idea is one short method. Colours are in `Palette`; the colour
of rock is in `res/shaders/common/rock.glsl`.

## Rocks

The sixth stage of the pipeline, in `world/terrain/placement/`. `RockPlacer` puts copies of the world's rocks (`RockCatalog`)
on one square of ground at a time, one size at a time, from single points of the surface. A square follows from the seed
and its key alone, so it can be made on any worker, dropped and made again. `TerrainStreamer` asks for the squares within
each size's reach, and `RockFeature` draws them instanced.

Spots lie on a jittered grid, closer together by area where the ground is steep. Each rule decides for itself what goes
on a spot:

| Rule | Puts |
|---|---|
| `SteepRule` | walls of upright rock on steep coasts, outcrops along gentler banks |
| `MountainRule` | all rock of mountains: a skin of plates over the steep faces, which the shader bends onto the ground, deep rocks on summits and ridges, fallen rock only low down |
| `RimRule` | broken rims and outcrops set back behind them |
| `RubbleRule` | fallen rock below steep ground, and where a wall runs out |
| `ShoreRule` | groups of boulders along the water |
| `StackRule` | sea stacks off some headlands |
| `FieldRule` | rare lone boulders and small groups on hills |

Bare rock in the ground itself is the surface's decision (`CliffLayer` on coasts, `MountainLayer` on steep slopes and
crests), and the terrain fragment shader draws it.

## Looking at a world

```
java Ross.tools.RegionMap <seed> <km> <out.png> [centreKmX centreKmZ]
```

Draws a map, and compares its averages with the spec's. Use 20 km or more; smaller maps vary too much.

## Where the spec left room

| Question | Choice |
|---|---|
| Where is the shelf width worked out? | At the nearest land cell, noise and nearby water included |
| Which coastal cells count as cliff top, and so are not sand? | Sea cliff cells. Beach cliffs only exist where the coast is green already |
| Distance over land | Steps of 10 straight and 14 diagonal, at most 8% off |

**Land share:** the spec lists 52% from four maps. Its coastline formula averages 55.6% over 400 maps of 20 km, and one map varies by 3%.

## Rivers, ponds and lakes (planned, step 7)

Each region gets one small drainage map on 64 m cells, from noise and shore distance only. It covers the region, a 4,096 m tracing margin, and
another 2,688 m so that shore distance is right.

1. Routing height is the spec's, without the cliff term `45 * strength`. Source scores leave it out too.
2. Flood inward from the water. Land on the map's edge also starts a flood, marked unproven. Settle ties by world cell order.
3. Pick sources from ponds found on this grid, not from the 16 m biomes, in the region plus a 900 m rim.
4. Drop a river whose source ends up unproven. Rivers may run up to 4 km past their own region.
5. Each region reads its own map and its 8 neighbours'. Where two rivers meet they follow the same directions, so they merge exactly.
6. Smooth each point using only cells downstream of it, or lines shift where rivers join.
7. Trim each river at the first water cell on the 16 m grid. Usually 16 m, at most about 400 m.

In the prototype a map takes about 50 ms (C, one core), and 64 regions matched one large map exactly. Lake outlines at 16 m are untested.
