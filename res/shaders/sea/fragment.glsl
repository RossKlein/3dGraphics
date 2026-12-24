#version 460 core
#include "common/frame.glsl"
#include "common/atmosphere.glsl"

// A flat sea at y = 0, found by meeting each view ray with that plane.

// ---- Tunables -------------------------------------------------------

// Light lost per metre of water, and the colour of the water itself.  These and
// the depth colours are in linear light.
const vec3  EXTINCTION    = vec3(0.34, 0.075, 0.06);
const vec3  SHALLOW_COLOR = vec3(0.02, 0.30, 0.33);
const vec3  DEEP_COLOR    = vec3(0.006, 0.055, 0.15);
const float SHALLOW_UNDER = 3.0;     // metres of water below which the colour is the shallow one
const float DEEP_UNDER    = 28.0;    // and above which it is the deep one
const float MAX_PATH      = 400.0;   // longer paths through the water look the same
const float OPEN_UNDER    = 60.0;    // depth assumed where there is no ground
const float GAMMA         = 2.2;

// About as bright as level ground is lit: all but fully at noon, when the sun is at its highest.
const float AMBIENT = 0.28;
const float DIFFUSE = 0.9;

// Ripples: size of a noise cell in metres, and the slope across it.
const vec3  RIPPLE_SIZE      = vec3(23.0, 7.0, 2.5);
const vec3  RIPPLE_SLOPE     = vec3(0.05, 0.03, 0.02);
const float RIPPLE_FADE      = 300.0;   // metres beyond which ripples flatten, so that they do not shimmer
const float RIPPLE_FADE_LEAST = 0.1;

const float FRESNEL_STRENGTH = 0.75;
const float FRESNEL_BASE     = 0.02;
const float FRESNEL_POWER    = 5.0;

const float GLINT_POWER    = 180.0;
const float GLINT_STRENGTH = 1.5;

const vec3  FOAM_COLOR   = vec3(0.93, 0.95, 0.95);
const float FOAM_UNDER   = 1.2;   // metres of water at which foam ends
const float FOAM_MOST    = 0.75;
const float FOAM_NOISE   = 1.6;   // size of a noise cell of its edge, in metres
const float FOAM_BREAKUP = 1.0;   // metres by which noise moves the edge
// The broad foam above is for beaches.  Where the ground under water is steep or uneven, as around a rock, there is
// only a thin broken line where it breaks the surface.
const float SHORE_SLOPE  = 0.25;  // rise over run up to which ground counts as a beach
const float ROCK_SLOPE   = 0.45;  // and from which it has no broad foam
const float PROBE_REACH  = 0.8;    // metres around the point at which the ground is looked at
const float LINE_UNDER   = 0.18;  // metres of water at which the line ends
const float LINE_NOISE   = 0.7;   // size of a noise cell that breaks it up, in metres

const float NOTHING = 1e9;        // distance to what is not there

// ---- Interface ------------------------------------------------------

in vec2 ndc;

// Added to what is behind, and how much of that still shows.
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;

layout(binding = 0) uniform sampler2D uSceneDepth;

// ---- Noise ----------------------------------------------------------

float hash(ivec2 cell, uint seed) {
    uvec2 q = uvec2(cell) * uvec2(1597334673u, 3812015801u);
    uint  n = (q.x ^ q.y ^ seed) * 2246822519u;
    n ^= n >> 15;
    n *= 3266489917u;
    return float(n >> 8) * (1.0 / 16777216.0);
}

// Value noise (x) and its gradient per cell (yz) at the point offset metres from
// the camera.  The camera's cell and its place in it are found apart from the
// offset, which keeps the fraction exact however far from the origin it is.
vec3 noise(vec2 offset, float size, uint seed) {
    vec2  base  = floor(uCameraPos.xz / size);
    vec2  local = (uCameraPos.xz - base * size + offset) / size;
    vec2  whole = floor(local);
    vec2  f     = local - whole;
    ivec2 cell  = ivec2(base) + ivec2(whole);

    float a = hash(cell,               seed);
    float b = hash(cell + ivec2(1, 0), seed);
    float c = hash(cell + ivec2(0, 1), seed);
    float d = hash(cell + ivec2(1, 1), seed);

    vec2  u  = f * f * (3.0 - 2.0 * f);
    vec2  du = 6.0 * f * (1.0 - f);
    float k  = a - b - c + d;
    return vec3(a + (b - a) * u.x + (c - a) * u.y + k * u.x * u.y,
                du * (vec2(b - a, c - a) + k * u.yx));
}

vec3 rippleNormal(vec2 offset, float fade) {
    vec2 slope = vec2(0.0);
    for (int i = 0; i < 3; i++) {
        slope += noise(offset, RIPPLE_SIZE[i], uint(i)).yz * RIPPLE_SLOPE[i];
    }
    slope *= fade;
    return normalize(vec3(-slope.x, 1.0, -slope.y));
}

// ---- Scene depth ----------------------------------------------------

// Distance along the ray to the solid world.  viewZ is the ray's z in view space.
float groundDistance(float viewZ) {
    float depth = texelFetch(uSceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (depth >= 1.0) return NOTHING;
    // The projection has no far plane, so depth = 1 - near / distance along -z.
    float near = -uProjection[3][2] / 2.0;
    return near / (1.0 - depth) / -viewZ;
}

// The steepest rise over run from the solid point rel, camera-relative, to what is seen a little way around it.
float steepness(vec3 rel) {
    ivec2 size  = textureSize(uSceneDepth, 0);
    float near  = -uProjection[3][2] / 2.0;
    float worst = 0.0;
    for (int i = 0; i < 4; i++) {
        vec3 aside = vec3(i < 2 ? PROBE_REACH : 0.0, 0.0, i < 2 ? 0.0 : PROBE_REACH) * ((i & 1) == 0 ? 1.0 : -1.0);
        vec4 clip  = uProjection * vec4(mat3(uView) * (rel + aside), 1.0);
        if (clip.w <= 0.0) continue;
        vec2 at = clip.xy / clip.w * 0.5 + 0.5;
        if (any(lessThan(at, vec2(0.0))) || any(greaterThanEqual(at, vec2(1.0)))) continue;

        ivec2 texel = ivec2(at * vec2(size));
        float depth = texelFetch(uSceneDepth, texel, 0).r;
        if (depth >= 1.0) continue;
        vec2  seen  = (vec2(texel) + 0.5) / vec2(size) * 2.0 - 1.0;
        vec3  view  = vec3(seen.x / uProjection[0][0], seen.y / uProjection[1][1], -1.0) * (near / (1.0 - depth));
        vec3  there = transpose(mat3(uView)) * view - rel;
        worst = max(worst, abs(there.y) / max(length(there.xz), PROBE_REACH));
    }
    return worst;
}

// ---- Main -----------------------------------------------------------

void main() {
    // As the sky builds its ray.
    vec3 viewRay = normalize(vec3(ndc.x / uProjection[0][0], ndc.y / uProjection[1][1], -1.0));
    vec3 ray     = normalize(transpose(mat3(uView)) * viewRay);

    bool  above   = uCameraPos.y > 0.0;
    float tGround = groundDistance(viewRay.z);

    // Where the ray enters the water, and where it leaves it.
    float tSea = 0.0;
    float tEnd = tGround;
    if (above) {
        if (ray.y >= 0.0) discard;
        tSea = -uCameraPos.y / ray.y;
        if (tGround < tSea) discard;
    } else if (ray.y > 0.0) {
        tEnd = min(tGround, -uCameraPos.y / ray.y);
    }

    // How level the solid surface is, 1 for flat ground.  Taken here, where all pixels of a block still do the same.
    vec3  bed      = cross(dFdx(ray * tGround), dFdy(ray * tGround));
    float flatness = abs(bed.y) / max(length(bed), 1e-20);

    float path  = min(tEnd - tSea, MAX_PATH);
    float under = tGround < NOTHING ? -(uCameraPos.y + ray.y * tGround) : OPEN_UNDER;

    // The colours are written as they are displayed, so they are converted here.
    vec3  toDisplay = vec3(1.0 / GAMMA);
    vec3  filtered  = pow(exp(-path * EXTINCTION), toDisplay);
    vec3  water     = pow(mix(SHALLOW_COLOR, DEEP_COLOR, smoothstep(SHALLOW_UNDER, DEEP_UNDER, under)), toDisplay);
    float daylight  = AMBIENT + DIFFUSE * max(uSunDir.y, 0.0);
    vec3  added     = water * (1.0 - filtered) * daylight;

    if (above) {
        vec2  offset = ray.xz * tSea;
        float fade   = clamp(RIPPLE_FADE / tSea, RIPPLE_FADE_LEAST, 1.0);
        vec3  n      = rippleNormal(offset, fade);

        // ---- Reflection ---------------------------------------------
        float facing  = max(dot(-ray, n), 0.0);
        float fresnel = FRESNEL_STRENGTH
                      * (FRESNEL_BASE + (1.0 - FRESNEL_BASE) * pow(1.0 - facing, FRESNEL_POWER));
        vec3 mirrored = reflect(ray, n);
        mirrored.y    = abs(mirrored.y);   // a ripple must not reflect what is under the water
        added     = mix(added, skyGradient(mirrored, uTimeOfDay), fresnel);
        filtered *= 1.0 - fresnel;

        float glint = pow(max(dot(mirrored, uSunDir), 0.0), GLINT_POWER);
        added += uSunColor * glint * GLINT_STRENGTH * step(0.0, uSunDir.y);

        // ---- Foam ---------------------------------------------------
        // By the depth straight down, so that the edge stays put as the camera moves.
        float edge = under + (noise(offset, FOAM_NOISE, 3u).x - 0.5) * FOAM_BREAKUP * fade;
        float foam = FOAM_MOST * (1.0 - smoothstep(0.5 * FOAM_UNDER, FOAM_UNDER, edge));
        if (foam > 0.0) {
            // A rock's side is steep where it is seen; its top is flat there but drops away around.
            float slope = sqrt(max(1.0 - flatness * flatness, 0.0)) / max(flatness, 0.05);
            foam *= 1.0 - smoothstep(SHORE_SLOPE, ROCK_SLOPE, max(slope, steepness(ray * tGround)));
            float broken = noise(offset, LINE_NOISE, 4u).x;
            float line   = FOAM_MOST * (1.0 - smoothstep(0.5 * LINE_UNDER, LINE_UNDER, under))
                         * smoothstep(0.4, 0.6, broken);
            foam = max(foam, line);
        }
        added     = mix(added, FOAM_COLOR * daylight, foam);
        filtered *= 1.0 - foam;
    }

    // ---- Atmospheric haze, as the terrain has it ------------------------
    float haze = clamp(1.0 - exp(-max(0.0, tSea - uHazeStart) * uHazeDensity), 0.0, 1.0);
    added     = mix(added, horizonColor(uTimeOfDay), haze);
    filtered *= 1.0 - haze;

    // Alphas that leave the target's alpha as it is.
    light   = vec4(added, 0.0);
    through = vec4(filtered, 1.0);
}
