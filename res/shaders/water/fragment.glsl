#version 460 core
#include "common/frame.glsl"
#include "common/ground.glsl"
#include "common/atmosphere.glsl"
#include "common/shadow.glsl"
#include "common/speed.glsl"

// The water of rivers, streams and ponds: clear and a little brown, darker under trees.  Ripples and long streaks lie along the current and go
// with it, and where it is fast or falls it is white.

layout(binding = 5) uniform sampler2D uSceneDepth;
#include "common/water.glsl"
#include "common/cloudmirror.glsl"
#include "common/mirrored.glsl"
#include "common/panorama.glsl"

// ---- Tunables -------------------------------------------------------

// Light lost per metre of water, and the colour of the water itself, in linear light.
#include "common/riverwater.glsl"
// Water fresh from the rock is clear: one sees some way down the shaft of a spring, into the dark.
const vec3  SPRING_EXTINCTION = vec3(0.45, 0.180, 0.220);
const vec3  SPRING_COLOR      = vec3(0.004, 0.030, 0.034);
// What a river turns into towards the sea: the colour of that where it is shallow, see common/seawater.glsl.
const vec3  MOUTH_EXTINCTION = vec3(0.10, 0.032, 0.026);
const vec3  MOUTH_COLOR      = vec3(0.020, 0.300, 0.330);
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
// In the pool of a spring water wells up in the middle and spreads: rings run outwards from there, and over the middle it seethes.
const float SPRING_RINGS      = 6.0;                         // from the middle to the edge
const float SPRING_RING_SPEED = 0.55;                        // of them that come up in a second; times AGAIN a whole number
const float SPRING_RING_SLOPE = 0.075;
const vec2  SPRING_MIDDLE     = vec2(0.40, 0.88);            // from where on it seethes a little and fully, 0 at the edge to 1 in the middle
const float SPRING_SEETHE_SIZE = 0.75, SPRING_SEETHE_SLOPE = 0.085;    // metres of its bulges, and how steep they are
const float SPRING_SEETHE_LASTS = 2.0;                       // seconds of each, of which AGAIN is a multiple
const float SPRING_SLOPE      = 0.16;                        // how steep the sides are of the bulge that it makes, see vertex.glsl
const float SPRING_BUBBLES    = 0.34;                        // how much of the water rising bubbles hide
const float SPRING_GLINT      = 0.35;                        // of the mirrored sun, which its bulge would spread to a white patch
const float SPRING_FOAM       = 0.55;                        // how white it is where they come up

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
// Of the sky, what the water mirrors in the shade wherever neither common/mirrored.glsl nor common/panorama.glsl knows: there the trees hide most of it, and it mirrors
// them.
const float MIRRORED_SHADE = 0.40;
const float SHADED         = 0.25;    // of the sun, what counts in the shade
// What these turn into towards the sea, along with the colour, and how much is left of the slope of ripples there.
const float MOUTH_SHADED   = 0.60;
const float MOUTH_RIPPLES  = 0.50;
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
in float vHeld;
in float vInland;
in float vWhite;
in float vSpring;
flat in int vRing;

uniform float uClock;    // seconds, 0 to AGAIN

layout(binding = 8)  uniform sampler2DArray groundWater;       // x: metres above the ground, yz: flow, metres a second, w: springs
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
    vec2 at = abs(rel - uMiddle.xy);
    return 1.0 - smoothstep(0.65, 0.95, max(at.x, at.y) / (wide * MORPH_END));
}

// The picture of running water, turned to the current of one place and carried along by it.  As every place has one speed, nothing is torn and
// nothing has to begin anew.
vec4 running(vec2 from, vec2 way, float speed, float across, vec2 chance, vec2 dx, vec2 dy) {
    mat2  turned = mat2(way.x, -way.y, way.y, way.x) / across;    // world to picture
    float turns  = round(speed / across * float(AGAIN)) / float(AGAIN);    // whole when the clock begins again
    return textureGrad(currentPicture, turned * from + chance - vec2(fract(turns * uClock), 0.0), turned * dx, turned * dy);
}

// dx and dy: how rel changes from pixel to pixel
Current currentAt(vec2 rel, vec2 dx, vec2 dy, float footprint) {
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
// ---- Springs --------------------------------------------------------

// Noise that the flow carries outwards.  It is in two parts, each of which begins anew while only the other shows: so it seethes.
vec3 seething(vec2 rel, vec2 flow) {
    float turn  = uClock / SPRING_SEETHE_LASTS, one = fract(turn), two = fract(turn + 0.5);
    vec3  first = noise(rel - flow * one * SPRING_SEETHE_LASTS, SPRING_SEETHE_SIZE, 81u + 16u * (uint(floor(turn)) & 7u));
    vec3  other = noise(rel - flow * two * SPRING_SEETHE_LASTS, SPRING_SEETHE_SIZE, 82u + 16u * (uint(floor(turn + 0.5)) & 7u));
    return mix(first, other, abs(1.0 - 2.0 * one));
}

// 0 to 1: how much of the streaks shows here for now.  Two noises go round against each other.
float streakPatches(vec2 rel) {
    float turn = 6.2831853 * STREAK_ROUNDS * uClock / float(AGAIN);
    vec2  off  = STREAK_WANDERS * vec2(cos(turn), sin(turn));
    float both = 0.6 * noise(rel + off, STREAK_PATCHES.x, 75u).x + 0.4 * noise(rel + vec2(off.x, -off.y), STREAK_PATCHES.y, 76u).x;
    return smoothstep(STREAK_PATCHY.x, STREAK_PATCHY.y, both);
}

void main() {
    // How the place changes from pixel to pixel.  Before any discard: beside a pixel that is gone these are garbage, which drew a dotted line of
    // mirrored sun where two rings meet.
    vec3 dx = dFdx(vRelPos), dy = dFdy(vRelPos);

    // ---- Where it is seen -----------------------------------------------
    // Wherever two rings overlap the finer one is drawn.
    if (vRing > 0) {
        vec2 finer = (vRelPos.xz - uRings[vRing - 1].xy) / uRings[vRing - 1].z + float(NV / 2);
        if (all(greaterThan(finer, vec2(0.0))) && all(lessThan(finer, vec2(NQ)))) discard;
    }
    float far     = length(vRelPos);
    vec3  ray     = vRelPos / far;
    float ground  = groundDistance((mat3(uView) * ray).z);
    vec3  surface = cross(dx, dy);
    surface = length(surface) < 1e-12 ? vec3(0.0, 1.0, 0.0) : normalize(surface);
    if (surface.y < 0.0) surface = -surface;
    // it runs out where it ends in the sea, which hides it wherever it stands higher
    float there = smoothstep(0.02, 0.30, vHeld);
    if (ground <= far || there <= 0.0 || dot(surface, ray) >= 0.0) discard;

    // ---- The water ------------------------------------------------------
    float path  = min(ground - far, 60.0);
    // Against the slope of the water: a stream that comes down towards the camera may lie higher than it.
    float under = path * -dot(surface, ray);
    there *= smoothstep(0.0, SOFT_EDGE, under);

    float lit      = sunShadow(vRelPos, vec3(0.0, 1.0, 0.0));
    float river    = riverShare(vInland, vRelPos.y + uCameraPos.y, vHeld);
    float daylight = AMBIENT + DIFFUSE * max(uSunDir.y, 0.0) * mix(mix(MOUTH_SHADED, SHADED, river), 1.0, lit);
    vec3  toDisplay = vec3(1.0 / GAMMA);
    float clear     = smoothstep(0.0, 0.25, vSpring);
    vec3  extinct   = mix(seaToRiver(MOUTH_EXTINCTION, RIVER_EXTINCTION, river), SPRING_EXTINCTION, clear);
    vec3  filtered  = pow(exp(-path * extinct), toDisplay);
    vec3  added     = pow(mix(seaToRiver(MOUTH_COLOR, RIVER_COLOR, river), SPRING_COLOR, clear), toDisplay) * (1.0 - filtered) * daylight;

    float speed = length(vFlow);
    float footprint = max(length(dx.xz), length(dy.xz));
    Current current = currentAt(vRelPos.xz, dx.xz, dy.xz, footprint);
    vec2  slope     = current.slope * mix(MOUTH_RIPPLES, 1.0, river);
    float rough     = current.rough;
    float middle    = 0.0, seethes = 0.0;
    float pool      = smoothstep(0.0, 0.15, vSpring);
    if (pool > 0.0) {
        middle = smoothstep(SPRING_MIDDLE.x, SPRING_MIDDLE.y, vSpring);
        vec2  outwards = speed > 1e-4 ? vFlow / speed : vec2(0.0);
        float close    = 1.0 - smoothstep(0.05, 0.40, footprint);
        vec3  heave    = seething(vRelPos.xz, 2.2 * vFlow);
        float uneven   = noise(vRelPos.xz, 2.3, 83u).x;
        float ring     = 6.2831853 * ((1.0 - vSpring) * SPRING_RINGS + 0.9 * uneven - fract(round(SPRING_RING_SPEED * float(AGAIN)) / float(AGAIN) * uClock));
        // no stream runs through here that ripples and streaks could go with
        slope  *= 1.0 - 0.75 * pool;
        slope  += close * pool * (0.35 + 0.65 * vSpring) * (1.0 - 0.6 * middle) * SPRING_RING_SLOPE * cos(ring) * outwards;
        slope  += close * middle * SPRING_SEETHE_SLOPE * 2.0 * heave.yz;
        slope  -= SPRING_SLOPE * 4.0 * middle * (1.0 - middle) * outwards;
        seethes = middle * smoothstep(0.42, 0.78, heave.x);
    }
    float web       = mix(current.foam, current.broadFoam, smoothstep(FOAM_HIGH.x, FOAM_HIGH.y, footprint));
    float white     = foamAt(vWhite, current, footprint);
    float streak    = STREAK_STRENGTH * current.streaks * smoothstep(STREAK_SPEED.x, STREAK_SPEED.y, speed) * streakPatches(vRelPos.xz) * (1.0 - pool)
                    * (1.0 - STREAK_BROKEN * (1.0 - smoothstep(0.25, 0.60, web)));
    float bubbles = 0.65 * smoothstep(0.05, 0.9, vWhite) * smoothstep(0.20, 0.60, current.broadFoam);
    added     = mix(added, FOAM_UNDER * daylight, bubbles);
    filtered *= 1.0 - bubbles;
    bubbles   = SPRING_BUBBLES * middle * (0.45 + 0.55 * seethes);
    added     = mix(added, FOAM_UNDER * daylight, bubbles);
    filtered *= 1.0 - bubbles;
    white     = max(white, SPRING_FOAM * seethes * smoothstep(0.35, 0.65, web) * middle);
    // tilted by its fall, which the speed tells more smoothly than the triangles do
    vec2 fall = speed > 0.0 ? vFlow / speed * max(speed - STILL_SPEED, 0.0) / SPEED_BY_FALL : vec2(0.0);
    vec3 n = normalize(vec3(fall.x - slope.x, 1.0, fall.y - slope.y));

    // ---- Reflection -----------------------------------------------------
    float facing   = max(dot(-ray, n), 0.0);
    float asSea    = seaRoughness() + rough;
    float fresnel  = mix(seaFresnel(facing, asSea), FRESNEL_MOST * (FRESNEL_BASE + (1.0 - FRESNEL_BASE) * pow(1.0 - facing, 5.0)), river);
    vec3  mirrored = reflect(ray, n);
    mirrored.y     = abs(mirrored.y) + (1.0 - river) * sqrt(asSea) * (1.0 - facing);
    mirrored       = normalize(mirrored);
    vec3     sky    = withClouds(skyGradient(mirrored, uTimeOfDay), vRelPos, mirrored, mix(asSea, rough, river));
    vec3     seen   = mix(LEAVES * daylight, sky, mix(mix(1.0, MIRRORED_SHADE, river), 1.0, lit));
    // The sea mirrors no land, so towards that it goes.
    if (river > 0.0) {
        Mirrored land = mirroredAt(vRelPos, mirrored, rough);
        if (land.solid + land.sky < 0.99) {
            Around around = panoramaAt(vRelPos, mirrored, rough, mirrorStart(gl_FragCoord.yx));
            seen = mix(seen, sky * (1.0 - around.light.a) + around.light.rgb, around.known * river);
        }
        seen = mix(seen, sky, land.sky * river);
        seen = mix(seen, land.light, land.solid * river);
    }
    added     = mix(added, seen, fresnel);
    filtered *= 1.0 - fresnel;
    // ripples too small to be seen spread the mirrored sun
    float power = 1.0 / (1.0 / GLINT_POWER + 4.0 * rough);
    added    += uSunColor * (pow(max(dot(mirrored, uSunDir), 0.0), power) * GLINT_STRENGTH * pow(power / GLINT_POWER, GLINT_SPREAD) * lit * step(0.0, uSunDir.y) * mix(1.0, SPRING_GLINT, pool));

    // ---- Streaks and foam, over all of that ------------------------------
    added     = mix(added, STREAK_COLOR * (0.18 + 0.85 * daylight), streak);
    filtered *= 1.0 - streak;
    float shaded = mix(FOAM_THIN, 1.0, smoothstep(0.25, 0.75, web)) * clamp(1.0 - FOAM_RELIEF * lit * dot(slope, uSunDir.xz), 0.65, 1.2);
    added     = mix(added, FOAM_COLOR * (0.18 + 0.85 * daylight) * shaded, FOAM_THICK * white);
    filtered *= 1.0 - FOAM_THICK * white;

    // ---- Haze, as the terrain has it ------------------------------------
    vec3  haze = hazeOver(far);
    added     = mix(added, horizonColor(uTimeOfDay, ray), haze);
    filtered *= 1.0 - haze;

    // The alphas say how fast it moves.
    light   = vec4(added * there, alphaOfSpeed(SPEED_RIVER) * there);
    through = vec4(mix(vec3(1.0), filtered, there), 1.0 - there);
}