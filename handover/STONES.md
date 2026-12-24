# Stone textures

## Your picks, and where they stand
**All 20 stones are final** (24 December 2026): 1 to 10, 12, 13a 13b 13c, 14, 15a 15c, 16, 18, 20. Removed: 11 17 19, 15b,
old 13, old 15. All 45 textures are in `tools/locked-stones.sha256`.

The code in `src` is ahead of `stones.patch` in three stones, so do not apply the patch again:

| Stone | Now |
|---|---|
| 4 | The large texture of the patch over the fine one of before, on every face |
| 6 | About a third of the lines of before, thinner |
| 16 | As before the patch. Its name is part of its seed: renaming a stone changes it |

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
