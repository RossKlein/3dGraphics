// Random numbers and noise of the grass.

uint pcg(uint v) {
    uint s = v * 747796405u + 2891336453u;
    uint w = ((s >> ((s >> 28u) + 4u)) ^ s) * 277803737u;
    return (w >> 22u) ^ w;
}

float unit(uint v) { return float(v >> 8u) / 16777216.0; }

// 0 to 1 for a place of a lattice, and which of the many that are wanted there.
float rnd(ivec2 c, int which) {
    return unit(pcg(uint(c.x) + pcg(uint(c.y) + pcg(uint(which)))));
}

float noise(vec2 p, int which) {
    ivec2 i = ivec2(floor(p));
    vec2  f = p - vec2(i);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(rnd(i, which), rnd(i + ivec2(1, 0), which), f.x),
               mix(rnd(i + ivec2(0, 1), which), rnd(i + ivec2(1, 1), which), f.x), f.y);
}

// ---- What clumps and the pictures of them that lie on the ground far off have to agree on

const float GATHERED = 4.0;     // metres across the patches that clumps gather in
const float SPARSEST = 0.45;    // the share of the clumps that there is where things grow worst

// 0 to 1: how much a kind that gathers does so at a place.
float gatheredAt(vec2 pos) { return smoothstep(0.3, 0.7, noise(pos / GATHERED, 3)); }

// 0 to 1: lighter and darker stretches of a field, as grasses of many sorts grow in it, and what each multiplies its colour with.
// The smaller ones even out where a pixel covers so many metres that it cannot show them.
float toneAt(vec2 pos, float footprint) {
    float small = 1.0 - smoothstep(0.5, 1.3, footprint), middle = 1.0 - smoothstep(2.5, 6.0, footprint);
    float tone  = 0.32 * (noise(pos / 31.0, 921) - 0.5);
    if (middle > 0.0) tone += 0.33 * middle * (noise(pos / 9.0, 922) - 0.5);
    if (small > 0.0)  tone += 0.35 * small * (noise(pos / 2.3, 923) - 0.5);
    return smoothstep(-0.27, 0.27, tone);
}
vec3 tonedBy(float tone) { return mix(vec3(0.63, 0.73, 0.74), vec3(1.20, 1.18, 1.04), tone); }

// The share of the clumps by how well things grow.
float sparseAt(float lush) { return mix(SPARSEST, 1.0, smoothstep(0.0, 0.7, lush)); }

const float STRAYED   = 0.035;    // share of the clumps that grow between patches
const float CRESTS    = 0.14;     // how much more of the coast grass stands on the crests of dunes than between them
const float STANDS_AT = 0.6, STANDS_BY = 0.16;    // how lush it is where stands of tall grass are as common as in the gallery, and by how much that shifts them

// Above 0 in the patches of a kind that stands in them, wide metres across and with that share of the ground: more of them here and
// fewer there.  lift is 0 on level ground, more where there are to be more.  The logarithm is about where noise of this spread
// has to be cut for the wanted share to lie above.  GrassPatches.java has the same sums for the bushes: change both together.
float patchField(vec2 pos, float wide, float share, float lift) {
    float field = 0.65 * noise(pos / wide, 911) + 0.35 * noise(pos / (0.4 * wide), 912) + 0.16 * (noise(pos / 70.0, 913) - 0.5);
    return field + lift - 0.5 - 0.09 * log((1.0 - share) / share);
}

// Above 0.62 on the whole where there are stands of tall grass, by how lush it is.
float standsField(vec2 pos, float more) { return more + 0.7 * noise(pos / 34.0, 905) + 0.3 * noise(pos / 12.0, 906); }
