// The colour and broken surface of rock, shared so that the ground between rocks matches them.
//
// Needs common/frame.glsl, and defines the including shader must have:
//   ROCK_LIGHT, ROCK_DARK  (vec3)  the stone of humid places
//   DRY_LIGHT, DRY_DARK    (vec3)  the stone of arid ones

#include "common/hash.glsl"

// ---- Value noise ----------------------------------------------------

// In [0, 1), one random value per unit cell, smoothly blended.  p is counted from the cell called origin, which keeps
// its fraction exact however far out that is.
float rockNoiseAt(vec3 p, ivec3 origin) {
    vec3  corner = floor(p);
    ivec3 c      = ivec3(corner) + origin;
    vec3  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(rockHash(c),                  rockHash(c + ivec3(1, 0, 0)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(rockHash(c + ivec3(0, 0, 1)), rockHash(c + ivec3(1, 0, 1)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 1)), rockHash(c + ivec3(1, 1, 1)), f.x), f.y), f.z);
}

// ---- Broken surface -------------------------------------------------
// Stone breaks into blocks: beds of very uneven thickness, cut by joints that lean either way and do not run on from
// bed to bed.  Some blocks are massive, others are broken again into smaller ones, and those once more; what is inside
// a block ends at its own edges.  Each face of a block is tilted its own way, which is what tells them apart.  Three
// sizes, each fading out before it gets down to a few pixels while the larger ones carry on.
//
// Nothing here paints: the blocks turn normals, and keep the sun off the strip under an edge that stands far out.

const float QUIET = 0.85;    // tilt and edges on big flat faces, of those where the rock is broken

// Mean thickness of the beds of each size, metres, larger first, and the metres of surface to a pixel at which the size
// begins to fade and at which it is gone: some 200, 50 and 14 metres away.
const float BED_THICK[3] = float[](1.4, 0.45, 0.14);
const vec2  BED_SEEN[3]  = vec2[](vec2(0.16, 0.3), vec2(0.045, 0.08), vec2(0.012, 0.022));
// Tangent of the angle that a face is tilted by at most, 8 to 10 degrees; no face by less than half of it.
const float BED_TILT[3]  = float[](0.14, 0.165, 0.176);
const vec2  BLOCK_WIDE   = vec2(1.6, 3.6);   // width of a block, in thicknesses of its bed
const float BEDS_WHOLE   = 0.15;             // share of the beds that no joint crosses
const float JOINT_LEAN   = 0.46;             // most that a joint leans from upright, as a tangent: 25 degrees
const float JOINTS_OPEN  = 0.8;              // share of the joints that show as a groove
const float EDGE_BEVEL   = 0.1;              // share of the mean thickness over which an edge is rounded off
const float EDGE_LIP     = 0.5;              // how far the normal turns up at the top of a bed
const float EDGE_UNDER   = 0.6;             // and down at the foot of the one above
const float EDGE_JOINT   = 0.55;             // and towards each other at a joint
const float EDGE_HIGH    = 0.67;             // the beds whose chance is above this stand out far enough for a shadow
const float STAND_MOST   = 0.3;              // of the mean thickness

uint sheetHash(ivec3 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u ^ uint(cell.z) * 2798796415u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    n = (n ^ (n >> 13u)) * 3266489917u;
    return n ^ (n >> 16u);
}

// How steeply the sun comes down on a face, as metres along the beds' normal for each metre that an edge stands out.
// up is the direction along the face in which the beds are stacked, n the face's normal; both in world axes.
float sunRise(vec3 up, vec3 n) {
    float length2 = dot(up, up);
    if (length2 < 1e-12) return 0.0;
    // None where the face is turned from the sun: there is no sunlight on it for an edge to keep off, and a strip would
    // only dim what the ground throws back.
    float facing = dot(uSunDir, n);
    return max(dot(uSunDir, up) * inversesqrt(length2), 0.0) / max(facing, 0.08) * smoothstep(0.0, 0.15, facing);
}

// Where bed boundary k lies, in thicknesses, and the chance that goes with the bed above it.  Every other boundary may
// be missing, which makes one thick bed of two.
bool boundary(int k, int size, int seed, out float at, out uint chance) {
    chance = sheetHash(ivec3(k, size, seed));
    at     = float(k) + (float(chance >> 24u) / 255.0 - 0.5) * 0.6;
    return (k & 1) != 0 || (chance & 255u) > 127u;
}

// One size of blocks.  p is in metres, y across the beds.  Adds the tilt of the surface to slope and takes from sun
// what an edge above keeps off.  Returns the block's own random number, in middle the way from p to the middle of the
// block and in massive whether its bed is too thick to be broken further.
uint blocks(vec3 p, int seed, int size, float pixel, float side, float strength, float rise, float fade,
            inout vec3 slope, inout float sun, out vec3 middle, out bool massive) {
    float thick = BED_THICK[size];

    float y    = p.y / thick;
    int   here = int(floor(y));
    float low  = float(here) - 3.0, high = float(here) + 3.0;
    uint  bed  = 0u, over = 0u;
    int   k    = here - 2;
    for (int j = here - 2; j <= here + 2; j++) {
        float at;
        uint  chance;
        if (!boundary(j, size, seed, at, chance)) continue;
        if (at <= y) {
            low = at; bed = chance; k = j;
        } else {
            high = at; over = chance;
            break;
        }
    }
    massive = high - low > 1.7;

    // The block of this bed: the nearest of the four scattered points around, in the plane of the bed.
    float wide  = mix(BLOCK_WIDE.x, BLOCK_WIDE.y, float(bed >> 8u & 255u) / 255.0);
    float width = thick * clamp(high - low, 0.6, 1.8) * wide;
    if (float(bed >> 16u & 255u) < 255.0 * BEDS_WHOLE) width *= 5.0;
    uint  set    = bed * 2654435761u;
    vec2  lean   = (vec2(set >> 24u, set >> 16u & 255u) / 255.0 - 0.5) * (2.0 * JOINT_LEAN);
    vec2  q      = (p.xz + (y - low) * thick * lean) / width + vec2(set & 255u, set >> 8u & 255u) / 256.0;
    vec2  corner = floor(q - 0.5);
    ivec2 first  = ivec2(corner);
    vec2  f      = q - corner;

    float near = 1e9, next = 1e9;
    vec2  toNear = vec2(0.0), toNext = vec2(0.0);
    uint  nearId = 0u, nextId = 0u;
    for (int i = 0; i < 4; i++) {
        ivec2 step = ivec2(i & 1, i >> 1);
        uint  id   = sheetHash(ivec3(first + step, int(bed) + size));
        vec2  to   = vec2(step) + 0.5 + (unpackUnorm4x8(id).xy - 0.5) * 0.8 - f;
        float d    = dot(to, to);
        if (d < near) {
            next = near; toNext = toNear; nextId = nearId;
            near = d;    toNear = to;     nearId = id;
        } else if (d < next) {
            next = d;    toNext = to;     nextId = id;
        }
    }
    vec2  across = normalize(toNext - toNear);
    float end    = dot(0.5 * (toNear + toNext), across) * width;   // metres to the block's end
    middle       = vec3(toNear.x * width, ((low + high) * 0.5 - y) * thick, toNear.y * width);

    float above = (y - low) * thick;      // metres from the edge below, and to the one above
    float below = (high - y) * thick;
    vec4  own   = unpackUnorm4x8(nearId * 2654435761u);

    // The face of the block, flat towards the edges within a pixel, where a sudden turn of the normal would crawl.
    float inside = smoothstep(0.0, max(pixel, 0.02 * thick), min(end, min(above, below) + (1.0 - side)));
    vec3  turn   = normalize(own.xyz - 0.5 + 1e-3) * (BED_TILT[size] * (0.5 + 0.5 * own.w) * inside);
    // Never rounded over less than a pixel and a half, and as much more gently.
    float bevel  = max(EDGE_BEVEL * thick, 1.5 * pixel);
    float gentle = EDGE_BEVEL * thick / bevel;
    turn.y += side * gentle * (EDGE_LIP * max(1.0 - below / bevel, 0.0) - EDGE_UNDER * max(1.0 - above / bevel, 0.0));
    // Seen on a face.  Along the beds they would net a top over with fine lines, like paving.
    if (float((nearId ^ nextId) * 2654435761u >> 24u) < 255.0 * JOINTS_OPEN) {
        turn.xz += across * (EDGE_JOINT * side * gentle * max(1.0 - end / bevel, 0.0));
    }
    slope += turn * (strength * fade);

    // Only under the few edges that stand far out, or the shadows would be a hatching of black lines: as much of this
    // pixel as lies in the strip.
    float chance = float(over >> 16u & 255u) / 255.0;
    if (chance > EDGE_HIGH && own.z > 0.25) {
        float stands = mix(0.4, 1.0, (chance - EDGE_HIGH) / (1.0 - EDGE_HIGH)) * STAND_MOST * thick;
        float strip  = min(stands * strength * rise, 0.45 * (high - low) * thick);
        float soft   = 0.5 * max(pixel, 0.001);
        float shade  = clamp((min(below + soft, strip) - max(below - soft, 0.0)) / (2.0 * soft), 0.0, 1.0);
        // A strip of a pixel or two would be a scratch drawn on the rock.
        shade *= smoothstep(2.0 * pixel, 5.0 * pixel, strip);
        sun *= 1.0 - shade * side * fade;
    }
    return nearId;
}

// The blocks at a point: detail too small for the triangles.
//
// p        metres in the space of the pattern, y across the beds
// seed     tells the pattern of one rock from another's
// pixel    metres of surface that one pixel covers
// side     1 on a face that is steep to the beds, 0 on one that lies along them
// strength of the tilts and edges
// broken   0 on a big flat face to 1 where the rock is broken, and how it changes over p: it decides how many blocks
//          are broken into smaller ones
// rise     see sunRise
// Returns the slope to add to the normal, in the space of p and not yet laid into the surface, and in sun the share of
// the direct sunlight that reaches the point.
vec3 rockSheets(vec3 p, int seed, float pixel, float side, float strength, float broken, vec3 change, float rise,
                out float sun) {
    // Beds are not ruled: they rise and fall over some metres.
    p.y += 0.13 * sin(0.83 * p.x + 1.7 * sin(0.31 * p.z)) + 0.09 * sin(1.13 * p.z - 0.47 * p.x);

    vec3 slope = vec3(0.0);
    sun = 1.0;
    int  within = seed;
    bool fine   = false;    // the large block is one that is broken all the way down
    for (int i = 0; i < 3; i++) {
        float fade = 1.0 - smoothstep(BED_SEEN[i].x, BED_SEEN[i].y, pixel);
        if (fade <= 0.0) break;   // the smaller ones are gone too
        vec3 middle;
        bool massive;
        uint id = blocks(p, within, i, pixel, side, strength, rise, fade, slope, sun, middle, massive);
        if (i == 2 || massive) break;
        // What the block is like is decided by how broken the rock is at its middle, so that it is the same all over.
        float there  = clamp(broken + dot(change, middle), 0.0, 1.0);
        float chance = float(id >> 8u) / 16777216.0;
        if (i == 0) {
            if (chance < mix(0.32, 0.03, there)) break;
            fine = chance > 0.78 - 0.5 * there;
        } else if (!fine || chance < 0.2) {
            break;
        }
        within = int(id >> 8u);
    }
    return slope;
}

// ---- Colour ---------------------------------------------------------

const float STONE_TONE = 0.55;    // where between the dark and the light of a stone its one colour lies
const float STONE_OWN  = 0.04;    // how far one rock is lighter or darker than the next

// One even colour to a climate: what varies over a surface is left to the light.
//
// damp: of the climate, 0 to 1.  own: -1 to 1, the rock's own difference, 0 for the ground.  height: metres above sea
// level.
vec3 rockColour(float damp, float own, float height) {
    // Which stone, with the same limits as the shingle has.
    float slate  = smoothstep(0.35, 0.6, damp);
    vec3  dark   = mix(DRY_DARK, ROCK_DARK, slate);
    vec3  colour = mix(dark, mix(DRY_LIGHT, ROCK_LIGHT, slate), STONE_TONE) * (1.0 + STONE_OWN * own);

    // Wet and dark just above the sea.
    float wet = 1.0 - smoothstep(0.6, 2.2, height);
    return mix(colour, dark * 0.55, 0.8 * wet);
}
