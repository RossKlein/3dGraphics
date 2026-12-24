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
//   LOD_COUNT, RING_VERTS, BEND_MOST

// ---- Strength --------------------------------------------------------

const float BAND      = 0.2;    // of a rock's size: how high above the ground it flows into it
const float BAND_MOST = 8.0;    // metres
const float SPREAD    = 0.4;    // of the band: how far out the foot of a face runs
const float SETTLE    = 0.6;    // how far what hardly stands out is drawn down to the ground, 0 to 1

// Of plates.  Slopes are in degrees from level, taken over some fifteen metres.
const float CLAD_FROM   = 42.0;  // gentler than this a plate is all below ground
const float CLAD_WHOLE  = 52.0;  // and from this steep it stands out as it was made
const float CLAD_RAGGED = 8.0;   // by how much the edge of the clad ground strays, block by block
const float CLAD_BLOCK  = 8.0;   // metres a side of those blocks; 4096 must hold a whole number
const float SUNK        = -4.0;  // metres under the ground at which a plate is out of sight
const float SLOPE_REACH = 9.0;   // metres from a point to where the ground is felt for its slope
const float CALM        = 0.28;  // share of its relief that a plate keeps where the rock is calm
const float CALM_CELL   = 128.0; // metres over which calm and broken rock take turns; 4096 must hold a whole number
const float CALM_FAR    = 0.55;  // share of it that is left far away, where whole faces should be read
const vec2  FAR         = vec2(400.0, 2000.0);  // metres from the camera over which it gets to that
const float FACE        = 4.5;   // metres that the faces of a plate stand out on average, before scaling
const float PLATE_BAND  = 4.0;   // metres above the ground that its material comes up a plate

// ---- Inputs ----------------------------------------------------------

layout(location = 0) in vec3 aPosition;   // metres from the mesh's origin
layout(location = 1) in vec4 aPacked;     // normal and how broken, see common/unpack.glsl

// One per copy; RockShader describes the words.
struct Instance {
    float x, y, z;      // camera-relative origin
    float scale;
    uint  turnXY;
    uint  turnZW;
    uint  soil;
    float fade;
    float size;         // metres across; below zero for a plate
    uint  dampBed;      // the climate's dampness in the low half; then x and z of the beds' normal in the mesh
};

layout(std430, binding = 0) readonly buffer Instances {
    Instance instances[];
};

// ---- Uniforms --------------------------------------------------------

layout(location = 0) uniform vec3 cameraFromAnchor;   // y: above sea level
layout(location = 4) uniform ivec3 anchor;            // whole metres, a multiple of 4096

// ---- Outputs ---------------------------------------------------------

out vec3  vRelPos;      // camera-relative, world axes
out vec3  vNormal;
// The rock's own space, turned so that its beds are level, and before any bending: the sheets are fixed in it.
out vec3  vBedPos;      // metres
out vec3  vBedNormal;
out float vBroken;      // 0 on a big flat face to 1 where the rock is broken
out float vCalm;        // share of its relief that a plate keeps here, 1 for any other rock
out vec3  vWorld;       // metres from the anchor
out float vDepth;

out float vAbove;       // metres over the ground, very many where there is none to be had
out float vMoved;       // 0 to 1: how far the surface has left the shape that its normals are of

flat out mat3 vTurn;
flat out float vSize;       // metres across, 0 for no ground
flat out float vBand;       // metres above the ground in which rock and ground run into each other
flat out vec4 vSoil;        // colour, amount
flat out vec2 vFadeTint;
flat out float vDamp;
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

// Camera-relative height of the drawn ground, or fallback beyond the last ring.
float groundBelow(vec2 at, float fallback) {
    Patch p = patchAt(at);
    if (p.ring < 0) return fallback;
    float steep;
    return patchHeight(p, steep) - uCameraPos.y;
}

// The point of the drawn ground that lies from base along out, which leans away from level as the plate does.  Two
// secant steps find it.  What they miss it by slides the point along the ground, never off it.
vec3 onGround(vec3 base, vec3 facing) {
    float f0 = base.y - groundBelow(base.xz, base.y);
    // Exact where the ground is level.
    float t1 = clamp(-f0 * facing.y, -BEND_MOST, BEND_MOST);
    vec2  at = base.xz + t1 * facing.xz;
    float f1 = base.y + t1 * facing.y - groundBelow(at, base.y + t1 * facing.y);
    // Metres that the line rises over the ground for each metre along it.  Where the line all but runs along the
    // ground this is next to nothing, and the step would fly off.
    float rate = abs(t1) > 0.01 ? (f1 - f0) / t1 : 1.0 / max(facing.y, 0.25);
    float t2   = clamp(t1 - f1 / clamp(rate, 0.5, 4.0), -BEND_MOST, BEND_MOST);
    at = base.xz + t2 * facing.xz;
    return vec3(at.x, groundBelow(at, base.y + t2 * facing.y), at.y);
}

// The rise per metre of the ground around a point of it, from three points about it.
vec2 slopeAround(vec3 p) {
    float h0 = groundBelow(p.xz + vec2(0.0, SLOPE_REACH), p.y);
    float h1 = groundBelow(p.xz + vec2(0.866, -0.5) * SLOPE_REACH, p.y);
    float h2 = groundBelow(p.xz + vec2(-0.866, -0.5) * SLOPE_REACH, p.y);
    return vec2((h1 - h2) / (1.732 * SLOPE_REACH), (h0 - 0.5 * (h1 + h2)) / (1.5 * SLOPE_REACH));
}

// How broken the rock is around a point, 0 to 1, in wide areas that belong to the world.
float broken(vec3 rel) {
    vec3  p = (cameraFromAnchor + rel) / CALM_CELL;
    ivec3 c = ivec3(floor(p)) + anchor / int(CALM_CELL);
    vec3  t = smoothstep(0.0, 1.0, fract(p));
    vec4  low = vec4(rockHash(c), rockHash(c + ivec3(1, 0, 0)), rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)));
    c.z++;
    vec4  high = vec4(rockHash(c), rockHash(c + ivec3(1, 0, 0)), rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)));
    vec4  four = mix(low, high, t.z);
    vec2  two  = mix(four.xy, four.zw, t.y);
    return smoothstep(0.4, 0.65, mix(two.x, two.y, t.x));
}

// Lays a vertex of a plate onto the ground: it keeps its place on the plate's plane, and its distance out of that
// plane counts from the ground instead.  All of it follows from where the vertex is, so no crack opens, and every
// level of detail bends alike.
//
// plane is the point of the plane, facing the plane's normal and depth the distance out of it.  The normal is turned
// with the ground.
vec3 bent(vec3 plane, vec3 facing, float depth, inout vec3 normal, out float above, out float moved) {
    vec3  foot  = onGround(plane, facing);
    vec2  rise  = slopeAround(foot);
    vec3  land  = normalize(vec3(-rise.x, 1.0, -rise.y));

    // Where the ground is too gentle the outward part goes under it, block by block, so that the clad ground ends
    // along the shape of the mountain.
    vec3  world = cameraFromAnchor + foot;
    float chance = rockHash(ivec3(floor(world / CLAD_BLOCK)) + anchor / int(CLAD_BLOCK));
    float steep = degrees(atan(length(rise))) + (chance - 0.5) * CLAD_RAGGED;
    float whole = smoothstep(CLAD_FROM + 2.0, CLAD_WHOLE - 2.0, steep);
    float stand = depth > SUNK ? SUNK + (depth - SUNK) * whole : depth;

    // the turn that takes the plate's normal to the ground's
    vec3  axis  = cross(facing, land);
    float c     = max(dot(facing, land), -0.9);
    normal = normal * c + cross(axis, normal) + axis * (dot(axis, normal) / (1.0 + c));

    above = stand * max(dot(facing, land), 0.0) / max(land.y, 0.2);
    // Faces between a block that stands and one that is sunk have no normals of their own.
    moved = depth > SUNK ? 4.0 * whole * (1.0 - whole) : 0.0;
    return foot + facing * stand;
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
    float calm   = 1.0;
    float band;
    float above  = 1e9;
    float moved;
    vec3  rel;
    if (it.size < 0.0) {
        band = PLATE_BAND;
        vec3  plane  = origin + turn * vec3(local.xy, 0.0);
        float relief = mix(CALM, 1.0, broken(plane)) * mix(1.0, CALM_FAR, smoothstep(FAR.x, FAR.y, length(plane)));
        // Its edges stay as deep in the ground as they are.
        relief = mix(1.0, relief, smoothstep(-1.0, 1.0, aPosition.z));
        calm   = relief;
        normal = turn * normalize(meshNormal * vec3(relief, relief, 1.0));
        rel  = bent(plane, turn[2], it.scale * mix(FACE, aPosition.z, relief), normal, above, moved);
    } else {
        band = min(BAND * size, BAND_MOST);
        rel  = flowed(origin + turn * local, origin + turn * vec3(0.0, 0.4 * size, 0.0),
                      size, band, soil.a, above, moved);
    }

    vec4 viewPos = uView * vec4(rel, 1.0);
    gl_Position  = uProjection * viewPos;

    vRelPos  = rel;
    vNormal  = normal;

    vec2 lean = unpackSnorm4x8(it.dampBed).zw;
    mat3 beds = bedSpace(vec3(lean.x, sqrt(max(1.0 - dot(lean, lean), 0.0)), lean.y));
    vBedPos    = beds * local;
    vBedNormal = beds * meshNormal;
    vBroken    = unpackBroken(aPacked);
    vCalm      = calm;
    vWorld   = cameraFromAnchor + rel;
    vDepth   = length(viewPos.xyz);

    vAbove    = above;
    vMoved    = moved;
    vTurn     = turn;
    vSize     = size;
    vBand     = band;
    vSoil     = soil;
    vFadeTint = vec2(it.fade, 0.0);
    vDamp     = float(it.dampBed & 0xFFFFu) / 65535.0;
    // Of what is stored of the rock, not of where the camera has it.
    uint own  = it.turnXY * 1597334677u ^ it.turnZW * 3812015801u ^ floatBitsToUint(it.scale) * 2798796415u;
    vSeed     = int((own ^ (own >> 15u)) * 2246822519u >> 8u);
}
