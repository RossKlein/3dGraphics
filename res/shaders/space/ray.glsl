// Which way a pixel looks.  Needs common/frame.glsl and uv, 0 to 1 over the picture.

// zoom: how many times larger everything is seen, from the middle of the picture on.
vec3 rayAt(vec2 uv, float zoom) {
    // The frame may be drawn shifted by a part of a pixel, see TemporalBlend.
    vec2 ndc = (uv * 2.0 - 1.0 + uProjection[2].xy) / zoom;
    return normalize(transpose(mat3(uView)) * vec3(ndc / vec2(uProjection[0][0], uProjection[1][1]), -1.0));
}
vec3 rayAt(vec2 uv) { return rayAt(uv, 1.0); }

// Radians that a pixel is across, in the middle of the picture.
float pixelWide(vec2 uv) { return 2.0 * fwidth(uv.y) / uProjection[1][1]; }

// From real light to a picture's colours, see bloom/shrink.glsl.
vec3 encoded(vec3 light) { return pow(light, vec3(1.0 / 2.2)); }
