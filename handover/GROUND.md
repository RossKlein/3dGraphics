# Ground textures

This is the **base layer** only: moss, rocks, branches and roots come on top later. Forest floors are dead leaves and
dirt, dry places loose sand.

## Your picks, and where they stand
| Kind | Numbers | State |
|---|---|---|
| Grass, swamp, sand, coral | 6 7 8, 13 14, 17 18 20, 25 26 | **Locked.** Checked: same bytes as in the pages you saw |
| Jungle | 1 2 3 | New: dead leaves on dirt. `pictures/changed_*.jpg` |
| Light canopy | 4 5 | More dead leaves and dirt, fewer sprouts |
| Cloud forest | 15 16 | New: dark, wet, half-rotted leaves on grey-brown mud |
| Coast grass | 9 10 | Mostly sand, thin loose clumps |
| Dry scrub | 11 12 | New: flat darker sand, a few dry tufts, straw |
| Loose sand | 19 | Replaces the smooth wet sand |
| Gravel | 21 to 24 | Small, even, round |

**You have not seen the changed ones yet.** They count as final only when you say so. The lead looked at them and found
them to match your words.

## What `ground.patch` holds
- Recipes: `Modules/soil/` (`SoilRecipes`, `Plants`, `SoilRecipe`, `SoilMaker`) and the painting helpers in
  `Modules/texture/`.
- `SoilChoice`: picks one version of each kind from the world's seed.
- `GroundType`: the mean colours. A texture is brought to its kind's mean, so changing one changes the texture. Leave
  the rows of the locked kinds alone.
- `TexturePool` takes a format, `GroundTextures` holds two pools (colour + height, slopes), `soil.glsl` reads them.
- 13 textures of 1024 x 1024 for 2 x 2 m, about 100 MB of video memory, 2 to 12 s each to make on one core.

It drew without GL errors here in one view. It was not yet looked at in the real game after merging.

## To do
1. **Measure on the card** with `tools/Bench.java` against the table in `NEXT.md`. Goal: no slower than the ground
   pushed today. If it misses the goal, tell the user the numbers before pushing.
   If it is slow, look here first: `soilRead` runs up to twice for a pixel, with up to four texture reads each; the
   reads near `PICK_BAND`; anisotropic filtering, which this patch lowers from 16 to 4 for every `TexturePool`, **the
   stones too** (make it a parameter if the stones look worse for it).
2. **`MadeStore`:** `TerrainFeature.load` makes the textures anew on every start. Keep them like the rocks and stones,
   with a recipe such as `TextureRecipe`; the store of the world is made in `Worlds.java`. Needs a version number that
   is raised whenever a recipe changes, as `StoneMaker.VERSION`.
3. **Green from afar:** you chose this. The floors of the forests are brown now, but from above a forest should be green.
   Give each forest kind (`LIGHT_CANOPY`, `DENSE_JUNGLE`, `SWAMP_FOREST`, `CLOUD_FOREST`) a treetop colour, and fade the
   floor to it between about 60 and 200 m from the camera. One removable block in `soil.glsl`; the feet of rocks use the
   same function, or a seam shows. The greens of before: canopy `42803A`, jungle `1D5931`, cloud forest `35654F`.
4. **Beaches:** the loose sand as the main sand, rippled sand in broad patches. Now a beach has one sand texture.
5. Look at borders between kinds, repeats from 15 m and 250 m up, and the feet of rocks.
