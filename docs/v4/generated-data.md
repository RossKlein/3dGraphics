# v4 Generated data: from the CPU to the disk and the GPU

**Status: a plan. Built so far:** steps 1 and 2. `TexturePool`, used by the stone gallery (F5), and `MadeStore`, which keeps
the rocks and stones of every world, the sands that all worlds share and the stone textures of the gallery.

Worlds are made from a seed, and more and more is made that way: rock meshes today, stone and ground textures next, plants
later. All of it takes the same three steps: *make it on a worker, keep it with the world, bring it to the GPU*. The first
step has one way of being done (`LoadRecipe`, `FeatureLoader`). The other two have grown one by one.

## What there is today

| Data | How it reaches the GPU | In the way |
|---|---|---|
| Rock meshes | `MeshPool`: a temporary buffer for every upload, then a copy | works; makes and drops two buffers per mesh |
| Rock instances and draw commands | `FrameList`: mapped memory in three parts, one to a frame, with a fence each | good; the pattern to follow |
| Terrain heights and colours | `TerrainRing`: two `glTexSubImage3D` for every rectangle, from CPU memory | the driver copies or waits as it likes |
| Camera, rings, shadow boxes | three uniform blocks, each with its own code | the same thing written three times |
| Images from files | `TextureLoader`: one 2D texture each, no arrays | teapot world only |
| Ring indices, teapot, full-screen quad | `glBufferData` in five places | harmless, small |
| Generated textures | nothing | needed for stone and ground |

Uploads are limited to `glUploadBudgetMs` a frame, but time is only looked at *between* uploads: a single large one, such as a
5 MB texture, runs to its end and can cost a frame.

On disk there is `MadeStore`, below.

## 1. A world on disk

```
worlds/<seed>/
  world.save        what cannot be made again: small, precious      (not built)
  made/             what can: rocks, textures. May be deleted at any time
    rocks/<id>.bin
    stone/<number>-<part>.bin
worlds/gallery/made/    the same for the galleries (F3, F5), which share their rocks
worlds/shared/made/     what is the same in every world: the sands
```

The two are kept apart on purpose. A new version of the game throws `made/` away and makes it again, and must never touch
`world.save`. It also keeps a save small: a world can be given to somebody else as `world.save` alone.

**`world.save`** (step 5): a version, the seed, a name, the time of day, where the player is, when it was last played. Later:
whatever the player changes, see [collisions-and-changes.md](collisions-and-changes.md). Written on leaving a world and every few minutes, to a new file that then takes the place of the
old one, with the one before kept as `world.save.old`. An older version is read and brought up to date, never rejected.

**`MadeStore`** (`Modules/made`, one for each loaded world) does everything that is the same for all of it: magic number,
version, hash of the settings, checksum, a limit on size, written aside and moved into place, a damaged file counts as none,
one complaint if nothing can be written. What is made only says what is its own:

```java
public interface Recipe<T> {
    String folder();                        // "rocks"
    String id();
    int    version();                       // raised when the same settings give other bytes
    Object settings();                      // records, enums, lists; its toString is hashed
    long   mostBytes();                     // larger files are not read
    T      make(BooleanSupplier cancelled);
    int    bytes(T made);
    void   write(T made, ByteBuffer out);
    T      read(ByteBuffer in);             // may keep slices: the buffer is direct
}

T rock = store.get(recipe, cancelled);      // read, or made and kept
```

A file is read into one direct buffer, and what goes to the GPU are slices of it. Nothing is compressed.

| Recipe | For | Version is raised in |
|---|---|---|
| `RockRecipe` | the packed levels of one rock | `RockRecipe.VERSION` |
| `SandRecipe` | colours and slopes of one sand | `SandRecipe.version()` |
| `TextureRecipe` | any `Texture`, whatever the bytes to a texel | by who builds it; `StoneMaker.VERSION` for stones |

**The first start** makes everything, and nearly all of that time went into the barks: one took over a minute on a single core, and only
two were painted at once. Now a picture is painted on all cores (`Rows`, `Painting.everywhere`), `Fractal` remembers the cell of its
lattice, and `WorkingMemory` lets only as many large ones be made at once as there is memory for. Bark "cedar", RTX 3080 laptop with
an i7-11800H: 80 s before, 7.5 s now. The whole first start of the overworld from an empty folder, on the same laptop: 401 s before,
77 s now, and all 442 files the same byte for byte. What is asked in `everywhere` may change its own texel only and may
not ask for chance; `Cells` keep what they found, so each thread has a copy.

**Left-overs.** At the first tick of a world, `*.bin` and `*.tmp` files more than a day old in the folders that were asked for,
and that nobody asked for, are deleted. So everything a world keeps has to be asked for while it loads. The galleries share a
store and each asks for part of it, so theirs is not cleared. The `rocks/` folder of before `MadeStore` is emptied of its own
files by the rocks' feature.

**In the game** (step 5): the pause menu lists the worlds there are, by name and when last played, to open or delete. That also
answers the question of old worlds filling the disk.

## 2. One way to the GPU

```
worker                       GL thread, once a frame                      GPU
makes bytes  ->  Uploads  ->  staging ring  -- glCopy... / glTextureSub... -->  MeshPool, TexturePool, terrain rings
                 (queue)       (mapped, three parts)
every frame  ------------->  FrameRing (the same memory, no copy)  ------>  instances, commands, uniform blocks
```

Rule: **a worker makes bytes, the GL thread only copies them**. No packing, no computing of normals or mip levels in an upload.
No feature calls `glBufferData` or `glTexImage` itself.

| Piece | Does | From |
|---|---|---|
| `FrameRing` | mapped memory in three parts with a fence each; hands out aligned pieces for this frame | taken out of `FrameList` |
| `Uploads` | takes jobs of "these bytes to that place", copies them through a `FrameRing`, **limited by bytes per frame**; cuts large ones into slices (mip levels, rows, ranges of a buffer) and reports when all of it has arrived | replaces the temporary buffers of `MeshPool` |
| `MeshPool` | as today; `add` reserves the range at once and lets `Uploads` fill it | exists |
| `TexturePool` | the same for textures, below | new |
| `FrameList` | as today, on a `FrameRing` | exists |
| `UniformBlock` | a small block rewritten each frame, by name and binding | replaces three copies |

### TexturePool

One pool holds textures of **one size, format and number of mip levels**, as layers of a `GL_TEXTURE_2D_ARRAY`. That is what
`MeshPool` is to one vertex layout.

```java
TexturePool stones = gpu.own(new TexturePool(1024, RGBA8, layers), TexturePool::dispose);
int layer = stones.add(texture);            // any thread's bytes, all mip levels, made on a worker
stones.bind(unit);                          // once; shaders pick the layer by number
```

- A mesh, an instance or a kind of ground names its texture by **layer number**. Nothing is bound between two draws, so rocks
  of all stones still go out in one multi-draw.
- Grows like `MeshPool`: a larger array, the old layers copied on the GPU, the old array deleted.
- Filtering (trilinear, anisotropic) and wrapping belong to the pool.
- Compression (BC7 for colour, BC5 for slopes) would quarter the video memory. Later, if it is needed: it has to be done on a
  worker, and `made/` would keep the compressed bytes.

Not planned: bindless textures and sparse arrays. A few arrays are enough for what is generated here, and they work everywhere.

## 3. Order of work

Each step is a commit and leaves the game running.

1. **`TexturePool`**, in its simple form, uploading directly. With the stone gallery, which is its first user. Done.
2. **`MadeStore`**, with rocks and stone textures on it. Done.
3. **`FrameRing` and `Uploads`**; `FrameList`, `MeshPool` and `TexturePool` move onto them.
4. **Terrain rings** upload through `Uploads`; **`UniformBlock`** for the camera, the rings and the shadow boxes.
5. **`world.save`**, and the list of worlds in the pause menu.

Steps 1 and 2 come with the textures. 3 to 5 can wait until the look of the ground and rocks is settled.

## 4. How to check it

- Same pictures before and after each step: none of this may change what is drawn.
- **Longest frame while loading a world**: today's value first, then after step 3. That is the number it is for.
- GPU objects do not grow over ten changes of world.
- Leave a world, return: same place and time. Delete `made/`: the same world comes back, only slower.
- One test: a `world.save` cut short or damaged falls back to the one before.
