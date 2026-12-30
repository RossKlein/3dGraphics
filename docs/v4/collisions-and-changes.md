# v4 Collisions, permanent numbers and saved changes

**Status: begun.** Built so far: Jolt Physics is in the project (`lib/`, `natives/joltjni.dll`), and the camera slides along the ground, rocks, trunks and limbs.
All else here is a plan. Still to be tried in the game: whether flying low and fast lags with it. C switches it off, V shows it.

Three things that lean on each other: what can be touched, how a thing is told from all others, and how a world keeps what was
changed in it. One unit is one metre everywhere.

## 1. Physics beside drawing

A `SceneFeature` has a half that draws it, `renderer()`. Physics is a third half beside that, equally optional. Drawing, its levels of
detail and its rules stay as they are: colliders have rules of their own.

Every thing belongs to a **group**, and the group says how it is treated:

| Group | Such as | Collider loaded |
|---|---|---|
| Ground | terrain | within the reach of what moves, before all others |
| Solid | rocks, trunks and thick limbs | within the reach of what moves, the largest first |
| Loose | coconuts, small stones, broken branches | within 60 m; still until touched, then a moving body, which rests again past 150 m |
| Soft | vines, large fronds | the nearest 40 or so within 25 m; the wind moves the rest as it does today |
| Passing | leaves, bushes, grass | never; may slow what flies through, or rustle |

A single thing can leave the group of its feature: one felled tree is Loose while all others stay Solid.

**Streaming.** Colliders are made from the squares and tiles that `TerrainStore` holds already, and only within the **reach** of what moves:
a line from it to where it will be in a second, with thickness. The numbers are first guesses.
- Ahead it is 30 m and a second of flight, to all other sides 30 m and a quarter of a second, but 60 m at most. Distances are in space, so
  from high above the land nothing is loaded.
- Looked at again after 5 m or a change of speed or direction. What is there is kept until it is 1.5 times as far off as it has to be.
- What is seen, and how finely, has no part in it.
- One worker at a time at most. Neither a frame nor a step of physics waits for a collider. The height of the ground is always known, so
  nothing gets under it even where a collider is late.
- A square knows its lowest and highest point, so high above the land all of it is passed over at once.
- Ground of 1 m reaches about 160 m ahead, which is 0.2 s at 750 m/s. Colliders start on coarser ground and become exact close by.
- **Levels of detail** are only needed for what is one of a kind. Rocks and trees are copies of shapes made once while the world loads, from
  the meshes that are drawn: a copy takes about 0.002 ms however many triangles it has. So all of them have the finest, at any speed.
- **One of a kind** (`RockPhysics`, `TreePhysics`): bent plates always, in four levels by distance and speed; within 25 m rocks from 16 m on,
  whose undersides are let down and whose foot flows into the ground; within 20 m trees that lean or stand on a slope. 1 to 6 ms each. From
  200 m/s on only plates. The points are where the vertex shaders put them: what changes there has to be changed here as well.
- Boughs, twigs, leaves, canes, lianas and corals stop nothing yet, nor do bushes and grass.
- **Whoever walks and the bird** are characters of Jolt (`Mover`): a person 8 times as large (`Obstacles.GRAND`), as the grass is, so 14.8 m tall and 6.4 m wide, and a ball of 0.6 m. They ignore the backs of triangles, so
  that they can leave a rock from inside. Jolt holds them fast when they are deep in something, or pushed against two walls that nearly face
  each other; `Mover` moves them by hand then. Legs do not climb out of a cleft between rocks that is steeper than 50 degrees.
- The picture begins as far from the eye as is free around it (`Camera.clear`): 1 m when flying freely, about 0.2 m when walking. Nearer means
  coarser depth far away.
- **Ground** is built, to be tried out: `Colliders`, `Reach` and `GroundPhysics`. Its levels are the tiles that are there anyway: 1 m within
  64 m, 2 m within 128 m, 4 m within 256 m, then 8 m; from 200 m/s on without the first and from 500 m/s without the second as well.

**The bird** moves by its own rules, see [flight-physics.md](flight-physics.md), and asks Jolt what is in its way.

Found in the trial, to be seen to:
- Jolt cuts a square metre of ground along the other diagonal than `TerrainRing` draws: up to 13 cm off, about 2 cm once turned.
- Only the front of a triangle stops anything: with its corners the wrong way round one flies in and is held inside. What is drawn from both
  sides, as wood is, does not show such a mistake.
- Coconuts roll on for more than 20 s without some resistance to rolling.

## 2. Permanent numbers

Every thing has one number of 64 bits: its layer, its square, and its place in that square. Jolt carries it on the body, so a touch says
which tree it was.
- A number is never used again. What is taken away leaves a gap.
- What is new, or has left its square, gets a number from a counter in the save, and is kept where it comes to rest.
- Layers need fixed numbers of their own that never change, as do kinds of rocks and shapes of trees.
- A place in a square follows from the rules of placing. So the first change to a square saves its whole list (about 1 KB), and from then on
  it no longer depends on those rules.

## 3. What a world keeps

The land follows from the seed, so only what differs from it is saved. A chunk is at one of three levels and only goes up when it has to:

| Level | When | Saved |
|---|---|---|
| Untouched | nearly all of the world | nothing |
| Changed | a few things moved or gone, a little digging | a list of changes: things by their numbers, ground as differences in height |
| Remade | terraformed: most of it is not what the seed gives | the whole chunk, which no longer asks the generator for anything |

**Loading.** Changes are put in by the job that makes the chunk, before anything of it is shown. A chunk without any costs one lookup.
The list of changes should be small enough to be read once with the world and stay in memory.

**Expected size.** 100 hours at 90 m/s over new land pass over about 10,000 km² of 1 m ground. A change every 10 s of that is 36,000,
some 36 MB at 1 KB each: an estimate. To save all of that ground instead would take 12 GB for forest and 65 GB for coast.

It goes into `world.save`, apart from `made/`, which can be deleted at any time, see [generated-data.md](generated-data.md).

**When the generator changes,** an old save gets the new land around its changes. That is fine for now. Once there are saves that matter,
a save has to stay with the version of the generator that it began with.

### Later: terraforming

Not to be built now, but nothing above may stand in its way. Remade chunks are what makes it possible: only the few that somebody has
really reshaped are saved whole, however large the world is.

- Measured on real tiles of 64 m: 3 to 4 KB in forest and 18 to 20 KB at a coast, packed, and 0.2 to 0.35 ms to unpack. So 5 km² of remade
  ground take some 5 to 25 MB.
- Packing: each number less what its neighbours foretell, heights in steps of 1/256 m, then `Deflater`. Over half of a coast tile is `swell`,
  which has not been made smaller yet.
- Files: opening one took 0.46 ms and reading a little from an open one about 0.01 ms, so many chunks go into one file, about 1 km² each.
- Coarser levels have to show the change too, or it vanishes from afar.
- Still open: from how much change on a chunk is remade; how its edge meets untouched neighbours; what water does in it; what becomes of
  trees and rocks whose ground is taken away. Ground has one height at each point, so digging makes pits and hills, not caves.

## 4. Order of work

1. Permanent numbers and groups.
2. Colliders for ground and rocks, with sliding along them and a key that switches them off.
3. The first thing that can be knocked loose, and `world.save` with it: leave, come back, and it is still changed.
4. Trunks and limbs, then more loose things.
5. Soft vines and fronds, which also have to be drawn as they bend.
6. Later: terraforming, as above.
