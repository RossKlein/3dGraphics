#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/atmosphere.glsl"
#include "common/shadow.glsl"

// The water of rivers, streams and ponds: clear and a little brown, darker under trees.  Ripples and long streaks lie along the current and go
// with it, and where it is fast or falls it is white.

layout(binding = 5) uniform sampler2D uSceneDepth;
#include "common/water.glsl"

// ---- Tunables -------------------------------------------------------

// Light lost per metre of water, and the colour of the water itself, in linear light.
const vec3  EXTINCTION  = vec3(0.95, 0.70, 0.95);
const vec3  WATER_COLOR = vec3(0.030, 0.062, 0.040);
const float GAMMA       = 2.2;

const float AMBIENT = 0.28;    // as the sea is lit
const float DIFFUSE = 0.9;

const float SPEED_SEEN       = 2.0;     // how much faster it looks than Waters has it, whose speeds are those of a lazy river
const float STILL_SPEED_SEEN = 0.12;    // metres a second that ripples move at the least, also in ponds, and which way there
const vec2  STILL_WAY        = vec2(0.86, 0.51);
const float STILL_LEAST      = 0.35;    // how strong ripples of ponds are without wind, and how much a fresh wind adds
const float STILL_WIND       = 0.90;

// Ripples lie there twice, large and small.  Slow water has broad ones that hardly rise, fast water short and steep ones.
const vec2  CALM_TO_FAST      = vec2(0.25, 1.30);    // metres a second
const vec2  RIPPLE_SLOW       = vec2(17.0, 7.3);     // metres across the picture of each
const vec2  RIPPLE_FAST       = vec2(8.6, 3.7);
const vec2  RIPPLE_SLOW_SLOPE = vec2(0.045, 0.022);
const vec2  RIPPLE_FAST_SLOPE = vec2(0.150, 0.110);
const float SMALL_SLOWER      = 0.70;                // the small ones run slower, or both would look like one stiff sheet
const float RIPPLE_CELL       = 8.0;                 // metres between the places that each have one current; a power of two
const vec2  RIPPLE_SEEN       = vec2(0.45, 1.20);    // metres to a pixel over which they are lost

// Streaks are thin pale lines of bubbles, laid over the finished water.
const float STREAK_CELL     = 16.0;
const float STREAKS_ACROSS  = 58.0;                     // metres across their picture; for how broad they are in it see current.glsl
const vec2  STREAK_SPEED    = vec2(0.33, 0.75);         // metres a second over which they come: the slowest quarter of river water has none
const vec2  STREAK_PATCHES  = vec2(46.0, 19.0);         // metres across the noises that fade them in and out
const vec2  STREAK_PATCHY   = vec2(0.46, 0.72);         // from where on in that noise there are some and all: higher for more empty water
const float STREAK_WANDERS  = 30.0;                     // metres that the noises go round in, so that patches come and go
const float STREAK_ROUNDS   = 24.0;                     // how often they do in AGAIN seconds, a whole number
const float STREAK_STRENGTH = 0.55;                     // how much of the water one hides at the most
const float STREAK_BROKEN   = 0.25;                     // how much of that is lost where the web of foam has holes
const vec3  STREAK_COLOR    = vec3(0.74, 0.83, 0.81);   // as it is displayed in full light
const vec3  FOAM_COLOR      = vec3(0.90, 0.94, 0.95);    // as it is displayed in full light
const vec3  FOAM_UNDER      = vec3(0.34, 0.52, 0.47);    // water full of bubbles
const float FOAM_THICK      = 0.90;                      // how much of the water foam hides
const float FOAM_IN_STREAKS = 0.72;                      // of a little white water, how much shows
const vec2  FOAM_CUT        = vec2(0.84, 0.45);          // how bright its web has to be to show, and how much less where there is much
const float FOAM_SOFT       = 0.15;
const float FOAM_THIN       = 0.60;                      // how bright it is where its web is thin
const float FOAM_RELIEF     = 2.2;                       // how much brighter ripples in it are that face the sun
const vec2  FOAM_HIGH       = vec2(0.10, 0.45);          // metres to a pixel over which its broad web takes over, and over which it is an even white
const vec2  FOAM_FAR        = vec2(1.20, 4.00);
const float FOAM_EVEN       = 0.60;

const float FRESNEL_BASE   = 0.06;    // more than water has, or it could hardly be seen in the shade
const float FRESNEL_MOST   = 0.85;
// Of the sky, what the water mirrors in the shade: there the trees hide most of it, and it mirrors them.
const float MIRRORED_SHADE = 0.40;
const vec3  LEAVES         = vec3(0.16, 0.24, 0.13);
const float GLINT_POWER    = 220.0;
const float GLINT_STRENGTH = 3.0;    // brightest that the mirrored sun gets; 1 is white
const float GLINT_SPREAD   = 1.25;   // how much of that is lost where it is spread over many small ripples, as a power of how much wider it is

// How fast water runs on the level at the most, at the outside of a bend, and by how much faster for each metre that it
// falls to a metre, as Waters has it.
const float STILL_SPEED = 0.66, SPEED_BY_FALL = 6.0;
const float SOFT_EDGE   = 0.10;                  // metres of water over which it begins

// ---- Interface ------------------------------------------------------

in vec3 vRelPos;
in vec2 vFlow;
in float vLevel;
in float vWhite;
flat in int vRing;

uniform float uClock;    // seconds, 0 to AGAIN

layout(binding = 8)  uniform sampler2DArray groundWater;       // x: metres above the ground, yz: flow, metres a second
layout(binding = 15) uniform sampler2D      currentPicture;    // see current.glsl

// Added to what is behind, and how much of that still shows.
layout(location = 0, index = 0) out vec4 light;
layout(location = 0, index = 1) out vec4 through;

// ---- The current ----------------------------------------------------

struct Current {
    vec2  slope;      // of the ripples, along world x and z
    float rough;      // square of the slope of the ripples too small to be seen from here
    float streaks;    // 0 to 1: how much of a thin streak is there
    float foam;       // the web of it: 0 to 1, near by and from high up
    float broadFoam;
};

// The flow at a point of a ring, or of the next one where this one does not reach.
vec2 flowAt(int ring, ivec2 step) {
    ivec2 cell = step - uRingOrigins[ring].xy;
    if (ring + 1 < LOD_COUNT && (any(lessThan(cell, ivec2(0))) || any(greaterThan(cell, ivec2(NQ))))) {
        ring++;
        cell = (step >> 1) - uRingOrigins[ring].xy;
    }
    return texelFetch(groundWater, ringTexel(ring, cell), 0).yz;
}

// Four places around the pixel, wide metres apart, with the flow at each and how much each counts.  They stay where they are in the world.
struct Places {
    ivec2 step[4];
    ivec2 metres[4];    // where they are in the world, the same in every ring, to draw their chances from
    vec2  from[4];      // metres from the place to the pixel
    float weight[4];
};

Places placesAround(vec2 rel, float wide) {
    float spacing = uRings[vRing].z;
    int   many    = max(int(wide / spacing + 0.5), 1);
    vec2  at      = (rel - uRings[vRing].xy) / spacing + float(NV / 2);
    ivec2 whole   = ivec2(floor(at)) + uRingOrigins[vRing].xy;
    ivec2 low     = ivec2(floor(vec2(whole) / float(many)));
    vec2  in_     = (vec2(whole - low * many) + fract(at)) / float(many);
    vec2  share   = smoothstep(0.12, 0.88, in_);
    Places p;
    for (int i = 0; i < 4; i++) {
        ivec2 corner = ivec2(i & 1, i >> 1);
        p.step[i]   = (low + corner) * many;
        p.metres[i] = p.step[i] * int(spacing + 0.5);
        p.from[i]   = (in_ - vec2(corner)) * float(many) * spacing;
        p.weight[i] = mix(1.0 - share.x, share.x, float(corner.x)) * mix(1.0 - share.y, share.y, float(corner.y));
    }
    return p;
}

// Places cannot lie closer than the points of a ring do, so what has them so many metres apart is gone, 1 to 0, before a coarser ring begins.
float coveredBy(vec2 rel, float wide) {
    vec2 at = abs(rel);
    return 1.0 - smoothstep(0.65, 0.95, max(at.x, at.y) / (wide * MORPH_END));
}

// The picture of running water, turned to the current of one place and carried along by it.  As every place has one speed, nothing is torn and
// nothing has to begin anew.
vec4 running(vec2 from, vec2 way, float speed, float across, vec2 chance, vec2 dx, vec2 dy) {
    mat2  turned = mat2(way.x, -way.y, way.y, way.x) / across;    // world to picture
    float turns  = round(speed / across * float(AGAIN)) / float(AGAIN);    // whole when the clock begins again
    return textureGrad(currentPicture, turned * from + chance - vec2(fract(turns * uClock), 0.0), turned * dx, turned * dy);
}

Current currentAt(vec2 rel, float footprint) {
    vec2    dx = dFdx(rel), dy = dFdy(rel);
    Current c  = Current(vec2(0.0), 0.0, 0.0, 0.0, 0.0);

    // ---- Ripples and the fine web of foam ----
    // Where four unlike pictures are mixed they would get flat, so what is lost by it is given back.
    float squares = 0.0, steep = 0.0;
    float seen    = (1.0 - smoothstep(RIPPLE_SEEN.x, RIPPLE_SEEN.y, footprint)) * coveredBy(rel, RIPPLE_CELL);
    Places p = placesAround(rel, RIPPLE_CELL);
    for (int i = 0; i < 4; i++) {
        vec2  flow  = flowAt(vRing, p.step[i]);
        float speed = length(flow), fast = smoothstep(CALM_TO_FAST.x, CALM_TO_FAST.y, speed);
        vec2  way   = speed > 0.02 ? flow / speed : STILL_WAY;
        float still = 1.0 - smoothstep(0.02, 0.15, speed), w = p.weight[i];
        vec2  high  = mix(RIPPLE_SLOW_SLOPE, RIPPLE_FAST_SLOPE, fast) * mix(1.0, STILL_LEAST + STILL_WIND * uWind.z, still);
        steep   += w * dot(high, high);
        squares += w * w;
        if (seen <= 0.0) continue;
        vec2  chance = vec2(hash(p.metres[i], 71u), hash(p.metres[i], 72u)), size = mix(RIPPLE_SLOW, RIPPLE_FAST, fast);
        float run    = max(speed * SPEED_SEEN, STILL_SPEED_SEEN);
        vec4  large  = running(p.from[i], way, run, size.x, chance, dx, dy);
        vec4  small  = running(p.from[i], way, run * SMALL_SLOWER, size.y, chance.yx + 0.37, dx, dy);
        vec2  slope  = high.x * large.xy + high.y * small.xy;
        c.slope += w * mat2(way.x, way.y, -way.y, way.x) * slope;
        c.foam  += w * large.w;
    }
    c.slope *= seen / sqrt(squares);
    c.rough  = steep * smoothstep(0.02, RIPPLE_SEEN.y, footprint);

    // ---- Streaks, and the broad web of foam ----
    squares = 0.0;
    float streaks = 0.0;
    p = placesAround(rel, STREAK_CELL);
    for (int i = 0; i < 4; i++) {
        vec2  flow   = flowAt(vRing, p.step[i]);
        float speed  = length(flow);
        vec2  way    = speed > 0.02 ? flow / speed : STILL_WAY;
        vec2  chance = vec2(hash(p.metres[i], 73u), hash(p.metres[i], 74u));
        vec4  broad  = running(p.from[i], way, max(speed * SPEED_SEEN, STILL_SPEED_SEEN), STREAKS_ACROSS, chance, dx, dy);
        streaks     += p.weight[i] * broad.z;
        c.broadFoam += p.weight[i] * broad.w;
        squares     += p.weight[i] * p.weight[i];
    }
    c.streaks = min(coveredBy(rel, STREAK_CELL) * streaks / sqrt(squares), 1.0);
    return c;
}

// How white it is where there is so much white water: a few drawn out streaks first, then ever more of the web, and whole in rapids.
float foamAt(float much, Current c, float footprint) {
    if (much <= 0.003) return 0.0;
    much *= mix(FOAM_IN_STREAKS, 1.0, much * much) * (0.4 + 1.2 * smoothstep(0.20, 0.62, c.broadFoam));
    float cut   = FOAM_CUT.x - FOAM_CUT.y * min(much, 1.0), some = min(much * 6.0, 1.0);
    float near  = smoothstep(cut - FOAM_SOFT, cut + FOAM_SOFT, 0.62 * c.foam + 0.38 * c.broadFoam);
    float high  = smoothstep(cut - FOAM_SOFT, cut + FOAM_SOFT, c.broadFoam);
    float white = mix(near, high, smoothstep(FOAM_HIGH.x, FOAM_HIGH.y, footprint));
    return some * mix(white, FOAM_EVEN * min(much, 1.0), smoothstep(FOAM_FAR.x, FOAM_FAR.y, footprint));
}
// 0 to 1: how much of the streaks shows here for now.  Two noises go round against each other.
float streakPatches(vec2 rel) {
    float turn = 6.2831853 * STREAK_ROUNDS * uClock / float(AGAIN);
    vec2  off  = STREAK_WANDERS * vec2(cos(turn), sin(turn));
    float both = 0.6 * noise(rel + off, STREAK_PATCHES.x, 75u).x + 0.4 * noise(rel + vec2(off.x, -off.y), STREAK_PATCHES.y, 76u).x;
    return smoothstep(STREAK_PATCHY.x, STREAK_PATCHY.y, both);
}

void main() {
    // ---- Where it is seen -----------------------------------------------
    // Wherever two rings overlap the finer one is drawn.
    if (vRing > 0) {
        vec2 finer = (vRelPos.xz - uRings[vRing - 1].xy) / uRings[vRing - 1].z + float(NV / 2);
        if (all(greaterThan(finer, vec2(0.0))) && all(lessThan(finer, vec2(NQ)))) discard;
    }
    float far     = length(vRelPos);
    vec3  ray     = vRelPos / far;
    float ground  = groundDistance((mat3(uView) * ray).z);
    vec3  surface = cross(dFdx(vRelPos), dFdy(vRelPos));
    surface = length(surface) < 1e-12 ? vec3(0.0, 1.0, 0.0) : normalize(surface);
    if (surface.y < 0.0) surface = -surface;
    // the sea takes over where it ends in it
    float there = smoothstep(0.02, 0.18, vLevel);
    if (ground <= far || there <= 0.0 || dot(surface, ray) >= 0.0) discard;

    // ---- The water ------------------------------------------------------
    float path  = min(ground - far, 60.0);
    float under = path * -ray.y;
    there *= smoothstep(0.0, SOFT_EDGE, under);

    float lit      = sunShadow(vRelPos, vec3(0.0, 1.0, 0.0));
    float daylight = AMBIENT + DIFFUSE * max(uSunDir.y, 0.0) * mix(0.25, 1.0, lit);
    vec3  toDisplay = vec3(1.0 / GAMMA);
    vec3  filtered  = pow(exp(-path * EXTINCTION), toDisplay);
    vec3  added     = pow(WATER_COLOR, toDisplay) * (1.0 - filtered) * daylight;

    float speed = length(vFlow);
    float footprint = max(length(dFdx(vRelPos.xz)), length(dFdy(vRelPos.xz)));
    Current current = currentAt(vRelPos.xz, footprint);
    vec2  slope     = current.slope;
    float rough     = current.rough;
    float web       = mix(current.foam, current.broadFoam, smoothstep(FOAM_HIGH.x, FOAM_HIGH.y, footprint));
    float white     = foamAt(vWhite, current, footprint);
    float streak    = STREAK_STRENGTH * current.streaks * smoothstep(STREAK_SPEED.x, STREAK_SPEED.y, speed) * streakPatches(vRelPos.xz)
                    * (1.0 - STREAK_BROKEN * (1.0 - smoothstep(0.25, 0.60, web)));
    float bubbles = 0.65 * smoothstep(0.05, 0.9, vWhite) * smoothstep(0.20, 0.60, current.broadFoam);
    added     = mix(added, FOAM_UNDER * daylight, bubbles);
    filtered *= 1.0 - bubbles;
    // tilted by its fall, which the speed tells more smoothly than the triangles do
    vec2 fall = speed > 0.0 ? vFlow / speed * max(speed - STILL_SPEED, 0.0) / SPEED_BY_FALL : vec2(0.0);
    vec3 n = normalize(vec3(fall.x - slope.x, 1.0, fall.y - slope.y));

    // ---- Reflection -----------------------------------------------------
    float facing   = max(dot(-ray, n), 0.0);
    float fresnel  = FRESNEL_MOST * (FRESNEL_BASE + (1.0 - FRESNEL_BASE) * pow(1.0 - facing, 5.0));
    vec3  mirrored = reflect(ray, n);
    mirrored.y     = abs(mirrored.y);
    added     = mix(added, mix(LEAVES * daylight, skyGradient(mirrored, uTimeOfDay), mix(MIRRORED_SHADE, 1.0, lit)), fresnel);
    filtered *= 1.0 - fresnel;
    // ripples too small to be seen spread the mirrored sun
    float power = 1.0 / (1.0 / GLINT_POWER + 4.0 * rough);
    added    += uSunColor * (pow(max(dot(mirrored, uSunDir), 0.0), power) * GLINT_STRENGTH * pow(power / GLINT_POWER, GLINT_SPREAD) * lit * step(0.0, uSunDir.y));

    // ---- Streaks and foam, over all of that ------------------------------
    added     = mix(added, STREAK_COLOR * (0.18 + 0.85 * daylight), streak);
    filtered *= 1.0 - streak;
    float shaded = mix(FOAM_THIN, 1.0, smoothstep(0.25, 0.75, web)) * clamp(1.0 - FOAM_RELIEF * lit * dot(slope, uSunDir.xz), 0.65, 1.2);
    added     = mix(added, FOAM_COLOR * (0.18 + 0.85 * daylight) * shaded, FOAM_THICK * white);
    filtered *= 1.0 - FOAM_THICK * white;

    // ---- Haze, as the terrain has it ------------------------------------
    float haze = clamp(1.0 - exp(-max(0.0, far - uHazeStart) * uHazeDensity), 0.0, 1.0);
    added     = mix(added, horizonColor(uTimeOfDay, ray), haze);
    filtered *= 1.0 - haze;

    light   = vec4(added * there, 0.0);
    through = vec4(mix(vec3(1.0), filtered, there), 1.0);
}