# v4 Architecture

Status: agreed direction. Build steps 1 to 5 (config and shaders, job system, World View, Scenes, terrain regions) are implemented; **the rest is not yet**.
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
- `TerrainRing` takes a concrete `HeightmapGenerator`.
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
- `Job`, `JobScheduler` (3 workers, frame + streaming lanes, GL lane), `CancelToken`, `JobProfiler`
- `JobGroup` (cancel everything a scene started), `LoadRecipe` (load on a worker, upload on the GL thread)

**World Data** - noise, concurrent map + LRU, file channels
- `RegionGenerator` -> `Region`: what the terrain is, over 8 km at 16 m cells. Exists today in `Ross.Modules.world.region`, see
  [terrain-regions.md](terrain-regions.md)
- `TerrainSource` interface: `sample(tileKey) -> TerrainTile`, built from the regions the tile touches
- `RegionCache`, `TileKey`, `TerrainTile`, `TileCache`, `Chunk`, `ChunkCoord`, `ChunkSerializer`
- `HeightmapGenerator` and `BiomeMap` still make the world you see. Step 6 replaces them

**Streaming** - set difference and priority ordering, plain Java
- `StreamingPlanner`: view position + LOD rules -> tiles and chunks to load, keep, cancel
- `LODSelector` for props

**World View** - quaternions, matrices, elapsed-time movement
- Exists today in `Ross.Modules.view`; `WorldView` owns the pieces below
- `Camera` (position, rotation, FOV), `WorldClock` (time of day, pause)
- `MovementController` interface: `FreeFly`, `Orbit`, later `BirdFlight`
- Makes one `FrameSnapshot` per tick (camera, matrices, sun, haze), which `SceneManager` publishes; no terrain, no OpenGL
- Flight physics that needs ground height gets a read-only height query, not the generator

**Scenes** - composition only. Implemented, see [scene-system.md](scene-system.md)
- `SceneDefinition`: the recipe. Config, movement, features, post passes; a terrain source later
- `Scene`: a running recipe. Owns its World View, job group and GPU resource scope; tile cache and planner later
- `SceneFeature`: one addable piece (sky, terrain, props, water, particles) with an update half and a render half
- `SceneManager`: load, activate, swap, free. One active scene plus one loading

**Renderer** - OpenGL 4.6, GLSL
- `RenderFeature` interface: `stage`, `init`, `draw`; implementations `SkyRenderer`, `TerrainRenderer`, `TeapotRenderer`,
  later `InstancedMeshRenderer`
- `Renderer`: the frame function. World buffer -> post passes -> screen -> UI
- `TerrainRing`, shaders, `TerrainVboPool`, `ModelBuilder`, `Framebuffer`, `PostProcessChain`
- `GpuScope`: tracks a scene's GL objects and frees them on the GL thread, so features need no `dispose`
- There is no separate render profile: stages order the features, and the recipe holds the post passes

**UI** - RmlUi (JNI), flamegraph
- `RmlUi`, HUD, pause menu, debug overlay. All belong to the engine for now, as overlays that stay when worlds change. The HUD
  moves into the recipes once a world needs its own

### Example recipes

| | Overworld | Test world |
|---|---|---|
| Terrain | `HeightmapGenerator(seed)` | none, or flat |
| Movement | `FreeFly`, later `BirdFlight` | `Orbit` |
| Features | sky, terrain, later props | sky, model |
| Look | haze, god rays, 5 rings | no haze, no post passes |

Keep it to these four interfaces (`TerrainSource`, `MovementController`, `SceneFeature`, `RenderFeature`).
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

**In the background (3 workers, across many frames)**
- `TerrainSource` fills a tile (4.8 ms here) -> `TileCache` publishes it -> dependent prop placement starts
  -> its GPU upload joins the GL queue.

**Render frame (render thread)**
1. Platform: poll window and input events.
2. Renderer: read the newest snapshot once and use only that for the whole frame.
3. Jobs: run queued GL uploads, up to 2 ms.
4. Renderer: shift each terrain ring to the snapshot camera and copy newly exposed strips from `TileCache`.
   Missing tile: use the coarser parent tile and mark the area for replacement.
5. Renderer: draw the profile's features into the world buffer: sky, terrain (coarse to fine), props.
6. Renderer: run the profile's post passes, for example god rays.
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
| `MeshPool` | geometry that rarely changes; one per vertex layout | `TerrainVboPool`, with variable-size ranges instead of fixed slots |
| `InstanceBuffer` | transforms per chunk; add or remove a chunk's block | `InstanceBatch` in `entity-system.md`, but updating one block rather than rebuilding all |
| `StreamBuffer` | data rewritten every frame, such as particles | new; three rotating regions so the CPU never writes what the GPU is reading |

Everything allocated is recorded in the scene's `GpuScope`, so features cannot leak it.

**Shaders - `ShaderLibrary`** (Renderer)
- Exists today: `ShaderDefines` passes Java constants to a shader, and `#include "common/atmosphere.glsl"` shares GLSL
- Exists today: one `FrameData` uniform block (camera, sun, haze, time) at binding 0. A shader that includes
  `common/frame.glsl` gets these without Java code
- Still to come: loading by name and sharing programs, once a second feature needs the same shader

**Jobs - `LoadRecipe`** (Jobs). A feature describes steps and never touches a queue:

```java
LoadRecipe.cpu("rocks", cancelled -> placeRocks(tile, cancelled))   // worker, streaming lane
          .needs(terrainJob)                                      // waits for terrain
          .group(sceneJobs)
          .thenUpload(data -> instances.put(chunk, data))         // GL thread, inside the 2 ms budget
          .submit(scheduler);
```

The caller sets the name, needed jobs, `JobGroup`, priority and optional cancel token; the recipe creates the jobs and
links them. This keeps the rule already in `entity-system.md`: game code never creates jobs directly.

**Render stages** (Renderer): Background -> Opaque -> Post -> UI exist today; Cutout and Transparent go between Opaque and
Post with the first feature that needs them. Each stage sets depth and blend state, replacing the render layer numbers in
`entity-system.md`.

### Individual objects

`Entity` = id, asset, transform, optional behaviour. Owned by the Scene; static ones stored in their `Chunk`.
Entities hold no GL objects and do not draw themselves; features draw them in batches.
This changes `entity-system.md`, where each `GameObject` has its own `render()` and jobs: one draw call per object,
and render reading state while update changes it.

### Rules
- Features do not call each other. They share through `FrameSnapshot`, `TileCache` or a named render target.
- Render targets are requested, not reached for. Water foam needs scene depth, which is a renderbuffer today
  (`Framebuffer`) and cannot be sampled; it must become a texture.
- Jobs and draws carry the feature name, so the flamegraph shows cost per feature.
- A service is added only when a second feature needs it.

### In the way today
- There is no material: each renderer picks its own shader and textures in code, and nothing draws a `TexturedModel`.

## 4. CPU jobs (4 hardware threads)

Today: render thread + update thread (mostly asleep) + **one pool of 3 workers** = 5 threads.
The pool has a frame lane and a streaming lane. Frame jobs go first, and at most 2 streaming jobs run at once,
so a worker is always free for frame work. GL jobs have their own lane, drained by the render thread.

Job size target: about 1-5 ms. Smaller work runs inline; larger work gets split.

| Job | Lane | Size | Depends on | Notes |
|---|---|---|---|---|
| Move camera + publish snapshot | update thread, inline | microseconds | - | `WorldView.advance` and `snapshot`; too small to be a job |
| Plan streaming | update thread, inline | target < 0.1 ms | snapshot | Diffs needed tiles against cache; issues and cancels jobs |
| Generate region (8 km) | stream | about 240 ms measured, one worker | - | Rare: one takes 160 s to cross at 50 units/s |
| Generate tile (64x64 samples) | stream | 4.8 ms measured with today's generator | the regions it touches | Coarse levels first, then nearest |
| Place assets for a chunk (via `LoadRecipe`) | stream | to be measured | its level-0 tile | The real use of `dependsOn` |
| Load/save edited chunk | stream | I/O | - | Only edited chunks |
| Upload tile region | GL | small copies | tile | Within the existing 2 ms budget |

Tile sizes measured: 32x32 = 1.2 ms, **64x64 = 4.8 ms**, 128x128 = 19 ms. 64 also equals today's
`CHUNK_SIZE` at LOD 0. Filling all five rings (80 tiles): 391 ms on 1 worker, 128 ms on 3.

### Dependencies
The dependency system had problems: double dispatch, chains stuck after a cancel, and jobs running after a failed
dependency. These are fixed. [job-system.md](job-system.md) describes how it works now.

## 5. What reaches the GPU each frame

Now: view and projection matrices, sun, haze and time; 7 uniforms per ring; any new height/humidity strips;
5 draws, about 533K triangles, with no frustum culling.

| Work | Today | Verdict |
|---|---|---|
| Height + humidity noise | CPU: jobs for the first fill, **render thread** while flying | Move the rest to jobs. Keep on CPU: physics and props need the values too |
| Vertex position, normals | GPU | Correct place |
| Biome colour, texturing, haze | GPU | Correct place; pass a biome/material channel once generation outgrows height + humidity |
| `uplift` + ruggedness noise | Computed in both `heightAt` and `humidityAt` | Compute once per sample (6 of 63 noise calls) |
| Same terrain sample | Recomputed for overlapping rings, and again on revisiting | Tile cache removes revisits |
| Ring index buffers | 5 built; rings 1-4 are identical | Need 2 |
| Sun direction, horizon colour | Derived in two places each | Once, in the snapshot / a shared shader include |

Cost of generation on the render thread: about 0.3 ms per 256-sample strip.
- Startup and world loads: about 370 ms for the first fill, now done by jobs before the world is shown.
- Today's speed (0.5 units x 100 ticks = 50 units/s) along one axis: about 97 strips/s, 29 ms per second. Fine.
- At 500 units/s: about 2.9 ms of every 10 ms frame, before adding any new generation layers.

Target per frame: one snapshot, ring offsets, and copies of already-generated tile data.

## 6. Chunks and terrain caching

Three concepts, kept separate:
- **Region** = what the terrain is: land, biome, cliffs, rough height. 512x512 cells of 16 m, about 3 MB. Needed because the rules look
  up to 3.6 km around a cell, so a tile cannot be generated alone. See [terrain-regions.md](terrain-regions.md).
- **Tile** = the exact surface, computed from regions. Key `(level, x, z)`, 64x64 samples spaced `2^level` apart. Disposable.
  Level 4 (16 m) and anything coarser reads region cells directly.
- **Chunk** = what lives in a 64x64-unit area: props, edits, save state. Not a mesh.

Flow: planner lists tiles each ring needs plus one tile of margin along the flight direction ->
cache hit, or generate job (after its regions) -> tile immutable once published -> ring copies the newly exposed region.

- **Memory:** 32 KB per tile (float height + 4 bytes: two biome IDs, their blend, cliff strength). The rings touch at most
  125 tiles (4 MB). A 512-tile LRU cache is 16 MB.
- **Missing tile:** fill from the coarser level, then overwrite when it arrives. The render thread never waits.
- **Cancellation:** drop queued tiles that leave the needed set.
- **Disk:** the seed reproduces terrain, so save only edits. `ChunkSerializer` already works this way.
- **LOD:** the clipmap handles terrain; `Chunk` + `LODSelector` + a `TerrainVboPool`-style pool handle props.
- **Retire:** `ChunkMesh` and `MeshData`, unless wanted for collision.

## 7. Config

**Implemented** in `Ross.Modules.config`. Every value has one home:

| Record | Holds |
|---|---|
| `EngineConfig` | tick rate, workers, streaming cap, GL upload budget |
| `UserSettings` | starting window size, FOV, mouse sensitivity, vsync, frame cap, wireframe |
| `SceneConfig` | per world: seed, starting time of day, haze, near plane, camera start and speed, `BiomeRules` |
| `BiomeRules` | sea level, height and humidity limits, snow fade, rock slope |

`World` keeps the grid sizes, and derives what follows from them. The current window size comes from `Window`.
Terrain shaders receive ring size, skirt depth, biome limits and colours as `#define`s from `TerrainShader`.

Still open:
- Heights over a 40 km square of the current seed span -131 to 520, but mountains start at 600, snow at 800
  and alpine at 900. **Those biomes never appeared.**

## 8. Other review findings

1. **Depth precision (fixed):** the near plane was 0.01, so 24-bit depth resolved only about 6 units at distance
   1000 and 25 at 2040. It is now 1.0, which is 100x better. Geometry closer than 1 unit is clipped.
2. **Far plane (fixed):** it was `-1000`, which only by its sign acted as infinite. `Mat4f.infinitePerspective`
   now makes that deliberate.
3. **LOD changes are not hidden by haze:** haze starts at 1500 units; rings end near 127, 255, 510 and 1020.
   Needs blending between rings (geomorphing), not just skirts.
4. **Camera races (fixed):** the update thread publishes one immutable `FrameSnapshot` per tick, and a frame reads it once,
   so a frame can no longer mix two ticks.
5. **Movement ignored elapsed time (fixed):** speed is now `SceneConfig.flySpeed` in units per second, and mouse look is in degrees
   per pixel, so neither depends on tick or frame rate.
6. **Per-vertex colour noise is keyed to each ring's own grid**, so shading changes at ring boundaries.
7. **`JobModule` had too many roles (mostly fixed):** it now only wires window, input, scheduler, `Renderer` and `SceneManager` together.
8. **GPU memory was never freed (fixed):** a world's `GpuScope` is freed on the GL thread once its jobs have ended.
9. **No portable build and few tests:** a Windows `.bat` with a hardcoded LWJGL path, only the job system, World View and world swapping have tests,
   and the RmlUi DLL is Windows-only.

What is solid: the clipmap approach, seamless world-space noise, GL upload budgeting, post-process
structure, uniform caching, and explicit native memory frees.

## 9. Build order

1. Config records; `ShaderLibrary` with `#define`s, includes and the `FrameData` block; near plane fix. **Implemented**,
   except sharing programs in `ShaderLibrary` (section 3).
2. Job system fixes and tests; `JobGroup`, `LoadRecipe`. **Implemented.**
3. World View: camera and movement out of `JobModule` and the layers; `FrameSnapshot`. **Implemented.**
4. Scenes: `SceneDefinition`, `SceneManager`, feature split, render stages, `GpuScope`; the overworld and the teapot world. **Implemented.**
5. Terrain regions: the new land, biome, cliff and depth rules, in an endless world. **Implemented**, not yet drawn.
6. Final height, `TerrainTile`, region and tile caches, generate jobs, planner; rings read from tiles, so no generator calls on the
   render thread; camera position in `double`.
7. Rivers, ponds and lakes, cut into the land.
8. Ring blending and detail cutoff per LOD; biome blending; cliff faces without stretched textures.
9. `MeshPool`, `InstanceBuffer`, `InstancedMeshFeature`, chunks. Test: one rock, then a second asset with no new Java classes.
10. Water surface. Test: nothing outside `features/water/` changes except the recipe line and scene depth texture.

## 10. How to check each step
- Job system: the tests in `test/Ross/Modules` pass.
- Scenes: swapping between the two worlds repeatedly leaves no jobs or GL objects behind. Checked for step 4: 20 swaps, plus
  requests in the middle of loads, return to the same counts.
- Regions: overlapping regions agree on every cell (`RegionTest`), and `RegionMap` draws a map and compares its averages with the spec.
- Terrain: the flamegraph shows no terrain generation on the render thread.
- Visual checks: the engine also runs on Linux with software OpenGL 4.6 under a virtual display, without the
  RmlUi HUD. Only real frame rates need the target PC.
