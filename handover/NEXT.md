# Next steps (temporary, delete this folder when done)

State: 24 December 2026, branch `claude/buffer-pipeline-lod-design-rc9lk2`. Everything in `src` and `res` works and is
tested. The unfinished work is here as two patches on top of the commit before this folder.

| File | What it is |
|---|---|
| `GROUND.md` + `ground.patch` | Ground textures and their use in the world |
| `STONES.md` + `stones.patch` | The final list of stones for the gallery (F5), then for the real cliffs |
| `pictures/` | Changed textures, old beside new |
| `tools/` | Timing program, preview programs, checksums of the locked textures |
| `forest-floor-and-tufts.md` | Your write-up for the grass tufts later |

    git apply --3way handover/ground.patch
    git apply --3way handover/stones.patch

Both compile, and both apply together. No tests were run on either.

## Order
1. Look at `pictures/` and say which textures are final.
2. Ground in the world: measure on the graphics card, green from afar, commit (`GROUND.md`).
3. Stone gallery with the final list, commit (`STONES.md`).
4. Stones on the real cliffs and mountains, commit (`STONES.md`).
5. Update `docs/v4/rocks.md`, `terrain-regions.md`, `generated-data.md`. All tests. Push. No pull request unless asked.

Later: moss, rocks, branches and roots on the ground; grass tufts; round boulders on peaks; `world.save` and a list of
worlds; sea receiving shadows; collision; rivers.

## How you wanted it done
- One commit for each large block, a few smaller ones inside it.
- Sonnet helpers on medium write the code in small tasks with the big picture explained. The lead researches, writes
  stubs, reviews, and only writes code when a helper gets it wrong.
- Few tests: only high-level features or risky things. Not after every step, but all at the end.
- Rock: sharp, varied, sheer, big and bold, not crumbly. Pale in arid places, slate in humid ones.
- No baked shading: all light and dark comes from the sun. Pictures with sun shadows off unless a check needs them.
- Everything follows from position and seed. The world is endless.

## Speed on the RTX 3080 Laptop, 1920 x 1080, milliseconds a frame
Seed `deadbeefcafebabe`. "Before" is `6a267d3` (one colour per grid point), "pushed" is `fbd5792` (ground per pixel).

| View | Ground: before | Ground: pushed | + rocks: before | + rocks: pushed | + shadows: before | + shadows: pushed |
|---|---|---|---|---|---|---|
| 3 m up, inland | 0.35 | 0.64 | 0.52 | 0.85 | 1.36 | 1.72 |
| 15 m up, inland | 0.38 | 0.71 | 0.56 | 0.93 | 1.54 | 1.93 |
| 250 m up, inland | 0.42 | 0.78 | 0.54 | 0.92 | 1.57 | 2.01 |
| 3 m up, beach | 0.36 | 0.65 | 0.45 | 0.74 | 1.29 | 1.59 |

So the graphics card is nowhere near a limit: 2 ms a frame leaves room for 500 frames a second. The new ground textures
were **not** measured on the card yet. In a slow software renderer they cost 2 to 3 times the ground of "before", which
says little about a real card.

100 FPS in the gallery is most likely the engine's own cap (`maxFps`), not a limit of the card.

## Timing program
`tools/Bench.java` + `Load.java` + `Soils.java`. `Soils` needs `ground.patch`; without it, leave its `load` empty.

    javac --release 17 -nowarn -d out-bench -cp "C:\winbin\lwjgl-opengl-new\*" -sourcepath src handover\tools\Bench.java handover\tools\Load.java handover\tools\Soils.java
    java -cp "out-bench;res;C:\winbin\lwjgl-opengl-new\*" Bench 1920 1080 200 1 gjs3,864,-1968,3,30,8 gjs15,864,-1968,15,30,28 gjs250,864,-1968,250,30,250 beach3,1280,-2192,3,200,8

It opens a hidden window. The rocks it makes go to `made/` in the folder it runs in, so run it in a copy.

## Tests
Each is a `main`: `Ross.Modules.{JobTest, LoadRecipeTest, JobGroupTest, WorldViewTest, SceneManagerTest, JobSchedulerTest}`,
`Ross.Modules.rock.RockTest`, `Ross.Modules.world.terrain.placement.RockPlacerTest`,
`Ross.Modules.world.terrain.region.RegionTest`, `Ross.Modules.world.terrain.surface.SurfaceTest`,
`Ross.Instance.features.rocks.MadeStoreTest`. All 11 passed on the pushed code.

Load times on two cores with `MadeStore`: a world 68 s the first time, 7 s after; the stone gallery 146 s, then 1 s.

## Still open with you
- Are the "VIDEO to HOST memory" messages from OpenGL gone during map generation?
- FPS near a mountain in the real game, shadows on and off (F6).
