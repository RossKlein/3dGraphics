// Colour of the atmosphere over the day, shared so that distance haze blends
// into the sky.  tod: 0=midnight  0.25=dawn  0.5=noon  0.75=dusk
#include "common/frame.glsl"

// How high the sun stands at a time of day: 1 at noon, 0 as it rises and sets.  0.26 is an hour before it sets, 0.5 two.
float sunHeight(float tod) { return -cos(6.2831853 * tod); }

const float DAY_BELOW  = 0.26;     // sun's height under which the sky starts to redden
const float RED_MOST   = -0.05;    // and at which it is reddest, just after sunset
const float NIGHT_FROM = -0.30;    // and under which it is night

// Weights of the day (x), dawn/dusk (y) and night (z) palettes, which add up to 1.
vec3 skyFactors(float tod) {
    float height = sunHeight(tod);
    float dayF   = smoothstep(RED_MOST, DAY_BELOW, height);
    float nightF = 1.0 - smoothstep(NIGHT_FROM, RED_MOST, height);
    return vec3(dayF, 1.0 - dayF - nightF, nightF);
}

// The sky at the horizon towards ray, which need not be a unit vector.
vec3 horizonColor(float tod, vec3 ray) {
    vec3 horDay   = vec3(0.65, 0.85, 1.00);
    vec3 horDusk  = vec3(1.00, 0.47, 0.13);    // on the sun's side
    vec3 horAway  = vec3(0.50, 0.38, 0.46);    // and on the other
    vec3 horNight = vec3(0.03, 0.03, 0.08);

    float sunward = 0.5 + 0.5 * dot(ray.xz, uSunDir.xz) / max(length(ray.xz) * length(uSunDir.xz), 1e-4);
    vec3 f = skyFactors(tod);
    vec3 clear = horDay * f.x + mix(horAway, horDusk, sunward * sunward) * f.y + horNight * f.z;
    // Under a grey sky there is little blue and red left.
    float grey = 0.8 * uWind.w * smoothstep(0.55, 1.0, uClouds.x);
    return mix(clear, vec3(0.66, 0.70, 0.74) * f.x + vec3(0.38, 0.36, 0.40) * f.y + horNight * f.z, grey);
}

// The sky without the sun.  ray is a unit vector in world space.
vec3 skyGradient(vec3 ray, float tod) {
    vec3 f = skyFactors(tod);

    vec3 zenDay   = vec3(0.06, 0.28, 0.80);
    vec3 zenDusk  = vec3(0.11, 0.13, 0.32);
    vec3 zenNight = vec3(0.01, 0.01, 0.05);

    vec3 zenith  = zenDay * f.x + zenDusk * f.y + zenNight * f.z;
    vec3 horizon = horizonColor(tod, ray);

    // Below the horizon: clamp y to 0, so mix() outputs the pure horizon colour.
    // This lets the terrain's depth haze blend seamlessly into the sky background
    // instead of cutting to a hard ground colour.
    // The red of dusk keeps closer to the horizon than the paleness of day.
    float h = 1.0 - pow(1.0 - clamp(ray.y, 0.0, 1.0), 1.0 + 1.2 * f.y);
    return mix(horizon, zenith, h);
}
