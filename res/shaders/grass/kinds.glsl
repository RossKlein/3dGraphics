// The kinds of grass, and a clump as it is handed from where they are placed to where they are drawn.
// Defines supplied by GrassKinds: KINDS, THINNING.

// Nine rows a kind; see Grass for what they mean.  The names below are those of the variable kind.
layout(location = 0) uniform vec4 kinds[9 * KINDS];
#define LOW       kinds[9 * kind].x
#define HIGH      kinds[9 * kind].y
#define RADIUS    kinds[9 * kind].z
#define WIDTH     kinds[9 * kind].w
#define BLADES    kinds[9 * kind + 1].x
#define LEAN      kinds[9 * kind + 1].y
#define CURVE     kinds[9 * kind + 1].z
#define SWAY      kinds[9 * kind + 1].w
#define ROOT      kinds[9 * kind + 2].rgb
#define HEADS     kinds[9 * kind + 2].w
#define TIP       kinds[9 * kind + 3].rgb
#define HEAD      int(kinds[9 * kind + 3].w)
#define DEAD      kinds[9 * kind + 4].rgb
#define DEAD_ONES kinds[9 * kind + 4].w
#define HEAD_RGB  kinds[9 * kind + 5].rgb
#define DOWNWIND  kinds[9 * kind + 5].w
#define RANGE     kinds[9 * kind + 6].x
#define DENSITY   kinds[9 * kind + 6].y
#define GATHER    kinds[9 * kind + 6].z
#define FULL      kinds[9 * kind + 6].w     // metres up to which every blade is there
#define OTHER     kinds[9 * kind + 7].rgb
#define OTHERS    kinds[9 * kind + 7].w
#define PATCH     kinds[9 * kind + 8].x
#define PATCHED   kinds[9 * kind + 8].y
#define HEEDS     kinds[9 * kind + 8].z     // how much it matters to it how well things grow
#define LAID      kinds[9 * kind + 8].w     // 1 if pictures of it lie on the ground, see cover.glsl, 2 if it also is lighter and darker in stretches, see toneAt

struct Clump {
    vec3  foot;     // camera-relative
    uint  sized;    // unorm2x16: 0 to 1: lower towards an edge; and the tone of the field there, see toneAt
    uint  seed;     // of its own random numbers
    uint  look;     // from the lowest bit: kind 4, sun 8, x and z of the ground's normal 8 each, how lush it is 4
    uint  ground;   // the ground's colour, and the wind there: unorm4x8
    float share;    // of its blades that are there at its distance, by which those get wider; two are the least
};

// Where it is looked up how much sun a clump gets.
vec3 sunlitAt(vec3 foot, int kind, float size) { return foot + vec3(0.0, 0.3 * HIGH * size, 0.0); }

// The blades of a clump close by: fewer where little grows.
float bladesOf(int kind, float lush) { return BLADES * mix(0.45, 1.0, lush); }

float goneAt(float dist, float range) { return smoothstep(0.62, 1.0, dist / range); }