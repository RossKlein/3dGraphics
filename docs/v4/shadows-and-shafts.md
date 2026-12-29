# v4 shadows that are needed, and shafts of light

Status: **built** (2026-12-28), and not judged in the game yet. Follows [gpu-plan.md](gpu-plan.md), whose step 4 left shadows for later. What it
brought and where it differs from the plan is at the [end](#what-came-of-it).

**The goal:** draw only the parts of trees whose shadow lands on something in the picture, or in the air in front of it. Then use the same
shadows to light the air, so that the sun comes through the canopy in shafts.

## What was counted

Triangles of trees in the shadow maps for each frame, in millions, at five places inland with one height of the sun:

| | Forest floor | Among the crowns | 200 m up | 660 m up | 1,500 m up |
|---|---|---|---|---|---|
| Now | 7.6 | 8.4 | 5.0 | 2.6 | 1.7 |
| Needed, with the air | 1.7 | 1.3 | 1.9 | 1.2 | 0.3 |
| Left | 22% | 15% | 39% | 47% | 16% |

- **Now** counts the middle and the far layer half, as they are drawn in turn. **Needed** counts all three in full, see step 3.
- The air adds next to nothing: what shades it stands in front of ground that is in the picture too.
- Leaving out what is hidden from the sun as well gains nothing more, so it is not built.
- These are triangles and not milliseconds. In a flight through the canopy shadows took 6.9 of 17.9 ms, 6.6 of them trees.

## The order of a frame

| Now | Then |
|---|---|
| 1. shadows | 1. trees, stones, ground |
| 2. panorama, if one is due | 2. **mark what the shadows are needed for** |
| 3. trees, stones, grass, ground | 3. shadows, only what is marked |
| 4. ambient occlusion, light | 4. panorama, if one is due |
| 5. water, clouds, mist | 5. grass |
| 6. smoothing, sun rays, exposure | 6. ambient occlusion, light |
| | 7. water, clouds, mist, **shafts** |
| | 8. smoothing, exposure |

## Steps

They are built and handed over together. The order is that of the work, so that a mistake is found where it was made.

### 1. The hitch

The newest flight had one frame with 51 ms in the trees' drawing, the one before it 24 ms; older profiles have less than 1 ms there. So it came with
the parts of trees. Suspects: `Hiding.sendParts` makes its buffer anew whenever a shape arrives, stores are made anew when they grow, or a shader is used for the first time.
Time each of them first, then fix the one it is. The new stores for shadows would do the same otherwise.

### 2. The new order

- A new `RenderStage.SHADED` after `OPAQUE`: solid things that look up the shadows while they are drawn. Only grass and its gallery are in it.
- `Renderer` draws the shadows between the two and puts the frame's camera, the target and the viewport back afterwards.
- Nothing is left out yet, so the picture has to be **exactly** as before. That is checked before going on.
- Costs a little: grass no longer hides the ground below it from being drawn, and the depth is copied once more.

### 3. Marks

One small picture for each layer, a number for every 8 x 8 texels: the depth of what is furthest from the sun of all that needs a shadow there. 0 is nothing.

- **Surfaces:** a compute shader goes over all pixels, finds the layer that `shadow.glsl` would read, also the next one where two blend, and marks it.
- **Air:** one line of sight for every 16 x 16 pixels, marked from the camera to what it ends at, one piece at a time. The number of steps is fixed. This also covers the surface of water,
  which is not in the depth yet.
- **Grass** reads the sun at the foot of each clump, which may be hidden while its tips show. So clumps are placed first and mark their foot, and get their sunlight in a second step after the shadows.
- **Wider by one piece** all round, for the blur of the shadows, and then ever coarser levels, as for the depth picture of `Hiding`. 2048 halves evenly, so there are no odd sizes.
- **All three layers are drawn in every frame.** Now two of them take turns, and one that is a frame old would have been drawn for what was in the picture *then*: in a turn, shadows would be
  missing at the edge. Costs about 1.7 ms more on the processor for listing (5.2 now), which waits for the card at present, and draws the ground's and stones' small shadows more often.

### 4. Leaving parts out

- `Hiding` gets a second way to look, for the sun: a box is kept if any mark below it is deeper than its near side. No perspective, and one round instead of two, as the marks are of this very frame.
- Whole trees first, then their parts, as on the screen. The shadow shaders find their records by the list of what is seen.
- How much the card works through comes from the processor, as now. Nothing is cleared with values from an array, which hung the card.
- When a panorama is due, all shadows are drawn, as it looks all round. That is for a moment every 8 to 30 seconds near water, and costs what every frame costs now.
- Only trees are left out. All else together takes 0.3 ms.

### 5. Shafts

- **On half of the picture's pixels across and up,** 16 steps along the line of sight, each with one look into the shadow map and one at the clouds. Each pixel starts a little further on, and the smoothing over
  time takes out the grain. Laid over the picture without running across edges.
- **How much air there is to light:** a little everywhere, and much more where the mist lies (`mist/map.glsl`). So they are strong over swamps and in the morning, and faint at noon.
- **Brightest towards the sun,** gone at night, below the sun's lowest height for shadows, and in the shade of clouds.
- **The mist's own glow towards the sun goes,** or that light would count twice.
- **The sun rays of now** (`GodRaysPass`) smear bright sky across the picture and only work with the sun in view. Both together would be too much. They stay in the code until the new ones are liked.
- **A row in the settings** turns them off, beside ambient occlusion.
- All numbers that change the look stand together at the top of the shader: strength, reach, share of thin air, how much brighter towards the sun.

**To watch:** how fine they get depends on the shadow maps. Up to 60 m a texel is 6 cm, up to 300 m 29 cm, and beyond that leaves have no holes for the sun, so far shafts come only from gaps between crowns.

## How it is checked

- **No shadow may be missing.** A test build draws each shadow map twice in the same frame, whole and with parts left out, and compares every place that is read: surfaces, water, grass and air. The number of
  differences has to be 0. At the five places, in a fast turn, while flying at 100 m/s, with a panorama due, and by the river.
- **With a low sun too,** where shadows are long. All counts so far are for one height of the sun, so the gain may differ there.
- **First at one place with a time limit,** as with everything new on the card.
- **Time** at the five places, before and after in turn, the shafts apart from the rest. Then the 12 tests and the shaders' check.

## What came of it

Milliseconds of the card for a frame, at 2560 x 1332, on the laptop, mean of two runs before and one after:

| | Forest floor | Among the crowns | 200 m up | 660 m up | 1,500 m up |
|---|---|---|---|---|---|
| Before | 22.3 | 18.4 | 15.0 | 13.8 | 13.6 |
| After, shafts off | 21.0 | 15.9 | 14.9 | 12.9 | 13.2 |
| After, shafts on | 21.9 | 16.5 | 15.9 | 13.2 | 13.6 |
| The shafts alone | 0.9 | 0.8 | 0.9 | 0.3 | 0.3 |

The saving is smaller than the count of triangles promised: what shadows cost is mostly the pixels of leaves, a dozen deep, and marks take 0.5 ms.

**Different from the plan:**

- **The panorama marks what it needs too** (`Panorama.mark`), by drawing its depth first. It is due in a third of all frames of a flight and not for a moment
  now and then, so drawing everything for it lost all that was gained.
- **The nearest layer begins with the depth that is needed** in each piece (`shadow/fill_vertex.glsl`) instead of empty, so pixels behind that are dropped before their shader
  runs. Further out it cost more than it saved.
- **A line of sight goes as far as the furthest pixel of its block.** At first it stopped at its own pixel, and the air past a near leaf had no marks.
- **The shafts are given up from 80 to 400 m.** Reaching further, they were a flat haze and not shafts.
- **The hitch** was the driver, which stops for some 40 ms when a list on the card has to grow. All lists now have room from the start, and `Panorama` makes its views only
  once. In a flight of 18 seconds through the crowns at 100 m/s, 4 to 8 frames took longer than 33 ms before and 1 or 2 do now, of about 40 ms. Those left wait for the card; why is not known.

**Checked** by drawing the same frame with the needed shadows and with all: at five places, with five heights of the sun, in a full turn and in a flight at 100 m/s, the pictures
differ about as much as when the same thing is drawn twice. With the shafts off the picture is as before.

**Grain:** the smoothing over time did not take it out, and it showed as static in all shafts. So `shafts/even.glsl` now averages each full set of sixteen starting places, and what is kept is the lit share of the way and not the amount of light, so that thin vines go by their own distance (`shafts/way.glsl`). Most of the static was not from the shafts though, but from what dissolves in a weave of pixels, vines above all: with the camera and the wind standing still, 3.8% of the pixels kept changing by more than 4 of 255 from frame to frame. `temporal/fragment.glsl` now gives a new frame 3% instead of 8 to 15% where nothing moves on the screen (`STILL`), and while the camera stands it keeps in mind what has come and gone (`KEPT`). That leaves 0.02%. In flight it is as before, and with `KEPT` in flight too vines left long trails. What moves by itself, such as waves and leaves in the wind, smeared by that while the camera stood. So the picture's alpha now says how fast each pixel does (`common/speed.glsl`), and a new frame counts for at least as much as the pixels it has moved by, up to the old 8 to 15%. Vines close by in the wind therefore flicker a little again, as they did before.

**To tune:** the numbers at the top of `shafts/gather.glsl`. `STRENGTH` changes all of it, `THIN` is clear air, `MISTY` is mist. Where shafts begin and end is in `shafts/way.glsl`.

## What it should have brought

Guesses, to be replaced by what is measured:

| | Milliseconds |
|---|---|
| Shadows low down | 2 to 3 less |
| Marks | 0.3 to 0.6 more |
| Shafts | 0.5 to 1 more |

So near the ground it should still be faster than now with the shafts on. From high up, where shadows are cheap already, it may come out even or slightly slower.

**If it goes wrong:** should marking cost more than it saves from high up, it is switched off there, as each layer can also be drawn whole.

## To be decided

1. **Do the shafts take the place of the sun rays of now?** Yes. "Light shafts" in the settings menu switches between the two while they are compared, then the old ones go.
2. **How strong?** Proposed: clearly visible under the canopy and in mist, faint in clear air at noon. Settled by eye.
