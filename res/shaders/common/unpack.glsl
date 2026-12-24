// The packed word of a rock vertex, attribute 1: x and y are the normal in signed octahedral coordinates, z is how
// broken the surface is there, 0 to 1. Packed by RockVertices.
// Attribute 2 is the broad normal, the same way: the mean of all faces that meet at the vertex.

vec3 unpackNormal(vec4 word) {
    vec2 e = word.xy;
    vec3 n = vec3(e, 1.0 - abs(e.x) - abs(e.y));
    // the lower half of the octahedron is folded out over the corners of the square
    if (n.z < 0.0) n.xy = (1.0 - abs(n.yx)) * mix(vec2(-1.0), vec2(1.0), greaterThanEqual(n.xy, vec2(0.0)));
    return normalize(n);
}

float unpackBroken(vec4 word) {
    return clamp(word.z, 0.0, 1.0);
}
