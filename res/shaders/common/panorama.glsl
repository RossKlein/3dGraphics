// What stands around the water next to the camera, whether it is on the screen or not: seen from one place over it in all directions, see
// Panorama.  For where common/mirrored.glsl does not know.  Needs common/frame.glsl.

layout(binding = 20) uniform samplerCubeArray panoramaLight;       // in the fourth channel how much is hidden by it, which its colour is multiplied with
layout(binding = 21) uniform samplerCubeArray panoramaDistance;    // metres from the place that it is seen from
layout(std140, binding = 6) uniform Panorama {
    vec4 uPanoramaLatest;    // xyz: the place that it is seen from, camera-relative; w: 0 to 1: how much it counts
    vec4 uPanoramaOlder;     // the same of the one before
    vec4 uPanoramaMore;      // x: which of the two is the latest, y: 0 to 1: how much it has taken over
};

const vec2  PANORAMA_REACH  = vec2(50.0, 80.0);    // metres from its place over which it fades out: further off too much is hidden from there
const int   PANORAMA_STEPS  = 16;                  // along a ray, each longer than the last
const int   PANORAMA_HALVES = 5;
const vec2  PANORAMA_METRES = vec2(0.5, 400.0);    // of the first and the last of them
const vec2  PANORAMA_THICK  = vec2(1.5, 0.08);     // metres that things are taken to be thick, and more for each metre that they are away
const float PANORAMA_BLUR   = 0.5;                 // how much ripples blur it
const float PANORAMA_SOFTEST = 4.0;                // the last of its levels

struct Around {
    vec4  light;    // of what the ray meets, multiplied with the fourth: how much of the sky that hides
    float known;    // 0 to 1
};

// from: a place on the water, camera-relative; to: a unit vector; rough: as mirroredAt has it; begin: 0 to 1, where in each step it looks.
Around panoramaAt(vec3 from, vec3 to, float rough, float begin) {
    // Each pixel has one of the two, more and more of them the latest.
    bool  latest = fract(begin * 7.0 + 0.5) < uPanoramaMore.y;
    vec4  place  = latest ? uPanoramaLatest : uPanoramaOlder;
    float which  = latest ? uPanoramaMore.x : 1.0 - uPanoramaMore.x;
    vec3  start  = from - place.xyz;
    Around a = Around(vec4(0.0), place.w * (1.0 - smoothstep(PANORAMA_REACH.x, PANORAMA_REACH.y, length(start))));
    if (a.known <= 0.0) return a;

    float done = 0.0;
    vec3  met  = start + to * PANORAMA_METRES.y;
    bool  behind = false;
    for (int i = 0; i < PANORAMA_STEPS; i++) {
        float t = PANORAMA_METRES.x * pow(PANORAMA_METRES.y / PANORAMA_METRES.x, (float(i) + begin) / float(PANORAMA_STEPS));
        vec3  p = start + to * t;
        bool  now = length(p) > textureLod(panoramaDistance, vec4(p, which), 0.0).r;
        if (now && !behind) {
            float outside = done, inside = t;
            for (int j = 0; j < PANORAMA_HALVES; j++) {
                float middle = 0.5 * (outside + inside);
                p = start + to * middle;
                if (length(p) > textureLod(panoramaDistance, vec4(p, which), 0.0).r) inside = middle; else outside = middle;
            }
            p = start + to * inside;
            float there = textureLod(panoramaDistance, vec4(p, which), 0.0).r;
            // Further behind it goes past, hidden from the place.
            if (length(p) - there < PANORAMA_THICK.x + PANORAMA_THICK.y * there) {
                met = p;
                break;
            }
        }
        behind = now;
        done   = t;
    }
    float texels = PANORAMA_BLUR * sqrt(rough) * float(textureSize(panoramaLight, 0).x) * 0.64;    // to a radian
    a.light = textureLod(panoramaLight, vec4(met, which), min(log2(1.0 + texels), PANORAMA_SOFTEST));
    return a;
}
