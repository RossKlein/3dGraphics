# The forest floor and the grass tufts: how they work, for rebuilding them in another game

Both features are drawn entirely by shaders from a few numbers. Neither has a texture of its own that an artist paints: the forest
floor is **noise thresholded per pixel**, and the grass is **instanced clumps whose every blade is worked out in the vertex shader**.
This is written so you can port the ideas to any engine (Unity, Unreal, Godot, a custom one). The shader code is GLSL ES 3.00 (WebGL2),
and every value quoted is this project's default.

Source files, for reference (all under `web/src/terrain/` unless noted):

| What | File |
| --- | --- |
| Forest floor maths | `passes/ground/ground.frag.glsl` (`soilEarth`, `surfaceColour`) |
| Noise and hash | `shaders/noise.glsl` |
| Grass vertex and fragment shaders | `passes/tufts/tufts.vert.glsl`, `tufts.frag.glsl` |
| Grass tiles, levels of detail, draw loop | `passes/tufts/tufts.ts` |
| Engine constants | `limits.ts` |
| The numbers an artist sets | `course_maker/models.py` (`Surface`, `Tufts`), defaults in `course_maker/look_defaults.py` |

---

## 0. What both features read

| Input | What it is here | Replace it with |
| --- | --- | --- |
| **Class map** | A texture, 0.5 m per texel, nearest filtered; the red channel is a surface class (0 rough, 1 fairway, 2 green, 3 collar, 4 tee, 5 bunker, 6 water, 7 path, 8 woods) | Your splat map, biome map or vertex colours: anything that says "what is this ground" at a point |
| **Height field** | A float texture, 1 m per sample, bilinear, in metres | Your terrain heightmap |
| **Seamless grass photo** | `grass.png`, 1254 x 1254, tiled every 6.8 m, repeat wrap, mipmapped | Any seamless grass texture |
| **Per-surface numbers** | A table with one row per class (colour, second colour, mottle, grain, tuft height and so on), uploaded as one uniform array | A material or a ScriptableObject per surface |
| **Edge mask** (grass only) | A tiny texture, one byte per 2 m block, 255 where a block is near the edge between two surfaces | Optional speed-up; see 2.6 |
| **Shadow** (grass only) | A baked "how much of the sun reaches here" texture | Your shadow lookup |

Nothing about a surface's colour is written in a shader: the shaders read it from the table by class number.

---

# Part 1: The forest floor

## 1.1 What it looks like

A woodland floor of **crisp flecks of two colours**: brown soil with green grass specks (in the default look). It is not a blend and
not a texture: every fleck has a hard edge, soil chunks have grass holes in them and grass chunks have soil holes in them, "like a
Swiss cheese". The pattern is the same at every zoom: up close you see 30 cm chunks with 2 to 5 cm holes; far away it fades to a flat
average colour rather than shimmering.

It is the "woods" surface class. The trees on it, and the standing grass tufts (part 2), are separate things drawn on top.

## 1.2 The numbers an artist sets (the woods row of the surface table)

| Field | Default | Meaning |
| --- | --- | --- |
| `color` | (0.42, 0.31, 0.20) brown | The base colour |
| `earth` | (0.40, 0.65, 0.24) green | The second colour the flecks take (it is called `earth` because the first version had a grass base flecked with soil; swap them freely) |
| `mottle` | 0.4 | How much of the ground takes the second colour (see 1.4) |
| `grain` | 0.38 | How much the grass photo's own light and dark shows through the colour |
| `speckleDark` | 0.2 | How much dark salt-and-pepper grains darken it near the camera |
| `bump` / `bumpMap` | 0.5 / grass | Normal-map detail strength (slope RMS) and which map: the grass photo's own light and dark read as height |
| `tuft`, `tuftDensity`, `tuftClump` | 2.88, 0.08, 1.0 | The standing grass on it (part 2) |

Engine constants, not the artist's (`limits.ts`):

| Constant | Value | Meaning |
| --- | --- | --- |
| `SOIL_GRAIN_METRES` | 0.30 | Size of the coarse noise layer that makes chunks |
| `SOIL_FINE_METRES` | 0.12 | Size of the fine chunk layer |
| `SOIL_FINER_METRES` | 0.05 | Size of the coarse hole layer |
| `SOIL_FINEST_METRES` | 0.02 | Size of the fine hole layer |
| `SOIL_CONTRAST` | 2 | Stretches each noise sum over 0 to 1 so a threshold can pick a share |
| `SOIL_HOLE_SHARE` | 0.27 | Share of the ground that is a hole in its chunk |

## 1.3 The noise

A **PCG integer hash**, not the usual `fract(sin(x) * 43758)` hash: that one leaves a faint lattice that shows from afar as a grid.

```glsl
uint pcg(uint v) {
  uint s = v * 747796405u + 2891336453u;
  uint w = ((s >> ((s >> 28u) + 4u)) ^ s) * 277803737u;
  return (w >> 22u) ^ w;
}
// a number in [0, 1) for a lattice point c, and a salt that tells one use from another
float rnd(ivec2 c, int salt) {
  return float(pcg(uint(c.x) + pcg(uint(c.y) + pcg(uint(salt)))) >> 8u) / 16777216.0;
}
// smooth noise, one value per unit square, 0 to 1: bilinear between four lattice values with a cubic ease
float valueNoise(vec2 p) {
  ivec2 i = ivec2(floor(p));
  vec2 f = fract(p);
  vec2 u = f * f * (3.0 - 2.0 * f);
  return mix(mix(rnd(i, 100), rnd(i + ivec2(1, 0), 100), u.x),
             mix(rnd(i + ivec2(0, 1), 100), rnd(i + ivec2(1, 1), 100), u.x), u.y);
}
```

Any decent value or gradient noise will do. What matters is that it is a function of **world position**, so the floor does not move
with the camera and meets itself across tile boundaries.

## 1.4 The core: `soilEarth`

It returns 0 for the base colour and 1 for the second colour at a point. Two masks, each a **threshold of noise**, so every edge is
crisp:

1. **Chunks**: noise at 30 cm (weight 0.6) plus noise at 12 cm (weight 0.4). Threshold so that a share `coverage` of the ground is on.
2. **Holes**: noise at 5 cm (0.3) plus noise at 2 cm (0.3) plus a little of the grass photo's own green channel (0.15), so a hole has a
   blade's edge. Threshold so that 27% of the ground (`SOIL_HOLE_SHARE`) is a hole.
3. Where a hole is on, **flip** the chunk's colour. So second-colour chunks have base-colour holes, and base-colour chunks have
   second-colour holes.

How `mottle` becomes `coverage`: `coverage = 1 - exp(-0.4 * mottle)`. That is 0.148 at the default 0.4 (about half the ground at
mottle 1.6, nearly all at the maximum 10). Because of the hole flip the average share of the second colour is
`coverage * (1 - 0.27) + (1 - coverage) * 0.27`, which is **34%** at the defaults, not 15%.

```glsl
// How much of a layer of noise a pixel can still see: a layer finer than a pixel is not there
float soilVisible(float scale, float footprint) {
  return 1.0 - smoothstep(0.5 * scale, 1.5 * scale, footprint);
}

// p: ground position in metres. tex: the grass photo's green over its average here (about 1).
// footprint: metres one pixel covers. coverage: share of ground that is the second colour.
// soften: widens every edge (0 for a forest floor's crisp edges).
float soilEarth(vec2 p, float tex, float footprint, float coverage, float soften) {
  // ---- chunks
  float chunkWeight0 = 0.6 * soilVisible(0.30, footprint);
  float chunkWeight1 = 0.4 * soilVisible(0.12, footprint);
  float chunkSum = chunkWeight0 * (valueNoise(p / 0.30 + vec2(31.7, 12.9)) - 0.5)
                 + chunkWeight1 * (valueNoise(p / 0.12 + vec2(57.3, 4.1)) - 0.5);
  float chunk = clamp(0.5 + SOIL_CONTRAST * chunkSum / max(sqrt(chunkWeight0 * chunkWeight0 + chunkWeight1 * chunkWeight1), 0.05), 0.0, 1.0);
  float edgeChunk = 0.25 * footprint / 0.12 + 0.01 + soften;        // about a pixel of the chunk's edge
  float soil = smoothstep(1.0 - coverage - edgeChunk, 1.0 - coverage + edgeChunk, chunk);

  // ---- holes
  float holeWeight0 = 0.3 * soilVisible(0.05, footprint);
  float holeWeight1 = 0.3 * soilVisible(0.02, footprint);
  float holeSum = holeWeight0 * (valueNoise(p / 0.05 + vec2(83.9, 66.2)) - 0.5)
                + holeWeight1 * (valueNoise(p / 0.02 + vec2(17.1, 91.6)) - 0.5)
                + 0.15 * (clamp(0.5 + (tex - 1.0) * 2.0, 0.0, 1.0) - 0.5);
  float hole = clamp(0.5 + SOIL_CONTRAST * holeSum / sqrt(holeWeight0 * holeWeight0 + holeWeight1 * holeWeight1 + 0.0225), 0.0, 1.0);
  float edgeHole = 0.25 * footprint / 0.02 + 0.01 + soften;
  float flipped = smoothstep(1.0 - 0.27 - edgeHole, 1.0 - 0.27 + edgeHole, hole);
  flipped = mix(flipped, 0.27, smoothstep(0.5 * 0.05, 1.5 * 0.05, footprint));   // far off, holes are just their share

  // ---- combine, and fade to the average colour with distance
  float nearEarth = mix(soil, 1.0 - soil, flipped);
  float average = mix(coverage, 1.0 - coverage, 0.27);
  return mix(nearEarth, average, smoothstep(0.5 * 0.30, 1.5 * 0.30, footprint));
}
```

### Why it is built this way (the parts worth copying)

* **Thresholding, not blending.** `smoothstep(t - e, t + e, noise)` with `e` about a quarter of a pixel gives a hard edge that stays
  one pixel wide at every distance. That is what makes it read as flecks, not mud.
* **Dividing by the root of the summed squared weights** keeps the spread of the sum constant when a layer is faded out for
  distance, so the share of ground above a threshold does not change as detail drops away. Without it the floor would go lighter or
  darker as you zoom out.
* **Level of detail from the screen derivative.** `footprint = max(fwidth(p.x), fwidth(p.y))`, the metres one pixel covers. A layer
  is faded out when a pixel is bigger than half its scale (`soilVisible`), and once a pixel is bigger than the chunk size the whole
  function returns the average share. So the floor is noise up close and a flat tinted colour far away, never aliased.
* **The hole layer reads the grass photo**, so the holes follow blade shapes at close range. `tex` is
  `texture(grass, p / (tileMetres * 0.7) + 0.11).g / tileAverage.g`.
* The same function crumbles the **lake bed** into the shore (coverage becomes the distance into the lake, `soften` widens the
  edges), which is why it takes `coverage` and `soften` as arguments.

## 1.5 Putting a surface colour together

```glsl
vec3 grain = texture(grassTile, p / tileMetres).rgb / tileAverage;     // the photo's light and dark, around 1
vec2 soil  = vec2(texture(grassTile, p / (tileMetres * 0.7) + 0.11).g / tileAverage.g, footprint);

vec3 surfaceColour(...) {
  vec3 a = surfaceColor(cls);
  if (surfaceMottle(cls) > 0.0) {
    float coverage = 1.0 - exp(-0.4 * surfaceMottle(cls));
    a = mix(a, surfaceEarth(cls), soilEarth(p, soil.x, soil.y, coverage, 0.0));
  }
  return a * mix(vec3(1.0), grain, surfaceGrain(cls));                  // the photo modulates it
}
```

Then, for every ground pixel and not just the woods, these are layered on (all mipmapped, so they fade with distance):

1. **Speckle**: a 256 x 256 texture of one byte a grain (128 plain, 0 dark, 64 barely dark, 255 pale; 7% pepper, 7% pale pepper,
   14% salt), tiled every `speckleGrain` x 256 metres. `albedo *= 1 + visible * (speck < 0 ? speck * speckleDark : speck * specklePale)`.
   Its contrast is raised by `sqrt(grains per pixel)` as grains shrink below a pixel, which puts back what mipmap averaging took, and it
   fades out toward the grass range. Woods use `speckleDark` 0.2.
2. **Normal-map detail** from the grass photo's own light and dark read as height (central differences, normalised to RMS slope 1, so
   `bump` is the RMS slope: 0.5 is about 27 degrees). It adds to the slope the sun shades.
3. **Lighting** (all baked, see the baked-lighting notes): light = `(1 - A) * sun + A * sky`, where `A` is the shadow colour; ground
   under trees is darkened by a baked sky-visibility texture; slope shades only the sun's share.

If you do not have a baked lighting system, the forest floor still works with plain lighting: the effect is entirely in albedo.

## 1.6 Porting notes

* You need **screen-space derivatives of world position** (`fwidth(p)`) for the level of detail. In Unity, `ddx`/`ddy` of the world
  position; in Unreal a `DDX`/`DDY` on `AbsoluteWorldPosition`.
* **Do not call derivative-dependent functions in a branch that differs across a pixel quad.** The ground shader calculates the
  grass texture lookups first and branches only afterwards. If you must branch, use explicit gradients.
* **Use world-space noise coordinates in metres**, not UVs, so the floor is seamless over any mesh and the layer sizes mean what the
  constants say.
* If you would rather bake it: render `soilEarth` to a texture at 1 cm per pixel for a region, but the procedural version has no
  memory cost and is not limited by a bake resolution, which is why it is done per pixel here.

---

# Part 2: The grass tufts

## 2.1 What it looks like

Standing grass in the rough and the woods: **clumps of tapered blades** that lean out from the middle of each clump. Clumps are
placed on a jittered grid, gather into patches (strongly in woods, barely in the rough), stop at the edge of the surface they grow
on, shrink to nothing at the draw distance, and use fewer, wider blades the further they are from the camera.

The defining trick: **there is no mesh, no instance buffer and no CPU data.** The draw call has no vertex attributes. Every clump's
position, size and existence, and every blade's shape, are computed in the vertex shader from `gl_InstanceID` and `gl_VertexID` and a
hash, plus two texture lookups (the class map and the height field). Nothing is built or updated when the terrain changes or the
camera moves.

## 2.2 The numbers an artist sets

Global (`Tufts` in the look):

| Field | Default | Meaning |
| --- | --- | --- |
| `height` | 0.17 m | The tallest blade of a clump on a surface whose `tuft` is 1 |
| `spread` | 0.7 m | How wide a clump is across (its own size, however tall) |
| `bladeWidth` | 0.043 m | Thickness of a blade at its foot |
| `blades` | 18 | Blades in a clump seen close up |
| `root` | (0.16, 0.31, 0.10) | Colour at the foot of a blade |
| `tip` | (0.46, 0.66, 0.24) | Colour at the tip |

Per surface (the same table as the forest floor):

| Field | Rough | Woods | Meaning |
| --- | --- | --- | --- |
| `tuft` | 2.01 | 2.88 | Height factor: tallest blade = `height * tuft` (0.34 m and 0.49 m). 0 for no grass on that surface |
| `tuftDensity` | 1.0 | 0.08 | Share of the clumps that would grow that do |
| `tuftClump` | 0.08 | 1.0 | How much they gather into patches, 0 even, 1 tussocks with bare ground between |

Viewer settings (not part of a course): **range** (default 200 m, the radius grass is drawn to) and **density** (1 means one clump
cell per square metre; 2 is twice as many to the square metre).

Engine constants (`limits.ts`, `tufts.ts`): `TUFT_TILE` 16 (clumps across a draw tile), `BLADE_VERTS` 9, `TUFT_PATCH_METRES` 1.5,
`TUFT_EDGE_MARGIN` 0.25, `BLADE_LOD` [40, 100] m, `MAX_ACROSS` 6144.

## 2.3 The patch of clumps and the draw loop (CPU side)

Clumps live on a world-fixed grid of cells `cell` metres apart, `cell = max(1 / sqrt(density), 2 * range / 6144)`, so
`across = ceil(2 * range / cell)` cells fill a square patch around the camera's target (400 x 400 = 160,000 candidate clumps at the
defaults). The patch centre is **snapped to a whole number of cells**, and a clump's identity is the hash of its **world** cell index,
so clumps stay put as the camera moves instead of swimming.

The patch is drawn in **tiles of 16 x 16 clumps** (16 m at density 1). Per frame the CPU:

1. Walks the tiles; skips any tile whose box is farther than `range` from the target, or outside the camera frustum (a box test with
   a margin: half a cell for jitter + 1.5 m for clump radius and lean).
2. For each tile that stays, chooses a blade count by the tile's distance to the **eye**:

```ts
// within 40 m: all the blades; to 100 m: half; beyond: a quarter; never fewer than 3
const share = distance < 40 ? 1 : distance < 100 ? 0.5 : 0.25;
const blades = Math.min(full, Math.max(3, Math.round(full * share)));   // full = tufts.blades (18)
```

3. Issues one instanced draw per tile, no attributes, no vertex buffer:

```ts
gl.uniform2i(uTile, tx, ty);          // the first clump of this tile
gl.uniform1i(uBlades, blades);
gl.drawArraysInstanced(gl.TRIANGLES, 0, blades * 9, 16 * 16);   // 256 clumps, blades*9 vertices each
```

Uniforms for the whole patch: `uViewProj`, `uEye`, `uCentre` (snapped), `uCell`, `uN` (= `across`), `uRadius` (= range), `uTall`
(= `tufts.height`), `uTuftShape` = (spread, bladeWidth, full blade count), plus the look table, the height and class textures.
State: depth test on (LEQUAL), **no blending, no alpha, no cutout, no culling**; it is drawn after the ground and the trees.

## 2.4 The vertex shader, step by step

Each vertex recomputes everything about its clump, which works because the hash is deterministic. (The cost is bounded by the
cheap early-outs and by the edge mask below.)

**1. Which clump.**

```glsl
ivec2 cell = uTile + ivec2(gl_InstanceID % TILE, gl_InstanceID / TILE);
if (cell.x >= uN || cell.y >= uN) { hide(); return; }                 // the last tiles overhang the patch
vec2 idx = floor(uCentre / uCell + 0.5) + vec2(cell) - float(uN) * 0.5;
ivec2 cl = ivec2(idx);                                               // the clump's world identity
// stands up to half a cell into its neighbours', so clumps bunch and leave gaps and the grid never shows
vec2 pos = (idx + 0.5 + (vec2(rnd(cl, 1), rnd(cl, 2)) - 0.5) * 2.0) * uCell;
```

`hide()` writes `gl_Position = vec4(2, 2, 2, 1)`, which is outside the clip volume, so the whole triangle is discarded.

**2. Does grass grow here?**

```glsl
int cls = classAt(pos);                    // texelFetch of the class map
float tuft = surfaceTuft(cls);             // 0 where nothing stands
float dist = distance(pos, uCentre);
if (tuft <= 0.0 || dist >= uRadius || heightAt(pos).y < 0.5) { hide(); return; }
```

**3. Density and patches.** Grass gathers into patches about 1.5 m across (smooth value noise run through a smoothstep):

```glsl
float gathered = smoothstep(0.3, 0.7, valueNoise(pos / 1.5));        // 1 in a patch, 0 between
float clumping = surfaceTuftClump(cls);
if (rnd(cl, 3) >= surfaceTuftDensity(cls) * mix(1.0, 2.0 * gathered, clumping)) { hide(); return; }
```

So the chance a clump exists is `density` where `clumping` is 0, and `density * 2 * gathered` where it is 1. Woods (0.08, 1.0): up to
16% of cells inside patches, none between, about 8% overall, in tussocks. Rough (1.0, 0.08): essentially every clump.

**4. Edge shrink: do not overhang another surface.** Sample the class map at eight points on a ring of radius
`0.5 * spread + 0.25` around the clump; count how many are also grass; the clump shrinks to nothing as that falls below about half:

```glsl
float whole = 1.0;
if (nearAnEdge) {                                           // the edge mask says: skip this where no edge is near (nearly everywhere)
  float inside = 1.0;
  for (int i = 0; i < 8; i++) if (surfaceTuft(classAt(pos + TAPS[i] * reach)) > 0.0) inside += 1.0;
  whole = smoothstep(0.5, 1.0, inside / 9.0);
  if (whole <= 0.0) { hide(); return; }
}
```

**5. The clump's size.**

```glsl
float seed = rnd(cl, 4);
float fade = 1.0 - smoothstep(0.6 * uRadius, uRadius, dist);          // shrinks to nothing at the range
float tall   = uTall * tuft * (0.75 + 0.5 * seed) * mix(1.0, 0.55 + 0.45 * gathered, clumping) * fade * whole;
float radius = 0.5 * spread * whole * (0.4 + 0.6 * fade) * (0.7 + 0.6 * rnd(cl, 5));   // each clump its own width
if (tall < 0.002) { hide(); return; }
```

In a patch (clumping 1) clump height runs from 0.55 to 1.0 times, so the middle of a tussock is taller than its rim.

**6. Which blade and vertex.** A blade is 9 vertices: `blade = gl_VertexID / 9`, `v = gl_VertexID - blade * 9`. A clump has between half
and all of `uBlades` blades (`if (blade >= ceil(uBlades * (0.5 + 0.5 * rnd(cl, 6)))) hide`). Each blade takes its own hash stream:
`salt = 16 + blade * 8`, using `salt` to `salt + 6`.

```glsl
float angle  = rnd(cl, salt) * 6.2831853;
vec2 outward = vec2(cos(angle), sin(angle));
float rim    = sqrt(rnd(cl, salt + 1));                 // uniform over the clump's disc: 0 in the middle, 1 at the edge
vec2 root    = pos + outward * (rim * radius);
float height = tall * (0.5 + 0.5 * rnd(cl, salt + 2)) * (1.0 - 0.45 * rim);     // shorter toward the rim
float lean   = (0.15 + 0.6 * rnd(cl, salt + 3)) * (0.3 + 0.7 * rim);            // outwards, more at the rim
vec3 base    = vec3(root.x, heightAt(root).x * uScale, root.y);                 // the blade stands on the ground
```

**7. The blade is a flat strip turned to face the camera.** Seventy percent of the way toward facing the camera, so it is never seen
edge-on but still shows variety:

```glsl
vec3 toEye = uEye - base;
vec2 side = normalize(vec2(-toEye.z, toEye.x) + 1e-5);                // across the line of sight
float yaw = rnd(cl, salt + 4) * 3.14159265;
vec2 across = vec2(cos(yaw), sin(yaw));
if (dot(across, side) < 0.0) across = -across;
across = normalize(mix(across, side, 0.7));
```

**8. The blade's shape.** Nine vertices, in three rows (foot, middle at 55% of the height, tip), from two tables indexed by `v`:

```glsl
const int   ROW[9]  = int[9](0, 0, 1, 0, 1, 1, 1, 1, 2);
const float SIDE[9] = float[9](-1.0, 1.0, -1.0, 1.0, 1.0, -1.0, -1.0, 1.0, 0.0);
const float ALONG[3]  = float[3](0.0, 0.55, 1.0);    // how far up each row is
const float NARROW[3] = float[3](1.0, 0.7, 0.0);     // how much of the thickness is left there
```

That is one quad from the foot to the middle (six vertices, two triangles) and a triangle for the tip (three). (A comment in the
source says "two quads and a tip"; the tables make one quad and a tip.) The blade bends in a curve and is thinned for distance:

```glsl
// fewer blades far off, so each is wider by as much as there are fewer
float thick = 0.5 * bladeWidth * (fullBlades / float(uBlades)) * (0.8 + 0.4 * rnd(cl, salt + 5)) * NARROW[row];
float up    = ALONG[row];
vec2 bend   = outward * (lean * height * up * up);                    // a curve: leans more toward the tip
vec3 world  = base + vec3(bend.x, height * up * (1.0 - 0.3 * lean * up), bend.y)
                   + vec3(across.x, 0.0, across.y) * (thick * SIDE[v]);
gl_Position = uViewProj * vec4(world, 1.0);
```

**9. Varyings.**

```glsl
vAlong  = up;                          // 0 at the foot, 1 at the tip
vSeed   = rnd(cl, salt + 6);           // this blade's own lightness
vShadow = sunOn ? 1.0 - bakedSunVisibilityAt(base.xz) : shadowMapAt(base);   // the ground's shadow, at the root
```

## 2.5 The fragment shader

A blade is real geometry, so nothing is cut out. The colour is a gradient with a little per-blade variation, tinted by shadow:

```glsl
vec3 colour = mix(uTuftRoot, uTuftTip, vAlong) * (0.85 + 0.3 * vSeed);
outColor = vec4(colour * mix(vec3(1.0), shadowTint, clamp(vShadow, 0.0, 1.0) * shadowStrength), 1.0);
```

There is deliberately **no per-blade sun lighting**: the dark root to light tip gradient stands in for ambient occlusion, and the
only lighting is the ground's shadow at the root, so grass under a tree is darkened exactly as the ground beneath it is. Tufts do not
cast shadows themselves (too small, too many).

## 2.6 Why it is cheap, and what each saving costs

* **No CPU data.** Placement is a hash of the world cell, so there is nothing to upload, rebuild or keep in step with the terrain.
* **Tile culling on the CPU**: a tile out of view or out of range is never sent.
* **Blade levels of detail**: 18, 9, then 5 blades per clump by tile distance (never fewer than 3), with the blades wider by the inverse.
  The cost is spent where it shows. There is no blending between levels; the thicker far blades hide the change.
* **Early-out in the shader** on class, range, density and size before any blade work.
* **The edge mask** (`EDGE_BLOCK` = 4 class cells, 2 m blocks, 1 byte each, built once on the CPU when the class map loads: marked
  wherever an edge between two classes is within 7 cells): the eight-tap edge test, which every vertex would otherwise run, is
  skipped where no edge is near, which is nearly everywhere. If you skip the mask, test edges per clump rather than per vertex, or
  bake the "distance to the edge of this surface" into the class map.
* **Rough sizing**: at defaults a 200 m range at density 1 is a 400 x 400 patch of 160,000 candidate clumps in 625 tiles, and only the
  tiles in view are drawn; the 3D panel shows the count of instances sent ("N instances of M").

## 2.7 Porting notes

* **Vertex pulling from IDs**: in HLSL use `SV_VertexID` and `SV_InstanceID` with an empty vertex buffer (or `DrawProceduralIndirect`
  in Unity, a procedural mesh in Unreal, a `RenderingDevice` draw in Godot). If your engine needs a vertex buffer, supply a static
  9-vertex blade and use instancing with `instanceID * bladesPerClump + bladeID`; or a compute shader that writes visible blades into
  a buffer each frame, which is also the way to get shadows cast by the grass.
* **Hash**: use an integer hash (PCG) keyed by the clump's world cell. Never key on the instance number alone, or the grass moves
  when the camera does.
* **Position the patch on a cell lattice**, not on the camera: `centre = round(camera / cell) * cell`.
* **Height and class lookups**: replace `heightAt` and `classAt` with your terrain height texture and splat or biome map. If your
  terrain data is not a texture, you can instead scatter on the CPU in chunks and keep only the blade expansion on the GPU.
* **Draw the grass after the ground**, depth tested, opaque; shade it from the same shadow data as the ground so they agree.
* **Grass height at the edge**: the `whole` shrink is what stops grass hanging over a path or bunker. It is worth keeping.
* **Cost control for your own budget**: expose range, density and blade count; they are the three knobs that decide the frame cost.

---

# Part 3: How they sit together

On a woods pixel, from the bottom up: the **forest floor** albedo (soil flecks, grass photo grain, dark speckle), lit by baked light
(the trees' canopy occlusion darkens it, tree shadows fall across it, the slope and normal-map detail shade the sun's share); then
**tufts** draw over it in tussocks, each blade root-to-tip graded and shadowed as the ground at its root is. The tufts' colours are
set so a blade's root is darker than the floor between and the tip is lighter, which is what makes the clumps stand out from the
speckled floor. In the rough the same tufts are even and dense over a green surface; the difference between rough and woods is only
numbers in the surface table (`tuft`, `tuftDensity`, `tuftClump`, and the floor's `color`, `earth`, `mottle`).