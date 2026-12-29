// How waxy leaves shine: they mirror the sun as a soft spot and the sky as a sheen, most where one looks along them.
// Needs common/atmosphere.glsl and common/light.glsl, whose sunReach and aroundReach have to be set.

// ---- Tuning ---------------------------------------------------------------
const float GLOSS_SUN    = 1.6;                  // times the mirrored sun: the simplest one to change
const float GLOSS_SKY    = 1.0;                  // and the mirrored sky
const float GLOSS_FACING = 0.04;                 // share of the light that is mirrored looking straight at a leaf; along it all of it is
const vec2  GLOSS_ROUGH  = vec2(0.24, 0.60);     // how soft it is near by and far away, where a pixel has many leaves and sharp spots would flicker
const vec2  GLOSS_FAR    = vec2(0.01, 0.12);     // metres to a pixel over which it goes from the one to the other
const float GLOSS_MOST   = 1.5;                  // brightest that the spot gets, as real light
const float GLOSS_SHADED = 0.25;                 // of the sky, what is left to mirror in the shade, where other leaves hide it
// ---------------------------------------------------------------------------

// What is added to the light that comes from a leaf, as real light and not encoded.  rel is where it is from the camera, n its normal, covers
// how many metres a pixel does.
vec3 glossOf(vec3 rel, vec3 n, float covers) {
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
        float mirrors = GLOSS_FACING + (1.0 - GLOSS_FACING) * pow(1.0 - max(dot(to, half_), 0.0), 5.0);
        float hides   = lit * sqrt(seen * seen * (1.0 - a2) + a2) + seen * sqrt(lit * lit * (1.0 - a2) + a2);
        float spot    = a2 / (d * d) * mirrors * 0.5 / hides * lit;
        shine += uSunColor * min(GLOSS_SUN * SUN_STRENGTH * spot * sun, GLOSS_MOST);
    }

    vec3  mirrored = reflect(-to, n);
    float mirrors  = GLOSS_FACING + (max(1.0 - rough, GLOSS_FACING) - GLOSS_FACING) * pow(1.0 - seen, 5.0);
    // From below come other leaves and the ground, which are dark.
    float open     = smoothstep(-0.2, 0.5, mirrored.y) * aroundReach * mix(GLOSS_SHADED, 1.0, sunReach);
    return shine + pow(skyGradient(mirrored, uTimeOfDay), vec3(1.0 / LIGHT_ENCODE)) * (GLOSS_SKY * mirrors * open);
}
