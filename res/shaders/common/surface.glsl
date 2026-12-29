// What solid things write for each pixel, and light/fragment.glsl reads: what is there, and not yet how it is lit.
// Whoever reads it defines SURFACE_READ, and PANORAMA has a writeSurface of its own, see panorama/write.glsl.

struct Surface {
    vec3  colour;    // times how open the place is; gamma-encoded as all colours are
    vec3  normal;    // that is lit, bumps included; a unit vector
    vec3  facet;     // of the face itself, turned to the camera, for the shadow; a unit vector.  That to the sun if its own faces are not to count
    int   kind;
    float glow;      // 0 to 1: how much sunlight comes through it, which each kind does in its own way.  Of AS_PLAIN, which has none: metres a second
                     // that the wind swings it by, see common/speed.glsl
    float darkens;   // 0 to 1: how far things close by may darken it, see occlusion/around.glsl.  Mind what moves or morphs: the dark in its gaps
                     // comes and goes with them.  The rock of mountains has 0 for that, as it is so large and flat that it showed with every change of detail
};

const int AS_FINISHED = 0;    // lit by whoever drew it, so the light pass leaves it alone
const int AS_PLAIN    = 1;    // does not glow
const int AS_GRASS    = 2;    // as grassGlow of common/glow.glsl has it
const int AS_LEAF     = 3;    // as leafGlow there
const int AS_CORAL    = 4;    // evenly, from wherever one looks: tipGlow there
const int AS_BLOWN    = 5;    // as AS_FINISHED, but it moves in the wind
const int AS_DULL     = 6;    // as AS_LEAF, but withered, so that it does not shine

// Not a kind yet, but the number of the thing that is in front there, see writeNumber.
const int AS_NUMBER   = 255;

// A unit vector as a point of a square, 0 to 1: the sphere as an octahedron, its lower half folded outwards.
vec2 packedNormal(vec3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    vec2 folded = (1.0 - abs(n.zx)) * vec2(n.x < 0.0 ? -1.0 : 1.0, n.z < 0.0 ? -1.0 : 1.0);
    return (n.y < 0.0 ? folded : n.xz) * 0.5 + 0.5;
}

vec3 unpackedNormal(vec2 p) {
    p = p * 2.0 - 1.0;
    vec3  n    = vec3(p.x, 1.0 - abs(p.x) - abs(p.y), p.y);
    float fold = max(-n.y, 0.0);
    n.x += n.x < 0.0 ? fold : -fold;
    n.z += n.z < 0.0 ? fold : -fold;
    return normalize(n);
}

// Three textures, see LightPass.
#ifdef SURFACE_READ
// The number that writeNumber has left there, or -1.
int numberOf(vec4 kind) {
    ivec4 b = ivec4(round(kind * 255.0));
    return b.a == AS_NUMBER ? b.r | b.g << 8 | b.b << 16 : -1;
}

Surface surfaceOf(vec4 colour, vec2 shape, vec4 kind) {
    return Surface(colour.rgb, unpackedNormal(shape), unpackedNormal(kind.rg), int(round(kind.a * 255.0)), kind.b, colour.a);
}
#elif !defined(PANORAMA)
layout(location = 0) out vec4 outColor;
layout(location = 1) out vec2 outShape;
layout(location = 2) out vec4 outKind;

void writeSurface(Surface s) {
    outColor = vec4(s.colour, s.darkens);
    outShape = packedNormal(s.normal);
    outKind  = vec4(packedNormal(s.facet), s.glow, float(s.kind) / 255.0);
}

// For what is drawn twice, first its depth alone: which of many things it is, below 2^24.  Goes into the last texture only, and
// what is drawn the second time has to cover all of it.  See hiding/marks.glsl.
void writeNumber(int number) {
    outKind = vec4(number & 255, number >> 8 & 255, number >> 16 & 255, AS_NUMBER) / 255.0;
}

// For what lights itself: the picture as it is to be, its alpha as hideableLight of common/light.glsl has it.
void writeFinished(vec4 lit) {
    outColor = lit;
    outShape = vec2(0.5);
    outKind  = vec4(0.0);
}

// The same for what moves in the wind.
void writeBlown(vec4 lit) {
    writeFinished(lit);
    outKind.a = float(AS_BLOWN) / 255.0;
}
#endif