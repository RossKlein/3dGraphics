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
| 2. Surface | What *shape and colour* is it exactly? | height, kind of ground, rock, dampness and distance to the water at a point | inside stages 3 and 4 | yes |
| 3. Tile | Which points do we need? | `TerrainTile` | worker, up to 8 ms | yes |
| 4. Scatter | What *lies on* the ground? | a `Square` of each `Layer`; of rocks a `RockTile` | worker | no, one per layer |
| 5. Stream | What is needed *now*? | jobs, and the `TerrainStore` | update thread | all levels |
| 6. Draw | How does it reach the screen? | rings and rocks | render thread | one ring each |

Where a new feature goes:
- It has to look *around* itself (distances, flow, spreading): a `RegionPass`, stage 1.
- It only needs its own spot: a `SurfaceLayer`, stage 2.
- A new reason for rocks to lie somewhere: a `RockRule`, stage 4.
- Something else to be strewn over the ground: a `Scatter`, stage 4. See "Something new on the ground" in
  [architecture.md](architecture.md).
- Water needs both: `RiverCourses` and `WaterCourses` find where it runs once a region is done, `RiverLayer` and `WaterLayer` cut the beds.

Rules:
- Each stage has its own package: `region`, `surface`, `tile`, `placement`, `stream`; stage 6 is `Instance/features/terrain` and
  `features/rocks`. `noise` holds the tools they share and knows no terrain rules.
- A stage uses only earlier ones, and only stage 6 touches OpenGL. `TerrainPipeline` holds stages 1 to 4.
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
| `SwellPass` | where the waves at the shore go, and how much open water they come over, see [water.md](water.md) |
| `RoughPass` | after the cliffs: where high land makes the sea rough, see [water.md](water.md) |
| `CliffPass` | where coastal cliffs start, how far they spread, sea cliff or beach cliff; `coastCliff`, which carries on under beach and water |
| `BiomePass` | biomes, wetness, rough height, mountains added to the cliff strength |
| `DepthPass` | water depth: a shelf 15-32 m deep at its end, then a drop to 110-450 m; and where reefs are, which raises the sea floor by up to 10 m. Depths are averaged over 5 x 5 cells, twice, and blended by a spline (`RegionPatch.depth`), or cells and the flat facets of the shore distance show as diamonds on the bed |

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

`Surface.fill` works out height, kind of ground and dampness at any point, by running these layers on it:

| Layer | Does |
|---|---|
| `HillLayer` | hills, flatter near the sea |
| `MountainLayer` | mountains: ridges and summits cut into flat faces, and where they are bare rock |
| `SeaFloorLayer` | the swells of the sea bed and the humps that reefs stand on, where there is no land; the corals themselves are placed, see [corals.md](corals.md) |
| `CliffLayer` | the banks of the coastal cliffs, and where rock is bare |
| `SoilLayer` | the kind of ground (`GroundType`), from biome, height and cliffs, and dampness |
| `DuneLayer` | dunes on sand and on coast grass that is on no sea cliff |
| `RiverLayer` | valleys, rivers, lakes, estuaries and deltas, and greener ground beside them |
| `WaterLayer` | the beds and banks of streams and ponds, and how high the water stands |
| `LushLayer` | how well things grow, from climate, sea and fresh water: see [grass.md](grass.md) |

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
with rounded crests. [Rocks](rocks.md) placed on it make the cliffs, the rubble and most that is finer than about 40 m.
`SurfaceProbe`, from `Surface.probe`, tells whoever places them about single points.

**Mountains** (`MountainLayer`, `MountainFacets`). A smooth mass of ridges, spurs, gullies and summits is read only at the
scattered corners of a lattice 120 m apart, and is flat between them. Corners move uphill, so crests become edges, and are held
to a greatest steepness. A second lattice, 46 m apart, breaks up the steep faces. A spline rounds the edges where the points are
close enough to show it. No mountain stands within 450 m of the coast, only its tableland, see the tall cliffs below. Rock is bare from about 34 to 39 degrees of face slope,
and on gentler slopes high up. Where the ground within some 25 m is gentle on the whole, neither height counts nor those angles:
soil reaches 11 degrees steeper (`SPREAD`, `GENTLE_ALL`, `GENTLE_NONE`), so grass spreads from level tops over their shoulders while
walls stay bare.

**Character of mountains** (`MountainFeatures`), cut into the faces afterwards, each where its own noise has it, and only from
45 m above the foot: nearly level shelves, ledges that climb across a face, clefts along lines of a noise, and perches (small flat
tops over a sheer drop, at most one to a cell of 150 m). Soil lies on the flat parts. Edges are rounder the further apart the
points are.

**Cliffs** (`CliffLayer`) are a line, not a height to blend: 16 m cells would turn them into a ramp. Each point gets its
distance behind the foot of the cliff. In front of it nothing is raised; behind it rises an S-shaped bank with a rounded
foot and rim.
- The line runs at the water for sea cliffs, at the back of the beach for beach cliffs, and curves from one to the other.
- Four characters change along the coast, each quite soon into the next: sheer, ribbed, stepped, craggy slope. The two treads of a stepped cliff
  are 13 to 36 m wide on a high one, each of its own width, and things grow on them.
- **Tall cliffs** are a fifth. No mountain itself stands within 450 m of the coast, but where one would reach it, it is cut down there to a flat
  tableland of some 125 m (`LandRules.tableland`), which ends in a sheer wall behind a beach of 4 to 40 m. Only coasts with 600 m of land behind
  them have it (`Region.backed`, by the way over land), so small islands do not.
- Height goes up to 78 m, less on craggy slopes and where the cliff runs out. Headlands, buttresses, ribs and gullies
  shape the line, and the top stands higher or lower from block to block.
- The shore distance and cliff strength are splines over the cells, or every cell border would fold the bank.

**Shapes come from `RockNoise`**, whose edges are as sharp as points can hold:

| Noise | Shape | Used for |
|---|---|---|
| `crease` | `1 - abs(n)` with a rounded crest; small ones sit mostly on big ones | ribs, gullies, mountain ridges and spurs |
| `blocks` | irregular blocks that slope into each other | headlands, buttresses |

To tune cliffs, change the numbers in `CliffLayer`: each idea is one short method. The kinds of ground, with their colours and pieces, are in `GroundType`; `common/soil.glsl` draws them per pixel. The
stones of a world are in `WorldStones`, where each of them is in `StoneMap`, and their two colours in `res/shaders/common/sandstone.glsl`.

## Soil

`common/soil.glsl` draws the ground per pixel, for the terrain and for the soil on rocks alike.

**Where two kinds meet.** `soilMeeting` is the one place that says how:

| Pair | Near | Far |
|---|---|---|
| sand and sand | an even fade | the same |
| sand, gravel, shingle | the stones lie scattered in clumps | an even fade |
| mud and sand or shingle | a fade of some 30 m in damp patches, only near the level of the sea (`soilMudOut`): higher up mud lies in narrow strips | an even fade |
| anything that grows | single blades in the colour of their own grass, on an even fade | an even fade |
| soil and stone | the soil fades out over the stone, whose own edge stays | the same |

There is no noise on a border seen from far: it made the land look blotched.

**Dunes**, the low coast behind the beach, are of the same sand: see [grass.md](grass.md).
`DuneLayer` raises them, on beaches too, from 22 m off the sea and fully from 62 m. Noise 380 m broad says which stretches have them
and which are flat. Ridges along the shore are mixed with hills, up to 11 m high; few slopes are steeper than the 30 degrees or so that loose sand holds.
They come after `SoilLayer`, so that a high dune does not turn to grass, and before the rivers, which cut through them. Wind has no part in them yet: it is to
decide which way they run and which side is steep. **Sand** follows the water. A tile says how far each point is from the coast (`TerrainTile.shore`, to 255 m), and a region which
way the water is. Sand is dark and wet at the water, then has ripples parallel to it that fade out inland. Three made textures
(`Modules/soil`: washed, shells, loose) of 8 x 8 m lie over it in patches at 60%, so that the ripples show through; washed ones
near the water, shells further up. They are the same in all worlds and kept once, in `worlds/shared/made/`.

**Jungle and swamp floors** are dead leaves with some yellowish moss, not flecks (`soilLitter`, `GroundType.litter`). Two more of those textures, painted by
`Litter`: whole leaves, and leaves that have all but become earth, which lie in patches over 28% of the jungle and 70% of the swamp. They are drawn four times
as large as they were painted (`LITTER_LARGER`), turned another way every 38 m, and where two of them meet the higher leaf hides the lower. The moss is
noise, not painted: the second colour of the ground and its share, and leaves stick out of it. From 840 to 2,280 m off, where the trees end, the floor
turns into the green of the forest. Cloud forest and light canopy are flecks as before.

## Rocks

Whatever fails to be made is tried again after 1 s and then after 5 s, and then given up with a line on the console.

Stage 4 has its own page: [rocks.md](rocks.md). `TerrainStreamer` asks for the squares within each size's reach.

Bare rock in the ground itself is the surface's decision (`CliffLayer` on coasts, `MountainLayer` on mountains), and the
terrain fragment shader draws it with the same code the rocks blend into (`common/landscape.glsl`).

## Looking at a world

```
java Ross.tools.RegionMap <seed> <km> <out.png> [centreKmX centreKmZ]
```

In the game, M changes the size of the same map (`MinimapFeature`); both take their colours from `MapPainter`.

Draws a map, and compares its averages with the spec's. Use 20 km or more; smaller maps vary too much.

## Where the spec left room

| Question | Choice |
|---|---|
| Where is the shelf width worked out? | At the nearest land cell, noise and nearby water included |
| Which coastal cells count as cliff top, and so are not sand? | Sea cliff cells. Beach cliffs only exist where the coast is green already |
| Distance over land | Steps of 10 straight and 14 diagonal, at most 8% off |

**Mountains:** half as much land as the spec has, by choice: about 6% instead of 12%, so 15% of the land has any cliff strength and
not 20%. `RISING` and `SUMMIT` in `LandRules` set it. Coasts and the height of the highest summits are as the spec has them.

**Land share:** the spec lists 52% from four maps. Its coastline formula averages 55.6% over 400 maps of 20 km, and one map varies by 3%.

## Rivers, lakes and mouths

Rivers cross the borders of regions. Each region has a small `DrainageMap`, on cells of 64 m, of itself and 4 km around it, made from
noise and shore distance only. `RiverCourses` reads a region's own map and those of its 8 neighbours, so both sides of a border find the
same river. A map takes some 100 ms and the last 64 are kept.

1. The ground is that of `HillLayer`, plus a rough height for mountains. It is flooded inward from the sea; ties are settled by position.
   Land at the map's edge starts a flood too, marked unproven, and a source that ends in one is dropped.
2. Each source is followed to the sea. Width grows with the way and with every river that joins.
3. A point's place depends only on cells downstream, so rivers that share a stretch have the same line.
4. The level only falls. In a lake it is the lake's. Above the foot of a mountain a river is not shown; streams run there.
5. **`RiverLayer`** cuts a valley 150 m to each side: a nearly level strip by the water, then slopes that get steeper. Banks are greener.

**Mouths** (`RiverCourses.end`), by chance, weighed by the place:

| Mouth | More likely where | Shape |
|---|---|---|
| Plain | always possible, and where a delta finds no room | runs straight out |
| Estuary | the coast is sheltered, rocky, or drops away fast | opens like a funnel to 3 or 4 times its width, level with the sea, between mudflats |
| Delta | the river is large, the shelf wide, the land behind flat | a small fan of grass, at most 270 m long, with a net of channels that part and meet again |

**A delta's net** is made in 6 steps from the river to the sea, each shorter than the last by a fifth, with more forks in each. Every fork
leads to one or more of the next step, and some neighbours meet again, which leaves islands. The water is shared out by chance and the width
follows the share, so a few channels stay large and most end 2 to 4 m wide. The channels lie in `Waters.arms`, apart from the rivers, as
they have low banks and no valleys. The fan opens only as far to each side as there is sea.

A delta needs open sea before it and no other river joining just above. Over 81 regions the most common end is plain, then estuary; deltas are rare.

## Slow and fast water

At a bend water is slow at the inside and fast at the outside. `Waters.Builder.bend` works out once for every piece of a river or
stream how sharply it turns, from the pieces before and after it, taken a little further up as water swings on. `Waters.At.turn` is
then -1 at the slow inside to 1 at the fast outside, and 0 in the middle, on straights, in lakes and in estuaries.
What reads it:

| What | Slow inside | Fast outside |
|---|---|---|
| Bed (`RiverLayer`, `WaterLayer`) | up to half as deep, slopes gently | up to 45% deeper, deep close to the bank |
| Bank | a bar that hardly rises, about as wide as half the river at most | cut steep, 1 to 4.5 m high; a wall of up to 18 m where the land lies high above |
| Ground | gravel, mud in the water and in places | no gravel strip |
| Rocks (`RiverRule`) | many small ones, some in the water | large ones along the bank and at its foot |
| Speed (`Waters.At.flowX`) | down to 0.15 of the middle's | up to 1.9 times it, so ripples come by themselves |
| Reeds (`grass/place.glsl`) | out into the water | none |

Reeds ask only for the speed in the water texture, so lakes and ponds count as slow. They stand in up to 2 m of water. Parts of a
lake's shore have a shelf of 1.3 m of water some 26 m wide for them, others drop off at once. An estuary is as broad as a lake and
loses nine tenths of its speed away from the open sea (`RiverLayer.SLACK`), so it has shelves and reeds too.

**Rivers lie in the ground.** The level of a stretch is 2.5 m below the lowest ground under its line and up to 45 m beside it
(`RiverCourses.lowest`), not below that of its cell of 64 m, or the river would stand above the land behind a rim.

**Gravel beaches.** `BiomePass` decides which beaches are of gravel (`SHINGLY`: raise it for fewer), and `DepthPass` carries that on over
the sea floor before them and to the foot of some coastal cliffs (`Region.SHINGLE`). `SoilLayer` lays it with frayed ends, 22 to 70 m wide on land
(`BELT`) and down to 2 to 7 m of water (`SHALLOWS`); behind it is sand with dune grass. The shader (`soilPebbles`) draws pebbles, three sizes of
cobbles in drifts, and a faint dusting of sand (`GroundType.SANDY`; patches of sand looked like stains); stones by the water are dark and wet. Real rocks come from `ShingleRule`.

**Beds.** The kinds of ground are drawn from points 4 m apart, too far for the gravel of a stream. So the shader lays the bed itself, by the depth of
fresh water at the pixel (`soilUnder`, `soilBed` in `soil.glsl`): silt, stones and dead leaves, of its own for each kind of ground
(`GroundType.bed`). Mud, shingle and the sea bed stay as they are.

## Streams and ponds

`WaterCourses` finds these last, in about 0.1 s, on the ground with its rivers. The region carries them (`Region.waters`).

1. The ground is read every 32 m. From the sea and the rivers upwards, each point is given the lowest way out.
2. Water stays in hollows deeper than 5 m and makes a pond there. Shallower ones it cuts through.
3. Rain is added up downhill, more of it in wet biomes. From about 0.16 km² of wet land on it is a stream. It widens all the way: a few metres far inland, 20 to 38 m where it ends.
   It has to spring in forest, narrow, and end in a river, a lake or the sea. Short ones are left out: under 450 m, 800 m to the sea, 300 m as a branch.
4. The level only ever falls, and lies 0.45 m under the lowest ground beside it, down to that of the river it joins.
5. Some slow stretches widen to ponds. Others lie by themselves, by the chances and sizes in the table below.

- **`WaterLayer`** cuts bed and banks. Where the land beside is lower than the water a small rim holds it in.
- **Far off** streams and rivers are drawn wider than they are. They are as deep there as in their middle, or the
  water would be too thin to see. A stream is left out only where it is narrower than half the distance between points.
- **`WaterRenderer`** draws the water on the same grid as the ground, in only those squares that have some. A tile carries the height of
  the water over the ground and its flow (`TerrainTile.water`), so both meet at the same line in every ring.
- Rivers and streams begin in a pool with rocks around it, see "Springs" in `water.md`.
- Ripples, streaks and foam go with the flow, see `water.md`. In the shade water mirrors leaves instead of sky.
- Streams end at a region's border, unlike rivers.
- Not there yet: waterfalls, plants at the edge, sound, anything that floats.

## The rules, from the prototype
The prototype is `prototype/terrain` (commit `c195ac9`); its `README.md` says which file does what. What it settles beyond the steps:

| What | Rule |
|---|---|
| Sources | ponds in cloud forest, or in dense jungle and clearings above 115 m; the best within 900 m; the river must run at least 1.3 km |
| Width | `14 + 22 * sqrt(km from the source) * (sources joined) ^ 0.45` metres, at most 130 |
| Valleys | the routing height has valley lines from a noise of 2,300 m. **Not taken over:** rivers follow the real hills instead |
| Bends | a noise of 430 m moves the line by up to 55 m |
| Lakes | hollows deeper than 13 m that a river runs through, filled whole. **Here at most about 29 ha,** and none in mountains |
| Ponds | one chance to a 400 m cell: swamp 65%, cloud forest 60%, clearing 50%, dense jungle 22%, light canopy 8%, grass 5%; radius 14 to 62 m, largest in swamp |
| Green banks | dry scrub within 150 m turns to grass; that within 60 m, and grass within 85 m, to light canopy |
| Waterfalls | where a river reaches the sea at a sea cliff. **Not built:** it cuts a gorge through the cliff |
