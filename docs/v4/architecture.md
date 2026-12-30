# v4 Architecture

Status: agreed direction. Build steps 1 to 6 and 8, and the instanced part of 9 (rocks), are implemented; **the rest is not yet**.
Unless a section says "today", it describes the target.
Where another v4 doc disagrees with this one, this one wins.

Many class names below do not exist yet. Search `src/` to check.
Timings come from a 4-core cloud machine on Java 21, not the target PC. Use them as ratios.

---

## 1. Modules

Scene management sits in **Scenes**, not **World View**:
a scene owns a World View, so a World View that also managed scenes would be a circular dependency.

```
Scenes         SceneManager -> Scene (recipe + owned state)
                 |  picks and wires pieces from the modules below
Building       World View | World Data | Streaming | Renderer | UI
blocks           |
Foundation     Config | Platform | Jobs
```

Rules
- Dependencies point down only. No building block knows which scene is using it.
- World Data has no OpenGL. Renderer never generates terrain. Scenes make no OpenGL calls.
- CPU to GPU crossings: immutable `FrameSnapshot`, immutable `TerrainTile`, and GL upload jobs.

### What still couples a world together
- `TerrainFeature` always builds its ground from regions; a world with other ground needs its own feature.
- `GameState` mixes bird and weather data. Nothing uses it yet.

### Detail per module

**Config** - records, shader `#define` generation
- `EngineConfig` (tick rate, workers, budgets), `UserSettings` (what the settings menu changes), `SceneConfig` (per world)
- Values that differ between worlds move out of `World` statics into `SceneConfig`: seed, biome limits, haze,
  ring count, sea level.

**Platform** - GLFW, OpenGL context creation
- `Window`, `InputHandler`, `Engine` loops
- `InputState`: immutable copy of the keys, with the mouse and wheel movement since the last tick. `InputHandler` collects it on the
  render/main thread, as GLFW requires; the update thread takes one per tick
- `RawMouse`: a thread that fetches the mouse's own reports from Windows, many at a time, while the cursor is disabled: movement, buttons
  and wheel. Windows then sends no other messages of the mouse. GLFW takes those on the render thread until none is left, which with a
  mouse of 4000 reports a second took 2.8 ms a frame and 81 at worst; without them it is 0.02 and 0.7. In menus and behind other
  windows the thread stops listening and GLFW has the mouse
- `MouseTravel`: all that the mouse has moved so far. The tick and the frame both read it, so neither takes movement from the other

**Jobs** - worker threads, locks, atomics
- `Job`, `JobScheduler` (workers by the machine: 10 of 16 threads, frame + streaming lanes, GL lane), `CancelToken`; `profile/`: threads note scopes, the profiler thread adds them up into a `Profile`, `GpuTimer` adds the graphics card
- `JobGroup` (cancel everything a scene started), `LoadRecipe` (load on a worker, upload on the GL thread)

**World Data** - noise, concurrent map + LRU, file channels
- `TerrainPipeline`: every step of making the ground, in order. Lives in `Ross.Modules.world.terrain`, see
  [terrain-regions.md](terrain-regions.md)
- `Region`: what the terrain is, over 8 km at 16 m cells, as a list of `RegionPass`es
- `Surface`: exact height and colour at any point, from the regions around it, as a list of `SurfaceLayer`s
- `TileKey`, `TerrainTile`, and `TerrainStore`, which holds the finished regions, tiles and squares of a world
- `Scatter`: places one kind of thing on the ground, square by square (`Layer`, `SquareKey`, `Square`). The rocks are one
- `RockCatalog`, `RockLibrary` (the meshes) and `RockPlacer` (where copies lie), see [rocks.md](rocks.md)
- Later: `Chunk`, for props and edits

**Streaming** - set difference and priority ordering, plain Java
- `TerrainStreamer`: a list of `Anchor`s, the most urgent first (what is drawn, then whatever `TerrainFeature.hold` was asked for, such as the tree of the dive) -> regions, tiles and squares of each `Scatter` to make, keep, cancel. Chunks later

**World View** - quaternions, matrices, elapsed-time movement
- Exists today in `Ross.Modules.view`; `WorldView` owns the pieces below
- `Camera` (position, rotation, FOV), `WorldClock` (time of day, pause)
- `MovementController` interface: `FreeFly`, `Orbit`, later `BirdFlight`
- Makes one `FrameSnapshot` per tick (camera, matrices, sun, haze), which `SceneManager` publishes; no terrain, no OpenGL
- Flight physics that needs ground height gets a read-only height query, not the generator

**Scenes** - composition only. Implemented, see [scene-system.md](scene-system.md)
- `SceneDefinition`: the recipe. Config, movement, features, post passes; a terrain source later
- `Scene`: a running recipe. Owns its World View, job group and GPU resource scope
- `SceneFeature`: one addable piece (sky, terrain, props, water, particles) with an update half and a render half
- `SceneManager`: load, activate, swap, free. One active scene plus one loading

**Renderer** - OpenGL 4.6, GLSL
- `RenderFeature` interface: `stage`, `init`, `draw`; implementations `SkyRenderer`, `TerrainRenderer`, `RockRenderer`,
  `SeaRenderer`, `TeapotRenderer`, `RockGalleryRenderer`
- `Renderer`: the frame function. World buffer (solid things -> ambient occlusion -> light -> water, which mirrors a copy of all that and near by the `Panorama`, clouds) -> smoothing -> post passes -> eye adaptation -> screen -> UI
- `ScatterRenderer`: draws any number of copies of what a `Scatter` placed, see section 3
- `TerrainRing`, `GroundTextures`, shaders, `MeshPool`, `FrameList`, `ModelBuilder`, `Framebuffer`, `PostProcessChain`, `EyeAdaptation`
- `DrawnGround`: lets another feature read the ground exactly as it is drawn
- `GpuScope`: tracks a scene's GL objects and frees them on the GL thread, so features need no `dispose`
- There is no separate render profile: stages order the features, and the recipe holds the post passes

**UI** - RmlUi (JNI); `ProfilerPanel` shows a `Profile` as flame graphs
- `RmlUi`, HUD, pause menu with the settings, debug overlay. All belong to the engine for now, as overlays that stay when worlds change. The HUD
  moves into the recipes once a world needs its own

### Example recipes

| | Overworld | Test world |
|---|---|---|
| Terrain | regions from a seed | none, or flat |
| Movement | `FreeFly`, later `BirdFlight` | `Orbit` |
| Features | sky, terrain, rocks, sea, later props | sky, model |
| Look | haze, god rays, 6 rings | no haze, no post passes |

Keep it to these three interfaces (`MovementController`, `SceneFeature`, `RenderFeature`).
No plugin system, scene files or full ECS until two real worlds need one. Building both worlds above is the test.

## 2. One frame, start to finish

Two loops run at once, both targeting 100 per second (10 ms). They never wait for each other.

**Update tick (update thread)**
1. Platform: take the latest `InputState`.
2. Scenes: `SceneManager` picks the active scene and applies any pending swap.
3. World View: `MovementController` moves the camera by elapsed time; the clock advances.
4. Streaming: list the tiles and chunks needed around the new position; queue missing ones, cancel stale ones.
5. Scenes: each `SceneFeature` updates. Work over about 1 ms goes to the frame lane, and the tick waits for it.
6. World View + Scenes: publish an immutable `FrameSnapshot` (scene id, camera, matrices, sun, haze, feature data).

**In the background (workers, across many frames)**
- `TerrainPipeline` fills a tile or a square of rocks -> `TerrainStore` publishes it. The rings copy tiles from there
  and the rock renderer reads the squares; neither is a GL job.

**Render frame (render thread)**
1. Platform: poll window and input events, after the wait for the screen, so that they are fresh.
2. Renderer: read the newest snapshot once and use only that for the whole frame. `WorldView.look` turns it by what the mouse
   has moved since its tick. The camera itself stays with the update thread, which turns it by the same movement at the next tick.
   Its place is the one between two ticks (`Trail`), a little over a tick ago, as frames and ticks do not keep step: at 57 frames a second every fourth would move half as far as the others.
3. Jobs: run queued GL uploads, up to 2 ms.
4. Renderer: shift each terrain ring to the snapshot camera and copy newly exposed strips from `TerrainStore`.
   Missing tile: use the coarser parent tile and mark the area for replacement. Meanwhile `FrameHelpers` look up the squares of trees and
   other strewn things (`RenderFeature.find`), and then work out what of them each picture shows and write it into the `FrameList`, one thread to
   a feature and picture (`Listing`). The render thread only makes room in the list and sends squares that are new.
5. Renderer: draw the scene's features into the world buffer, by `RenderStage`: solid things, then the shadows that those and the air before
   them need, then what looks up shadows while it is drawn (grass), the light, and what can be seen through, last the shafts of light. See
   [shadows-and-shafts.md](shadows-and-shafts.md): whatever looks up the shadow map must be marked before, or it finds shadows missing.
6. Renderer: smooth the picture (`Smoothing`: by `TemporalBlend`, a blend with the frames before known as TAA, or edges by
   FXAA; either with a slight blur far away or without), then run the scene's post passes, for example god rays,
   and show the result as an eye sees it that is used to the light (`EyeAdaptation`, below). All of this has as many pixels as
   the resolution in the settings menu says (50 to 100 % of the window's, across and up); showing it is what stretches it to
   the window, along a curve that keeps it sharp. The UI always has all pixels. Distant scattered things get simpler a bit sooner at a low
   resolution, as their detail goes by pixels. Light shafts, and the god rays that they replace while they are on, are gathered on half of the picture's pixels across and up.
7. UI: draw HUD and debug overlay.
8. Platform: swap buffers.

**Worked example:** flying at 50 units/s
- Ring 0 shifts one texel every 20 ms: one 256-sample strip copied every other frame.
- A new column of ring-0 tiles is needed every 1.28 s: about 5 tiles, 24 ms of worker time, about 15 ms on 2 workers.
- One tile of margin gives 1.28 s to do it. At 500 units/s it gives 128 ms, still enough on these timings.

**Swapping worlds:** the new scene loads its tiles in the background while the old one (or a loading screen) draws.
When it is ready (today: textures and all rings; later: coarse tiles), the next snapshot names the new scene. The old scene's jobs are cancelled and
its `GpuScope` is freed on the render thread.

### Getting used to the light
Like an iris, the picture opens in the dark and closes in the light (known as eye adaptation or auto exposure).
Built in `EyeAdaptation`; every number to tune is in `res/shaders/exposure/tuning.glsl`.

- **Measuring:** the smoothed picture is shrunk to 48x32 pixels of brightness. On one more pixel the mean of its logarithm is taken,
  without the darkest and the brightest part, and from it how far the eye is to open. That pixel moves there by time, not by
  frames, slower into the dark than into the light. Nothing is read back, so nothing waits.
- **Showing:** the picture is made brighter by that much and gets more contrast the further the eye is open. In an open landscape by day
  the eye is as far closed as it goes and changes nothing. In the same step the picture goes through the tonemapping below.
- **What the sun shines on in a dark place** is brightened less than the rest (`HOLDS_BACK`), and gets little of the added contrast
  (`BRIGHTENS`), in `exposure/opened.glsl`. With all of both, leaves in the sun were almost white while one stood in a jungle.
- **Against the sun** it stays closed (`SUN_CLOSES`), so that trunks, leaves and rocks before the sun are nearly black, as in life. The brightest part of
  the picture does not count in the mean, so without this it opened there too. It goes by how directly one looks at the sun and by how
  much of the picture glares: in a cave or behind a rock with no sky to see it opens as elsewhere.
- **At night** it opens less, and at dusk it hardly does in the open, so that they stay what they are.
- **A new world** or a jump of the camera starts already used to the light.
- **Order:** last before the UI. `TemporalBlend` compares frames, and god rays tell sky from land by fixed brightnesses, so both must see
  the picture as drawn. The measuring comes before the god rays, so that their glare does not close the eye.
- **Shadows are to feel dark.** How dark is `SKY_SHADED` in `common/light.glsl`, for everything that is lit, and not a matter of the eye:
  an eye that opens further makes the sun brighter from cover, but lifts the shade as well and it no longer looks dark.

### Ambient occlusion
Where things stand close together they keep the light of the sky off each other: at the foot of trunks and rocks, in bushes, under ledges.
Built in `AmbientOcclusion` and `LightPass` as GTAO, from the depth of the picture; on and off in the settings menu (`ambientOcclusion`).

- **Three steps** in `res/shaders/occlusion`: `shrink` takes the distance of the nearest of every two by two pixels, `gather` finds how open
  each of those is, and `around`, a part of the light pass, takes that off. Each of 4 by 4 pixels looks in other directions, and `around` takes the
  mean of those on the same surface.
- **Only light from around is taken**, never that of the sun. A solid thing says in `darkens` of `common/surface.glsl` how far it may be darkened;
  the rock of mountains says 0. One that lights itself writes `hideableLight(haze)` of `common/light.glsl` into the alpha instead.
- **Order:** after the solid things, whose depth it needs, and before their light. Water and clouds come later and are not darkened by what is behind them.
- **From high up** it reaches further (`REACH_LEAST`), so that whole crowns and rocks darken each other. It ends at 900 to 1,500 m.
- **How strong** is `STRENGTH` and `DARKEST` in `around.glsl`. 1.5 and 0.12 were too strong: leaves and grass have dark gaps of their own.

### Tonemapping
What is drawn may be brighter than white (1), and AgX (`common/agx.glsl`) makes of it what a screen can show: bright light is pressed
together and goes pale, as on film, instead of being cut off. The numbers are the `TONE_...` ones in `exposure/tuning.glsl`: brightness,
contrast by day and by night, saturation. Plain AgX looks grey and flat here, so it is set between that and its look called Punchy.

- **Darks** have a contrast and a saturation of their own (`TONE_CONTRAST_DARKS`, `TONE_SATURATION_DARKS`; what counts as dark is `AGX_DARK` in
  `common/agx.glsl`). With those of the rest, leaves in the shade came out at a third to three quarters of the brightness they are drawn with.
- **Highlights** are spread up to white again after it (`TONE_HIGHLIGHTS`, `agxHighlights`): AgX shows white as a light grey of 208 of 255, and foam
  in the sun and in half the light were nearly the same grey. Less of it the further the eye has opened, or leaves in the sun would wash out.
- **Beyond white** go the sun and its glow (`DISC_BRIGHT`, `GLOW_BRIGHT` in `sky/fragment.glsl`), clouds in the sun (`BEYOND_WHITE` in
  `clouds/march.glsl`), the sun mirrored in the sea and in streams (`GLITTER_MOST`, `GLINT_STRENGTH`), and foam a little. Whatever is new
  and shines should do so too: 1 is white and comes out as a light grey.
- **Encoding:** all shaders still write colours as displayed, and blend them so; only AgX itself turns them into real light, by 2.2.
- **Buffers** hold 16 bit floating point numbers, twice the size of the ten bits before. `temporal/fragment.glsl` drops what is no
  number, as it would stay in the blend for good.
- **On and off** in the settings menu (`toneMapped`). Off cuts off at white, as before there was tonemapping, but the sun's glow is wider now.

### Shiny leaves
Fresh leaves are waxy: they mirror the sun as a soft spot and the sky as a pale sheen. Built in the light pass (`common/gloss.glsl`, called from
`light/fragment.glsl`), without any map of light or reflections; on and off in the settings menu (`glossyLeaves`). Every number to tune is at the top of `gloss.glsl`.

- **How strong** is `GLOSS_SUN` for the spot and `GLOSS_SKY` for the sheen. `GLOSS_MOST` holds back the spot, or leaves before the sun turn white.
- **At midday** all of it is `GLOSS_MIDDAY` times as strong, which comes in with the height of the sun (`GLOSS_HIGH`), so that a low sun looks as it did. From 3.5 on leaves
  turned milky.
- **Leaves stay green** by three numbers: `GLOSS_ALONG`, as with more whole branches turned into flat grey sheets at a flat angle; `GLOSS_PALE`, which takes blue
  out of the mirrored sky; and `GLOSS_SHADED`, as with 0.25 crowns in the shade were blue.
- **The inside of crowns** and the gaps between leaves do not shine. How open a place is, is painted into the colour of a leaf, so `GLOSS_OPEN` goes by how bright that is.
- **Dull ones:** withered leaves of trees write `AS_DULL` of `common/surface.glsl`, which is lit as `AS_LEAF` but does not shine. Those of bushes, and moss, are left out by
  their low glow.
- **Far away** it is softer (`GLOSS_ROUGH`, `GLOSS_FAR`), so that leaves do not sparkle.
- **Cost:** 0.03 ms in the jungle and nothing to measure elsewhere, at 2560 x 1351 on an RTX 4080 Super, in "light" of the profiler.

### Bloom
What is brighter than white glows a little over what is around it: the sun, its path on the sea, foam and clouds in the sun. Built in `Bloom`, with the shaders in
`res/shaders/bloom`; on and off in the settings menu (`bloom`). Every number to tune is in `bloom/tuning.glsl`.

- **Two steps:** `shrink` keeps what is brighter than white and halves the picture up to 6 times, `widen` lays all sizes over each other, from the smallest up.
- **How strong** is `BLOOM_STRENGTH`: 0.10 could hardly be seen, and from 0.28 on clouds got fuzzy rims. `BLOOM_FROM` is the brightness from which on things glow; lower, and all of a
  bright sky does. `BLOOM_MOST` holds back the sun, which has a glow of its own in the sky shader, and glitter, which would make it flicker.
- **At midday** it is `BLOOM_MIDDAY` times as strong, which comes in with the height of the sun (`BLOOM_HIGH`). The two numbers above are for a low sun: a bright blue sky
  hides more of the glow. From 4 on clouds got fuzzy rims.
- **Order:** after the post-processing, and added in `exposure/fragment.glsl` as real light before the eye and AgX, so with tonemapping on or off. The eye does not measure it.
- **Cost:** 0.10 ms wherever one looks, "bloom" in the profiler, on the same card and at the same size.

### Light from the surroundings
Shade is lit by the sky and by light that the ground throws back. Both take the colours of what is around, in `sunAndSky` of `common/light.glsl`, so ground, rock, trees and grass
all have it. Only the colour changes, and hardly how bright it is. The numbers to tune are at the top of `light.glsl`.

- **Dawn and dusk:** `DUSK_TINTS` is how far shade takes the colours of the sky: orange on the side of the sun, violet on the other. By day and at night it does nothing. At 0.6
  cliffs were too red.
- **Under trees:** `LEAF_LIGHT` is green and a little darker. It ends between 22 and 55 m above the ground (`UNDER_CROWNS`). `GroundType.leafy` says how closed the leaves are
  over each kind of ground. Any greener and trunks turned olive.
- **The ground:** `GROUND_TINTS` is how far the light thrown back takes its colour: yellowish over sand, green over grass.
- **How the light knows:** `SurroundingsRenderer` makes a small map each frame, right after the terrain is prepared, with a point every 16 m up to 2 km from the camera.
  Whoever lights something calls `lookAround` of `common/surroundings.glsl` first. Worlds without that map, such as the galleries, have only the colours of dusk.
- **Not done:** water and foam have light of their own, and mist its own colour.
- **Cost:** 0.01 ms for the map and 0.01 ms in "light", at 2560 x 1351 on an RTX 4080 Super.

### Colour correction
Last of all, in the same step (`exposure/grade.glsl`), with tonemapping on or off: greens lose some of their colour and go towards olive,
at the same brightness; reds and oranges get a little more; what is dark gets slightly cool, what is bright slightly warm, but not the blue sky; and the whole picture gets warmer by `WARMTH`. Yellow, turquoise and blue do
not count as green, so sand and sea keep their colours. The numbers are in `exposure/tuning.glsl` (`GREENS_...`, `REDS_STRONGER`, `..._TINT`, and `..._SATURATION` for mids and highlights without the shadows); on and
off in the settings menu (`colourCorrected`).
- **The matrices** are easy to get turned round: the rows of each add up to 1, or white turns blue.

## 3. Adding new things to a world

The scene split gives a new thing somewhere to plug in (`SceneFeature` + `RenderFeature`).
Its buffers, shaders and jobs come from shared services, so no feature rebuilds that plumbing.

### Three sizes of addition

| Adding | Example | What you write | New GL or job code |
|---|---|---|---|
| **Strewn thing** | rock, oak, coral, grass tuft | layers, a `Scatter` that places it, its models, a `ScatterRenderer` with its shaders | the record of one copy, and binding |
| **Material** | mossy rock, glowing crystal | a `Material`: shader name, textures, render stage | GLSL only |
| **Feature** | water, grass, particles, skinned animals | a feature folder (below) | yes, inside that folder |

Most additions should be the first two.

### Something new on the ground

| Write | It says | The rocks' |
|---|---|---|
| an enum of `Layer`s | how far each class is seen, in what squares it is placed | `RockSize` |
| a `Scatter`, added to the list in `TerrainPipeline` | what lies where in one square, from the seed alone | `RockPlacer` |
| its `Square` | the copies in flat arrays; any words beyond the turn are its own | `RockTile` |
| a `ScatterModel` for each kind | the levels of detail, packed | `RockRecipe` |
| a `ScatterRenderer` | its shaders and the record of one copy that they read | `RockRenderer` |

The rest is shared: making squares around the camera and dropping them, culling, levels of detail, dissolving, shadows, sorting,
and the `FrameList`.

### A feature is one folder

```
features/water/
  WaterFeature.java    update half: what to load, per-tick logic, data for the snapshot. No OpenGL
  WaterRenderer.java   GL half: init, draw, dispose
  WaterConfig.java     tunable values
  water.vert / water.frag
```

Added with one line in a recipe in `Instance/Worlds.java`. Removing the line removes its jobs, buffers and draws. Features live in
`Instance/features/<name>/`; their shaders stay in `res/shaders/<name>/`.

`SceneFeature` hooks (all optional): `load(loader)` asks for what the world needs before it is shown; `update(tick)`; `renderer()`.
`RenderFeature` hooks: `stage()`, `init(gpu)`, `draw(frame)`. Still to come, with chunks: `load(chunk)`, `unload(chunk)` and
`extract(snapshot)`.

### Shared services a feature asks for

**Buffers - `GpuBuffers`** (Renderer). Three kinds cover almost everything:

| Kind | For | Basis |
|---|---|---|
| `MeshPool` | geometry that rarely changes; one per vertex layout | one large buffer, each mesh taking a range of its own size |
| `FrameList` | all instances and draw commands of a frame, of every feature and picture, in the order of drawing | mapped memory in three parts, one to a frame |
| `StreamBuffer` | data rewritten every frame, such as particles | new; three rotating regions so the CPU never writes what the GPU is reading |

Everything allocated is recorded in the scene's `GpuScope`, so features cannot leak it.

Nothing out of sight is drawn, without a feature asking: `MeshPool` keeps the box of every mesh, and its one way to draw a
single mesh wants the `Sight` of the screen or of a shadow layer and tries the box against it. `ScatterRenderer` does the same
for instances. Only what draws with a vertex array of its own has to ask `RenderFrame.sight` itself.

`MeshPool` and `FrameList` exist, and so far serve the rocks: `ScatterRenderer` keeps every level of detail of every
rock in one pool, and writes the instances and indirect draw commands of each frame into the `FrameList`. Which rocks
lie where is the rock stage of the terrain pipeline ([rocks.md](rocks.md)), streamed by `TerrainStreamer` with the tiles.

**Shaders - `ShaderLibrary`** (Renderer)
- Exists today: `ShaderDefines` passes Java constants to a shader, and `#include "common/atmosphere.glsl"` shares GLSL
- Exists today: one `FrameData` uniform block (camera, sun, haze, time) at binding 0. A shader that includes
  `common/frame.glsl` gets these without Java code
- Still to come: loading by name and sharing programs, once a second feature needs the same shader

**Jobs - `LoadRecipe`** (Jobs). A feature describes steps and never touches a queue:

```java
LoadRecipe.cpu("props", cancelled -> placeProps(tile, cancelled))   // worker, streaming lane
          .needs(terrainJob)                                      // waits for terrain
          .group(sceneJobs)
          .thenUpload(data -> instances.put(chunk, data))         // GL thread, inside the 2 ms budget
          .submit(scheduler);
```

The caller sets the name, needed jobs, `JobGroup`, priority and optional cancel token; the recipe creates the jobs and
links them. Game code never creates jobs directly.

**Render stages** (Renderer): Background -> Opaque -> Transparent -> Post -> UI exist today; Cutout goes after Opaque
with the first feature that needs it. Each stage sets depth and blend state.

### Individual objects

`Entity` = id, asset, transform, optional behaviour. Owned by the Scene; static ones stored in their `Chunk`.
Entities hold no GL objects and do not draw themselves; features draw them in batches. Drawing themselves would mean one draw
call per object, and rendering state while an update changes it.

### Rules
- Features do not call each other. They share through `FrameSnapshot`, `TerrainStore` or a named render target.
- Render targets are requested, not reached for. The depth of the solid world
  comes with the `RenderFrame` of the Transparent stage, as a copy made only when a feature uses that stage.
- Jobs and draws carry the feature name, so the flamegraph shows cost per feature.
- A service is added only when a second feature needs it.

### In the way today
- There is no material: each renderer picks its own shader and textures in code, and nothing draws a `TexturedModel`.

## 4. CPU jobs (4 hardware threads)

Today: render thread + update thread (mostly asleep) + **one pool of workers** (3 to 10, by the machine, see `EngineConfig`).
The pool has a frame lane and a streaming lane. Frame jobs go first, and at most 2 streaming jobs run at once,
so a worker is always free for frame work. GL jobs have their own lane, drained by the render thread.
What the frame itself waits for, its draw lists, is done by up to 3 threads of its own (`FrameHelpers`), as the workers may be busy with
jobs of hundreds of milliseconds. The render thread takes part once its own loading is done.

Job size target: about 1-5 ms. Smaller work runs inline; larger work gets split.

| Job | Lane | Size | Depends on | Notes |
|---|---|---|---|---|
| Move camera + publish snapshot | update thread, inline | microseconds | - | `WorldView.advance` and `snapshot`; too small to be a job |
| Plan streaming | update thread, inline | target < 0.1 ms | snapshot | Diffs needed tiles against cache; issues and cancels jobs |
| Generate region (8 km) | stream | about 240 ms measured, one worker | - | Rare: one takes 160 s to cross at 50 units/s |
| Generate tile (64x64 samples) | stream | 8 ms with cliffs, 2.5 ms inland, 0.1 ms open sea | the regions it touches | Coarse levels first, then nearest |
| Place assets for a chunk (via `LoadRecipe`) | stream | to be measured | its level-0 tile | The real use of `dependsOn` |
| Load/save edited chunk | stream | I/O | - | Only edited chunks |
| Copy tiles into rings | render thread, inline | 0.5 ms a frame at 50 units/s, 13 ms for a first fill | tile | `TerrainRing.update` |

Loading a world makes 216 tiles and up to 9 regions: about 2.5 s on 3 workers of the cloud machine.

### Dependencies
The dependency system had problems: double dispatch, chains stuck after a cancel, and jobs running after a failed
dependency. These are fixed. [job-system.md](job-system.md) describes how it works now.

## 5. What reaches the GPU each frame

Now: view and projection matrices, sun, haze and time; a small uniform block that places the rings; any new height and
colour strips; 6 terrain draws, about 630K triangles, with no frustum culling; one indirect multi-draw for all rocks, culled
rock by rock on the CPU; and one round grid with its waves for the sea.

| Work | Today | Verdict |
|---|---|---|
| Height and colour | CPU, in jobs, stored in tiles | Keep on CPU: physics and props need the values too |
| Vertex position, normals | GPU | Correct place |
| Rock on steep ground, its layers, haze | GPU | Correct place |
| Ring index buffers | 6 built; rings 1-5 are identical | Need 2 |
| Sun direction, horizon colour | Derived in two places each | Once, in the snapshot / a shared shader include |

No terrain is generated on the render thread. Per frame: one snapshot, ring offsets, and copies of already-generated tile data.

## 6. Chunks and terrain caching

Three concepts, kept separate:
- **Region** = what the terrain is: land, biome, cliffs, rough height. 512x512 cells of 16 m, about 3 MB. Needed because the rules look
  up to 3.6 km around a cell, so a tile cannot be generated alone. See [terrain-regions.md](terrain-regions.md).
- **Tile** = the exact surface, computed from regions. Key `(level, x, z)`, 64x64 samples spaced `2^level` apart. Disposable.
  All levels are computed the same way; levels 4 and 5 could read region cells directly if that ever costs too much.
- **Chunk** = what lives in a 64x64-unit area: props, edits, save state. Not a mesh.

Flow: `TerrainStreamer` lists the tiles each ring around an anchor needs plus 32 points of margin -> stored already, or a job (after its regions) ->
tile immutable once stored -> ring copies the parts it needs.

- **Memory:** 36 KB per tile (float height, kind of ground, how bare the rock is, dampness), 3 MB per region. While flying, at most about 360 tiles
  and 14 regions: under 60 MB.
- **Missing tile:** the ring shows the coarser level there, then replaces it. The render thread never waits.
- **Cancellation:** queued tiles more than one tile outside the needed area are dropped; stored ones more than two outside are forgotten.
- **Ring textures** are addressed by world position, so one tile is always one unbroken rectangle.
- **Disk:** the seed reproduces terrain, so save only edits, see [collisions-and-changes.md](collisions-and-changes.md). Rock meshes are kept on disk only to load faster.
- **LOD:** the clipmap handles terrain. Rocks pick a mesh level by size on screen. Props and edits would use `Chunk`.

## 7. Config

**Implemented** in `Ross.Modules.config`. Every value has one home:

| Record | Holds |
|---|---|
| `EngineConfig` | tick rate, workers, streaming cap, GL upload budget |
| `UserSettings` | window size, open maximized, FOV, mouse sensitivity, flight sensitivity, flying speed, vsync, frame cap, resolution, light shafts, wireframe, shadow map |
| `SceneConfig` | per world: seed, starting time of day, haze, near plane, camera start and speed |

**Settings that are saved.** `settings.properties` in the working directory (not in git) is read once, when the program
starts, and written only when something is changed in the settings menu. It holds only what differs from
`UserSettings.DEFAULT`, so a default changed in the code still arrives; a value that makes no sense is reported and
ignored. In between, `LiveSettings` holds the settings in memory. The camera, for one, takes its sensitivity from there
each tick, which is why a change applies at once. The menu changes them through `JobModule.changeSettings`, which also
tells the window. Window size, wireframe and shadow map have no row in the menu and apply at the next start. A new row is one entry in
`SettingsMenu.ROWS`.

`World` keeps the grid sizes, and derives what follows from them. The current window size comes from `Window`.
Terrain and rock shaders receive ring sizes and stone colours as `#define`s from `TerrainShader` and `RockShader`. The kinds of ground are in `GroundType`.

## 8. Other review findings

1. **Depth precision (fixed):** the near plane was 0.01, so 24-bit depth resolved only about 6 units at distance
   1000 and 25 at 2040. It is now 1.0, which is 100x better. Geometry closer than 1 unit is clipped.
2. **Far plane (fixed):** it was `-1000`, which only by its sign acted as infinite. `Mat4f.infinitePerspective`
   now makes that deliberate.
3. **LOD changes (fixed):** haze starts at 1000 units but rings end near 127, 255, 510, 1020 and 2040, so detail popped. The outer
   fifth of each ring now morphs onto the surface of the next coarser one, by distance from the camera.
4. **Camera races (fixed):** the update thread publishes one immutable `FrameSnapshot` per tick, and a frame reads it once,
   so a frame can no longer mix two ticks.
5. **Movement ignored elapsed time (fixed):** speed is now `SceneConfig.flySpeed` in units per second, and mouse look is in degrees
   per pixel, so neither depends on tick or frame rate.
6. **Per-vertex colour noise is keyed to each ring's own grid**, so shading changes at ring boundaries.
7. **`JobModule` had too many roles (mostly fixed):** it now only wires window, input, scheduler, `Renderer` and `SceneManager` together.
8. **GPU memory was never freed (fixed):** a world's `GpuScope` is freed on the GL thread once its jobs have ended.
9. **No portable build and few tests:** a Windows `.bat` with a hardcoded LWJGL path, tests are plain mains under `test/`,
   and the RmlUi DLL is Windows-only.

What is solid: the clipmap approach, seamless world-space noise, GL upload budgeting, post-process
structure, uniform caching, and explicit native memory frees.

## 9. Build order

1. Config records; `ShaderLibrary` with `#define`s, includes and the `FrameData` block; near plane fix. **Implemented**,
   except sharing programs in `ShaderLibrary` (section 3).
2. Job system fixes and tests; `JobGroup`, `LoadRecipe`. **Implemented.**
3. World View: camera and movement out of `JobModule` and the layers; `FrameSnapshot`. **Implemented.**
4. Scenes: `SceneDefinition`, `SceneManager`, feature split, render stages, `GpuScope`; the overworld and the teapot world. **Implemented.**
5. Terrain regions: the new land, biome, cliff and depth rules, in an endless world. **Implemented.**
6. Final height, soil colours and a first draft of cliffs and sea; tiles, streaming, rings read from tiles. **Implemented.** The camera
   position stays a `float`: it is accurate to 2 cm up to 200 km out.
7. Rivers, ponds and lakes, cut into the land.
8. Detail per level and morphing between rings: **implemented**, brought forward. Still to do: soft biome borders; ground textures, without
   stretching on cliff faces; splitting each cell along the diagonal that follows the ground, which removes the teeth left on steep edges.
9. `MeshPool`, `FrameList`, `Scatter` and `ScatterRenderer`: **implemented**, for rocks. Still to do: chunks, and
   one thing drawn as several pieces, for the trees ([trees.md](trees.md)).
10. Generated data: a save per world, a texture pool and one way to upload. **Planned** in [generated-data.md](generated-data.md).
    Collisions, permanent numbers for things, and what is saved of a changed world: **planned** in [collisions-and-changes.md](collisions-and-changes.md).
11. Water surface: waves and foam. **The open sea and the coast are implemented**, rivers are planned, see [water.md](water.md).

## 10. How to check each step
- Job system: the tests in `test/Ross/Modules` pass.
- Scenes: swapping between the two worlds repeatedly leaves no jobs or GL objects behind. Checked for step 4: 20 swaps, plus
  requests in the middle of loads, return to the same counts.
- Regions: overlapping regions agree on every cell (`RegionTest`), and `RegionMap` draws a map and compares its averages with the spec.
- Terrain: the flamegraph shows no terrain generation on the render thread.
- Rocks: the tests in `test/Ross/Modules/rock` and `world/terrain/placement` pass; F3 shows the gallery.
- Visual checks: the engine also runs on Linux with software OpenGL 4.6 under a virtual display, without the
  RmlUi HUD. Only real frame rates need the target PC.
