# Moving water and foam: a plan

The open sea and the coast are built, rivers are not. The old foam, which lay along every edge and on fast rivers, is gone.

## What there is

- **Sea** (`features/sea`, `shaders/waves`, `shaders/sea`): see below.
- **Streams and rivers** (`WaterRenderer`, `shaders/water`): a grid with a flow at each point. Ripples are carried by the flow in two layers that take
  turns, which is Valve's way. Known flaw of it: it pulses.
- **What the card knows of the coast:** height of the sea floor, and the metres to the coastline, up to 255 on land and 2600 out to sea, where they
  are below 0 (`groundHeight.b`, `TerrainTile.shore`).

## The open sea, as built

`Waves` works it out on the graphics card in every frame, about 0.7 to 1 ms: the strength of each wave from the wind (JONSWAP over 750 km, and a swell),
two passes of an FFT of 256 points, then height, sideways shift, slope and how far crests are squeezed. Four sizes of tile, 3989, 797, 151 and 23 m, each
with waves of its own lengths; none is a multiple of another, so repeats do not line up. It begins again after 256 s without a jump.

- **Height** in a wind of 1 (29 m/s) is 21 m from trough to crest, at .6 14 m, at .35 9 m, some 4.7 times what it first was. Waves are as much longer, or they
  would be spikes. Where it is calm that is times .9, where it is roughest times 2 (`OPEN_SEA_HEIGHT`); more would fold over everywhere, as they cannot get longer
  from place to place. For the same reason their sideways shift stops growing at 1.2 (`SIDEWAYS_MOST`).
- **Surface:** a round grid about the camera to the horizon, drawn from the inside out with depth, so that a wave hides the one behind it. It only
  carries waves that it is fine enough for; the rest are in the slopes. Waves close to a camera that is low stay under it.
- **Calmer near land:** each size of wave fades over its own depth of water (`FULL_HEIGHT_DEPTH` in `common/waves.glsl`). **Gusts** make patches of rougher water.
- **Light** (`sea/above.glsl`): waves too small for a pixel make it rougher, which widens the path of the sun and dims the mirrored sky at the horizon.
- **Foam** comes where all sizes of wave together squeeze a crest (`FOAM_FROM`), stays for a few seconds and breaks up into a web. One size alone never folds over, so each only remembers its part and the drawing adds them up.
- **From under water** there is no surface yet, only a flat plane.
- The depth is copied again after the water for the smoothing, which would otherwise take waves for the ground under them.

## The coast, as built

`common/breakers.glsl`, asked by the vertices of the sea and again by each pixel. The waves of the open sea all go with the wind and cannot turn, so
these are waves of their own, laid over them. Within 700 to 260 m of the shore (`SHORE_WAVES_WITHIN`) they take over. At a flat coast little is left of the others (`OPEN_SEA_LEFT_FLAT`); at a rough one most of their
chop and foam goes right into what breaks (`OPEN_SEA_LEFT_ROUGH`, `OPEN_SEA_EXTRA_FOAM`), or a smooth band lies between the two.

- **Way** (`SwellPass`, for each region): the phase goes by a distance to the shore. With the distance to the nearest land they ran round every island in
  rings, also on its back. So islands of up to 0.2 square kilometres within 1300 m of larger land are left out of it, and 70% of it is averaged over some 250 m
  each way (`COARSER`): waves come to the real beach at a slight angle and break along it.
- **Where there are any:** from each place near a shore, the water is measured along 7 ways out to sea. Land within 500 m counts as shut, 2000 m of water as open.
  Behind islands, in sounds and in narrow bays there are none, only small waves of the wind. Waves do not bounce back from a coast.
- **How rough** (`roughness` in `common/waves.glsl`, for the open sea too): from 0 to 1. Out at sea patches some 5 and 2 km across (`ROUGH_PATCH_MOST`) and high land
  add up. At the shore only high land counts: flat coasts are calm, with waves 1.1 to 2.9 m high (`HEIGHT_FLAT_COAST`), and the roughest have 20 times that (`HEIGHT_ROUGH_COAST`),
  though the depth allows them no more than about itself (`HEIGHT_PER_DEPTH`). `RoughPass` averages how high the land is within some 1300 m, the nearest
  counting most: from 14 m on it counts and from 42 m in full. Of the shores of the usual world a quarter has nothing of that and a quarter more than .8.
- **Back again:** between two waves the water falls 1.1 m below the still sea at a flat coast and up to 5.5 m at the roughest (`PULL_BACK`), bares the sand, and takes foam out with it. Sand that low is drawn soaked anyway.
- **Unlike each other:** noise bends the crests and makes parts of them high and others low. No two that follow each other are as high (`HEIGHT_BY_WAVE`) or as far
  apart (`UNEVEN_TIMING`: from about half to twice the average). At flat coasts one wave in 12 is 4 times as high along about a quarter of its crest (`BIG_WAVE_HEIGHT`), which is
  one in some 15 minutes at any place.
- **Shape:** 18 s apart. They go 14 m/s far out and 26 m/s at the shore (`SPEED_FAR_OUT`, `SPEED_AT_SHORE`), most of that gained in the last 170 m; real ones
  slow down, but that looked like crawling. So they are 256 m apart far out and 475 m at the shore. As it gets shallow they get higher and steeper, and their tops are moved forward by up to
  1.55 times their height, so that they really hang over (`LEAN_FORWARD`) and the top runs ahead of the rest. They break at a depth of about 1 to 2 times their height (`BREAKS_AT`), lose height with the depth
  and run up the beach by up to .57 m at a flat coast and 2.8 m at the roughest (`RUN_UP`).
- **Wash on the beach** (`sea/wash.glsl`): the grid of the sea does not know the triangles of the ground, so each bump came through it. So where the sea would lie
  below the ground, water is drawn with the ground's own triangles, 5 cm above them (`WASH_ABOVE_GROUND`), as rivers are. It takes over right where the sea ends and has
  its colour and foam. How far up it runs goes by the way to the shore on an even beach (`BEACH_RISE`), so bumps up to 2.5 m high are washed over (`BUMP_PER_WAVE`,
  `BUMP_MOST`); steep ground stays dry (`WASH_STEEP`). Only squares of 16 cells near the shore are drawn (`TerrainRing.coastSquares`), up to 900 m off. Where the
  water is, both ask `common/seaplace.glsl`. Tried before: bending the grid of the sea to the ground, which left teeth along rocks.
- **Foam:** on the front of what breaks, then left lying as a web that fades until the next one comes. Nothing lies along an edge by itself: at a cliff in
  deep water nothing breaks.
- **From afar** the grid is too coarse for them: they first stop hanging over, then get flat (`COARSE` in `common/seaplace.glsl`), and only their light and foam stay.
- **Not yet:** spray, waves that burst on cliffs, sand that is wet just where the last wave has been and dries, breaking on reefs far out.

## Rivers and streams

`res/shaders/water/`, `WaterRenderer`. Built: ripples, streaks and white water. Next: standing humps in rapids, then river mouths.

- **One picture, laid along the current.** `current.glsl` paints it once: ripples, long streaks and a web of foam, all drawn out along x. Around each pixel
  there are 4 fixed places, 8 m apart for ripples and 16 m for streaks. Each turns the picture to its own current and moves it at its own speed, and the 4 are
  mixed. Nothing is stretched, so nothing starts anew and pulses as it did before.
- **Slow and fast:** slow water has broad ripples that hardly rise, fast water short, steep ones (`RIPPLE_SLOW`, `RIPPLE_FAST`). It looks twice as fast as `Waters` says
  (`SPEED_SEEN`), whose speeds are those of a lazy river. Ponds have faint ripples, stronger in wind.
- **Streaks** are thin, soft, nearly straight pale lines, few of them (`STREAKS_SHARE`), broadest at the tip downstream with a tail that thins out behind it, in loose groups, blended over the finished water; most where it runs fastest, none in the slowest
  quarter (`STREAK_SPEED`). A noise fades them in and out in patches that come and go (`STREAK_PATCHY`), or they lie too evenly (`STREAK_STRENGTH`; how broad, long
  and many in `current.glsl`). Tried and not wanted: darker water between them; broad patches that mirror more sky, which looked like a glowing blue layer; and
  lines along the contours of a noise, which curl like noodles.
- **Differences between pixels** (`dFdx`, `texture()`) are taken before any `discard`: next to a pixel that is gone they are garbage, which drew a dotted line across lakes
  where two rings meet. The same goes for the sea.
- **No line between rings:** the 4 places draw their chances from their position in metres, the same in every ring, and the flow there is the same too. Far off, before a ring
  is too coarse for the places, the pattern fades out (`coveredBy`).
- **White water** needs speed: `WHITE_SPEED` in `vertex.glsl`, about a tenth of all river water and a fifth of streams. Every vertex also looks 40 m upstream, so foam drifts down
  and thins out (`WHITE_LASTS`). Nothing lies along an edge by itself.
- **The mirrored sun** spreads over ripples too small to see (`GLINT_SPREAD`), or rivers turn white from high up.
- **Cost:** 0.2 to 0.5 ms at 960 x 540.
- **Not yet:** foam and swirls behind rocks, for which the current has to go round them; waterfalls.

## What water mirrors

- **Clouds, in the sea, rivers and lakes** (`common/cloudmirror.glsl`): a picture of 512 x 512 of the whole sky, seen from the sea below the camera. So it has the
  undersides of clouds also from above them, and does not change as one looks elsewhere. `clouds/march.glsl` draws it with `MIRRORED`, an eighth in each frame, and
  `CloudRenderer` shows the last whole one. Each pixel of water looks up where its own ray meets the clouds (`MIRROR_CLOUDS_AT`). Waves too small to see blur it.
- **Land, rocks, reeds and trees, in rivers and lakes** (`common/mirrored.glsl`, "screen space reflections"): after the light and before the water the picture is copied at half its
  size (`Framebuffer.copySmaller`), only if a river is in view. Each pixel goes along its mirrored ray through the depth in 28 steps. TAA smooths the noise of that.
- **What is not in the picture** (trees above its top as soon as one looks down a little, their sides and undersides from high above) comes from the **panorama** (`Panorama`,
  `common/panorama.glsl`): for each patch of 48 x 48 m with both water and land (`WaterPatches`) a picture of trees and ground in all directions but down, seen from 1.5 m above the water
  about its middle and kept, as a cube map with distances. 56 patches within 420 m of the camera have one: the nearest, where those out of sight count as 150 m further away. The trees are
  those that are loaded, in the simpler versions, out to 400 m (`ForestRenderer.panoramaListing`), lit as they are drawn. **Rocks, reeds and grass are not in it.**
- **Open water has none of its own**, but goes by those of the shore up to 160 to 220 m away. With 100 m the crowns were cut off in the water when one flies low over a large lake.
- **When they are drawn:** one side of one of them in a frame, so 5 frames each and some 4 seconds for all 56, the nearest first. Again after 30 seconds, near the camera after 8, or when the
  sun has moved by 1.5 degrees. A new one takes over in 0.6 seconds.
- **How it is looked up:** a small map says which picture is the nearest. Each pixel asks it for a place up to 14 m off, by its noise, so that one picture turns into the next without a seam. Then
  it goes along its ray in 16 steps through the distances. What a ray passes behind without meeting it counts as met only within 35 to 90 m of the picture's place: from further off that put
  trees into the water that were not there. All of them take about 270 MB on the graphics card.
- **What is still missing:** water more than 320 to 410 m from the camera, once the trees behind it are above the top of the screen. It mirrors the sky.
- **Where neither knows** the river has the sky and clouds, in the shade mixed with a leaf green.
- **Tried before:** a map of crowns from above that every pixel marched through, which had no trunks and crowns were blobs; and a single picture at the water nearest to the camera, which
  did not reach far enough from high up.
- **The sea mirrors no land yet.** Towards it a river mirrors ever less.
- **Cost**, 2560 x 1440, RTX 3080 Laptop: the picture of clouds 0.2 ms; rays and copy 1.3 ms with water on half of the picture, 2.1 ms on all of it, both in a made-up scene.
- **Cost of the panorama**, the same, in a swamp forest over a lake 400 m across, from 40 and 140 m above it: 1.6 to 1.8 ms a frame to look it up, and 0.2 to 0.3 ms more in frames that draw a side.

## Springs

Every river and stream begins in a small round pool in a ring of cliff, where water wells up from below (`Waters.Builder.spring`).

- **Size:** half its width is 8 to 12 m for a river, up to 15 m where one is broad already as it comes out of the mountains, and 4.6 to 7 m for a stream. A river that
  begins in a lake has none, nor has a stream where the ground around is too uneven (`POOL_UNEVEN`) or a river is near. A region of the overworld has about 6 and 28.
- **Shaft:** it goes straight down by 1.55 times that (`POOL_DEEP`), so 12 to 23 m for a river (`WaterLayer.shaft`). The ground around rises at least 1.7 m above the water
  (`WaterLayer.rim`), but not where the stream runs out.
- **Walls:** `SpringRule` stands small copies of the cliff faces (`FACE` of the huge rocks) in rings, one course on the other from the rim to the floor, with a gap at the way
  out. No other rule lays rocks there. A few loose ones lie on the rim. Tried before: a shallow bowl with a ring of boulders, which looked like a puddle.
- **Water:** clearer than that of rivers (`SPRING_EXTINCTION`), so that the walls are seen going down into the dark.
- **Current:** it runs outwards from the middle. The water texture has a fourth number for it, from 1 at the edge to 2 in the middle, which the shader goes by: the middle bulges and
  heaves (`SPRING_RISE`, `SPRING_HEAVES`), seethes and brings up bubbles, and rings run to the edge (`SPRING_RINGS`). No streaks and no reeds in the pool.

## River mouths

Rivers run at exactly the level of the sea for the last few hundred metres. They used to be drawn only above it and left the rest to the sea, which draws back between two waves:
their mouths, deltas and low side streams lay dry. Now the river is drawn all the way, and the sea shows only where it stands higher.

- **End:** over the sea floor the water lies ever thinner, by how deep the floor is without the river's bed (`WaterLayer.runOut`). The fourth number of the water texture tells
  how much is left, 0 to 1.
- **Colour:** that end is mostly hidden by the sea, so by it alone the full colour of the river met that of the sea in a hard line. Over its last 170 m (`RIVER_TURNS_BY`), where
  it lies at the level of the sea, a river turns into the colour of shallow sea. River and sea both ask `riverShare` in `common/riverwater.glsl`, so they agree wherever they meet.
  By the same share it goes over to mirroring as little as the sea does (`seaFresnel` in `common/water.glsl`), or the line would still show from low down.
- **Sea:** `sea/above.glsl` asks for the river at each pixel over shallow ground (`riverAt`) and leaves out what is not higher than it, by a little more for each metre inland
  (`OVER_RIVER`). So waves still run up into a mouth, tinted like the river at first (`MIXES_OVER`).
## Proposal

| Water | Technique | Why |
|---|---|---|
| Open sea (built) | FFT waves, 4 sizes of tile laid over each other, driven by the `Weather`'s wind | looks right from close by and from high up; says by itself where crests curl over |
| Coast (built) | wave trains that go by the distance to the shore and the depth | FFT waves know nothing of a coast |
| Rivers (built) | ripples lined up with the flow, in blended cells | does not stretch, so nothing has to start anew and pulse |
| Foam | one web-like picture of foam, shown only where something makes foam | nothing lies along an edge by itself |

**Where foam comes from:** crests that curl over in strong wind; breaking waves and what they leave; the front of the sheet on the sand; steep or fast
river stretches; later behind rocks in a river, for which the flow first has to go round them.

**Not proposed:** simulating shallow water. It looks best at a beach but covers a limited area around the camera, and we fly fast over a large world.

Order: open sea, coast, rivers, each with its own foam.

## Sources

- FFT sea, MIT licence, with foam that builds up and fades: https://github.com/2Retr0/GodotOceanWaves
- FFT sea explained, 256 or 512 texels, up to 4 cascades: https://rtryan98.github.io/2025/10/04/ocean-rendering-part-1.html
- Shore waves from a baked distance and depth: https://bitreal.github.io/Technical-Art-Blog/2026/03/04/ocean_waves_shader.html
- Crest calls good shoreline waves an open problem: https://crest.readthedocs.io/en/4.20.1/user/shallows-and-shorelines.html
- Ripples lined up with the flow: https://catlikecoding.com/unity/tutorials/flow/directional-flow/
- Carried ripples, and foam carried by the flow (Uncharted): https://www.slideshare.net/slideshow/water-technologyofunchartedgdc2012/12977478
- Why carried waves pulse: https://80.lv/articles/river-editor-water-simulation-in-real-time/
- Simulated beach, for its look: https://reboot16.itch.io/godot-rsw
