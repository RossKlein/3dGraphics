# v4 Terrain Regions

Status: regions are **implemented** in `src/Ross/Modules/world/region/`, but the game does not draw from them yet. That is build step 6 in
[architecture.md](architecture.md). Sections marked "planned" describe later steps.

The world is endless and warm: sea cliffs, beaches, reefs, jungle, mountains. The rules come from the terrain generation spec.
One world unit is one metre.

## Why two levels

What a cell is depends on land up to 3.6 km away. Water depth depends on the nearest shore, which depends on whether that shore is a
cliff, which depends on land further along. A small tile cannot work that out alone.

```
Region (8,192 m, 16 m cells)    what the terrain is     about 3 MB
   -> Tile (64 x 64 samples)    its exact surface       planned, step 6
      -> Rings on the GPU       what is drawn           read from tiles in step 6
```

Cell `i` lies at exactly `16 * i` metres. That is the spacing of ring 4, so ring 4 and anything coarser can use region cells directly.

## How a region is computed

`RegionGenerator.generate` fills a `RegionWork`, an area with 225 extra cells on every side, then keeps the middle.

| Pass | Fills in |
|---|---|
| `CoastPass` | land and water, shore distance, share of water nearby, humidity, which coast can be green |
| `CliffPass` | where coastal cliffs start, how far they spread, sea cliff or beach cliff |
| `BiomePass` | biomes, wetness, rough height, mountains added to the cliff strength |
| `DepthPass` | water depth and coral |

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

## Looking at a world

```
java Ross.tools.RegionMap <seed> <km> <out.png> [centreKmX centreKmZ]
```

Draws a map, and compares its averages with the spec's. Use 20 km or more; smaller maps vary too much.

## Where the spec left room

| Question | Choice |
|---|---|
| Where is the shelf width worked out? | At the nearest land cell, noise and nearby water included |
| Does coral raise the sea floor? | Not in the region. Cells are flagged, and `depth` is the floor without coral, for tiles to raise |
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
