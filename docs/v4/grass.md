# Grass

Status: six kinds grow in the worlds, and stand by themselves in the **grass gallery (F11)**.

## The kinds
All are drawn alike; `Grass` (`Modules/grass`) has the numbers that make them differ: length, clumps, width, bend, how far wind moves
them, colours, seed heads, and how much they gather in patches.

| Kind | Metres | Where it grows |
|---|---|---|
| Meadow | 2.4-5 | grassland, clearings, the green tops of the coast; the main one |
| Tall grass | 8-16 | stands in grassland and clearings |
| Coast grass | 5.6-10 | dunes behind beaches: thick patches some 22 m across on less than a quarter of the sand, a few strays between; some clumps straw; bent by a wind that always blows |
| Dry bunch grass | 4.4-8.8 | dry scrub; patches some 13 m across on well over half of the soil, about one clump in eight green |
| Reeds and sedge | 8.8-19 | stretches of the shore of lakes, ponds and the slow inside of river bends, on the bank and out to 2 m of water |
| Shade grass | 2-4.2 | light, swamp and cloud forest, a little in jungle |

The sizes are eight times those of real grass, and right all the same: the trees are far larger than real ones and the view is wide, so
that grass of its true size looked like a lawn. Clumps stand further apart and blades are wider for it. `GroundType.grows` is the table of what
grows on which ground. Ferns and plants with large leaves are a step of their own.
**Dunes** are what the coast is to be like, as where grass is planted to hold the sand: clumps of grass and small shrubs on open sand,
later with bramble. `GroundType.DUNES` is that ground, the sand of the beach with a little straw on it. `SoilLayer` lays it where the
region says coast grass, up to about 13 m; higher, on sea cliffs and on the islands of deltas the ground stays green. `DuneLayer`
shapes the land there, see [terrain-regions.md](terrain-regions.md), and more of the grass stands on crests than in hollows (`CRESTS` in `noise.glsl`).

## Where it grows well
`LushLayer`, the last step of the surface, gives every point a number from 0 to 1, `lush`: poor in dry climates, poor in the wind and salt
within some 400 m of the sea and beside sand, good along fresh water (rivers and lakes to 140 m, streams and ponds to 18 m; not where the tide
comes in), with a little noise. It is the fourth number of the height texture. Meadow, tall and shade grass heed it (`Grass.heeds`): down to a third of their
height, fewer clumps with fewer blades, more straw, and stands of tall grass gather where it is high. By the sea crests are worse and
hollows better. Dune grass, dry grass and reeds do not heed it. The ground under them turns to the colour of straw by the same number (`GroundType.withers`).

## How it is drawn
After [forest-floor-and-tufts.md](forest-floor-and-tufts.md), part 2, but in two steps, both on the graphics card. Nothing is stored
or streamed.
1. **Placing**, once a frame for each clump, in a compute shader (`res/shaders/grass/placing.glsl`; `place.glsl` for the worlds,
   `gallery_place.glsl` for the gallery). `GrassClumps` lists the tiles of 16 by 16 clumps that are near enough, in view and on ground
   of the right kind. The shader finds height, kind, slope, rock and water of the ground as it is drawn (`common/ground.glsl`,
   `common/bare.glsl`), looks up the sun once, and writes down the clumps that stand and are in view.
2. **Drawing**, one command for each bin of clumps with about as many blades. `vertex.glsl` makes every blade from the numbers of its
   clump, blade and vertex; there is no mesh.

- **Where it stops.** Not on rock, steep ground or in water. Over the border to other soil it gets thinner over some 7 m (`STRAYS`), as the
  colours of the ground do; at sand and shingle it ends sharply.
- **Fewer and wider with distance.** Every blade is there up to `whole()` metres; beyond, their number falls with the distance and they get
  wider for it, never thinner than about a pixel. The last blade of a clump is always partly grown, so none comes or goes at once. Where
  less than two would be left, whole clumps sink into the ground instead. Nothing is left at `range()`, 420 to 720 m. Far blades have
  only every second row joined up.
- **Into the ground.** A blade starts in nearly the colour of the ground. Towards `range()` it sinks and takes on that colour altogether.
- **Light.** The face is mostly taken as looking up, more so far off, so a field is lit as one. Shadow is that of the clump.
  Blades glow against the sun as leaves do. They cast no shadow.
- **Wind.** It is that of the [weather](weather.md). Gusts are noise that travels over the ground; each blade quivers by itself as well.

## The gallery
A bed of each kind on its own ground, single clumps before each, and a meadow of 240 by 212 m with stands of tall grass behind. The ground
is only painted like that of the worlds (`gallery_fragment.glsl`), and the sun spots over the shade grass are noise, not trees.

## Further off
The game is seen from the height of a bird, mostly from beyond where blades end (`range()`, 420 to 720 m). There all grasses that grow on land
(`GrassPictures.KINDS`: all but reeds) lie on the ground as pictures.
- **Taken** once at the start by `GrassViews`, of the very blades that stand in the world (`VIEWED` in `vertex.glsl`): a field of 32 x 32 m which
  repeats, from straight above and at 52, 28 and 13 degrees, those from six ways each. Every blade is put where a look that goes through it meets the ground,
  so the pictures stay where they are on the ground. Colour and cover only; light and shadow are those of the ground when it is seen. 95 pictures, some 130 MB.
- **Laid** by `cover.glsl` in the shaders of terrain and rock, from 40 to 115 m on, under the blades, so that nothing shows where those end. It mixes the pictures
  next to the angle and the way of looking, and two parts of each so that none is seen to repeat, then gives back the contrast that mixing takes.
- **Over bare soil.** Coast and dry grass (`Grass.open()`) have sand or soil between their clumps, which a picture under the blades would cover. Theirs only
  comes while the blades go, from 0.60 to 0.95 of `range()`, in spots of 2.6 m that are each there or not (`laidAt`).
- **Crests** (`crest.glsl`) are always measured on the points 16 m apart, whichever ring is drawn, for clumps and pictures alike. Measured on the drawn ring, as it was
  first, 12 to 20 % of the patches changed from one ring to the next, as each ring rounds hills off in its own way. Pictures on dunes are chosen by that broad shape too.
- **Patches.** Coast, dry and tall grass lie in the same patches and stands as their clumps (`patchField`, `standsField` in `noise.glsl`, `laidPatches` in
  `cover.glsl`), coast grass rather on crests. Where a pixel is wider than the patches there is their mean. Their blades are not toned and their pictures have
  less contrast (`PLAIN_TONE`, `PLAIN_GRAIN`).
- **Where** follows from the kinds of ground (`uGrass`), and from the same noise and `lush` as the clumps: what both need is in `noise.glsl`. There is
  also `toneAt`, lighter and darker stretches of a field, for both, but weaker in the pictures (`laidTone`), where they looked too yellow.

## Still to do
- Large merged clumps for tall grass further off, of which only a flat picture is left; flat cards would vanish from above.
- Frame time has not been measured. What it costs is set by `whole()`, `range()` and `THINNING` in `Grass`, and by how far apart clumps are.
- It grows through trunks and rocks that stand in it, which hide it.
- Small shrubs and bramble on the dunes, see [accents.md](accents.md); dense young growth at the edge of jungle.
