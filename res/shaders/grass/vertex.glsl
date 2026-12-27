#version 460 core
#include "common/frame.glsl"
#include "grass/noise.glsl"
#include "grass/kinds.glsl"

// Clumps of grass without any mesh: which clump by the instance's number, which blade and where on it by the vertex's.
// Defines supplied by GrassShader: ROWS of two vertices up a blade, and those of GrassKinds.
// VIEWED, with VIEW_METRES, is for the pictures that GrassViews takes of a field of one kind, which repeats itself.

#ifdef VIEWED
layout(location = 65) uniform vec4  slant;      // xy: the way one looks, 0 for straight down; the cotangent and sine of how steeply
layout(location = 66) uniform ivec2 field;      // the kind, and clumps along each side
layout(location = 67) uniform vec3  soil;       // the colour of the ground
layout(location = 68) uniform ivec4 fields;     // the first that is drawn by x and z, and how many each way

// The clumps of the field, and of the fields all around, some of whose blades are seen before it.
Clump viewed() {
    int   all  = fields.z * fields.w, nth = gl_InstanceID / all, copy = gl_InstanceID % all, kind = field.x;
    ivec2 cell = ivec2(nth % field.y, nth / field.y);
    vec2  pos  = (vec2(cell) + 0.5 + 1.7 * (vec2(rnd(cell, 1), rnd(cell, 2)) - 0.5)) * (VIEW_METRES / float(field.y));
    pos += VIEW_METRES * vec2(fields.xy + ivec2(copy % fields.z, copy / fields.z));
    return Clump(vec3(pos.x, 0.0, pos.y), 0x7FFFFFFFu, pcg(uint(cell.x) + pcg(uint(cell.y) + pcg(uint(kind)))),
                 uint(kind) | 255u << 4 | 128u << 12 | 128u << 20 | 15u << 28, packUnorm4x8(vec4(soil, 0.4)), 1.0);
}
#else
layout(std430, binding = 0) readonly buffer Clumps { Clump clumps[]; };
#endif

layout(location = 64) uniform float seconds;

const int PLUME = 1, SPIKE = 2, CATTAIL = 3;

#ifdef VIEWED
const vec2  WIND     = vec2(0.86, 0.51);       // where it blows to, a unit vector
#else
#define     WIND       uWind.xy
#endif
const float TURNED   = 0.55;                   // how much of the way blades are turned to the camera, or many would be seen edge on
const float THINNEST = 0.00055;                // half the width of a blade by its distance: about half a pixel
// How far up each row is and how wide the blade there, by its width.
const float UP[ROWS]   = float[](0.0, 0.18, 0.36, 0.54, 0.71, 0.87, 1.0);
const float WIDE[ROWS] = float[](0.62, 0.90, 1.0, 0.94, 0.74, 0.42, 0.0);
// The same of stems with a head.
const float PLUME_UP[ROWS]     = float[](0.0, 0.32, 0.62, 0.70, 0.80, 0.91, 1.0);
const float PLUME_WIDE[ROWS]   = float[](0.24, 0.22, 0.20, 0.85, 1.15, 0.70, 0.0);
const float SPIKE_UP[ROWS]     = float[](0.0, 0.38, 0.74, 0.79, 0.86, 0.94, 1.0);
const float SPIKE_WIDE[ROWS]   = float[](0.30, 0.28, 0.26, 0.70, 0.80, 0.50, 0.0);
const float CATTAIL_UP[ROWS]   = float[](0.0, 0.38, 0.76, 0.775, 0.86, 0.95, 1.0);
const float CATTAIL_WIDE[ROWS] = float[](0.24, 0.23, 0.22, 1.0, 1.05, 0.95, 0.0);

out vec3 vRelPos;
out vec3 vNormal;
out vec3 vColour;
out float vAcross;     // -1 to 1 over the blade
out float vOpen;       // 0 deep between the others to 1 above them
out float vLit;        // of the sun
out float vThin;       // how much light comes through

void hide() { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); }

uint seed;             // the clump's

// 0 to 1, for each of the many that are wanted of a clump.
float some(int which) { return unit(pcg(seed + uint(which))); }

void main() {
    // ---- The clump ------------------------------------------------------
#ifdef VIEWED
    Clump clump  = viewed();
#else
    Clump clump  = clumps[gl_BaseInstance + gl_InstanceID];
#endif
    int   kind   = int(clump.look & 15u);
    vec3  foot   = clump.foot;
    vec2  sized  = unpackUnorm2x16(clump.sized);
    float size   = sized.x, share = clump.share;
#ifdef VIEWED
    float dist   = 0.0, gone = 0.0;
#else
    float dist   = length(foot), gone = goneAt(dist, RANGE);
#endif
    vec4  under  = unpackUnorm4x8(clump.ground);
    vec3  ground = under.rgb;
    vec3  slope  = vec3(vec2(clump.look >> 12 & 255u, clump.look >> 20 & 255u) / 127.5 - 1.0, 0.0).xzy;
    slope.y      = sqrt(max(1.0 - dot(slope.xz, slope.xz), 0.04));
    seed         = clump.seed;
    float dry    = 1.0 - float(clump.look >> 28) / 15.0;    // how little grows

    // ---- The blade ------------------------------------------------------
    int   blade = gl_VertexID / (2 * ROWS), at = gl_VertexID % (2 * ROWS), row = at / 2, salt = 16 + blade * 13;
    float side  = float(at % 2) * 2.0 - 1.0;
    // the last of those that are there is only partly grown, so that none comes or goes at once
    float grown = clamp(max(share * bladesOf(kind, 1.0 - dry), 2.0) - float(blade), 0.0, 1.0);
    if (grown <= 0.0) { hide(); return; }

    int  head = HEAD > 0 && some(salt) < HEADS ? HEAD : 0;
    float up, wide;
    if (head == PLUME)        { up = PLUME_UP[row];   wide = PLUME_WIDE[row]; }
    else if (head == SPIKE)   { up = SPIKE_UP[row];   wide = SPIKE_WIDE[row]; }
    else if (head == CATTAIL) { up = CATTAIL_UP[row]; wide = CATTAIL_WIDE[row]; }
    else                      { up = UP[row];         wide = WIDE[row]; }

    float turn = 6.2831853 * some(salt + 1), rim = sqrt(some(salt + 2));
    vec2  out_ = vec2(cos(turn), sin(turn));
    float tall = 0.6 * some(5) + 0.4 * some(salt + 3);
    float len  = mix(LOW, HIGH, tall) * (1.0 - 0.28 * rim) * size * grown;
    float lean = LEAN * (0.25 + 0.95 * rim) * (0.6 + 0.8 * some(salt + 4));
    float bent = CURVE * (0.45 + 1.1 * some(salt + 5));
    if (head != 0) {
        len  *= 1.22;
        lean *= 0.55;
        bent *= head == PLUME ? 0.55 : 0.3;
    }
    vec2 root = out_ * (rim * RADIUS * (0.7 + 0.6 * some(6)));

    // Follows its own bend, so that it is as long however far it droops.
    vec2  along = vec2(0.0);     // outwards and up
    float below = 0.0;
    for (int i = 1; i <= 4; i++) {
        float to = up * float(i) / 4.0, t = 0.5 * (below + to), a = lean + bent * t * sqrt(t);
        along += (to - below) * vec2(sin(a), cos(a));
        below  = to;
    }
    float angle = lean + bent * up * sqrt(up);

    // ---- Wind -----------------------------------------------------------
    float gust    = under.w;
    float quiver  = sin(seconds * (2.2 + 2.0 * some(salt + 6)) * inversesqrt(max(0.5 * HIGH, 1.0)) + 6.2831853 * some(salt + 7));
    float push    = SWAY * (0.12 + 0.95 * gust + (0.10 + 0.16 * gust) * quiver) + DOWNWIND * (0.7 + 0.6 * some(salt + 8));
    vec2  blown   = WIND * push * up * up + vec2(-WIND.y, WIND.x) * (0.05 * quiver * SWAY * up);

    vec2 rise = -slope.xz / slope.y;     // of the ground
    vec3 rel  = foot + vec3(root.x, dot(root, rise), root.y)
              + len * vec3(out_.x * along.x + blown.x, along.y - 0.42 * push * push * up * up, out_.y * along.x + blown.y);
    rel.y = max(rel.y, foot.y + dot(rel.xz - foot.xz, rise) + 0.01);

    // ---- Its width ------------------------------------------------------
    // turned partly to the camera
    vec2 across = normalize(vec2(-out_.y, out_.x) + 0.8 * (some(salt + 9) - 0.5) * out_);
#ifdef VIEWED
    vec2 sight  = vec2(-slant.y, slant.x);
#else
    vec2 sight  = normalize(vec2(-rel.z, rel.x) + 1e-5);
#endif
    if (dot(across, sight) < 0.0) across = -across;
    if (sight != vec2(0.0)) across = normalize(mix(across, sight, head != 0 ? 0.95 : TURNED));
    float breadth = 0.5 * WIDTH * (0.75 + 0.5 * some(salt + 10)) / pow(max(share, 0.03), 0.85);
    if (head != 0) breadth = 0.5 * (head == PLUME ? 0.140 : head == CATTAIL ? 0.120 : 0.050) / pow(max(share, 0.03), 0.6);
    breadth = max(breadth * wide * (0.3 + 0.7 * size) * (0.4 + 0.6 * grown), wide > 0.0 ? THINNEST * dist : 0.0);
    rel.xz += across * (breadth * side);

    // ---- What the pixels need -------------------------------------------
    // The face that looks up, rounded over its width, and near to the ground's own: a field is lit as one.
    vec3 face = normalize(vec3(-out_.x * cos(angle), sin(angle) + 0.15, -out_.y * cos(angle)));
    vec3 n    = normalize(face + 0.55 * side * vec3(across.x, 0.0, across.y));
    vNormal   = normalize(mix(n, slope, mix(0.50, 0.85, smoothstep(10.0, 70.0, dist))));

    float tone = (0.86 + 0.28 * some(salt + 11)) * (0.92 + 0.16 * some(7));
    bool  other = some(8) < OTHERS;
    vec3  tip   = some(salt + 12) < DEAD_ONES * (other ? 0.4 : 1.0) + 0.40 * dry ? DEAD : other ? OTHER : mix(TIP, 1.12 * ground, 0.65 * dry);
    vec3  foot_ = mix(other ? 0.6 * OTHER : ROOT, ground, 0.45 + 0.45 * dry);
    vColour = mix(foot_, tip, smoothstep(0.05, 0.95, up)) * tone;
    if (head != 0) vColour = (row >= 3 ? HEAD_RGB : mix(ROOT, TIP, 0.7)) * tone;
#ifdef VIEWED
    // clumps that differ more, and the foot of the blades in the shade of those around
    vColour *= mix(0.70, 1.25, some(9)) * mix(0.62, 1.12, smoothstep(0.0, 0.8, up));
#else
    if (LAID > 1.0) vColour *= tonedBy(sized.y);
#endif
    // where it ends it is of the colour of the ground, unless that wears its picture
    gone   *= 1.0 - min(LAID, 1.0);
    vColour = mix(vColour, ground * 1.02, 0.75 * gone);
    vOpen   = mix(0.58, 1.0, smoothstep(0.0, 0.70, up * (0.55 + 0.45 * tall)));
    // short thin clumps hardly shade themselves
    vOpen   = mix(vOpen, 1.0, max(0.8 * gone, 0.75 * dry));
    vAcross = side * min(wide * 2.0, 1.0);
    vThin   = head == CATTAIL ? 0.0 : up;
    vLit    = float(clump.look >> 4 & 255u) / 255.0;
    vRelPos = rel;
#ifdef VIEWED
    // Each point is put where a look that goes through it meets the ground.
    vec2  met  = rel.xz + slant.xy * (rel.y * slant.z);
    float deep = slant.w * (slant.z * dot(slant.xy, rel.xz) - rel.y);
    gl_Position = vec4(met / VIEW_METRES * 2.0 - 1.0, deep / 200.0, 1.0);
#else
    gl_Position = uProjection * (uView * vec4(rel, 1.0));
#endif
}