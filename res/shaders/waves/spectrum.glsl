#version 460 core

// How strong each wave of the open sea is and where it is in its swing, for waves/fft.glsl to add them all up.
// Defines supplied by WaveShader: SIDE, WAVE_BANDS and TURN.
//
// The strengths are those measured at sea for a wind that has blown over FETCH (JONSWAP, spread out by Hasselmann), and a swell.

layout(local_size_x = 8, local_size_y = 8) in;

// Two real fields to each pair of channels, as the real and the imaginary part.
layout(binding = 0, rgba32f) writeonly uniform image2DArray one;    // sideways x and height, sideways z and how much that changes over x
layout(binding = 1, rgba32f) writeonly uniform image2DArray two;    // slope in x and z, how much the sideways ways change over their own

layout(location = 0) uniform float seconds;    // 0 to TURN, after which all begins again
layout(location = 1) uniform vec3  wind;       // xy: where it blows to, z: metres a second

const vec4  BANDS[] = WAVE_BANDS;       // metres across the tile, and radians a metre from which and up to which it has waves
const float PI      = 3.14159265;
const float GRAVITY = 9.81;
const float FETCH   = 750000.0;         // metres.  Waves get higher and longer alike, so as steep as before, if this grows as the square of the wind does
const float PEAKED  = 3.3;
const float HIGHER  = 1.30;             // times the height that was measured
const float FINEST  = 0.012;            // metres, about which waves are smoothed away
const float SWELL   = 0.60;             // metres of swell, as its root mean square: a quarter of its height from trough to crest
const float SWELL_LONG  = 430.0;        // metres from crest to crest
const vec2  SWELL_WAY   = vec2(0.62, 0.78);
const float SWELL_TIGHT = 30.0;         // how much it keeps to that

// Two normal random numbers, the same for a wave on every run.
vec2 gauss(ivec2 wave, int layer) {
    uvec3 v = uvec3(wave + 512, layer + 7) * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x;
    vec2 u = (vec2(v.xy >> 8u) + 0.5) / 16777216.0;
    return sqrt(-2.0 * log(u.x)) * vec2(cos(2.0 * PI * u.y), sin(2.0 * PI * u.y));
}

// How much of the waves goes towards an angle from where they mostly go to, of which part is the cosine: 1 all round.
float spread(float part, float s) {
    float s2 = s * s, s3 = s2 * s, s4 = s2 * s2;
    float whole = s < 5.0 ? -0.000564 * s4 + 0.00776 * s3 - 0.044 * s2 + 0.192 * s + 0.163
                          : -4.80e-08 * s4 + 1.07e-05 * s3 - 9.53e-04 * s2 + 5.90e-02 * s + 0.393;
    return whole * pow(max(0.5 + 0.5 * part, 1e-6), s);
}

// Square metres of height, for each square radian a metre around k.
float strength(vec2 k) {
    float len   = length(k), speed = max(wind.z, 1.0);
    float swing = sqrt(GRAVITY * len);
    float peak  = 22.0 * pow(GRAVITY * GRAVITY / (speed * FETCH), 1.0 / 3.0);
    float alpha = 0.076 * pow(speed * speed / (FETCH * GRAVITY), 0.22);
    float width = swing <= peak ? 0.07 : 0.09;
    float near  = (swing - peak) / (width * peak);
    float ratio = peak / swing;
    float all   = alpha * GRAVITY * GRAVITY / pow(swing, 5.0) * exp(-1.25 * ratio * ratio * ratio * ratio)
                * pow(PEAKED, exp(-0.5 * near * near));
    float s     = min(swing <= peak ? 6.97 * pow(swing / peak, 4.06)
                                    : 9.77 * pow(swing / peak, -2.33 - 1.45 * (speed * peak / GRAVITY - 1.17)), 90.0);
    float waves = all * spread(dot(k, wind.xy) / len, s) * (0.5 * sqrt(GRAVITY / len)) / len;

    float kp   = 2.0 * PI / SWELL_LONG, wide = 0.22 * kp, off = (len - kp) / wide;
    float swell = SWELL * SWELL * exp(-0.5 * off * off) / (wide * sqrt(2.0 * PI)) / len * spread(dot(k, normalize(SWELL_WAY)) / len, SWELL_TIGHT);
    return (HIGHER * HIGHER * waves + swell) * exp(-len * len * FINEST * FINEST);
}

vec2 times(vec2 a, vec2 b) { return vec2(a.x * b.x - a.y * b.y, a.x * b.y + a.y * b.x); }
vec2 byI(vec2 a) { return vec2(-a.y, a.x); }

void main() {
    ivec3 at   = ivec3(gl_GlobalInvocationID);
    ivec2 wave = at.xy - SIDE * ivec2(greaterThanEqual(at.xy, ivec2(SIDE / 2)));
    float apart = 2.0 * PI / BANDS[at.z].x;
    vec2  k    = vec2(wave) * apart;
    float len  = length(k);
    if (len < max(BANDS[at.z].y, 1e-6) || len >= BANDS[at.z].z || any(equal(wave, ivec2(-SIDE / 2)))) {
        imageStore(one, at, vec4(0.0));
        imageStore(two, at, vec4(0.0));
        return;
    }
    // Whole swings in TURN, so that it can begin again without a jump
    float step_ = 2.0 * PI / TURN;
    float phase = floor(sqrt(GRAVITY * len) / step_ + 0.5) * step_ * seconds;
    vec2  swung = vec2(cos(phase), -sin(phase));
    vec2  with  = gauss( wave, at.z) * 0.5 * apart * sqrt(strength( k));
    vec2  back  = gauss(-wave, at.z) * 0.5 * apart * sqrt(strength(-k));
    vec2  h     = times(with, swung) + times(vec2(back.x, -back.y), vec2(swung.x, -swung.y));

    vec2 ih = byI(h), to = k / len;
    imageStore(one, at, vec4(ih * to.x + byI(h), ih * to.y + byI(-h * k.x * to.y)));
    imageStore(two, at, vec4(ih * k.x + byI(ih * k.y), -h * k.x * to.x + byI(-h * k.y * to.y)));
}
