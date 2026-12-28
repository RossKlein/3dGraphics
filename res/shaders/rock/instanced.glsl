#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/hash.glsl"
#include "common/unpack.glsl"

// Many copies of the library's rocks, each half sunk in the ground of its own place.  Where one meets the ground its
// foot flows into it; everything higher up keeps the shape it was made with.
//
// Plates are the exception: sheets of rock that clad a mountain side.  They are bent to the ground as it is drawn, so
// that they are a skin of it, and stand out of it only where it is steep.

// Defines supplied by RockShader:
//   LOD_COUNT, RING_VERTS, BEND_MOST, LIE_SIDE, LIE_WIDTH, LIE_HEIGHT
//   and CASTING for the shadows of those that dissolve or change their level

// ---- Strength --------------------------------------------------------

const float BAND      = 0.2;    // of a rock's size: how high above the ground it flows into it
const float BAND_MOST = 8.0;    // metres
const float SPREAD    = 0.4;    // of the band: how far out the foot of a face runs
const float SETTLE    = 0.6;    // how far what hardly stands out is drawn down to the ground, 0 to 1

// From and to which steepness an underside is let down, as how far its broad normal points down: less, and it is a front.
const vec2  UNDERSIDE = vec2(0.15, 0.8);
const float TUCKED    = 0.35;   // metres that it goes in towards the middle of the rock for each metre down

// Of plates.
const float SUNK        = -4.0;  // metres under the ground at which a plate is out of sight
const float CALM        = 0.30;  // share of its relief that a plate keeps where the rock is calm
const float BROKEN    = 0.6;    // share of it that it keeps where the rock is most broken
const float CALM_CELL   = 128.0; // metres over which calm and broken rock take turns; 4096 must hold a whole number
const float FACE        = 4.5;   // metres that the faces of a plate stand out on average, before scaling
const float PLATE_BAND  = 4.0;   // metres above the ground that its material comes up a plate

const float LEVELS_APART = 0.006;   // metres, for each metre from the camera, that two levels of detail differ by

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aPacked;     // normal and how broken, see common/unpack.glsl
layout(location = 2) in vec4 aBroad;      // broad normal

// One per copy; RockShader describes the words.
struct Instance {
    float x, y, z;      // camera-relative origin
    float scale;
    uint  turnXY;
    uint  turnZW;
    uint  soil;
    uint  share;        // from and to which threshold of the dither it has the pixels, 16 bits each
    float size;         // metres across; below zero for a plate
    uint  dampBed;      // the climate's dampness in seven bits, how white the stone is in five, which one in four; then x and z of the beds' normal in the mesh
    uint  lie;          // of a plate, which block of the lies is its; else metres that its undersides are let down, a float
};

layout(std430, binding = 0) readonly buffer Instances {
    Instance instances[];
};

// How the plates lie on the ground, LIE_SIDE by LIE_SIDE points for each; see PlateLie.
layout(std430, binding = 1) readonly buffer Lies {
    uvec2 lies[];
};

// ---- Uniforms --------------------------------------------------------

layout(location = 0) uniform vec3 cameraFromAnchor;   // y: above sea level
layout(location = 4) uniform ivec3 anchor;            // whole metres, a multiple of 4096

// ---- Outputs ---------------------------------------------------------

// All is drawn twice, first its depth alone: that has to come out the same.
invariant gl_Position;

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
// The rock's own space, turned so that its beds are level, and before any bending: the sheets are fixed in it.
out vec3  vBedPos;      // metres
out vec3  vBedNormal;
out vec3  vWorld;       // metres from the anchor

out float vAbove;       // metres over the ground, very many where there is none to be had
out float vMoved;       // 0 to 1: how far the surface has left the shape that its normals are of
out vec3  vBroad;       // normal without a jump at sharp edges, for what lies over them

flat out mat3 vTurn;
flat out float vSize;       // metres across, 0 for no ground
flat out float vBand;       // metres above the ground in which rock and ground run into each other
flat out vec4 vSoil;        // colour, amount
flat out float vTint;
flat out vec2 vShare;
flat out float vDamp;
flat out int  vStone;       // which of the world's stones it is of
flat out float vWhite;      // how white that is, 0 for red to 1
flat out int  vPlate;
flat out int  vSeed;        // tells one rock from another, the same wherever the camera is

// ---- Main ------------------------------------------------------------

mat3 rotation(vec4 q) {
    vec3 a = q.xyz * q.xyz * 2.0;
    vec3 b = q.xyz * q.yzx * 2.0;     // xy, yz, zx
    vec3 c = q.xyz * q.w * 2.0;
    return mat3(1.0 - a.y - a.z, b.x + c.z,       b.z - c.y,
                b.x - c.z,       1.0 - a.x - a.z, b.y + c.x,
                b.z + c.y,       b.y - c.x,       1.0 - a.x - a.y);
}

// Turns the mesh's space so that the beds are level: y becomes the distance across them.  bed is their unit normal,
// which leans no great way from the mesh's y.
mat3 bedSpace(vec3 bed) {
    vec3 along = normalize(vec3(1.0, 0.0, 0.0) - bed * bed.x);
    return transpose(mat3(along, bed, cross(along, bed)));
}

// Lets the foot of a rock down into the ground and out over it.  All of it follows from where a vertex is and never
// from its normal, so that the copies of a vertex along a crease stay together and no crack opens.
vec3 flowed(vec3 rel, vec3 middle, float size, float band, float soil, inout float above, out float moved) {
    moved = 0.0;
    Patch here = patchAt(rel.xz);
    if (here.ring < 0) return rel;
    float steep;
    float under = patchHeight(here, steep);
    above = rel.y + uCameraPos.y - under;
    // What is deep in the ground is left alone too: it would only tilt the faces that reach up out of it.
    if (above >= band || above <= -2.0 * band) return rel;

    vec2  kind = patchKind(here);
    float soft = yielding(under, kind.x, kind.y, soil);
    if (soft <= 0.0) return rel;
    // Stones have nothing to spare: pressed to the ground only scraps of them would be left.
    float broad = smoothstep(1.5, 6.0, size);
    soft *= broad;
    float low  = 1.0 - clamp(above / band, 0.0, 1.0);
    // On a steep face a foot run out would hang from it in points.
    float push = SPREAD * band * low * low * smoothstep(-2.0, -0.5, above / band) * soft
               * (1.0 - 0.85 * smoothstep(0.6, 1.4, steep));
    // Away from the rock's middle, which all copies of a vertex agree on and which is outwards for a face.
    vec2  away = rel.xz - middle.xz;
    away /= max(length(away), 0.25 * size);
    rel.xz += away * push;
    Patch there = patchAt(rel.xz);
    float drop  = there.ring < 0 ? 0.0 : patchHeight(there, steep) - under;
    // Where the ground falls away or climbs within the run-out, less of it: a foot that cannot follow the ground
    // would stand off it as a flap, and one that did would hang down a drop or climb a wall.
    float kept  = 1.0 - smoothstep(0.25 * band, band, abs(drop));
    rel.xz -= away * push * (1.0 - kept);

    // What hardly stands out settles; the profile leaves the band with the slope it had, so no edge shows there.
    if (above > 0.0) {
        float s = above / band;
        above = mix(above, band * s * s * (2.0 - s), SETTLE * soft);
    }
    // The ground where the vertex ends up is all but this far along the slope to where it was looked up.
    rel.y = under + drop * kept + above - uCameraPos.y;
    moved = soft * low;
    return rel;
}

// ---- Plates -----------------------------------------------------------

// How a plate lies at one point of its grid: how far out the ground is, how much the plate stands out, and x and z of
// the ground's normal.
vec4 lieAt(uint block, ivec2 at) {
    uvec2 word = lies[block * uint(LIE_SIDE * LIE_SIDE) + uint(at.y * LIE_SIDE + at.x)];
    return vec4(unpackSnorm2x16(word.x).x * BEND_MOST, unpackUnorm2x16(word.x).y, unpackSnorm2x16(word.y));
}

// The same anywhere on it; at is in the metres of the mesh.
vec4 lieOf(uint block, vec2 at) {
    vec2  f = clamp((at / vec2(LIE_WIDTH, LIE_HEIGHT) * 0.5 + 0.5) * float(LIE_SIDE - 1), 0.0, float(LIE_SIDE - 1));
    ivec2 c = min(ivec2(f), LIE_SIDE - 2);
    f -= vec2(c);
    return mix(mix(lieAt(block, c), lieAt(block, c + ivec2(1, 0)), f.x),
               mix(lieAt(block, c + ivec2(0, 1)), lieAt(block, c + 1), f.x), f.y);
}

// Smooth noise from 0 to 1 that belongs to the world, changing over cell metres.
float worldNoise(vec3 rel, float cell) {
    vec3  p = (cameraFromAnchor + rel) / cell;
    ivec3 c = ivec3(floor(p)) + anchor / int(cell);
    vec3  t = smoothstep(0.0, 1.0, fract(p));
    vec4  low = vec4(rockHash(c), rockHash(c + ivec3(1, 0, 0)), rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)));
    c.z++;
    vec4  high = vec4(rockHash(c), rockHash(c + ivec3(1, 0, 0)), rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)));
    vec4  four = mix(low, high, t.z);
    vec2  two  = mix(four.xy, four.zw, t.y);
    return mix(two.x, two.y, t.x);
}

// How broken the rock is around a point, 0 to 1, in wide areas.
float broken(vec3 rel) {
    return smoothstep(0.5, 0.8, worldNoise(rel, CALM_CELL));
}

// Lays a vertex of a plate onto the ground: it keeps its place on the plate's plane, and its distance out of that
// plane counts from the ground instead.  Where the ground lies, how it faces and what of the plate stands out was
// settled when the plate was placed, so all levels of detail show the same rock at any distance.  Only the height is that
// of the ground as it is drawn, or a plate would hang over or under what is seen there.
//
// plane is the point of the plane, facing the plane's normal and depth the distance out of it.  The normals are turned
// with the ground.
vec3 bent(vec3 plane, vec3 facing, float depth, vec4 lie, inout vec3 normal, inout vec3 broad, out float above, out float moved) {
    vec3  foot  = plane + facing * lie.x;
    Patch under = patchAt(foot.xz);
    float steep;
    float whole = lie.y;
    if (under.ring >= 0) {
        float ground = patchHeight(under, steep) - uCameraPos.y;
        // What is sunk may stay as deep as it is: it has no ground of its own, and would be stretched up a wall to it.
        foot.y = mix(min(foot.y, ground), ground, smoothstep(0.0, 0.2, whole));
    }
    float stand = depth <= SUNK ? depth : SUNK + (depth - SUNK) * whole;
    vec3  land  = normalize(vec3(lie.z, sqrt(max(1.0 - dot(lie.zw, lie.zw), 0.0)), lie.w));

    // the turn that takes the plate's normal to the ground's
    vec3  axis  = cross(facing, land);
    float c     = max(dot(facing, land), -0.9);
    normal = normal * c + cross(axis, normal) + axis * (dot(axis, normal) / (1.0 + c));
    broad  = broad * c + cross(axis, broad) + axis * (dot(axis, broad) / (1.0 + c));

    above = stand * max(dot(facing, land), 0.0) / max(land.y, 0.2);
    // Faces between a block that stands and one that is sunk have no normals of their own.
    moved = 4.0 * whole * (1.0 - whole);
    // What is sunk goes straight into the ground.  Along the plate's normal it might only slide over it.
    return foot + normalize(mix(land, facing, whole)) * stand;
}

void main() {
    Instance it = instances[gl_BaseInstance + gl_InstanceID];

    mat3 turn  = rotation(normalize(vec4(unpackSnorm2x16(it.turnXY), unpackSnorm2x16(it.turnZW))));
    vec3 local  = aPosition * it.scale;
    vec3 origin = vec3(it.x, it.y, it.z);
    vec4 soil   = unpackUnorm4x8(it.soil);
    float size   = abs(it.size);
    vec3  meshNormal = unpackNormal(aPacked);
    vec3  normal = turn * meshNormal;
    vec3  broad  = turn * unpackNormal(aBroad);
    float band;
    float above  = 1e9;
    float moved;
    vec3  rel;
    if (it.size < 0.0) {
        band = PLATE_BAND;
        vec3  plane  = origin + turn * vec3(local.xy, 0.0);
        float relief = mix(CALM, BROKEN, broken(plane));
        // Its edges stay as deep in the ground as they are.
        relief = mix(1.0, relief, smoothstep(-1.0, 1.0, aPosition.z));
        normal = turn * normalize(meshNormal * vec3(relief, relief, 1.0));
        broad  = turn * normalize(unpackNormal(aBroad) * vec3(relief, relief, 1.0));
        rel  = bent(plane, turn[2], it.scale * mix(FACE, aPosition.z, relief), lieOf(it.lie, aPosition.xy),
                    normal, broad, above, moved);
    } else {
        band = min(BAND * size, BAND_MOST);
        // The undersides sink onto the rocks below and close the gaps there.  By the broad normal, which the copies of
        // a vertex along a crease share, so that no crack opens.  The stone is not stretched but runs on.
        float under = smoothstep(UNDERSIDE.x, UNDERSIDE.y, -broad.y);
        vec3  middle = turn * vec3(0.0, 0.4 * size, 0.0);
        vec2  inward = middle.xz - (turn * local).xz;
        inward *= TUCKED / max(length(inward), 0.25 * size);
        local += (uintBitsToFloat(it.lie) * under * vec3(inward.x, -1.0, inward.y)) * turn;
        rel  = flowed(origin + turn * local, origin + middle,
                      size, band, soil.a, above, moved);
        // The normals of what was drawn out are those of the shape before.
        moved = max(moved, under * smoothstep(0.0, 1.0, uintBitsToFloat(it.lie)));
    }

#ifdef CASTING
    // Between two levels one of those on the screen is not the one that casts.  They differ by a few pixels at most, so by
    // less the nearer they are.
    rel -= uSunDir * (unpackUnorm2x16(it.share).x * LEVELS_APART * length(rel));
#endif
    vec4 viewPos = uView * vec4(rel, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = rel;
    vNormal  = normal;

    vec2 lean = unpackSnorm4x8(it.dampBed).zw;
    mat3 beds = bedSpace(vec3(lean.x, sqrt(max(1.0 - dot(lean, lean), 0.0)), lean.y));
    vBedPos    = beds * local;
    vBedNormal = beds * meshNormal;
    vWorld   = cameraFromAnchor + rel;

    vAbove    = above;
    vMoved    = moved;
    vBroad    = broad;
    vTurn     = turn;
    vSize     = size;
    vBand     = band;
    vSoil     = soil;
    vTint     = 0.0;
    vShare    = unpackUnorm2x16(it.share);
#ifdef CASTING
    vShare.x  = 0.0;
#endif
    vDamp     = float(it.dampBed & 0x7Fu) / 127.0;
    vWhite    = float(it.dampBed >> 7u & 0x1Fu) / 31.0;
    vStone    = int(it.dampBed >> 12u & 0xFu);
    vPlate    = it.size < 0.0 ? 1 : 0;
    // Of what is stored of the rock, not of where the camera has it.
    uint own  = it.turnXY * 1597334677u ^ it.turnZW * 3812015801u ^ floatBitsToUint(it.scale) * 2798796415u;
    vSeed     = int((own ^ (own >> 15u)) * 2246822519u >> 8u);
}
