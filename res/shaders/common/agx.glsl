// AgX, the way Troy Sobotka's film-like picture is made of light: brightness is pressed together evenly over 16.5
// doublings, and the brighter a colour gets the paler, as on film, instead of being cut off into gaudy patches.
// The matrices and the curve are those of three.js and Filament, after Benjamin Wrensch's short version of it.

// From the colours of an ordinary screen to those of a wide one, in which AgX works, and back.  All by
// columns; the rows of each add up to 1, or grey would not stay grey.
const mat3 TO_WIDE   = mat3(0.6274, 0.0691, 0.0164,   0.3293, 0.9195, 0.0880,   0.0433, 0.0113, 0.8956);
const mat3 FROM_WIDE = mat3(1.6605, -0.1246, -0.0182,   -0.5876, 1.1329, -0.1006,   -0.0728, -0.0083, 1.1187);

// Mixes the channels a little, which is what makes bright colours go pale, and most of the way back.
const mat3 AGX_INSET = mat3(
    0.856627153315983,  0.137318972929847, 0.11189821299995,
    0.0951212405381588, 0.761241990602591, 0.0767994186031903,
    0.0482516061458583, 0.101439036467562, 0.811302368396859);
const mat3 AGX_OUTSET = mat3(
     1.1271005818144368,   -0.1413297634984383,   -0.14132976349843826,
    -0.11060664309660323,   1.157823702216272,    -0.11060664309660294,
    -0.016493938717834573, -0.016493938717834257,  1.2519364065950405);

// The darkest and the brightest light that is told apart, as logarithms to base 2: 10 doublings under middle grey, 6.5 over.
const float AGX_DARKEST = -12.47393, AGX_BRIGHTEST = 4.026069;

// Film's S-shaped curve, by a polynomial.
vec3 agxCurve(vec3 x) {
    vec3 x2 = x * x, x4 = x2 * x2;
    return 15.5 * x4 * x2 - 40.14 * x4 * x + 31.96 * x4 - 6.868 * x2 * x + 0.4298 * x2 + 0.1191 * x - 0.00232;
}

// Dark parts have a contrast and a saturation of their own, or they would turn black and gaudy long before bright ones look right.
const vec2 AGX_DARK = vec2(0.05, 0.50);    // brightness of the finished picture up to which only those count, and from which on they do not

// AgX shows white as a light grey, to have room for light far beyond it, and what is nearly as bright as almost the same grey.
// This spreads the brightest of its picture up to white again: strength 0 leaves it, 0.7 is about the most before the very top gets flat.
const vec2 AGX_BRIGHT = vec2(0.60, 0.85);    // brightness of its picture from which on that begins, and is full

vec3 agxHighlights(vec3 colour, float strength) {
    float grey   = dot(colour, vec3(0.2126, 0.7152, 0.0722));
    float wanted = grey + (1.0 - grey) * strength * smoothstep(AGX_BRIGHT.x, AGX_BRIGHT.y, grey);
    colour *= wanted / max(grey, 1e-4);
    // Only as much paler as it has to be for no channel to go past white.
    float most = max(colour.r, max(colour.g, colour.b));
    return most > 1.0 ? mix(vec3(wanted), colour, (1.0 - wanted) / (most - wanted)) : colour;
}

// The colour to show for a light, both as a screen of gamma 2.2 has them.  The light may be brighter than 1.  Contrast is an
// exponent and saturation a factor, for both of which 1 is AgX as it is.
vec3 agx(vec3 light, float contrast, float darkContrast, float saturation, float darkSaturation) {
    vec3 c = AGX_INSET * (TO_WIDE * pow(max(light, 0.0), vec3(2.2)));
    c = agxCurve(clamp((log2(max(c, 1e-10)) - AGX_DARKEST) / (AGX_BRIGHTEST - AGX_DARKEST), 0.0, 1.0));
    c = max(c, 0.0);
    c = pow(c, mix(vec3(darkContrast), vec3(contrast), smoothstep(vec3(AGX_DARK.x), vec3(AGX_DARK.y), c)));
    float grey = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = max(mix(vec3(grey), c, mix(darkSaturation, saturation, smoothstep(AGX_DARK.x, AGX_DARK.y, grey))), 0.0);
    c = FROM_WIDE * pow(max(AGX_OUTSET * c, 0.0), vec3(2.2));
    return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2));
}