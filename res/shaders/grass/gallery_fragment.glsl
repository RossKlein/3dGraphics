#version 460 core
#include "common/atmosphere.glsl"
#include "common/light.glsl"
#include "common/shadow.glsl"
#include "grass/noise.glsl"
#include "grass/gallery.glsl"

// Defines supplied by GrassGalleryShader: BEDS there are.

layout(location = 0)        uniform vec4 places[BEDS];
layout(location = BEDS)     uniform vec3 firsts[BEDS];
layout(location = 2 * BEDS) uniform vec3 seconds[BEDS];
layout(location = 3 * BEDS) uniform vec4 looks[BEDS];    // shape, share of the second colour, metres of its flecks, light that reaches it between the blades or 0 if there is no bed

const vec3 PLAIN = vec3(0.60, 0.57, 0.48), PLAIN_SECOND = vec3(0.54, 0.51, 0.43);
const vec3 SAND  = vec3(0.925, 0.851, 0.643);
const vec3 WATER = vec3(0.10, 0.17, 0.13);

in vec3 vRelPos;
in vec2 vAt;

#include "common/surface.glsl"

void main() {
    float footprint = max(length(dFdx(vAt)), length(dFdy(vAt)));
    vec3  first = PLAIN, second = PLAIN_SECOND;
    float share = 0.4, size = 0.5, pool = 0.0, below = 1.0;
    float lit   = sunShadow(vRelPos, vec3(0.0, 1.0, 0.0));
    for (int i = 0; i < BEDS; i++) {
        if (looks[i].w == 0.0) break;
        if (any(lessThan(vAt, places[i].xy)) || any(greaterThan(vAt, places[i].zw)) || inBed(places[i], vAt) <= 0.0) continue;
        first  = firsts[i];
        second = seconds[i];
        share  = looks[i].y;
        size   = looks[i].z;
        // where no grass is drawn any more it would only be a dark rim round the field
        below  = mix(1.0, looks[i].w, smoothstep(0.0, 1.5, inBed(places[i], vAt)) * (1.0 - smoothstep(60.0, 130.0, length(vRelPos))));
        int shape = int(looks[i].x);
        if (shape == SHORE) {
            float grown = smoothstep(0.25, 0.45, fromSand(places[i], vAt) + 0.25 * (noise(vAt / 0.35, 910) - 0.5));
            first  = mix(SAND, first, grown);
            second = mix(SAND * 0.93, second, grown);
            below  = mix(1.0, below, grown);
        }
        if (shape == POOL)   pool = 1.0 - smoothstep(0.97, 1.0, fromPool(places[i], vAt));
        if (shape == SHADED) lit *= dapples(vAt);
    }
    // crisp flecks, or from afar the colour of the whole
    float n     = 0.6 * noise(vAt / size, 911) + 0.4 * noise(vAt / size * 2.7, 912);
    float soft  = 0.03 + 0.5 * footprint / size;
    float fleck = mix(smoothstep(-soft, soft, n - (0.5 + 0.55 * (0.5 - share))), share, smoothstep(0.4, 1.6, footprint / size));
    vec3  colour = mix(first, second, fleck);

    sunReach = lit;
    vec3 shaded = sunAndSky(vec3(0.0, 1.0, 0.0), 1.0) * colour * below;
    if (pool > 0.0) {
        vec3  ray     = normalize(vRelPos);
        float fresnel = 0.05 + 0.95 * pow(1.0 - max(-ray.y, 0.0), 5.0);
        shaded = mix(shaded, mix(WATER, skyGradient(vec3(ray.x, abs(ray.y), ray.z), uTimeOfDay), 0.75 * fresnel + 0.06), pool);
    }
    float haze = smoothstep(350.0, 690.0, length(vRelPos.xz));
    writeFinished(vec4(mix(shaded, horizonColor(uTimeOfDay, vRelPos), haze), hideableLight(haze)));
}