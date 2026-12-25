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
- `EngineConfig` (tick rate, workers, budgets), `UserSettings` (resolution, FOV, vsync), `SceneConfig` (per world)
- Values that differ between worlds move out of `World` statics into `SceneConfig`: seed, biome limits, haze,
  ring count, sea level.

**Platform** - GLFW, OpenGL context creation
- `Window`, `InputHandler`, `Engine` loops
- `InputState`: immutable copy of the keys, with the mouse and wheel movement since the last tick. `InputHandler` collects it on the
  render/main thread, as GLFW requires; the update thread takes one per tick

**Jobs** - worker threads, locks, atomics
- `Job`, `JobScheduler` (workers by the machine: 10 of 16 threads, frame + streaming lanes, GL lane), `CancelToken`; `profile/`: threads note scopes, the profiler thread adds them up into a `Profile`, `GpuTimer` adds the graphics card
- `JobGroup` (cancel everything a scene started), `LoadRecipe` (load on a worker, upload on the GL thread)

**World Data** - noise, concurrent map + LRU, file channels
- `TerrainPipeline`: every step of making the ground, in order. Lives in `Ross.Modules.world.terrain`, see
  [terrain-regions.md](terrain-regions.md)
- `Region`: what the terrain is, over 8 km at 16 m cells, as a list of `RegionPass`es
- `Surface`: exact height and colour at any point, from the regions around it, as a list of `SurfaceLayer`s
- `TileKey`, `TerrainTile`, and `TerrainStore`, which holds the finished regions, tiles and rocks of a world
- `RockCatalog`, `RockLibrary` (the meshes) and `RockPlacer` (where copies lie), see [rocks.md](rocks.md)
- Later: `Chunk`, for props and edits

**Streaming** - set difference and priority ordering, plain Java
- `TerrainStreamer`: camera position -> regions, tiles and squares of rocks to make, keep, cancel. Chunks later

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
- `Renderer`: the frame function. World buffer -> post passes -> screen -> UI
- `TerrainRing`, `GroundTextures`, shaders, `MeshPool`, `FrameList`, `ModelBuilder`, `Framebuffer`, `PostProcessChain`
- `DrawnGround`: lets another feature read the ground exactly as it is drawn
- `GpuScope`: tracks a scene's GL objects and frees them on the GL thread, so features need no `dispose`
- There is no separate render profile: stages order the features, and the recipe holds the post passes

**UI** - RmlUi (JNI); `ProfilerPanel` shows a `Profile` as flame graphs
- `RmlUi`, HUD, pause menu, debug overlay. All belong to the engine for now, as overlays that stay when worlds change. The HUD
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
1. Platform: poll window and input events.
2. Renderer: read the newest snapshot once and use only that for the whole frame.
3. Jobs: run queued GL uploads, up to 2 ms.
4. Renderer: shift each terrain ring to the snapshot camera and copy newly exposed strips from `TerrainStore`.
   Missing tile: use the coarser parent tile and mark the area for replacement.
5. Renderer: draw the scene's features into the world buffer: sky, terrain (nearest ring first), rocks, sea.
6. Renderer: run the scene's post passes, for example god rays.
7. UI: draw HUD and debug overlay.
8. Platform: swap buffers.

**Worked example:** flying at 50 units/s
- Ring 0 shifts one texel every 20 ms: one 256-sample strip copied every other frame.
- A new column of ring-0 tiles is needed every 1.28 s: about 5 tiles, 24 ms of worker time, about 15 ms on 2 workers.
- One tile of margin gives 1.28 s to do it. At 500 units/s it gives 128 ms, still enough on these timings.

**Swapping worlds:** the new scene loads its tiles in the background while the old one (or a loading screen) draws.
When it is ready (today: textures and all rings; later: coarse tiles), the next snapshot names the new scene. The old scene's jobs are cancelled and
its `GpuScope` is freed on the render thread.

## 3. Adding new things to a world

The scene split gives a new thing somewhere to plug in (`SceneFeature` + `RenderFeature`).
Its buffers, shaders and jobs come from shared services, so no feature rebuilds that plumbing.

### Three sizes of addition

| Adding | Example | What you write | New GL or job code |
|---|---|---|---|
| **Asset** | rock, oak, ruin | an `AssetDef`: mesh, material, LOD distances, placement rule | none |
| **Material** | mossy rock, glowing crystal | a `Material`: shader name, textures, render stage | GLSL only |
| **Feature** | water, grass, particles, skinned animals | a feature folder (below) | yes, inside that folder |

Most additions should be the first two. `InstancedMeshFeature` draws every static asset; a skinned version comes with animation.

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
| `FrameList` | all instances and draw commands of a frame, of every feature and picture, in the order of drawing | `InstanceBatch` in `entity-system.md`, but updating one block rather than rebuilding all |
| `StreamBuffer` | data rewritten every frame, such as particles | new; three rotating regions so the CPU never writes what the GPU is reading |

Everything allocated is recorded in the scene's `GpuScope`, so features cannot leak it.

`MeshPool` and `FrameList` exist, and so far serve the rocks: `RockRenderer` keeps every level of detail of every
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
links them. This keeps the rule already in `entity-system.md`: game code never creates jobs directly.

**Render stages** (Renderer): Background -> Opaque -> Transparent -> Post -> UI exist today; Cutout goes after Opaque
with the first feature that needs it. Each stage sets depth and blend state, replacing the render layer numbers in
`entity-system.md`.

### Individual objects

`Entity` = id, asset, transform, optional behaviour. Owned by the Scene; static ones stored in their `Chunk`.
Entities hold no GL objects and do not draw themselves; features draw them in batches.
This changes `entity-system.md`, where each `GameObject` has its own `render()` and jobs: one draw call per object,
and render reading state while update changes it.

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
rock by rock on the CPU; and one full-screen pass for the sea.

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

Flow: `TerrainStreamer` lists the tiles each ring needs plus 32 points of margin -> stored already, or a job (after its regions) ->
tile immutable once stored -> ring copies the parts it needs.

- **Memory:** 36 KB per tile (float height, kind of ground, how bare the rock is, dampness), 3 MB per region. While flying, at most about 360 tiles
  and 14 regions: under 60 MB.
- **Missing tile:** the ring shows the coarser level there, then replaces it. The render thread never waits.
- **Cancellation:** queued tiles more than one tile outside the needed area are dropped; stored ones more than two outside are forgotten.
- **Ring textures** are addressed by world position, so one tile is always one unbroken rectangle.
- **Disk:** the seed reproduces terrain, so save only edits. Rock meshes are kept on disk only to load faster.
- **LOD:** the clipmap handles terrain. Rocks pick a mesh level by size on screen. Props and edits would use `Chunk`.

## 7. Config

**Implemented** in `Ross.Modules.config`. Every value has one home:

| Record | Holds |
|---|---|
| `EngineConfig` | tick rate, workers, streaming cap, GL upload budget |
| `UserSettings` | starting window size, FOV, mouse sensitivity, vsync, frame cap, wireframe |
| `SceneConfig` | per world: seed, starting time of day, haze, near plane, camera start and speed |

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
9. `MeshPool` and `FrameList`: **implemented**, for rocks. Still to do: `InstancedMeshFeature` and chunks. Test: a second
   asset with no new Java classes.
10. Generated data: a save per world, a texture pool and one way to upload. **Planned** in [generated-data.md](generated-data.md).
11. Water surface: waves and moving foam on the flat sea. Test: nothing outside `features/sea/` changes.

## 10. How to check each step
- Job system: the tests in `test/Ross/Modules` pass.
- Scenes: swapping between the two worlds repeatedly leaves no jobs or GL objects behind. Checked for step 4: 20 swaps, plus
  requests in the middle of loads, return to the same counts.
- Regions: overlapping regions agree on every cell (`RegionTest`), and `RegionMap` draws a map and compares its averages with the spec.
- Terrain: the flamegraph shows no terrain generation on the render thread.
- Rocks: the tests in `test/Ross/Modules/rock` and `world/terrain/placement` pass; F3 shows the gallery.
- Visual checks: the engine also runs on Linux with software OpenGL 4.6 under a virtual display, without the
  RmlUi HUD. Only real frame rates need the target PC.
