// How waxy leaves shine: they mirror the sun as a soft spot and the sky as a sheen, most where one looks along them.
// Needs common/atmosphere.glsl and common/light.glsl, whose sunReach and aroundReach have to be set.

// ---- Tuning ---------------------------------------------------------------
const float GLOSS_SUN    = 1.6;                  // times the mirrored sun: the simplest one to change
const float GLOSS_MIDDAY = 2.5;                  // times all of the shine while the sun is high: 1 is the same all day
const vec2  GLOSS_HIGH   = vec2(0.35, 0.75);     // sine of the sun's height over which that comes in: below the first, sundown stays as it is
const float GLOSS_SKY    = 0.7;                  // and the mirrored sky
const float GLOSS_FACING = 0.04;                 // share of the light that is mirrored looking straight at a leaf
const float GLOSS_ALONG  = 0.35;                 // and looking along it: more and whole branches turn into flat grey sheets
const float GLOSS_PALE   = 0.5;                  // how much of its blue the mirrored sky loses: 0 none, and leaves in the shade look blue
const vec2  GLOSS_OPEN   = vec2(0.05, 0.35);     // brightness of a leaf's own colour over which it begins to shine: gaps and the inside of crowns are darker
const vec2  GLOSS_ROUGH  = vec2(0.24, 0.60);     // how soft it is near by and far away, where a pixel has many leaves and sharp spots would flicker
const vec2  GLOSS_FAR    = vec2(0.01, 0.12);     // metres to a pixel over which it goes from the one to the other
const float GLOSS_MOST   = 0.5;                  // brightest that the spot gets, as real light
const float GLOSS_SHADED = 0.08;                 // of the sky, what is left to mirror in the shade and turned from the sun, where other leaves hide it
// ---------------------------------------------------------------------------

// What is added to the light that comes from a leaf, as real light and not encoded.  rel is where it is from the camera, n its normal, covers
// how many metres a pixel does.  colour is that of the leaf, in which its place in the crown is painted.
vec3 glossOf(vec3 rel, vec3 n, float covers, vec3 colour) {
    vec3  to = -normalize(rel);
    // Both sides of a leaf shine.
    if (dot(n, to) < 0.0) n = -n;
    float seen  = max(dot(n, to), 0.05), lit = dot(n, uSunDir);
    float rough = mix(GLOSS_ROUGH.x, GLOSS_ROUGH.y, smoothstep(GLOSS_FAR.x, GLOSS_FAR.y, covers));
    vec3  shine = vec3(0.0);

    float sun = sunReach * sunUp();
    if (lit > 0.0 && sun > 0.0) {
        // The usual way ("GGX"), times pi as sunAndSky leaves that out as well.
        vec3  half_ = normalize(to + uSunDir);
        float a2 = rough * rough, up = max(dot(n, half_), 0.0), d = up * up * (a2 - 1.0) + 1.0;
        float mirrors = mix(GLOSS_FACING, GLOSS_ALONG, pow(1.0 - max(dot(to, half_), 0.0), 5.0));
        float hides   = lit * sqrt(seen * seen * (1.0 - a2) + a2) + seen * sqrt(lit * lit * (1.0 - a2) + a2);
        float spot    = a2 / (d * d) * mirrors * 0.5 / hides * lit;
        shine += uSunColor * min(GLOSS_SUN * SUN_STRENGTH * spot * sun, GLOSS_MOST);
    }

    vec3  mirrored = reflect(-to, n);
    float mirrors  = mix(GLOSS_FACING, GLOSS_ALONG, pow(1.0 - seen, 5.0));
    // From below come other leaves and the ground, which are dark.
    float open     = smoothstep(-0.2, 0.5, mirrored.y) * aroundReach * mix(GLOSS_SHADED, 1.0, sunReach * smoothstep(-0.3, 0.3, lit));
    const vec3 BRIGHT = vec3(0.30, 0.59, 0.11);
    vec3  sky      = pow(skyGradient(mirrored, uTimeOfDay), vec3(1.0 / LIGHT_ENCODE));
    shine += mix(sky, vec3(dot(sky, BRIGHT)), GLOSS_PALE) * (GLOSS_SKY * mirrors * open);
    shine *= mix(1.0, GLOSS_MIDDAY, smoothstep(GLOSS_HIGH.x, GLOSS_HIGH.y, uSunDir.y));
    return shine * smoothstep(GLOSS_OPEN.x, GLOSS_OPEN.y, dot(colour, BRIGHT));
}
