# v4 Architecture

Status: agreed direction, **not implemented yet**. Unless a section says "today", it describes the target.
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

### Why: what couples a world together today
- `TerrainLayer.render()` and `TestWorldLayer.render()` both copy mouse look and FOV into `JobModule`.
  With neither layer present, the camera cannot turn.
- `SkyLayer` adds `GodRaysPass` to the global post-process chain itself.
- `TerrainRing` takes a concrete `HeightmapGenerator`, and biome thresholds are fixed in the shader.
- `GameState` mixes bird, weather and per-frame sun data; `JobModule` holds the only camera.
- `Main` hardcodes the layer list; `Scenes` is mostly commented out.

### Detail per module

**Config** - records, shader `#define` generation
- `EngineConfig` (tick rate, workers, budgets), `UserSettings` (resolution, FOV, vsync), `SceneConfig` (per world)
- Values that differ between worlds move out of `World` statics into `SceneConfig`: seed, biome limits, haze,
  ring count, sea level.

**Platform** - GLFW, OpenGL context creation
- `Window`, `InputHandler`, `Engine` loops
- New `InputState`: immutable copy of keys and mouse, polled on the render/main thread as GLFW requires

**Jobs** - `ExecutorService`, atomics
- `Job`, `JobQueue`, `CancelToken`, `JobProfiler`
- New `JobScheduler` (3 workers, frame + streaming lanes, GL queue), `JobGroup` (cancel everything a scene started)

**World Data** - noise, concurrent map + LRU, file channels
- New `TerrainSource` interface: `sample(tileKey) -> TerrainTile`; `HeightmapGenerator` is the first implementation
- `TileKey`, `TerrainTile`, `TileCache`, `BiomeMap` (rules become data), `Chunk`, `ChunkCoord`, `ChunkSerializer`

**Streaming** - set difference and priority ordering, plain Java
- `StreamingPlanner`: view position + LOD rules -> tiles and chunks to load, keep, cancel
- `LODSelector` for props

**World View** - quaternions, matrices, elapsed-time movement
- `Camera` (position, rotation, FOV, projection), `WorldClock` (time of day, pause)
- `MovementController` interface: `FreeFly` (today's `controls`), later `BirdFlight`, `Orbit`
- Builds the camera part of `FrameSnapshot`; no terrain, no OpenGL
- Flight physics that needs ground height gets a read-only height query, not the generator

**Scenes** - composition only
- `SceneDefinition`: the recipe. Terrain source, movement, features, render profile, config, UI
- `Scene`: a running recipe. Owns its World View, tile cache, planner, job group and GPU resource scope
- `SceneFeature`: one addable piece (sky, terrain, props, water, particles) with an update half and a render half
- `SceneManager`: load, activate, pause, swap, dispose. One active scene plus one loading

**Renderer** - OpenGL 4.6, GLSL
- `RenderFeature` interface: `init`, `draw`, `dispose`; implementations `SkyRenderer`, `ClipmapTerrainRenderer`,
  `InstancedMeshRenderer`
- `RenderProfile`: ordered features and post passes, near plane, haze, ring count. This is the per-world rendering rules
- `TerrainRing`, shaders, `TerrainVboPool`, `ModelBuilder`, `Framebuffer`, `PostProcessChain`
- `GpuScope`: tracks a scene's GL objects and frees them on the GL thread

**UI** - RmlUi (JNI), flamegraph
- `RmlUi`, HUD, pause menu, debug overlay. Debug belongs to the engine, HUD to the scene

Today's `Layer` splits in two: its update half becomes `SceneFeature`, its GL half `RenderFeature`.
`LayerManager`'s frame code (world buffer -> post-process -> screen) becomes the Renderer's frame function.

### Example recipes

| | Overworld | Test world |
|---|---|---|
| Terrain | `HeightmapGenerator(seed)` | none, or flat |
| Movement | `FreeFly`, later `BirdFlight` | `Orbit` |
| Features | sky, terrain, props | sky, model |
| Render profile | haze, god rays, 5 rings | no haze, no post passes |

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
When its coarse tiles are ready, the next snapshot names the new scene. The old scene's jobs are cancelled and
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

Added with one line in a `SceneDefinition`. Removing the line removes its jobs, buffers and draws.

`SceneFeature` hooks (all optional): `load(chunk)` returns a load recipe; `unload(chunk)`; `update(tick)`;
`extract(snapshot)`. `RenderFeature` hooks: `init(gpu)`, `draw(frame)`, `dispose()`.

### Shared services a feature asks for

**Buffers - `GpuBuffers`** (Renderer). Three kinds cover almost everything:

| Kind | For | Basis |
|---|---|---|
| `MeshPool` | geometry that rarely changes; one per vertex layout | `TerrainVboPool`, with variable-size ranges instead of fixed slots |
| `InstanceBuffer` | transforms per chunk; add or remove a chunk's block | `InstanceBatch` in `entity-system.md`, but updating one block rather than rebuilding all |
| `StreamBuffer` | data rewritten every frame, such as particles | new; three rotating regions so the CPU never writes what the GPU is reading |

Everything allocated is recorded in the scene's `GpuScope`, so features cannot leak it.

**Shaders - `ShaderLibrary`** (Renderer)
- Loads by name, shares programs, adds `#define`s from Config, supports `#include` for haze, lighting and horizon colour
- One `FrameData` uniform block (camera, sun, haze, time) at a fixed binding, so a new shader gets these without Java code

**Jobs - `LoadRecipe`** (Jobs). A feature describes steps and never touches a queue:

```java
LoadRecipe.cpu(() -> placeRocks(tile))        // worker, streaming lane
          .needs(tile(0, x, z))               // waits for terrain
          .thenUpload(data -> instances.put(chunk, data));   // GL thread, inside the 2 ms budget
```

The engine adds the dependency, cancel token, scene `JobGroup`, priority and profiler name. This keeps the rule already in
`entity-system.md`: game code never creates jobs directly.

**Render stages** (Renderer): Background -> Opaque -> Cutout -> Transparent -> Post -> UI.
Each stage sets depth and blend state, replacing the render layer numbers in `entity-system.md`.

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
- `Renderer.renderModel` always uses `StaticShader`; no other material is possible through it.
- Every layer repeats its own `glReady` setup, sun direction and haze code.
- Matrices are passed as queued string-named values, and `ModelRenderer` leaves wireframe and attribute state changed.
- `Shader` has no includes, so shared GLSL is copied between files.

## 4. CPU jobs (4 hardware threads)

Today: render thread + update thread + 4 foreground + 3 background workers = 9 threads.

Target: render thread, update thread (mostly asleep), and **one pool of 3 workers** with two lanes.
Frame jobs go first, and at most 2 streaming jobs run at once, so a worker is always free for frame work.

Job size target: about 1-5 ms. Smaller work runs inline; larger work gets split.

| Job | Lane | Size | Depends on | Notes |
|---|---|---|---|---|
| Move camera + publish snapshot | update thread, inline | microseconds | - | Replaces `controls` + `matrixWork`; too small to be jobs |
| Plan streaming | update thread, inline | target < 0.1 ms | snapshot | Diffs needed tiles against cache; issues and cancels jobs |
| Generate tile (64x64 samples) | stream | 4.8 ms measured | - | Coarse levels first, then nearest |
| Place assets for a chunk (via `LoadRecipe`) | stream | to be measured | its level-0 tile | The real use of `dependsOn` |
| Load/save edited chunk | stream | I/O | - | Only edited chunks |
| Upload tile region | GL | small copies | tile | Within the existing 2 ms budget |

Tile sizes measured: 32x32 = 1.2 ms, **64x64 = 4.8 ms**, 128x128 = 19 ms. 64 also equals today's
`CHUNK_SIZE` at LOD 0. Filling all five rings (80 tiles): 391 ms on 1 worker, 128 ms on 3.

### Is the dependency system sound? Not yet.
It exists and handles a simple A -> B, but nothing in the engine uses `dependsOn`. I stress-tested the real classes:

| # | Problem | Evidence |
|---|---|---|
| 1 | A dependent job can be queued **twice** when two jobs finish together (`onJobComplete` ignores the result of `heldJobs.remove`) | 262 of 50,000 runs |
| 2 | Cancelling the middle of a chain leaves the later jobs held forever | Reproduced |
| 3 | A job whose dependency **failed** still runs, on missing data | Reproduced |
| 4 | Reused jobs stay `complete` after their first run, so depending on `controls` never waits | Reproduced |
| 5 | A parent can miss its last subtask finishing and never complete | By reading; 0 of 50,000 runs |
| 6 | `assign` can miss a dependency finishing at that instant; the next job completion rescues it | By reading |
| 7 | Released jobs wait for the next 10 ms tick | By reading |

Fix: per-job atomic count of remaining dependencies, a done/failed/cancelled end state passed to dependents,
immediate dispatch when the count hits zero, and one-shot job instances. Keep the public `Job` API.

## 5. What reaches the GPU each frame

Now: view and projection matrices, sun, haze and time; 7 uniforms per ring; any new height/humidity strips;
5 draws, about 533K triangles, with no frustum culling.

| Work | Today | Verdict |
|---|---|---|
| Height + humidity noise | CPU, **render thread** | Move to jobs. Keep on CPU: physics and props need the values too |
| Vertex position, normals | GPU | Correct place |
| Biome colour, texturing, haze | GPU | Correct place; pass a biome/material channel once generation outgrows height + humidity |
| `uplift` + ruggedness noise | Computed in both `heightAt` and `humidityAt` | Compute once per sample (6 of 63 noise calls) |
| Same terrain sample | Recomputed for overlapping rings, and again on revisiting | Tile cache removes revisits |
| Ring index buffers | 5 built; rings 1-4 are identical | Need 2 |
| Sun direction, horizon colour | Derived in two places each | Once, in the snapshot / a shared shader include |

Cost of generation on the render thread: about 0.3 ms per 256-sample strip.
- Startup: about 370 ms for the first fill, so a visible stall.
- Today's speed (0.5 units x 100 ticks = 50 units/s) along one axis: about 97 strips/s, 29 ms per second. Fine.
- At 500 units/s: about 2.9 ms of every 10 ms frame, before adding any new generation layers.

Target per frame: one snapshot, ring offsets, and copies of already-generated tile data.

## 6. Chunks and terrain caching

Two concepts, kept separate:
- **Tile** = generated terrain data. Key `(level, x, z)`, 64x64 samples spaced `2^level` apart. Disposable.
- **Chunk** = what lives in a 64x64-unit area: props, edits, save state. Not a mesh.

Flow: planner lists tiles each ring needs plus one tile of margin along the flight direction ->
cache hit, or generate job -> tile immutable once published -> ring copies the newly exposed region.

- **Memory:** 32 KB per tile (float height + 4 bytes humidity/biome/material). The rings touch at most
  125 tiles (4 MB). A 512-tile LRU cache is 16 MB.
- **Missing tile:** fill from the coarser level, then overwrite when it arrives. The render thread never waits.
- **Cancellation:** drop queued tiles that leave the needed set.
- **Disk:** the seed reproduces terrain, so save only edits. `ChunkSerializer` already works this way.
- **LOD:** the clipmap handles terrain; `Chunk` + `LODSelector` + a `TerrainVboPool`-style pool handle props.
- **Retire:** `ChunkMesh` and `MeshData`, unless wanted for collision.

## 7. Config

Drift that exists today:
- Ring size and skirt constants, biome thresholds and colour tables are hand-copied between Java and GLSL.
- FOV is 60 in `Settings` but hardcoded to 70 in `JobModule`.
- Haze (`TerrainLayer`), near/far planes, thread counts and upload budget (`JobModule`), and seed (`Main`) are inline.
- `World` comments mention load radius 24 and chunk size 128; the values are 64 and 64.
- Heights over a 40 km square of the current seed span -131 to 520, but mountains start at 600, snow at 800
  and alpine at 900. **Those biomes never appeared.**

Plan: immutable records per module, derived values computed rather than typed, user settings kept separate
from engine constants, and terrain constants injected into shaders as `#define`s at load.

## 8. Other review findings

1. **Depth precision:** near plane is 0.01, so 24-bit depth resolves only about 6 units at distance 1000 and
   25 at 2040. Rings rely on the depth test where they overlap, so distant z-fighting is likely.
   A near plane of 1.0 is 100x better.
2. **Far plane is `-1000`:** the sign mistake happens to act as an infinite far plane. "Correcting" it to
   +1000 would clip terrain. Make it deliberately infinite.
3. **LOD changes are not hidden by haze:** haze starts at 1500 units; rings end near 127, 255, 510 and 1020.
   Needs blending between rings (geomorphing), not just skirts.
4. **Camera races:** `matrixWork` can read `rotation` while `controls` writes it, and the renderer reads position
   and matrices separately, so one frame can mix two ticks. The snapshot fixes both.
5. **Movement ignores elapsed time:** speed depends on tick rate.
6. **Per-vertex colour noise is keyed to each ring's own grid**, so shading changes at ring boundaries.
7. **`JobModule` has too many roles:** window, camera, input, scheduling and rendering.
8. **`LayerManager.dispose()` is never called**, and layer pop would delete GL objects on whichever thread calls it.
9. **No portable build and no tests:** a Windows `.bat` with a hardcoded LWJGL path, and Windows-only DLLs.

What is solid: the clipmap approach, seamless world-space noise, GL upload budgeting, layer/post-process
structure, uniform caching, and explicit native memory frees.

## 9. Build order

1. Config records; `ShaderLibrary` with `#define`s, includes and the `FrameData` block; near plane fix.
2. Job system fixes, with the stress cases above as tests; `JobGroup`, `LoadRecipe`.
3. World View: camera and movement out of `JobModule` and the layers; `FrameSnapshot`.
4. Scenes: `SceneDefinition`, `SceneManager`, feature split, render stages, `GpuScope`; port today's world and the teapot world.
5. `TerrainSource`, `TerrainTile`, `TileCache`, generate jobs, planner.
6. Rings read from tiles; no generator calls on the render thread.
7. Ring blending and detail cutoff per LOD.
8. `MeshPool`, `InstanceBuffer`, `InstancedMeshFeature`, chunks. Test: one rock, then a second asset with no new Java classes.
9. Water as the first new feature. Test: nothing outside `features/water/` changes except the recipe line and scene depth texture.

## 10. How to check each step
- Job system: the stress cases in section 4 report 0 failures.
- Scenes: swapping between the two worlds repeatedly leaves no jobs or GL objects behind.
- Terrain: the flamegraph shows no terrain generation on the render thread.
- Visual checks need a Windows machine for now, because the native libraries are Windows-only.
