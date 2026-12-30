// Looks up a map of all directions, as of a globe or the sky.

// at: how much of the way round, which may be any number, and how much of the way down from the pole.
// finer: below 1 it is as sharp as if it were seen from closer by, and flickers more.
vec3 allRound(sampler2D map, vec2 at, float finer) {
    // Where the two ends of the map meet, the first jumps.  Half a turn on it does not.
    float other = fract(at.x + 0.5);
    vec2  dx = dFdx(at), dy = dFdy(at), turned = vec2(dFdx(other), dFdy(other));
    if (abs(turned.x) < abs(dx.x)) dx.x = turned.x;
    if (abs(turned.y) < abs(dy.x)) dy.x = turned.y;
    return textureGrad(map, at, dx * finer, dy * finer).rgb;
}