#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "common/dither.glsl"
#include "common/hash.glsl"

// Pictures of leaves with holes between them.  Defines supplied by TreeShader: LEAF_SLOPE that a full channel of the
// slopes stands for; DEPTH for depth alone, and SPOTS too for the shadow map; FOREMOST if the depth of these leaves is
// there already, so that only what is in front has to be lit.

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

const vec3  THROUGH = vec3(0.95, 1.15, 0.30);    // the colour of sunlight that has come through a leaf
const float GLOW    = 0.34;

out vec4 outColor;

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
// The middle of the crown, camera-relative, and a number of its own; that is 0 if the leaves are to cast as they are.
#ifdef COPIES
flat in vec4 crown;
#else
layout(location = 5) uniform vec4 crown;
#endif

const float DAPPLE = 0.5;                        // metres across the spots of light in a canopy's shadow
const vec2  OPENS  = vec2(0.54, 0.76);           // of the noise, from where on light gets through and where most does
const float LIGHT  = 1.0;                        // share of it that does there
const float SPECK  = 0.24;                       // metres across what breaks up the spots

// 0 to 1, in a weave of two by two texels: the filter in shadow.glsl evens out just that, and shows any wider one.
float weave(vec2 texel) {
    uvec2 p = uvec2(texel) & 1u;
    return (float((p.x ^ p.y) << 1 | p.y) + 0.5) / 4.0;
}

float spots(vec2 p, int seed) {
    ivec2 i = ivec2(floor(p));
    vec2  f = p - vec2(i);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(rockHash(ivec3(i, seed)),               rockHash(ivec3(i + ivec2(1, 0), seed)), f.x),
               mix(rockHash(ivec3(i + ivec2(0, 1), seed)), rockHash(ivec3(i + ivec2(1, 1), seed)), f.x), f.y);
}

// Noise leaves are closer together than real ones and leave no gaps for the sun.  So some of their shadow is left out,
// in a weave that the filter of the shadows blurs to a paler one.  The noise lies square to the sun, so that all the
// leaves on a ray of light let it by together.  The edge of the shadow does not fade: that looked worse.
bool letsBy() {
    if (crown.w == 0.0) return false;
    int   seed  = int(crown.w);
    vec2  at    = (mat3(uView) * (vRelPos - crown.xyz)).xy;
    vec2  p     = at / DAPPLE;
    float noise = 0.65 * spots(p, seed) + 0.35 * spots(p * 2.3 + 7.0, seed + 1);
    float share = LIGHT * smoothstep(OPENS.x, OPENS.y, noise);
    // The weave has but four steps of brightness.  Specks hide them.
    share += 0.5 * (spots(at / SPECK, seed + 2) - 0.5) * smoothstep(0.0, 0.2, share);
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
#ifndef DEPTH
    vec3 n = normalize(vNormal);
    // Its own faces are not asked: leaves let some light by, and the pieces of mesh are not to show.
    sunReach = sunShadow(vRelPos, uSunDir);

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
    vec3  lit  = sunAndSky(n, 1.0) * colour * open;
    // Seen against the sun a leaf glows, and a little from any side that is turned from it.
    float against = pow(max(dot(normalize(vRelPos), uSunDir), 0.0), 3.0);
    float behind  = max(-dot(n, uSunDir), 0.0);
    lit += colour * THROUGH * (GLOW * (0.9 * against + 0.45 * behind + 0.12) * sunReach * sunUp() * open);

    float haze = hazeOver(length(vRelPos));
    outColor = vec4(mix(lit, horizonColor(uTimeOfDay, vRelPos), clamp(haze, 0.0, 1.0)), hideableLight(haze));
#endif
}