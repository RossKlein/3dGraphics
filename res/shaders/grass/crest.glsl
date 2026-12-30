// The broad shape of the land, by which grass gathers on crests: for the clumps and for the pictures of them on the ground.
// Needs common/ground.glsl.
//
// Always from the points of one ring, never those of the ring that is drawn: each ring rounds hills off in its own way, and patches
// of grass would change their outline whenever another one came to be drawn there.

const int  BROAD_RING = 4;                       // points 16 m apart, which show dunes but not the small bumps on them
const vec2 BROAD_ENDS = vec2(1600.0, 1950.0);    // metres from the camera over which it is given up, as that ring ends
const float CRESTED   = 2.7;                     // metres that a crest stands over the land 16 m to each side

struct Broad {
    float crest;    // -1 in a hollow to 1 on a crest
    vec3  normal;
    float known;    // 1, falling to 0 where the ring ends
};

float broadHeight(vec2 cell) {
    vec2  low  = floor(cell), f = cell - low;
    ivec2 step = (uRingOrigins[BROAD_RING].xy + ivec2(low)) & (NV - 1);
    vec4  four = textureGather(groundHeight, vec3(vec2(step + 1) / float(NV), BROAD_RING), 0);
    return dot(four, vec4((1.0 - f.x) * f.y, f.x * f.y, f.x * (1.0 - f.y), (1.0 - f.x) * (1.0 - f.y)));
}

// rel is camera-relative.
Broad broadAt(vec2 rel) {
    float known = 1.0 - smoothstep(BROAD_ENDS.x, BROAD_ENDS.y, max(abs(rel.x), abs(rel.y)));
    if (known <= 0.0) return Broad(0.0, vec3(0.0, 1.0, 0.0), 0.0);
    vec2  cell  = (rel - uRings[BROAD_RING].xy) / uRings[BROAD_RING].z + float(NV / 2);
    float left  = broadHeight(cell - vec2(1.0, 0.0)), right = broadHeight(cell + vec2(1.0, 0.0));
    float back  = broadHeight(cell - vec2(0.0, 1.0)), front = broadHeight(cell + vec2(0.0, 1.0));
    float crest = clamp((broadHeight(cell) - 0.25 * (left + right + back + front)) / CRESTED, -1.0, 1.0);
    return Broad(crest * known, slopeNormal(left, right, back, front, uRings[BROAD_RING].z), known);
}