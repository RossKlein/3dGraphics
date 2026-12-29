# v4 GPU plan

Status: **all four steps are built** (2026-12-27), see [Results](#results). From a review of everything the graphics card holds and does in a frame. The structure stays as it
is (shared instance list, mesh and texture pools, few draw calls); these steps take out work that is done over and over, or for nothing.

Order: **1** shadows, **2** ground, **3** rocks and corals, then a profile on both machines, **4** hiding. After each step: look first,
then tests and timing. Shading the ground after everything is placed (deferred shading) is a round of its own afterwards, see [light-plan.md](light-plan.md).

## What was measured

RTX 3080 laptop, 2560 x 1332, full resolution, three places. Frames of 26 to 38 ms.

| What | Number |
|---|---|
| Ground | 6.6 to 22 ms, nearly all of it pixels |
| Rocks | 2.9 to 9.6 ms; 9.6 ms for under 5% of the picture |
| Dissolving rocks | 68 to 92% of the shaded pixels are thrown away again |
| Corals | up to five triangles in view for each pixel they fill, about 2 ms |
| Near shadows of trees from 660 m up | 3.4 ms, and not one texel is written |
| Kinds of ground read from one point instead of blended for each pixel | frame 31 to 22 ms and 38 to 21 ms. A best case: that test had no wide borders |

Tried and not worth it: leaf vertices in the order they are drawn (no gain). Not tried, as they can gain next to nothing: fewer shaders (about 50, each bound
a few times a frame), one buffer for sea, water, grass and rings.

## Results

Milliseconds of the graphics card for a frame, RTX 3080 laptop, 2560 x 1332, full resolution, always the same four places.

| After | High up | Jungle | River mouth | Coast |
|---|---|---|---|---|
| Before | 31.8 | 26.7 | 36.4 | 34.9 |
| 1. Shadows | 27.1 | 26.4 | 35.8 | 34.2 |
| 2. Ground | 21.4 | 24.9 | 20.9 | 22.8 |
| 3. Rocks and corals | 16.2 | 24.4 | 15.9 | 16.3 |
| 4. Hiding | 16.6 | 24.1 | 16.0 | 16.6 |

- **The look:** step 1 sharpens some shadows from high up (1.4% of the pixels there); steps 2 and 3 change at most 0.3% of the pixels, by next to nothing.
- **What cost the most was not in the plan:** arrays in shaders that are asked by a number not known beforehand. Written out with constant numbers, the ground
  took 8 ms in place of 19 at the river mouth, and the grass pictures on rocks 3 ms less at the coast (`grass/cover.glsl`).
- **3a** is done for all copies, not only those that dissolve: first depth, then light.
- **3b was tried and taken out again.** Rocks cost pixels and not triangles, which are 3 to 12 pixels large already. A least size gained 0.2 ms on
  corals and made them visibly smoother.
- **3c** is there as a safety net only, at 600,000 triangles each for rocks and corals and 300,000 for accents: at 300,000 the mountains lost some of their ledges.
- **4 is for trees on the screen only** (`Hiding`, `shaders/hiding`). Standing still not one pixel changes, and in a fast turn next to none. (Trees may
  show a few leaves more or less from run to run then: `Thinning` goes by the real clock, with or without hiding.) In the jungle it draws 1,200 of 4,200 trees, which gains 0.4 ms;
  where there are few trees it costs up to 0.3 ms. With three times as many trees the jungle takes 27.6 ms in place of 30.6.
  Rocks were left out of it: in the jungle all of them together take 0.3 ms by now.
- **Leaves are coloured only on trees that show** (`Hiding.shown`, later than the rest of this round). Boxes let far trees through wherever there is a gap: in the
  jungle 45% of the leaf triangles were of trees with no pixel in front. The first pass now writes the number of each tree beside the depth, into a texture of the
  light pass that the colours overwrite; what is left there is coloured. Saves 1.1 ms in the jungle, nothing from high up, and changes no pixel.
  Their depth still has to be drawn, as only that tells who is in front.
- **Parts of trees** (2026-12-28, `TreeMesh.part`, `Hiding`): a tree that shows is mostly hidden itself. Its triangles are now in parts of 64 to 1,024 that are close
  together, each with a box. The card first looks at whole trees, then at the parts of those that show, and draws and colours only what is left. Five places inland:

  | | Forest floor | Among the crowns | 200 m up | 660 m up | 1,500 m up |
  |---|---|---|---|---|---|
  | Before | 24.0 | 20.7 | 15.5 | 13.8 | 13.9 |
  | After | 22.5 | 18.3 | 14.7 | 13.4 | 12.9 |

  At most 0.4% of the pixels change, all but a few by next to nothing: patches of light and shade on the forest floor. Shadows take 0.2 ms more low down, as thinned trees are now thinned part by part.
  The parts wait in a queue. How many of them the card works through is a fixed number: it once went by a number in the queue's head, the reset of that number sometimes left garbage there, and the card hung.
- **What is left in the jungle** is the trees themselves: about 8 of 22 ms on the screen and 5 in shadows, where parts were not left out yet. That is built since, see [shadows-and-shafts.md](shadows-and-shafts.md).

## 1. Shadows that follow what can be seen

**Now:** three boxes round the camera, 60, 300 and 1,500 m to each side. High up the near one hangs in the air, but every tree below it on the
sun's line is still drawn, because a layer has four sides and no far end.

- **a. A far end for each layer.** `Sight` gets a fifth plane for shadow layers: what lies wholly beyond the depth that
  `ShadowMap.placeLayer` covers is not listed. A layer with nothing in it is only cleared. The look does not change.
- **b. Layers that widen with height.** The nearest thing to be seen is as far off as the ground. So the middle layer grows from 300 to 600 m or
  so once the camera is some 400 m up: shadows from high up get *sharper* than today, where all beyond 300 m uses the coarse far layer.
  - In fixed steps and not gradually, with some play between up and down, or shadow edges would crawl.
  - It needs the height above the ground, which the renderer does not know today: it goes into the frame's snapshot.
  - The version a tree casts with goes by the size of a texel, no longer by the number of the layer (`Versions.CASTING`).

**Done when:** from 660 m up the near layer costs nothing, and nothing looks different low down. b is judged by eye.

## 2. Ground that is blended once

**Now:** `soilAround` and `soilWiden` in `common/soil.glsl` blend the kinds of ground from 16 to 64 points, for every pixel, in the ground,
the rocks and the corals. What comes out only changes when the terrain does.

- **a. A texture of shares.** For each point of rings 2 to 5, the only ones the blend reads, how much of each kind there is, wide borders
  included. 16 shares of one byte each, in four RGBA8 layers a ring: about 17 MB, with two texels to a cell so that borders stay round. The card blends between points by itself, so a pixel needs four reads.
- **b. Filled by a compute shader** with the same code as today, when a ring moves or a tile arrives. At first the whole ring (guess: 0.2 ms, in
  few frames); only the new strips if that shows. A strip has to include a margin, as the wide look reaches about 12 points out, and has to be
  done again when a *coarser* ring gets a tile.
- **c. `soilAt` reads it.** Ground, rocks and corals all go through it, so they stay alike where they meet. This is the finished surface that
  other things can read later, and deferred shading would read it too.

**To watch:** how far mud runs out depends on the exact height of the pixel, so that last mix stays in the pixel shader; it takes one of the two shares
that are free (there are 14 kinds). Where one ring turns into the next, both are read, as today.

**Done when:** before and after pictures of beach, mud, river mouth and jungle floor look alike, and rocks meet the ground without a seam.

## 3. Rocks and corals

- **a. Depth first for what dissolves.** As the leaves do it: first only the depth with the holes of the dither, then light only what is in front
  (`GL_EQUAL`, early tests). For the second program of rocks, corals and accents, so it belongs in `ScatterRenderer`. The look does not change.
  Both programs have to put a point at the very same depth: `invariant gl_Position`.
- **b. Simpler far away.** A level is chosen by how far its outline is off, which says nothing about how small its triangles get. It also gets a least
  size for a triangle, in pixels. The furthest level of a rock has 96 triangles, which may need one below it; the rocks would then be made anew once.
- **c. A limit on triangles** for each of rocks and corals, as trees have. Above it all of them go over to simpler levels a little sooner,
  slowly, so that nothing jumps; none is left out. To start with 300,000 for rocks and 150,000 for corals (guess; today up to 410,000 and 710,000).

**Done when:** a is seen to change nothing; b and c are judged by eye on a mountain and over a reef.

## 4. Leaving out what is hidden

**Now:** only what is outside the view is left out. `Thinning` guesses which trees are covered and takes leaves off them, but no tree is
skipped. Boxes tested against the depth of the finished picture, in one jungle and by one mountain:

| From | Trees hidden | Of their leaf triangles | Of rock triangles |
|---|---|---|---|
| 20 m up | 64% | 7% | 66% |
| 80 m up, two directions | 59 to 90% | 7 to 11% | 39 to 86% |
| 250 m up | 18% | 5% | 26% |
| 80 m up by a mountain | 37% | 29% | 20% |

- **Hidden trees are mostly far ones, which are cheap already.** So today this gains little. It pays once there are several times more trees,
  because then their number is what costs.
- **Not on the processor against hills**, as [trees.md](trees.md) had it: the ground alone hides at most 1% of the leaf triangles.
- **On the card, against the depth picture:** the processor lists what may be in view as today. A compute shader leaves out what is hidden and
  writes how many of each are drawn into the commands, which the card reads from a buffer already.
- **In two rounds,** or things would appear a frame late when the camera turns: first what was seen in the last frame, then a small depth
  picture from that, then whatever else it shows to be visible.
- **First for trees and rocks on the screen.** Shadows only if the profile says so; `Thinning` stays.

**Done when:** nothing flickers in a fast turn low over the jungle, and a denser test forest costs clearly less than without it.
