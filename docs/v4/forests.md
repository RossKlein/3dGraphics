# v4 Forests

Status: **a test forest is built, and a first version stands in the overworld; the rest is plan.** Which trees grow where, with which others, and how many. How a single tree is made and drawn is in
[trees.md](trees.md); the regions are in [terrain-regions.md](terrain-regions.md).

**How far to trust it.** Numbers in the section on real forests come from the sources at the end. No source knows our habits, so
**every percentage of a habit is a judgement** that follows from those findings. Tune them by eye.

## What real forests do

1. **A forest is a patchwork of ages.** Trees fall, light comes in, fast ones shoot up, slow ones replace them. In 50 hectares of old
   forest in Panama only 28% of the ground stayed under high canopy for 13 years on end.
2. **Gaps are many and small.** The same forest had about 4% of its ground in gaps in each year surveyed. Of 1,284 gaps:

   | Gap | Share of the gaps | Share of the gap area |
   |---|---|---|
   | 25 to 49 m² | 70% | 37% |
   | 50 to 99 m² | 22% | 27% |
   | 100 to 199 m² | 5% | 13% |
   | 200 to 399 m² | 3% | 14% |
   | 400 m² and more | 1% | 10% |

   The largest was 1,150 m². They were as common on slopes as on level ground. Some fast kinds need large ones: of three
   studied, one grew up in any gap over 102 m², one needed 215, one 376.
3. **Few trees are tall.** About 520 trees to a hectare are thicker than 10 cm, but only some 80 reach the canopy, and as few as 1.5
   stand above it (the lowest of several Amazon counts). Lowland canopy is 25 to 45 m high, single giants 60 m and more.
4. **Kinds clump.** Nearly every one of 1,768 kinds in six large plots stood closer to its own than chance would have it, rare ones most
   of all. Slope, ridge and valley explain part of that; seeds falling near the parent explain more.
5. **Sometimes one kind takes over.** Such forest has 60% or more of its canopy from one kind, fewer gaps, and often a sharp border.
6. **Wet valleys grow giants.** In Costa Rica, trees above the canopy were much more frequent in valleys and on lower slopes than on
   ridges.
7. **Swamps are lower and simpler.** In the Congo the canopy averaged 26.5 m on dry ground, 18 m in swamp and 9 m in palm swamp. In
   Borneo it falls from 50 to 60 m at a swamp's edge to low, thin, crowded trees in its middle.
8. **Mountains shrink trees, and near the sea they do it early.** 15 to 35 m on lower slopes, 2 to 20 m higher up, crooked, up to 80%
   covered in moss, with hardly any buttresses or climbers. On big inland mountains the change comes at 2,000 to 3,000 m, but on small
   coastal ones wind-cut dwarf forest starts at 300 to 600 m. **Ours are that sort.** On one mountain the sheltered side had trees of
   25 to 30 m, the windy side the same forest at 15 to 20 m, and its crest 3 to 10 m, all within 30 to 50 m of height.
9. **Salt and wind lower the coast.** Next to a beach come low plants, then shrubs, then forest, rising as the salt lessens. Typical
   shore trees have level tiers of branches (tropical almond) or a leaning, twisted trunk (Calophyllum).
10. **Grassland is not thin forest.** Tree cover there is usually 10 to 25%, and different kinds grow in it. Forest and savanna swap
    over at about half cover: above that, shade kills the grass that carries fire. Between the two, height jumps.
11. **Forest edges are walls.** A band of 3 to 7 m of fast trees and vines closes them; a change can be measured to 30 m and more.
12. **Vines are everywhere, but clumped.** 40 to 60% of trees carry them, most of all in gaps and on large trees.

## Three things about our trees

**Since then all trees have been made about twice as tall:** trunks are half as long again with the crown at the top, and every tree in the
overworld is 1.35 times as large (`Woods.GRAND`). Heights, sizes and trees per hectare in the tables below are those from before.

**Then another 20% taller** (`TreePlacer.TALL`, height only), **and by streams and ponds up to 35% taller still** and 12% wider: in full within
15 m of the water, fading out by 90 m. None stand in the water.

**Crowns have since been widened by a quarter** (limbs by 30%, `Growth.WIDE`) so that they close overhead, with about an eighth fewer trees to
a hectare. **The Column is no longer planted:** tall and thin, it did not go with the rest. The mixes in use are those in `Woods`.

- **Our crowns are far wider than real ones.** 80 canopy trees to a hectare have about 125 m² each. Ours have 80 to 1,300 m², on
  average 530 in the mix below. So **24 of ours fill a hectare as 80 real ones do.** I would keep that: it looks grand and there is a
  third as much to draw. Real numbers of these trees would be a solid mass.
- **A habit has one size so far.** It has to become a habit *and* a size, or there is no understorey, no low scrub and no dwarf
  forest on the peaks. This is the first thing to build. "Size" below is that factor; 1 is what stands in the gallery.
- **Habits stand in for species.** Each habit always has the same bark, leaves and form of trunk (`Species`), so a tree can be told by its
  outline, and as kinds stand in groups, so do bark and leaves:

  | Kind | Bark | Trunk | Habits |
  |---|---|---|---|
  | Mahogany | stringy | buttresses | Broken old giant, Windswept |
  | Kapok | buttress giant | smooth on the largest buttresses | Emergent, Twin |
  | Fig | patchwork | deep furrows, as if grown together | Twisted, Round, Ancient |
  | Mango | rainbow | smooth pole | Vase, Weeping, Leaning |
  | Heart leaf | peeling copper | small buttresses | Pagoda |
  | Cecropia | ringed | slender round pole | Candelabra, Skinny young |
  | Rain tree | ridged cedar | modest buttresses | Umbrella, Wide and low, Forked low |

  Single trees differ a little in warmth and light, and about one in 80 has fresh reddish leaves. The kinds' own greens are evened
  out half way, as in full they made the canopy a patchwork.

| Habit | Height, m | Crown, m² | Part it plays |
|---|---|---|---|
| Emergent | 65 to 69 | 1,115 | giant of wet lowland |
| Umbrella | 46 to 52 | 1,320 | top of old canopy |
| Column | 44 to 51 | 250 | squeezed between others |
| Twin | 40 to 45 | 490 | ordinary canopy |
| Broken old giant | 35 to 41 | 530 | very old, beside gaps |
| Candelabra | 34 to 38 | 670 | fast and light-hungry |
| Pagoda | 33 to 37 | 760 | fast and light-hungry; shore |
| Vase | 32 to 36 | 520 | ordinary canopy; can take over |
| Leaning | 31 to 35 | 490 | edges, gaps, banks, beaches |
| Weeping | 27 to 31 | 280 | wet ground |
| Twisted | 26 to 30 | 300 | poor, dry or windy ground |
| Wide and low | 25 to 27 | 860 | open country |
| Round | 24 to 27 | 250 | below the canopy; open country |
| Forked low | 24 to 30 | 440 | open country |
| Windswept | 24 to 28 | 440 | sea cliffs and crests |
| Skinny young tree | 17 to 18 | 80 | regrowth |

## What grows in each region

- **Mix:** share of the trees in the canopy, by number. Each row adds up to 100.
- **Crowns:** area of all crowns together, as a share of the ground. Over 100% they overlap.
- **Trees:** per hectare (100 by 100 m), which follows from crowns, size and mix.

### Dense jungle (24% of the land)

Patches of four sorts within it:

| Patch | Share of the region | Crowns | Trees | Size | Mix |
|---|---|---|---|---|---|
| Old | 75% | 125% | 24 | 1 | Column 22, Vase 17, Twin 12, Round 11, Umbrella 8, Candelabra 7, Leaning 6, Pagoda 5, Old giant 5, Emergent 4, Twisted 3 |
| Growing back | 15% | 105% | 53 | 0.8 | Skinny young 45, Column 18, Pagoda 12, Candelabra 10, Round 10, Leaning 5 |
| One kind | 6% | 125% | 28 | 1 | Vase 65, Column 15, Round 10, Old giant 6, Leaning 4 |
| Fresh gap | 4% | none | 0 | | a fallen trunk, big-leaved plants, vines over the rim |

- In the old patches that is about one emergent and two umbrellas to a hectare. By crown area umbrellas are a fifth of the roof.
- Emergents: up to twice as many in valleys and on lower slopes, hardly any on ridges.
- Gaps under 100 m² are smaller than one of our crowns and come about by themselves. Only larger ones need placing: about 7 to 10
  hectares, mostly 100 to 200 m².

### Light canopy (12%)

Young forest on drier ground, and the way from grassland to jungle. Crowns 90%, 48 trees, size 0.75: Skinny young 35, Column 20,
Round 13, Vase 12, Candelabra 8, Pagoda 7, Leaning 5. No emergents. Grass in the light between.

### Swamp forest (18%)

| Where | Crowns | Trees | Size | Mix |
|---|---|---|---|---|
| Rim, the outer 150 m | 110% | 28 | 0.95 | Column 30, Twin 20, Weeping 15, Leaning 12, Round 10, Umbrella 8, Old giant 5 |
| Middle | 75% | 77 | 0.55 | Column 40, Weeping 30, Leaning 15, Skinny young 15 |

It changes gradually from one to the other. Fewer kinds in larger groups than in the jungle. **Palms belong here above all** (6 to 47%
of the stems in flooded Amazon forest, over 80% in palm swamp), and we have none yet.

### Cloud forest (3%)

**Built otherwise, by choice:** old growth that is meant to impress rather than be true. A third of the trees are of the habit Ancient:
around 100 m tall with a crown 80 m across, on huge buttresses, hung with some 90 leafy vines, with more climbing the trunk. Between them stand Old giant, Twisted,
Round, Weeping and Leaning trees. From 340 to 480 m above the sea it gives way to lower, crooked forest. The table is the first plan.

| Where | Crowns | Trees | Size | Mix |
|---|---|---|---|---|
| Sheltered and lower | 110% | 60 | 0.65 | Round 28, Twisted 25, Vase 15, Twin 12, Old giant 10, Leaning 10 |
| Crests and windy sides | 100% | 310 | 0.25 | Twisted 50, Windswept 25, Round 15, Forked low 10 |

- Size falls smoothly from the lower to the upper row between about 250 and 500 m above the sea, sooner on the windy side.
- On a crest it drops within 30 to 50 m of height. That is what will make our ridges look right.
- Moss everywhere, no buttresses, few lianas. Tree ferns below, once we have them.

### Grassland (15%)

**Built thinner:** fewer single trees, and islands are rarer. Not settled.

| Where | Share of the region | Crowns | Trees | Size | Mix |
|---|---|---|---|---|---|
| Open | 92% | 12% | 7 | 0.5 | Wide and low 45, Round 25, Forked low 20, Twisted 10 |
| Forest islands and strips along water | 8% | 95% | 47 | 0.7 | Round 30, Column 20, Vase 20, Twin 10, Wide and low 10, Skinny young 10 |

Open trees stand alone or in twos to fives with wide spaces between, not evenly. Islands are dense with a hard edge.

### Dry scrub (7%)

**Built with hardly any trees,** as is coast grass: one now and then (`Woods.LONE`). Bushes and long grass are to grow there. The first plan was:

Crowns 25%, 30 trees, size 0.35, so 9 to 10 m tall: Twisted 35, Wide and low 30, Forked low 20, Round 15. Leaves thinner and duller.

### Coast (18%)

| Region | Where | Crowns | Trees | Size | Mix |
|---|---|---|---|---|---|
| Sand | last 30 m before the green | 30% | 14 | 0.6 | Leaning 45, Pagoda 25, Windswept 20, Round 10 |
| Coast grass | groves, 35% of it | 90% | 43 | 0.6 | Windswept 40, Round 20, Pagoda 15, Leaning 15, Wide and low 10 |
| Rocky beach | | none | 0 | | |

- Size rises with distance from the water: 0.3 at the first trees, full after 150 to 250 m.
- Windswept trees all stream the same way, inland. On sheltered bays Pagoda and Round take their share.
- Coconut palms are what one expects on the sand. Without them Leaning has to do.

### Clearing (4%)

Not tree-fall gaps: half of this land lies in patches of over 3 hectares, 25 times the largest gap in Panama. So treat them as **meadows
in the forest**: crowns 8%, a few Round and Wide and low trees of size 0.6, and a closed wall of forest around them.

## Who stands with whom

| Group | Together | Where |
|---|---|---|
| Giant and court | one Emergent, 40 to 60 m to the next; Columns and Rounds under its rim, never an Umbrella beside it | valleys, lower slopes |
| Old roof | 2 to 4 Umbrellas with crowns nearly touching; Vases and Twins between | level old jungle |
| Regrowth | Skinny young ones close together, a few Pagodas and Candelabras above them, all of an age | where a gap was |
| Rim of a gap | Leaning trees towards the light, an Old giant, most vines | gaps, banks |
| One family | 60% or more Vases, even height | rare, up to some hectares, sharp border |
| Wet hollow | Weeping trees in groups of 5 to 15, Columns behind | swamp, stream banks |
| Wind row | Windswept, then Twisted, then Round, each a little taller | from the sea inland, up a crest |
| Parkland | one Wide and low, alone, or with 2 or 3 Rounds | grassland |

Rarely or never together: Emergent or Umbrella with Windswept; Wide and low within closed jungle; Weeping on ridges; Skinny young trees
right under a closed roof in any number.

## Below the canopy

The tables above are only what is seen from the air. From the ground, most of what one sees is beneath it, and most real trees are:

| Layer | Per hectare in jungle (guess) | From |
|---|---|---|
| Understorey trees, 8 to 20 m | 60 to 100 | Round, Column and Skinny young, small |
| Saplings, 2 to 8 m | 300 or more | small whole meshes, drawn near only |
| Big-leaved plants, ferns, small palms | thousands | instances, like the grass; twice as many in gaps |

Old jungle is fairly open to walk in because it is dark; gaps, edges and river banks are the thick places.

## How it changes from one to the next

| Border | How |
|---|---|
| Grassland to jungle or light canopy | abrupt: 5 to 10 m of dense young trees and vines, full height after about 30 m |
| Light canopy to dense jungle | slow, 100 to 200 m; the mix and size slide over |
| Jungle to swamp | 50 to 100 m; Weeping comes in, Umbrella and Emergent stay behind |
| Jungle to cloud forest | by height above the sea, not by a line: slow at first, fast near a crest |
| Beach to forest | size climbs over 150 to 250 m |
| One-kind patch to mixed | sharp, 10 to 20 m |

Mix by **chance per tree**, never by blending two trees: half way across, each tree is from one side or the other.

## Turning it into noise

For later; only to show that every rule above has something to hang on.

| Needs | From |
|---|---|
| Region, height, slope, distance to the sea | there already |
| Ridge or valley | the height against its average within 100 to 200 m |
| Windy or sheltered side | slope against one wind direction for the world |
| Age: old, growing back | a noise of about 80 m |
| Gaps | scattered points with sizes drawn from the table above |
| Which kind is common here | one slow noise per habit, 60 to 200 m (guess: no source gave a distance), multiplied into the mix |
| One-kind patches | the peaks of a noise of about 600 m |

Order of placing: gaps, emergents, canopy from wide crowns to narrow, understorey, saplings. Each keeps its distance from those before
it by the size of its crown, and each asks the tables for its chances. Noise decides *what is likely*; seeded dice then decide each
tree.

## Missing kinds

**Palms are begun:** a coconut palm and a cane palm (`Palm`, `PalmTree`, `PalmFrond`) stand in the tree gallery (F7), at the right of the poles. They are grown at the scale of
the shapes in `Stand`, which the worlds stretch: coconut palms then stand 54 to 85 m tall, most of them below the canopy, and cane palms 27 to 59 m (`Woods.CANES` is 1.9 times as large as the shapes, as they were lost among the trees). Their trunks only sway as the whole tree does (`TreeMesh.stiffen`),
as the wind otherwise takes a trunk that leans for a branch. They are
shapes of `Stand` like all trees, in five versions: a cane palm has some 25,000 triangles close up, then 7,500, 3,400, 1,150 and 340. Two stands of `Woods` lie over those of the
other trees: `COCONUTS`, groves with gaps up to 35 to 115 m from the sea that mostly lean over the water, and `CANES`, thickets on banks and a broken wall round dense jungle. Noise
says where; the numbers are at the top of `Woods`. Next: a tall river palm for swamps, groves of palms alone, then dead fronds, coconuts and seedlings on the ground.

By how much they are missed: 1. **palms** (swamp, beach, understorey), 2. big-leaved undergrowth for gaps, 3. tree ferns (cloud forest),
4. strangler figs, 5. bamboo.

## Test forest

F8: a square kilometre of old jungle on level ground, 2,400 trees by the mix above (`Stand`, `ForestRenderer`). It came before the
sizes, as old jungle needs none.

- **Trees are shared:** 3 shapes to a habit, 33 in all, turned, stretched and tinted. All versions together take about 480 MB.
- **Room between crowns:** a shape grows among six made-up neighbours, which keeps it to its radius. Every tree then takes the best of
  24 places by room.
- **Cost,** RTX 3080 laptop at 1,720 x 1,000, hot: about 22 ms a frame, all of it the card's: 13 to 14 for the picture and 8 for the
  shadows. The world reaches 1,500 m, about seven times the ground.
- **Leaves are drawn twice,** first their depth alone, so that only those in front are lit. From 150 m up that took the picture from
  44 to 11 ms.
- **Shadows beyond the nearest layer** come from a version of their own (`Detail.DISTANT`): flat pictures and a plain trunk, 1,600
  triangles for 8,300. That took the shadows from 14 to 8 ms.
- **No more than 12 million triangles of leaves on the screen** and 6 million in the nearest layer of the shadow map (`ForestRenderer.MOST`).
  Above that trees lose leaves, not their level of detail: down to 15%, those first that are hidden most behind nearer crowns, or for shadows
  behind crowns nearer to the sun (`Thinning`, a guess on the processor for about 0.1 to 0.4 ms). In a swamp full of weeping trees, at
  2560 by 1440, that took frames from 48 to 31 ms on the ground and from 41 to 27 ms among the crowns.
- **What takes the time there:** in dense jungle about a fifth is triangles and the rest pixels; among weeping trees two fifths are triangles.
- **Not there yet:** gaps, anything below the canopy.

## In the overworld

First version, to be tuned by eye. `Woods` holds what grows where: nine sorts of forest and open country, each with a size, a number to
the hectare and a mix. `TreePlacer` asks the ground about each tree.

- **Similar trees stand together** (`Stand.patches`): the ground is divided into patches of about 150 m with winding borders, each of one
  habit, as many as its crowns need room for. Some habits have no patches and stand singly among the others (`Mix.odd`): in old jungle
  Emergent, Leaning, Candelabra, Pagoda and Old giant, 13% of the trees.
- **In grass: groves of a few large, wide trees** (`Woods.OPEN`, where a slow noise is high) and between them about one tree in ten
  hectares (`LONE`). Small round trees strewn evenly looked like a park.
- **Not there yet: the edge of the forest.** Real ones are closed by leaves, bushes and young trees down to the ground; ours shows bare
  trunks. Goes with shrubs and long grass.
- **Each sort has a stand of about two kilometres** that is laid over the whole world again and again and shows only where that sort grows.
  Trees so keep their distance within a sort, and squares can be made in any order. At a border between two sorts crowns may overlap.
- **No tree stands quite straight** (`TreePlacer`, bent by `tree/vertex.glsl`, so shadows and distant versions bend alike). Each leans up to 5%
  any way, 5 cm to a metre of height. On slopes three in four come out of the ground downhill, by very different amounts, and turn
  upwards within some metres. Forest trees with open ground, rock or water within 14 m lean 5 to 10% towards it, about 15% of all.
  Vines lean with their tree.
- **No trees** in water, on sand and shingle, on bare rock, or where the ground is steep or broken. Smaller ones by the sea.
- **None in placed rocks** either (`RockCover`), by the rough shapes the rocks are laid by. Rocks of 7 m and less are not asked about.
- **Five versions by distance** (`Versions`), sooner for small trees, which look as small as large ones do further off. The distance is
  that to the nearest part of the crown (`Crown`): all leaves are there up to some 60 m from it. The last two are
  flat pictures.
- **Trees end 2,400 m away up to 500 m above the sea,** and from there ever further off, up to 4,000 m from 1,500 m on (`TreeSquare.Trees.seen`), where the haze hides it. They
  dissolve over the last 15%. That is along the ground: in a straight line, the forest shrank as one climbed. The ground takes the colour of the forest by the same distance
  (`CANOPY`, `GroundTextures.treesEnd`). All to 4,000 m are always there, which takes 3.4 MB, and they arrive in time at 400 m/s. A world is shown once those within 1,000 m are there.
- **Trees are drawn before the ground,** so that ground they hide is not lit.
- **The furthest version** takes over from 330 to 420 m and draws about five neighbouring bunches of leaves as one picture (`Bunches`):
  277 triangles a tree, no branches. It also casts into the widest layer of the shadow map.
- **Cost,** same laptop and size, hot: about 15 ms a frame from 900 m up, 25 low over jungle. There the trees near by take most, then
  their shadows. Over nothing but jungle at 2560 x 1440: 17.0 ms from 500 m up, 15.7 from 750, 16.4 from 1,000 and 18.2 from 1,500; to 4,000 m from 500 m up it would be 19.6.
- **Left out of the tables so far:** gaps, the middle of swamps, windswept trees, trees on sand, giants in valleys.

## Next steps

1. Give every habit a size. Look at each at 0.25, 0.5 and 1 in the gallery.
2. One hectare of old jungle by these numbers, as a test plot, beside one that is growing back.
3. The noise, drawn on the map as coloured dots before any tree is drawn: far quicker to judge.
4. Into the world. Needs the simpler distance versions from [trees.md](trees.md) first: a square kilometre of old jungle is about 2,400
   canopy trees.

## Sources

Read in the original:
- [Hubbell and others 1999](https://faculty.lsu.edu/kharms/files/hubbell_etal_1999.pdf): gaps in Panama. The shares are worked out from
  its Table 1.
- [Bruijnzeel and Hamilton 2000](https://www.hydrology.nl/images/docs/ihp/2000_Decision_time_for_cloud_forests.pdf): lowland and mountain
  forest heights, moss, windy and sheltered sides.
- [Veenendaal and others 2015](https://bg.copernicus.org/articles/12/2927/2015/): from savanna to forest.

Only seen as abstracts or search extracts, so check before relying on a number:
- Clumping: [Condit and others 2000](https://pubmed.ncbi.nlm.nih.gov/10827950/).
- One kind taking over: [mixed-forest species in Gilbertiodendron forest](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC4028239/),
  [soil and monodominance](https://journals.plos.org/plosone/article?id=10.1371%2Fjournal.pone.0016996).
- Trees per hectare and palms: [Amazon heights](https://peerj.com/articles/18974/),
  [Jurua river](https://doi.org/10.3390/f11121361), [Peruvian palm swamp](https://onlinelibrary.wiley.com/doi/10.1111/gcb.17436).
  Canopy trees per hectare: [drone survey](https://onlinelibrary.wiley.com/doi/full/10.1002/ece3.74260).
- Giants: [Amazon laser survey](https://www.researchgate.net/publication/357630658_Distribuicao_espacial_de_arvores_emergentes_na_amazonia_a_partir_de_dados_oriundos_de_escaneamento_laser_aerotransportado),
  [Osa Peninsula](https://ui.adsabs.harvard.edu/abs/2015AGUFM.B51L..04B/abstract).
- Swamps: [Congo](https://royalsocietypublishing.org/rstb/article/381/1956/20240483/482880/Spatial-and-seasonal-taxonomic-patterns-in-moth),
  [Borneo](https://bg.copernicus.org/articles/12/6707/2015/).
- Gap sizes that fast trees need: [Brokaw's figures, quoted by Dalling's group](http://publish.illinois.edu/dalling/files/2021/07/26.pdf).
- Edges: [Queensland](https://rainforest-crc.jcu.edu.au/publications/weed_incursions4.pdf). Vines:
  [Laurance and others](https://repository.si.edu/bitstream/handle/10088/1469/Laurance_Ecology.pdf).
- Shore trees: [tropical almond](https://ask.ifas.ufl.edu/st626),
  [Calophyllum](https://webarchive.library.unt.edu/web/20090116105445/http:/www.agroforestry.net/tti/Calophyllum-kamani.pdf).
- Tree cover of savanna: [calibrating satellite maps](https://bg.copernicus.org/articles/19/1377/2022/).

Heights and crowns of our habits: measured on six trees of each. Shares of land: four worlds, nine regions of 8 km each.
