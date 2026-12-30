// The beds of the gallery, which its grass and the ground below it have in common.  Needs grass/noise.glsl.

// As GrassGallery.Shape has them.
const int WHOLE = 0, SHORE = 1, POOL = 2, STANDS = 3, SHADED = 4, SINGLE = 5;

// Metres inside a bed, with an edge that winds.
float inBed(vec4 bed, vec2 at) {
    vec2 in_ = min(at - bed.xy, bed.zw - at);
    return min(in_.x, in_.y) + 1.1 * (noise(at / 1.7, 900) - 0.5) - 0.3;
}

// 0 in the middle of the pool to 1 at its edge and on.
float fromPool(vec4 bed, vec2 at) {
    vec2 middle = 0.5 * (bed.xy + bed.zw);
    return length((at - middle) / vec2(3.8, 7.5)) + 0.22 * (noise(at / 2.6, 901) - 0.5);
}

// 0 on the sand to 1 where grass is dense.
float fromSand(vec4 bed, vec2 at) {
    return smoothstep(0.08, 0.45, (bed.w - at.y) / (bed.w - bed.y) + 0.30 * (noise(at / 3.1, 902) - 0.5));
}

// How much sun comes through leaves that are not there.
float dapples(vec2 at) {
    return 0.10 + 0.90 * smoothstep(0.52, 0.68, 0.65 * noise(at / 1.5, 903) + 0.35 * noise(at / 0.6, 904));
}