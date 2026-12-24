# v4 Implementation Notes

Notes on the code that fit in no feature's own document. [architecture.md](architecture.md) has the state and build order.

## Models

`Model` owns its VAO and buffers, and `dispose()` deletes them. `ModelBuilder` is used by the teapot world only; terrain and
rocks have buffers of their own.

## Jobs

GL-thread pinning (`Job.glThread`, `JobScheduler.drainGl`, 2 ms per frame), priority, `CancelToken` and dependencies are
implemented. See [job-system.md](job-system.md). Terrain and rock squares are made by workers, see `TerrainStreamer`.

## The `world/` package

`World` (grid constants) and the package `terrain`, described in [terrain-regions.md](terrain-regions.md) and
[rocks.md](rocks.md).

## What is saved

Terrain and rock placement follow from the seed and are not saved. Rock meshes are kept under `worlds/` only so that a world
loads faster the next time; the folder can be deleted at any time. Player edits and placed entities would need saving, and
neither exists yet.

## Not done

- No frustum culling of terrain rings.
- No chunks, props or entities.
