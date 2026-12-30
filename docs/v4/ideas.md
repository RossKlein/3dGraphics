# v4 Ideas

Not built, and not agreed in detail. What is left of older plans that were replaced; those are in git before this file.
[architecture.md](architecture.md) has what is decided.

## Trees
They have a plan of their own: [trees.md](trees.md).

## Ground
- Leaving out ground hidden behind hills is not worth it: its triangles cost 0.05 ms, and hidden pixels are skipped already.
- **Grass** has notes of its own: [grass.md](grass.md). [forest-floor-and-tufts.md](forest-floor-and-tufts.md) is how another project does it, and the forest floor.
- **Painted ground textures** (grass, jungle, canopy floors, scrub, gravel) were made and partly chosen, but never merged:
  `git show f893b2e:handover/GROUND.md` and `handover/ground.patch` beside it. Only the sands came from there.
- **Bushes, moss and dead wood** stand in a gallery and are still to be placed: [accents.md](accents.md).
- Roots; round boulders on peaks; jagged waterline; borders between biomes.

## World
- `world.save` and a list of worlds, see [generated-data.md](generated-data.md).
- Rivers; the sea receiving shadows; collision.

## Checking textures
The checksums of the 45 final stone textures and the program that writes them are in git: `f893b2e`, `handover/tools/`. To be
compared after any change in `Modules/texture`.
