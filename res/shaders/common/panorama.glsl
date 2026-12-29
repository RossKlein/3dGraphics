// What stands around the water near the camera, whether it is on the screen or not: pictures in all directions, each from one place over it, see
// Panorama.  For where common/mirrored.glsl does not know.  Needs common/frame.glsl.

layout(binding = 20) uniform samplerCubeArray panoramaLight;       // in the fourth channel how much is hidden by it, which its colour is multiplied with
layout(binding = 21) uniform samplerCubeArray panoramaDistance;    // metres from the place that it is seen from
layout(binding = 22) uniform usampler2D       panoramaMap;         // the number of the nearest picture and 1, or 0 for none
layout(binding = 23) uniform sampler2D        panoramaPictures;    // a column to each: xz: its place from the middle of the map, y: above the sea,
                                                                   // w: 0 to 1: how much it has taken over; below that its layer and that of the one before, or -1
layout(std140, binding = 6) uniform Panorama {
    vec4 uPanorama;    // xy: x and z of the middle of the map, camera-relative; z: 0 if there are no pictures
};

const vec2  PANORAMA_REACH  = vec2(160.0, 220.0);    // metres from its place over which it fades out: out there no trees are seen in the water
const vec2  PANORAMA_FAR    = vec2(320.0, 410.0);    // and from the camera
const float PANORAMA_MAP    = 16.0;                  // metres between the places of the map
const float PANORAMA_BLEND  = 28.0;                  // metres over which one picture turns into the next
const float PANORAMA_BRIGHT = 2.0;                   // what 1 stands for in it, as panorama/write.glsl has it
const int   PANORAMA_STEPS  = 16;                    // along a ray, each longer than the last
const int   PANORAMA_HALVES = 5;
const vec2  PANORAMA_METRES = vec2(0.5, 400.0);      // of the first and the last of them
const vec2  PANORAMA_THICK  = vec2(1.5, 0.08);       // metres that things are taken to be thick, and more for each metre that they are away
const vec2  PANORAMA_GUESS  = vec2(35.0, 90.0);      // metres from its place over which what a ray passes behind is no longer taken to be met
const float PANORAMA_BLUR   = 0.5;                   // how much ripples blur it
const float PANORAMA_SOFTEST = 4.0;                  // the last of its levels

struct Around {
    vec4  light;    // of what the ray meets, multiplied with the fourth: how much of the sky that hides
    float known;    // 0 to 1
};

// from: a place on the water, camera-relative; to: a unit vector; rough: as mirroredAt has it; begin: 0 to 1, where in each step it looks.
Around panoramaAt(vec3 from, vec3 to, float rough, float begin) {
    Around a = Around(vec4(0.0), 0.0);
    if (uPanorama.z <= 0.0) return a;
    // Each pixel goes by the picture of a place somewhere around it, so that one turns into the next.
    vec3  chance = fract(begin * vec3(7.0, 13.0, 29.0) + vec3(0.5, 0.25, 0.75));
    vec2  size   = vec2(textureSize(panoramaMap, 0));
    ivec2 cell   = ivec2(floor((from.xz - uPanorama.xy + (chance.xy - 0.5) * PANORAMA_BLEND) / PANORAMA_MAP + 0.5 * size));
    if (any(lessThan(cell, ivec2(0))) || any(greaterThanEqual(cell, ivec2(size)))) return a;
    int   number = int(texelFetch(panoramaMap, cell, 0).r) - 1;
    if (number < 0) return a;
    vec4  place  = texelFetch(panoramaPictures, ivec2(number, 0), 0);
    vec2  layers = texelFetch(panoramaPictures, ivec2(number, 1), 0).xy;
    float which  = chance.z < place.w ? layers.x : layers.y;
    if (which < 0.0) return a;
    vec3  start  = from - vec3(uPanorama.x + place.x, place.y - uCameraPos.y, uPanorama.y + place.z);
    a.known = (1.0 - smoothstep(PANORAMA_REACH.x, PANORAMA_REACH.y, length(start))) * (1.0 - smoothstep(PANORAMA_FAR.x, PANORAMA_FAR.y, length(from)));
    if (a.known <= 0.0) return a;

    float done = 0.0;
    vec3  met  = start + to * PANORAMA_METRES.y;
    bool  behind = false, hit = false;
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
                hit = true;
                break;
            }
        }
        behind = now;
        done   = t;
    }
    float texels = PANORAMA_BLUR * sqrt(rough) * float(textureSize(panoramaLight, 0).x) * 0.64;    // to a radian
    a.light = textureLod(panoramaLight, vec4(met, which), min(log2(1.0 + texels), PANORAMA_SOFTEST));
    a.light.rgb *= PANORAMA_BRIGHT;
    // Hidden from the place to the end.  Close to it the same trees hide the sky, but from further off the ray goes past them.
    if (!hit && behind) a.light *= 1.0 - smoothstep(PANORAMA_GUESS.x, PANORAMA_GUESS.y, length(start));
    return a;
}
