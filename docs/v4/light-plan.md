# Plan: light everything once, at the end

Status: **all five steps are built** (2026-12-28). Follows [gpu-plan.md](gpu-plan.md). The usual name for this is deferred shading.

Today every solid thing works out its own colour *and* its own light while it is drawn. In the new pipeline it only writes down
what it is made of, and one pass over the screen then lights every pixel once.

## The frame today

| | Pass | What it does |
|---|---|---|
| 1 | Prepare | waves, clouds |
| 2 | Shadows | depth as the sun sees it, in three layers round the camera |
| 3 | Sky | behind everything |
| 4 | **Solid things** | trees, accents, grass, ground, rocks, corals, each with its own shader. **Each looks up colour, bump and shadow, adds sun, sky and haze, and writes the finished colour** |
| 5 | Ambient occlusion | from the depth, darkens the finished picture where things stand close together |
| 6 | Transparent | sea, rivers, clouds, mist, laid over the picture |
| 7 | Finish | smoothing over time, eye, sun rays, tone mapping, colour correction, UI |

Trees, rocks, corals and accents already draw depth first, so hardly any hidden pixel of theirs is lit. Three kinds of waste are left:

- **What is covered later.** Ground that is drawn before the rocks on it is lit, then painted over.
- **Edges of triangles.** The card shades in blocks of 2 x 2 pixels, so along every edge pixels are lit that are then thrown away. Leaves are nearly all edge.
- **Light worked out twice for a pixel**, where soil lies on stone and the two are mixed.

## The frame afterwards

| | Pass | What changes |
|---|---|---|
| 1 to 3 | Prepare, shadows, sky | nothing |
| 4 | **Solid things** | the ground's depth comes first and its textures last, and **they write colour, normal and a few numbers. No shadow, sun, sky or haze** |
| 5a | Ambient occlusion | as today, but it does not touch the picture yet |
| 5b | **Light, new** | **once for each pixel: position from the depth, then shadow, sun, sky, glow of leaves, ambient occlusion and haze** |
| 6, 7 | Transparent, finish | nothing. They get the same lit picture as today |

### What is written for each pixel

| Texture | Bytes | Holds |
|---|---|---|
| Picture, there already (RGBA16F) | 8 | colour times how open the place is; the light pass turns it into the lit colour in place |
| Shape, new (RG16) | 4 | the normal that is lit, bumps included |
| Kind, new (RGBA8) | 4 | the normal of the face itself, for the shadow; how much it glows; which kind of surface |

That is 27 MB more at 2560 x 1332. Kinds are **finished** (leave the colour alone), **plain**, **grass**, **leaf** and **coral**; these differ only in how they glow.

**Finished** lets the two ways stand side by side, so one feature moves over at a time and every step can be compared. Grass stays that way for good:
each blade has its shadow from its foot, and its light costs under 0.1 ms.

## What it can gain

Measured on the RTX 3080 laptop at 2560 x 1332, in the four places of the last round. *Today* is what solid things save when their light is
made nearly free. *Once* is the same light worked out in one pass over the screen.

| Milliseconds | High up | Jungle | River mouth | Coast |
|---|---|---|---|---|
| Light today | 3.2 | 4.5 | 3.7 | 3.1 |
| Light once | 0.8 | 1.1 | 1.1 | 0.8 |
| **At most gained** | **2.5** | **3.4** | **2.6** | **2.3** |
| Whole frame, now | 16.6 | 24.1 | 16.0 | 16.6 |
| Whole frame, at best | 14.1 | 20.6 | 13.3 | 14.3 |

**This is the upper end.** Writing two more textures costs something too; step 2 was there to find out.

**What it does not help:** in the jungle about 8 ms go into the shapes and textures of trees and 5 into shadows. Both stay.

**What else it brings:** sun, shadow and haze stand in one place and not in seven shaders, so tuning them is one edit.
More lights, such as glowing plants, would cost by the pixels that they reach and not by everything drawn.

## The ground: depth first, shaded last

The light pass alone does not keep the ground from working out its textures under rocks and corals. For that it has to be shaded after them.
Tried by only drawing it last (not one pixel changes):

| Milliseconds | High up | Jungle | River mouth | Coast |
|---|---|---|---|---|
| Ground | -0.6 | -0.15 | -0.8 | -1.1 |
| Rocks and corals | +0.65 | +0.05 | +0.55 | +0.85 |
| **Together** | **0** | **-0.1** | **-0.3** | **-0.25** |

Rocks lose nearly all of it again, because the ground no longer hides those behind hills and what is buried of them. So it is drawn twice:

1. its depth alone, before the rocks: under 0.1 ms for a whole layer of the shadow map, which is the same kind of drawing,
2. rocks and corals, hidden by it as today,
3. its textures, only where it still shows.

**Built and measured:** the ground takes 0.5 ms less high up, 1.0 at the coast, 0.4 to 0.8 at the river mouth (two runs) and 0.05 in the jungle, and
rocks and corals cost the same as before. The depth takes under 0.1 ms. At most 0.05% of the pixels change, none by much. Part of it is light, so it does not add up in full with the table before.

## Steps

After each: the same four pictures and profiles, compared pixel by pixel, and a fast turn.

1. **The ground depth first, shaded last.** Small, changes no pixel, and is worth having even without the rest.
2. **The ground's light, as a trial.** The two textures, the light pass, and the ground moved over; all else writes *finished*. The ground is the
   largest part at the river mouth (2.9 of 3.7 ms).
   **Go on only if the river mouth gains at least 1 ms more.** If not, this step comes out again and step 1 stays.
   **Built and measured:** the river mouth gains 1.0 and 1.2 ms (two runs), the coast 0.5; high up and in the jungle nothing yet, as the
   ground is a small part there. At most 0.02% of the pixels change by more than 2 of 255. The light pass takes 0.4 to 1.1 ms, and at the river mouth and
   the coast it is nearly at its full cost already. What is written is in `common/surface.glsl`; each solid shader ends in `writeSurface` or `writeFinished`.
3. **Trees.** Bark, then leaves with their glow. Most of the gain in the jungle (3.9 of 4.5 ms).
   **Built and measured:** the jungle gains 2.2 ms and the place high up 1.8, the other two next to nothing. Trees themselves take 3.3 and 2.4 ms less,
   the light pass 0.9 and 0.3 more. At most 0.05% of the pixels change by more than 2 of 255, in single pixels, such as on the shaded underside of a branch.
4. **Rocks, corals, accents** and the galleries. Rocks last, as they share `landscape` with the ground, which must keep meeting them without a seam.
   **Built and measured:** together they take 0.5 ms less at the coast, 0.4 at the river mouth, 0.2 high up and 0.1 in the jungle; the light pass takes up to 0.1 more.
   At most 0.16% of the pixels change by more than 2 of 255. The stone, the soil on it and the ground at its foot are mixed into one material and lit once.
   Blades of grass, the ground of the grass gallery and the plain test shader still write *finished*.
5. **Ambient occlusion into the light pass.** Saves the step that lays it over the picture. It must go on reading the nearest of each two by two pixels, and slopes from those too: what is between two levels of detail is a weave of both, and with one pixel of the four rock flickered in turns of eight frames.

   **Built and measured:** ambient occlusion and light together take 0.06 to 0.1 ms less. The dark is now taken from the light of the sky and the ground before it
   is added up, no longer from the finished colour, so sunlight that comes through leaves is not darkened any more. At most 1.3% of the pixels change by more
   than 2 of 255. No solid shader but those that write *finished* has light code of its own.

   **Mind ambient occlusion on what moves or morphs.** It is worked out from the depth alone, so the dark in a gap comes and goes with the gap. Watch for it on anything that moves; that has not been tested yet. Most things change their level of detail without it showing. The case that is known is the rock of mountains: large and flat, so that every change of its shade shows. A surface that is not to be darkened says so in what it writes: `darkens` 0 in `common/surface.glsl`, or alpha 0 if it lights itself.

## What may look different

- **Where soil runs out over stone:** today two finished colours are mixed, afterwards two materials, which are then lit. The edge may get a touch
  lighter or darker. The one real change to the look, to be judged by eye.
- **Fine bumps** are kept in 16 bits a direction, so no bands should show in smooth light.
- **Shadows** need the normal of the face, which is why it is written too. Worked out from the depth it would go wrong along every edge.

Not part of this: visibility buffer (writing only the number of the triangle). It would save the edge pixels of the textures as well, but every
shader would have to be written anew.
