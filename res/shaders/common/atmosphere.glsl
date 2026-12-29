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

// ---- Haze ----
// There are two kinds.  Haze hides all colours alike, from uHazeStart on, and with it where the land ends.  Before that the clear air itself
// begins to show, most in blue and least in red, so that hills turn blue the further off they are.
const float AIR_FROM  = 150.0;                      // metres off at which it begins
const float AIR_THICK = 0.00013;                    // share of the light lost on a metre: the simplest one to change
const vec3  AIR_TINT  = vec3(0.30, 0.75, 2.00);     // times that for red, green and blue: all alike and it is pale and not blue
const float AIR_DEEP  = 1500.0;                     // metres up at which there is a third of it left, so that there is less over the land seen from high up

// 0 to 1 for red, green and blue: how much of something so many metres off is hidden.
vec3 hazeOver(float metres) {
    float haze = pow(max(metres - uHazeStart, 0.0) * uHazeDensity, uHazeBend);
    // None in worlds without haze, nor under water, which has a colour of its own.
    if (uHazeDensity <= 0.0 || uCameraPos.y <= 0.0) return vec3(1.0 - exp(-haze));
    // On the whole way down from the camera.
    float up  = uCameraPos.y / AIR_DEEP, thin = (1.0 - exp(-up)) / up;
    return 1.0 - exp(-haze - AIR_TINT * (AIR_THICK * thin * max(metres - AIR_FROM, 0.0)));
}

// ---- How deep the horizon lies ----
// It is where the haze has hidden the land and the sea.  From high up one looks down on that, so it lies below eye level.
const float HAZE_HIDES = 3.0;    // how thick the haze is there: 3 leaves 5 % of what is behind

// The sine of the angle by which it does.
float horizonDip() {
    float up = max(uCameraPos.y, 0.0), away = uHazeStart + pow(HAZE_HIDES, 1.0 / uHazeBend) / max(uHazeDensity, 1e-6);
    return up / length(vec2(up, away));
}

// ---- The wide glare around the sun, for the sky and for haze before it ----
// The sun has four looks by its height, which sky/fragment.glsl explains: noon, day, no streaks any more, low.
const vec2  LOOK_NOON  = vec2(0.85, 1.00);    // from where to where the first comes in: some 2 PM to noon
const vec2  LOOK_DAY   = vec2(0.35, 0.58);    // and the second: 4:40 PM to 3:40 PM
const vec2  LOOK_LOW   = vec2(0.06, 0.24);    // and the last goes out: 5:45 PM to 5 PM
const vec4  GLARE      = vec4(0.46, 0.56, 0.55, 0.50);    // how strong it is
const vec4  GLARE_SIZE = vec4(0.33, 0.42, 0.38, 0.30);    // and how wide, in radians
const float GLOW_BRIGHT = 2.4;    // added where light is strongest, close round the disc
const vec3  SUN_WHITE  = vec3(1.0, 0.985, 0.95);    // as it is in the sky, whatever tint its light has on the land

vec4 sunLook() {
    float height = sunHeight(uTimeOfDay);
    float noon   = smoothstep(LOOK_NOON.x, LOOK_NOON.y, height);
    float day    = smoothstep(LOOK_DAY.x, LOOK_DAY.y, height);
    float low    = 1.0 - smoothstep(LOOK_LOW.x, LOOK_LOW.y, height);
    return vec4(noon, day - noon, 1.0 - day - low, low);
}

// Whether there is a sun to be seen: it glows on for a little after it has set.
float sunShines() { return smoothstep(-0.10, 0.02, uSunDir.y); }

// Lays light over a colour so that it nears white, and goes beyond only where the light is strong.
vec3 withLight(vec3 colour, vec3 light) {
    light = clamp(light, 0.0, 1.0);
    return colour + max(1.0 - colour, 0.0) * light + GLOW_BRIGHT * light * light * light;
}

vec3 withGlare(vec3 colour, vec3 ray) {
    float shines = sunShines();
    if (shines <= 0.0) return colour;
    vec4  look = sunLook();
    float wide = acos(clamp(dot(ray, uSunDir), -1.0, 1.0));
    return withLight(colour, mix(SUN_WHITE, uSunColor, look.w) * (shines * dot(look, GLARE) * exp(-wide / dot(look, GLARE_SIZE))));
}

// ---- The sky ----

// The palest of the sky, which it has at the horizon, towards ray, which need not be a unit vector.
vec3 paleSky(float tod, vec3 ray) {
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

// The sky without the sun.  ray is a unit vector in world space, and dip how deep the horizon lies, 0 from sea level.
vec3 skyAbove(vec3 ray, float tod, float dip) {
    vec3 f = skyFactors(tod);

    vec3 zenDay   = vec3(0.06, 0.28, 0.80);
    vec3 zenDusk  = vec3(0.11, 0.13, 0.32);
    vec3 zenNight = vec3(0.01, 0.01, 0.05);

    vec3 zenith  = zenDay * f.x + zenDusk * f.y + zenNight * f.z;
    vec3 horizon = paleSky(tod, ray);

    // Below the horizon it is the pure horizon colour.
    // The red of dusk keeps closer to the horizon than the paleness of day.
    float up = clamp((ray.y + dip) / (1.0 + dip), 0.0, 1.0);
    return mix(horizon, zenith, 1.0 - pow(1.0 - up, 1.0 + 1.2 * f.y));
}

// The same as seen from sea level, for what mirrors it there.
vec3 skyGradient(vec3 ray, float tod) { return skyAbove(ray, tod, 0.0); }

// What haze towards ray, which need not be a unit vector, hides things with: the sky that is seen beside them, so that they run
// into it without a line.  What stands above eye level gets that of eye level, as haze lies low.
vec3 horizonColor(float tod, vec3 ray) {
    ray /= max(length(ray), 1e-4);
    return withGlare(skyAbove(vec3(ray.x, min(ray.y, 0.0), ray.z), tod, horizonDip()), ray);
}
