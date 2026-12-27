// A picture between its pixels, by a curve through the nearest four by four (Catmull-Rom), which stays sharper than plain
// mixing.  Five reads, as the corners hardly count.  The texture has to be read with linear filtering.
vec3 alongCurve(sampler2D picture, vec2 at) {
    vec2 size = vec2(textureSize(picture, 0));
    vec2 p = at * size, middle = floor(p - 0.5) + 0.5, f = p - middle;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w  = w1 + w2;
    vec2 a = (middle - 1.0) / size, b = (middle + w2 / w) / size, c = (middle + 2.0) / size;
    vec4 sum = vec4(textureLod(picture, vec2(b.x, a.y), 0.0).rgb, 1.0) * (w.x  * w0.y)
             + vec4(textureLod(picture, vec2(a.x, b.y), 0.0).rgb, 1.0) * (w0.x * w.y)
             + vec4(textureLod(picture, b, 0.0).rgb, 1.0)              * (w.x  * w.y)
             + vec4(textureLod(picture, vec2(c.x, b.y), 0.0).rgb, 1.0) * (w3.x * w.y)
             + vec4(textureLod(picture, vec2(b.x, c.y), 0.0).rgb, 1.0) * (w.x  * w3.y);
    return max(sum.rgb / sum.a, 0.0);
}
