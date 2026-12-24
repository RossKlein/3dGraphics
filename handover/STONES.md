# Stone textures

## Your picks, and where they stand
| Stones | State |
|---|---|
| 2 7 8 9 10 12 14 18, 13a 13b 13c, 15a 15c | **Locked.** All 28 textures checked: same bytes as you saw. 14 is the "11/10" |
| 1 3 4 5 6 16 20 | Reworked, `pictures/stone_*.jpg`, old beside new. **You have not seen them yet** |
| 11 17 19, 15b, old 13, old 15 | Removed |

What you asked for, and what the lead sees in the pictures:

| Stone | You asked | Now |
|---|---|---|
| 1, 3 | Uneven layers, thick and thin, fading | Done, fewer and more broken lines |
| 4 | Not machine-chiselled, worn cross-beds of unequal size | Regular lines gone, but there is a dark knot in the middle and the beds hardly read as beds. **Needs another try** |
| 5, 20 | Surface stays, ragged breaks for the circles | Done |
| 6 | About a third of the lines, the rest thinner | Nearly all lines are gone, which is **more than asked** |
| 16 | Calm faces, long torn steps in one direction | Done. Several steps lie close and parallel: check that it does not look too regular |

The helper was stopped in the middle of this, right after a change to 1, 3, 4, 6 and 16.

## What `stones.patch` holds
`Modules/stone/` (recipes, `StoneMaker.VERSION` 2) and `Modules/texture/` (`Conchoids` for ragged breaks, `Blocks` for the
13s, `Strata` for uneven layers and long steps; `Faults` is gone). The gallery on F5 shows the 20 stones of the final
list with your numbers. Raise `StoneMaker.VERSION` whenever a recipe changes, or old files are used.

Locked ones: after touching anything in `Modules/texture`, make them again and compare with
`tools/locked-stones.sha256` (`tools/StonePreview.java.txt` writes the files; its paths need changing).

## Next: the real cliffs and mountains
- Each world draws a few stones by its seed: pale ones for dry places, slates (16, 18) for humid ones, as rocks are
  coloured today.
- `res/shaders/rock/fragment.glsl` takes over the method of `res/shaders/stone/fragment.glsl`: real metres, following
  the rock's own layers, shifted and turned per rock, never turned where a recipe is `directed`.
- Each instance carries the layer number of its stone, so that all rocks still go out in one draw.
- The old brick pattern goes (`rockSheets` in `common/rock.glsl`).
- Bare rock ground beside the rocks gets the same stone, or the seam shows.
- Textures go through `MadeStore` with the world; about 60 MB of video memory for 10 stones.
- Measure with `tools/Bench.java` before and after, near a mountain.
