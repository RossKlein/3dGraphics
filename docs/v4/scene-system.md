# v4 Scene System

> **Status:** implemented in `Ross.Modules.scene` and `Ross.Modules.render`. It replaced the `Layer` stack.

A **world** is a recipe that can be loaded, swapped and unloaded while the engine runs. The recipes are in
`Instance/Worlds.java`:

```java
public static final SceneDefinition OVERWORLD = new SceneDefinition(
        "overworld",
        SceneConfig.OVERWORLD,                                       // seed, haze, start position, biomes
        settings -> new FreeFly(..., settings),                      // how the camera moves
        () -> List.of(sky, terrain, rocks, sea),                     // what is in it
        () -> List.of(new GodRaysPass()));                           // effects on the finished picture
```

F1 loads the overworld, F2 the teapot world, F3 the rock gallery, F4 an overworld made from a new random seed, F5 the stone gallery, F10 the [shrub gallery](accents.md), F11 the grass gallery.
`WorldKeys.WORLDS` lists these choices for the keys, the HUD and the pause menu.

`Worlds.overworld(seed)` is the overworld of any seed. The seed is shown on screen in hex and printed when a new one is
made, and `seed=<hex>` as an argument to `Main` opens it again.

### Recipes that have to be prepared

A seed other than the usual one needs a place to start that shows something, which takes a few seconds of looking at its
regions. Such a recipe has a `prepare` step: it runs on a worker and returns the recipe, start position included, that
is loaded in its place. `Worlds.startPlace` picks a spot over open water with coastal cliffs ahead.

The overworld's rocks share the terrain's streaming: `TerrainFeature` hands `RockFeature` the placed rocks and the drawn
ground. `RockFeature` loads one mesh set for each kind of rock, so the loading bar moves, and must come after the terrain in
the recipe, as its shaders read the ground the terrain has just placed.

## Who does what

| Type | Role |
|---|---|
| `SceneDefinition` | The recipe. Makes new objects each time, so a world can be loaded again |
| `Scene` | One running recipe. Owns its `WorldView`, `JobGroup`, `GpuScope`, features and post passes |
| `SceneManager` | One active scene, at most one loading, and old ones waiting to be freed. Runs the update tick |
| `SceneFeature` | One thing in a world: `load`, `update`, `renderer`. No OpenGL |
| `RenderFeature` | Its GL half: `stage`, `init`, `draw` |
| `Renderer` | Draws a list of render features. Knows nothing about scenes |
| `GpuScope` | Remembers how to free what a scene created on the GPU |

## Adding a feature

```java
public final class GrassFeature implements SceneFeature {
    private final GrassRenderer renderer = new GrassRenderer();

    @Override public RenderFeature renderer() { return renderer; }

    @Override public void load(FeatureLoader loader) {
        loader.load("grass", cancelled -> makeBlades(), renderer::upload);   // worker, then GL thread
    }
}

public final class GrassRenderer implements RenderFeature {
    @Override public RenderStage stage() { return RenderStage.OPAQUE; }

    @Override public void init(GpuScope gpu) {
        this.gpu = gpu;
        shader = gpu.own(new GrassShader(), GrassShader::exit);
    }

    void upload(MeshData mesh) { model = gpu.own(build(mesh), Model::dispose); }

    @Override public void draw(RenderFrame frame) { ... }
}
```

Then add `new GrassFeature()` to a recipe. `SceneFeature.drawing(renderer)` wraps something that only draws, like the sky.

- The world is not shown until everything `load` asked for has arrived, so `draw` needs no "is it ready" check.
- A load that is dropped halfway throws its result away without freeing it. Return arrays or `BufferUtils` buffers, not
  memory that must be freed by hand.
- Each GL object goes into the `GpuScope` as it is created. That is why render features have no dispose method.

## One frame

```
BACKGROUND, OPAQUE, TRANSPARENT  -> world buffer -> smoothing -> post passes -> eye adaptation -> screen
UI                                                 -> screen, on top
```

`RenderStage` sets the depth and blend state, so features do not. Within a stage, features draw in recipe order.
A `TRANSPARENT` feature writes two colours: the light it adds, and how much of what is behind still shows. It reads the depth of the
solid world from `RenderFrame.depthTexture`. A `Cutout` stage will be added with the first feature that needs one.

## Swapping worlds

| | Update thread | Render thread |
|---|---|---|
| 1 | Takes the request, creates the new `Scene`, submits its jobs | Keeps drawing the old scene; runs the new one's uploads, about 2 ms per frame |
| 2 | Every load is done: makes it active, runs the tick, publishes scene and snapshot together | |
| 3 | Hands the old scene over to be freed | Cancels its jobs, and keeps drawing the new scene until none is in flight |
| 4 | | Frees the old `GpuScope` |

- The scene is handed over only after its replacement is published, and the render thread frees scenes before it reads
  what to draw. A freed scene can therefore never be drawn.
- A new request while a world is loading drops that load and starts the new one.
- If a load fails, the error is printed and the current world stays.
- A world always starts fresh: camera, clock and pause state are not remembered.

## The first world

It loads like every other, while frames are drawn. Until it is ready an empty world stands in (`SceneManager.EMPTY`): a
dark background with the loading bar and no panels. A world that needs nothing but its GL objects is shown at once. If
the first world cannot be loaded there is nothing to stay in, so `freeRetired` throws on the GL thread and the program
ends.

The 2 ms upload budget per frame stays as it is while the empty world is up. Terrain tiles are not uploaded as jobs at
all, and a few hundred meshes of a couple of hundred kB fit into the budget within a few dozen frames.

## Overlays

The HUD (with the pause menu, loading bar and profiler) and the world keys are `SceneFeature`s that belong to the engine and stay when worlds change.
They are added in `Main` with `SceneManager.addOverlay`. The HUD can move into the recipes once a world needs its own;
until then this avoids restarting the UI library on every swap.

Pause and time of day belong to the active world's `WorldClock`.

## Open questions

- Flight will need shared values such as the bird's speed for the HUD. `GameState` holds the planned fields; nothing uses
  it yet.
