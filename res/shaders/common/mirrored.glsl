// What water mirrors of the land, rocks and trees, by going along the mirrored ray through the picture that is already drawn ("screen space
// reflections").  So it only finds what is in the picture itself; for the rest it says that it does not know.
// Needs common/frame.glsl, and before it uSceneDepth, the depth of the solid world.

layout(binding = 19) uniform sampler2D litPicture;    // half as large, and ever smaller and softer by its levels

const int   MIRROR_STEPS  = 28;       // along a ray, close together at first and then ever further apart
const int   MIRROR_HALVES = 5;        // how often the last of them is halved, to find the very place
const float MIRROR_REACH  = 30000.0;  // metres that a ray goes
const vec2  MIRROR_THICK  = vec2(1.5, 0.05);    // metres that things are taken to be thick, and more for each metre that they are away
const float MIRROR_SIDES  = 0.10;     // of the picture, over which it fades at the sides
const float MIRROR_BLUR   = 0.25;     // how much ripples blur what is mirrored, by how far away in the picture that is
const float MIRROR_SOFTEST = 3.0;     // the last level of litPicture that is used

struct Mirrored {
    vec3  light;    // of what the ray meets,
    float solid;    // and how sure that is, 0 to 1
    float sky;      // the same of that it meets nothing, passes behind nothing and gets to the sky
};

// Steps begin somewhere else in every pixel and, while frames are blended, in every frame.
float mirrorStart(vec2 pixel) {
    return fract(52.9829189 * fract(dot(pixel + 5.588238 * float(uDitherTurn), vec2(0.06711056, 0.00583715))));
}

// from: a place on the water, camera-relative; to: a unit vector; rough: square of the slope of ripples that are too small to be seen.
Mirrored mirroredAt(vec3 from, vec3 to, float rough) {
    Mirrored m = Mirrored(vec3(0.0), 0.0, 0.0);
    // A straight line in the world is one in the picture too, also in its depth, 1 - near / distance.
    float near  = -uProjection[3][2] / 2.0;
    vec4  first = uProjection * vec4(mat3(uView) * from, 1.0), along = uProjection * vec4(mat3(uView) * to, 0.0);
    float reach = along.w < 0.0 ? min(MIRROR_REACH, 0.95 * first.w / -along.w) : MIRROR_REACH;    // not past the camera
    vec4  last  = first + along * reach;
    vec3  start = 0.5 + 0.5 * first.xyz / first.w, way = 0.5 + 0.5 * last.xyz / last.w - start;
    way.xy += vec2(lessThan(abs(way.xy), vec2(1e-6))) * 1e-6;
    vec2  sides = (step(0.0, way.xy) - start.xy) / way.xy;
    way *= clamp(min(sides.x, sides.y), 0.0, 1.0);
    vec2  size  = vec2(textureSize(uSceneDepth, 0));
    if (length(way.xy * size) < 2.0) return m;

    float begin = mirrorStart(gl_FragCoord.xy), done = 0.0;
    bool  behind = false;
    ivec2 most  = ivec2(size) - 1;
    for (int i = 0; i < MIRROR_STEPS; i++) {
        float t = (float(i) + begin) / float(MIRROR_STEPS);
        t *= sqrt(t);
        vec3  at    = start + way * t;
        float there = texelFetch(uSceneDepth, min(ivec2(at.xy * size), most), 0).r;
        if (there < at.z) {
            behind = true;
            // It has met that if it was not yet far behind it a step before.
            float away = near / (1.0 - there), before = near / (1.0 - min(at.z, start.z + way.z * done));
            float thick = MIRROR_THICK.x + MIRROR_THICK.y * away;
            if (before < away + thick) {
                float outside = done, inside = t;
                for (int j = 0; j < MIRROR_HALVES; j++) {
                    float middle = 0.5 * (outside + inside);
                    vec3  p      = start + way * middle;
                    if (texelFetch(uSceneDepth, min(ivec2(p.xy * size), most), 0).r < p.z) inside = middle; else outside = middle;
                }
                at    = start + way * inside;
                away  = near / (1.0 - texelFetch(uSceneDepth, min(ivec2(at.xy * size), most), 0).r);
                float sure = 1.0 - smoothstep(thick, 2.0 * thick, near / (1.0 - at.z) - away);
                if (sure > 0.0) {
                    vec2  side = smoothstep(0.0, MIRROR_SIDES, at.xy) * smoothstep(0.0, MIRROR_SIDES, 1.0 - at.xy);
                    float wide = MIRROR_BLUR * sqrt(rough) * length((at.xy - start.xy) * size);
                    m.light = textureLod(litPicture, at.xy, min(log2(1.0 + wide), MIRROR_SOFTEST)).rgb;
                    m.solid = sure * side.x * side.y;
                    return m;
                }
            }
        }
        done = t;
    }
    // It is out in the open if there is sky where it ends.  What it has passed behind may have been met from behind or from below, unseen.
    if (behind) return m;
    vec2 end  = start.xy + way.xy;
    vec2 side = smoothstep(0.0, MIRROR_SIDES, end) * smoothstep(0.0, MIRROR_SIDES, 1.0 - end);
    m.sky = side.x * side.y * step(1.0, texelFetch(uSceneDepth, min(ivec2(end * size), most), 0).r);
    return m;
}
