// The waves of the open sea, as the shaders in waves/ make them.  Needs common/frame.glsl and common/water.glsl.
// Defines supplied by SeaShader: SIDE and WAVE_BANDS.

// Four sizes of tile that repeat, a layer to each.
layout(binding = 12) uniform sampler2DArray waveShifts;    // metres that the water is moved in x, y and z
layout(binding = 13) uniform sampler2DArray waveSlopes;    // xy: slope, z: its square, w: how far crests are or lately were squeezed, 1 where they fold over

const vec4  WAVE_BANDS_[] = WAVE_BANDS;    // x: metres across the tile
// Metres of water under which waves of each size are as high as in the open, and what is left of them at the shore.
const vec4  FULL_HEIGHT_DEPTH  = vec4(34.0, 12.0, 2.5, 0.6);
const vec4  LEFT_AT_SHORE = vec4(0.03, 0.06, 0.15, 0.40);
// Gusts: metres across, how fast they go with the clouds, and how strong each size of wave is where there is least and most wind.
const vec2  GUSTS     = vec2(1400.0, 370.0);
const float GUST_GOES = 0.45;
const vec4  GUST_LEAST = vec4(0.95, 0.80, 0.55, 0.45), GUST_MOST = vec4(1.05, 1.15, 1.30, 1.40);

// How rough the sea is, 0 to 1: patches, metres across, how rough they are at most, and what high land adds.  And times how high the waves of
// the open sea are where it is calmest and roughest; those at the shore have their own, see HEIGHT_ROUGH_COAST.
const vec2  ROUGH_PATCH_SIZE     = vec2(5200.0, 1900.0);
const float ROUGH_PATCH_MOST = 0.65;
const float ROUGH_BY_HIGH_LAND  = 0.60;
const vec2  OPEN_SEA_HEIGHT   = vec2(0.90, 2.00);
const float SIDEWAYS_MOST    = 1.20;    // times so much, waves are moved sideways at most: more, and they would fold over all along

float waveTile(int size) { return WAVE_BANDS_[size].x; }

// Where in a tile a place is, before the waves have moved it.  rest is relative to the camera.
vec2 waveAt(vec2 rest, int size) {
    float tile = waveTile(size);
    return (mod(uCameraPos.xz, tile) + rest) / tile;
}

// 0 to 1.  land is so too, see RoughPass.  share is how near the shore it is, see Coast: there it is only rough by high land, and flat coasts are calm.
float roughness(vec2 rest, float land, float share) {
    float patch_ = 0.62 * noise(rest, ROUGH_PATCH_SIZE.x, 91u).x + 0.38 * noise(rest, ROUGH_PATCH_SIZE.y, 92u).x;
    patch_ = smoothstep(0.25, 0.75, patch_);
    return mix(min(ROUGH_PATCH_MOST * patch_ + ROUGH_BY_HIGH_LAND * land, 1.0), land * mix(ROUGH_BY_HIGH_LAND, 1.0, patch_), share);
}

// How strong waves of each size are over this much water.
vec4 waveStrength(vec2 rest, float depth, float rough) {
    vec4  shore = mix(LEFT_AT_SHORE, vec4(1.0), smoothstep(vec4(0.0), FULL_HEIGHT_DEPTH, vec4(depth)));
    vec2  at    = rest - GUST_GOES * uDrift;
    float gust  = 0.6 * noise(at, GUSTS.x, 71u).x + 0.4 * noise(at, GUSTS.y, 72u).x;
    return mix(OPEN_SEA_HEIGHT.x, OPEN_SEA_HEIGHT.y, rough) * shore * mix(GUST_LEAST, GUST_MOST, smoothstep(0.25, 0.75, gust));
}
