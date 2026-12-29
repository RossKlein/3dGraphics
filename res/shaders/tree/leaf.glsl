#version 460 core
#include "common/frame.glsl"
#include "common/dither.glsl"
#include "common/hash.glsl"

// Pictures of leaves with holes between them.  Defines supplied by TreeShader: LEAF_SLOPE that a full channel of the
// slopes stands for; DEPTH for depth alone, and SPOTS too for the shadow map if some sun is to get through, with the
// SPOTS_METRES that the picture of that covers; FOREMOST if the depth of these leaves is there already, so that only what is
// in front has to be lit; PANORAMA for what water mirrors, see panorama/write.glsl; NUMBERED to write which tree it is beside the depth.

#ifdef FOREMOST
layout(early_fragment_tests) in;
#endif

in vec3 vRelPos;
in vec3 vNormal;
in vec2 vUv;          // 0 to 1 over the picture
in vec3 vMore;        // its number, how open to the sky, tint
flat in vec2 vShare;  // from and to which threshold of the dither this version of the tree has the pixels

#ifdef COPIES
flat in vec3 vTone;   // of this tree
#endif

layout(binding = 2) uniform sampler2DArray leaves;       // and in the fourth channel whether there is one
layout(binding = 3) uniform sampler2DArray leafSlopes;

const float GLOW = 0.34;    // how much sunlight comes through a leaf

#include "common/surface.glsl"
#ifdef PANORAMA
#include "panorama/write.glsl"
#endif

#ifdef NUMBERED
flat in int vNumber;
#endif

#ifndef DEPTH
in vec3 vInTree;      // metres from the foot of the tree, without the wind
flat in int vOwn;     // a number of the tree's own

// ---- Far crowns -------------------------------------------------------
// From afar the gaps between the leaves of a picture blur into one even green.  Lighter and darker spots take their place,
// in sizes that are some pixels across, and stay where they are on the tree.
const float FAR_CONTRAST = 0.34;                          // how much lighter and darker each size of spots makes it: 0 is even
const vec4  FAR_SPOTS    = vec4(0.45, 1.1, 2.7, 6.5);     // metres across
const vec2  FAR_FROM     = vec2(0.04, 0.12);              // metres that a pixel covers from where they begin, and are full
const vec2  FAR_PIXELS   = vec2(1.5, 3.5);                // pixels across from which spots of a size show, and show in full
const float FAR_DARKEST  = 0.40;
const float FAR_LIGHTER  = 0.40;                          // how strong the lighter ones are against the darker: more washes out leaves in the sun

float spotNoise(vec3 p, int seed) {
    ivec3 i = ivec3(floor(p)) + ivec3(seed * 31, 0, seed * 17);
    vec3  f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(rockHash(i),                  rockHash(i + ivec3(1, 0, 0)), f.x),
                   mix(rockHash(i + ivec3(0, 1, 0)), rockHash(i + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(rockHash(i + ivec3(0, 0, 1)), rockHash(i + ivec3(1, 0, 1)), f.x),
                   mix(rockHash(i + ivec3(0, 1, 1)), rockHash(i + ivec3(1, 1, 1)), f.x), f.y), f.z);
}

// What the colour of a leaf is multiplied with.  pixel is how many metres one covers.
float farSpots(float pixel) {
    float far = smoothstep(FAR_FROM.x, FAR_FROM.y, pixel);
    if (far <= 0.0) return 1.0;
    float sum = 0.0;
    for (int size = 0; size < 4; size++) {
        float seen = smoothstep(FAR_PIXELS.x, FAR_PIXELS.y, FAR_SPOTS[size] / pixel);
        if (seen > 0.0) sum += seen * (2.0 * spotNoise(vInTree / FAR_SPOTS[size], vOwn + 7 * size) - 1.0);
    }
    return max(1.0 + FAR_CONTRAST * far * (sum > 0.0 ? FAR_LIGHTER * sum : sum), FAR_DARKEST);
}
#endif

#ifdef SPOTS
// The middle of the crown, camera-relative, and a number of its own; that is 0 if the leaves are to cast as they are, which copies have a shader without SPOTS for.
#ifdef COPIES
flat in vec4 crown;
#else
layout(location = 5) uniform vec4 crown;
#endif

layout(binding = 4) uniform sampler2D sunSpots;    // how much sun gets through, SPOTS_METRES a side, see SunSpots

// 0 to 1, in a weave of two by two texels: the filter in shadow.glsl evens out just that, and shows any wider one.
float weave(vec2 texel) {
    uvec2 p = uvec2(texel) & 1u;
    return (float((p.x ^ p.y) << 1 | p.y) + 0.5) / 4.0;
}

// Noise leaves are closer together than real ones and leave no gaps for the sun.  So some of their shadow is left out,
// in a weave that the filter of the shadows blurs to a paler one.  The noise lies square to the sun, so that all the
// leaves on a ray of light let it by together.  The edge of the shadow does not fade: that looked worse.
bool letsBy() {
#ifndef COPIES
    if (crown.w == 0.0) return false;
#endif
    vec2  at    = (mat3(uView) * (vRelPos - crown.xyz)).xy;
    // Each tree begins somewhere else in the picture.
    float share = textureLod(sunSpots, at / SPOTS_METRES + fract(crown.w * vec2(0.7548777, 0.5698403)), 0.0).r;
    return weave(gl_FragCoord.xy) < share;
}
#endif

void main() {
    vec4 leaf = texture(leaves, vec3(vUv, round(vMore.x)));
#ifndef DEPTH
    // Before the discard: differences to a pixel that is gone are not defined, and leaves would get black rims.
    vec2 slope = (texture(leafSlopes, vec3(vUv, round(vMore.x))).rg * (255.0 / 127.5) - 1.0) * LEAF_SLOPE;
    vec2 dx = dFdx(vUv), dy = dFdy(vUv);
    vec3 dpdx = dFdx(vRelPos), dpdy = dFdy(vRelPos);
#endif
    // With FOREMOST too: far away two leaves can have the same depth, and a hole in one is not to cover the other.
    if (leaf.a < 0.5 || !ditheredIn(vShare, gl_FragCoord.xy)) discard;
#ifdef SPOTS
    if (letsBy()) discard;
#endif
#ifdef NUMBERED
    writeNumber(vNumber);
#endif
#ifndef DEPTH
    vec3 n = normalize(vNormal);

    // which ways in space the picture's right and up go
    float det   = dx.x * dy.y - dx.y * dy.x;
    if (abs(det) > 1e-14) {
        vec3 right = normalize((dpdx * dy.y - dpdy * dx.y) * sign(det));
        vec3 up    = normalize((dpdy * dx.x - dpdx * dy.x) * sign(det));
        n = normalize(n - 0.9 * (slope.x * right + slope.y * up));
    }

    // deeper hollows between the leaflets than the picture has, or a crown is one smooth green from afar
    leaf.rgb *= mix(0.62, 1.30, smoothstep(0.10, 0.45, dot(leaf.rgb, vec3(0.3, 0.6, 0.1))));
    float tint   = vMore.z;
    vec3  colour = leaf.rgb;
    if (tint > 1.5) colour = mix(vec3(dot(colour, vec3(0.45, 0.45, 0.1))), vec3(0.50, 0.33, 0.17), 0.62) * 1.05;
    else {
        colour *= 1.0 + tint * vec3(0.24, 0.07, -0.05);
#ifdef COPIES
        colour *= vTone;
#endif
    }

    colour *= farSpots(min(length(dpdx), length(dpdy)));

    float open = mix(0.35, 1.0, vMore.y);
    // Its own faces are not asked for the shadow: leaves let some light by, and the pieces of mesh are not to show.
    writeSurface(Surface(colour * open, n, uSunDir, tint > 1.5 ? AS_DULL : AS_LEAF, GLOW, 1.0));
#endif
}