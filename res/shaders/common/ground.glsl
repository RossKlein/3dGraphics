// The ground exactly as the terrain draws it, for the terrain itself and for whatever has to meet it.
// Needs common/frame.glsl.  Defines supplied from Java: LOD_COUNT, RING_VERTS.

const int NV = RING_VERTS;   // vertices per side of a ring (= texture dimension)
const int NQ = NV - 1;       // quads per side

// ---- Morphing to the next coarser ring --------------------------------
// From its inner edge to its outer one a ring slides vertically onto the surface of the next coarser one, so that the two meshes are
// one surface where they meet.  Both distances are in cells of the finer ring, measured along the longer axis from the place
// that the rings lie around, which is the camera's own unless it comes down on one from afar.  So the morph moves smoothly as
// the camera does, not in jumps as rings recentre.
// END: the finer ring reaches at least 126.5 cells from there and the coarser ring's hole begins at least 125
// cells out, so wherever both are drawn the morph is complete.
// START: the finer ring reaches at most 128 cells, which are 64 of the coarser one, and what it slides onto must not
// itself have begun to slide.  Any later and the ground changes its shape in a hurry as the camera comes near.
const float MORPH_START = 64.0;
const float MORPH_END   = 123.0;

// ---- The rings --------------------------------------------------------
// One layer to a ring.  A layer is addressed by world position: the point at step s of its level is texel
// s & (NV - 1), so that a ring that moves rewrites only what is newly exposed.

layout(binding = 0) uniform sampler2DArray groundHeight;   // RGBA32F: metres above sea level, dampness of the climate, metres to the sea and below 0 in it, how well things grow
layout(binding = 1) uniform sampler2DArray groundColour;   // RGBA8: r = kind of ground, g = stone in three bits and how white it is in five, b = which way the sea lies, a = rock

layout(std140, binding = 1) uniform GroundRings {
    vec4  uRings[LOD_COUNT];         // xy: camera-relative xz of the ring's centre; z: metres per cell
    ivec4 uRingOrigins[LOD_COUNT];   // xy: world step of cell (0, 0)
    vec4  uMiddle;                   // xy: camera-relative xz of the place that the rings lie around
    vec4  uFar;                      // xy: camera-relative xz of the corner of the map in common/farland.glsl, z: 1 / metres along its side, 0 if there is none, w: 1 while even the farthest trees have shadows
};

// The table of the kinds of ground, see GroundType.  A block and not constants: an array of constants that is indexed
// by the kind is slow in places.
const int GROUND_TYPES = 16;    // room for more than there are
const int GRASSES      = 5;     // whose pictures lie on the ground: as many as GrassPictures has, 8 at most

layout(std140, binding = 3) uniform GroundKinds {
    vec4 uColours[GROUND_TYPES];     // rgb, w: share of the second colour
    vec4 uSeconds[GROUND_TYPES];     // rgb, w: size of the pieces
    vec4 uLooks[GROUND_TYPES];       // x: relief, y: style, z: 1 if loose, w: how thick straw lies on it, or how far withers what grows on it
    vec4 uShingleDamp;               // rgb, w: which kind is shingle
    vec4 uShingleDampSecond;         // rgb, w: how much sand is dusted over it
    vec4 uClimate;                   // x: dampness up to which shingle has its dry colours, y: from which those of humid places, z: which kind is mud
    vec4 uWithered;                  // rgb, w: how lush it is where nothing has withered
    vec4 uWitheredSecond;            // rgb, w: metres along the ground from the place that the rings lie around at which the last trees end
    ivec4 uSoils[5];                 // layers of soilTextures, see Soil: x: colour, y: slope
    vec4 uGrass[2 * GROUND_TYPES];   // two rows a kind: how dense there grow the grasses whose pictures lie on the ground
    vec4 uBeds[GROUND_TYPES];        // what a stream lays bare of it: rgb of the silt, w: share with stones on it, below 0 if it stays as it is
    vec4 uBedSeconds[GROUND_TYPES];  // rgb of the other silt, w: share with dead leaves on it
    vec4 uLitter[GROUND_TYPES];      // floors of dead leaves: rgb of the forest from where no trees are drawn, w: share that is rotted, below 0 for other ground
};

struct Ground {
    float height;   // metres above sea level
    vec3  normal;
    vec4  colour;   // rgb = mean colour of the soil, a = rock
    float damp;
    float loose;    // 0 to 1: how much of it is loose sand or shingle
    float lush;     // 0 to 1: how well things grow
};

// Camera-relative xz of a ring's vertex.
vec2 ringPosition(int ring, ivec2 cell) {
    return uRings[ring].xy + vec2(cell - NV / 2) * uRings[ring].z;
}

// Texel of a ring cell, clamped to the ring boundary.
// Clamp prevents incorrect toroidal wrapping when sampling neighbours at the edge.
ivec3 ringTexel(int ring, ivec2 cell) {
    return ivec3((uRingOrigins[ring].xy + clamp(cell, 0, NQ)) & (NV - 1), ring);
}

// Normal from the heights one spacing to either side in x (left, right) and in z (back, front).
vec3 slopeNormal(float hL, float hR, float hB, float hF, float spacing) {
    vec3 tx = vec3(2.0 * spacing, hR - hL, 0.0);
    vec3 tz = vec3(0.0, hF - hB, 2.0 * spacing);
    return normalize(cross(tz, tx));
}

// How well things grow where groundColours is asked: to be set before, also for all of common/soil.glsl.
float lushHere = 1.0;

// The two colours of a kind of ground; those of shingle are of the stone of the climate, and what grows withers.
void groundColours(int type, float damp, out vec3 first, out vec3 second) {
    first  = uColours[type].rgb;
    second = uSeconds[type].rgb;
    if (type == int(uShingleDamp.w)) {
        float slate = smoothstep(uClimate.x, uClimate.y, damp);
        first  = mix(first, uShingleDamp.rgb, slate);
        second = mix(second, uShingleDampSecond.rgb, slate);
    } else if (uLooks[type].y < 0.5) {
        float dry = uLooks[type].w * (1.0 - smoothstep(0.0, uWithered.w, lushHere));
        first  = mix(first, uWithered.rgb, dry);
        second = mix(second, uWitheredSecond.rgb, dry);
    }
}

// The colour of the whole of a kind of ground, and how bare it is.
vec4 meanColour(ivec3 texel, out float loose) {
    vec4 stored = texelFetch(groundColour, texel, 0);
    int  type   = int(stored.r * 255.0 + 0.5);
    loose = uLooks[type].z;
    vec3 first, second;
    vec4 here = texelFetch(groundHeight, texel, 0);
    lushHere  = here.a;
    groundColours(type, here.g, first, second);
    return vec4(mix(first, second, uColours[type].w), stored.a);
}

float fetchHeight(int ring, ivec2 cell) {
    return texelFetch(groundHeight, ringTexel(ring, cell), 0).r;
}

Ground ownGround(int ring, ivec2 cell) {
    Ground g;
    ivec3 texel = ringTexel(ring, cell);
    vec4  here  = texelFetch(groundHeight, texel, 0);
    g.height = here.r;
    g.normal = slopeNormal(fetchHeight(ring, cell - ivec2(1, 0)), fetchHeight(ring, cell + ivec2(1, 0)),
                           fetchHeight(ring, cell - ivec2(0, 1)), fetchHeight(ring, cell + ivec2(0, 1)),
                           uRings[ring].z);
    g.colour = meanColour(texel, g.loose);
    g.damp   = here.g;
    g.lush   = here.a;
    return g;
}

// Coarser layers are addressed by the coarser level's own world step.  No clamp is needed: the finer ring lies well
// inside the coarser ring's window.
float fetchCoarseHeight(int ring, ivec2 p) {
    return texelFetch(groundHeight, ivec3(p & (NV - 1), ring), 0).r;
}

Ground coarsePoint(int ring, ivec2 p) {
    Ground g;
    vec4 here = texelFetch(groundHeight, ivec3(p & (NV - 1), ring), 0);
    g.height = here.r;
    g.normal = slopeNormal(fetchCoarseHeight(ring, p - ivec2(1, 0)), fetchCoarseHeight(ring, p + ivec2(1, 0)),
                           fetchCoarseHeight(ring, p - ivec2(0, 1)), fetchCoarseHeight(ring, p + ivec2(0, 1)),
                           uRings[ring].z);
    g.colour = meanColour(ivec3(p & (NV - 1), ring), g.loose);
    g.damp   = here.g;
    g.lush   = here.a;
    return g;
}

Ground mixGround(Ground a, Ground b, float t) {
    return Ground(mix(a.height, b.height, t),
                  normalize(mix(a.normal, b.normal, t)),
                  mix(a.colour, b.colour, t),
                  mix(a.damp, b.damp, t),
                  mix(a.loose, b.loose, t),
                  mix(a.lush, b.lush, t));
}

// The coarser mesh at a finer ring's world step.  A finer vertex is on a coarser vertex, halfway along a coarser edge,
// or at a coarser quad's centre.  Quads are split along the diagonal from (0,1) to (1,0), which passes through that
// centre, so in every case the surface there is the mean of two coarser points and nothing needs interpolating:
// (0, odd z) and (odd x, 0) from the coarser point at or below.  They coincide when both steps are even.
Ground coarseGround(int ring, ivec2 step) {
    ivec2 c   = step >> 1;      // arithmetic shift: rounds down for negative steps too
    ivec2 odd = step & 1;
    Ground a = coarsePoint(ring, c + ivec2(0, odd.y));
    Ground b = coarsePoint(ring, c + ivec2(odd.x, 0));
    return mixGround(a, b, 0.5);
}

// How far a vertex of a ring has slid onto the coarser one; the outermost ring has none to slide onto.
float morphOf(int ring, ivec2 cell) {
    if (ring + 1 >= LOD_COUNT) return 0.0;
    vec2  at = abs(ringPosition(ring, cell) - uMiddle.xy);
    return smoothstep(MORPH_START, MORPH_END, max(at.x, at.y) / uRings[ring].z);
}

// A ring's vertex as it is drawn.
Ground ringGround(int ring, ivec2 cell) {
    Ground ground = ownGround(ring, cell);
    float  t      = morphOf(ring, cell);
    if (t > 0.0) ground = mixGround(ground, coarseGround(ring + 1, uRingOrigins[ring].xy + cell), t);
    return ground;
}

// ---- Anywhere ---------------------------------------------------------

// Where a point lies in the cells of a ring.
vec2 cellOf(int ring, vec2 at) {
    return (at - uRings[ring].xy) / uRings[ring].z + float(NV / 2);
}

// The finest ring that covers a point, or -1.
int ringOver(vec2 at) {
    for (int ring = 0; ring < LOD_COUNT; ring++) {
        vec2 f = cellOf(ring, at);
        if (all(greaterThanEqual(f, vec2(0.0))) && all(lessThanEqual(f, vec2(NQ)))) return ring;
    }
    return -1;
}

// The triangle of the drawn ground that is over or under a point, and the point's weights in it.
struct Patch {
    int   ring;     // -1 where no ring reaches
    ivec2 a, b, c;  // cells
    vec3  weight;
};

// The finest ring that covers the point is the one seen there.
Patch patchAt(vec2 at) {
    Patch p;
    p.ring = -1;
    int ring = ringOver(at);
    if (ring >= 0) {
        vec2  f    = cellOf(ring, at);
        ivec2 cell = min(ivec2(f), NQ - 1);
        vec2  uv   = f - vec2(cell);
        p.ring = ring;
        p.b    = cell + ivec2(0, 1);
        p.c    = cell + ivec2(1, 0);
        // the same diagonal as the index buffer's
        if (uv.x + uv.y <= 1.0) {
            p.a      = cell;
            p.weight = vec3(1.0 - uv.x - uv.y, uv.y, uv.x);
        } else {
            p.a      = cell + 1;
            p.weight = vec3(uv.x + uv.y - 1.0, 1.0 - uv.x, 1.0 - uv.y);
        }
    }
    return p;
}

float drawnHeight(int ring, ivec2 cell) {
    float height = fetchHeight(ring, cell);
    float t      = morphOf(ring, cell);
    if (t > 0.0) {
        ivec2 step = uRingOrigins[ring].xy + cell;
        ivec2 c = step >> 1, odd = step & 1;
        float coarse = 0.5 * (fetchCoarseHeight(ring + 1, c + ivec2(0, odd.y))
                            + fetchCoarseHeight(ring + 1, c + ivec2(odd.x, 0)));
        height = mix(height, coarse, t);
    }
    return height;
}

// Metres above sea level: the three fetches it takes, six more where the ring morphs.  steep is the rise per metre
// of the triangle.
float patchHeight(Patch p, out float steep) {
    vec3 h = vec3(drawnHeight(p.ring, p.a), drawnHeight(p.ring, p.b), drawnHeight(p.ring, p.c));
    // a is the right-angled corner in both halves of a cell, so the two differ only in signs.
    steep = length(h.yz - h.xx) / uRings[p.ring].z;
    return dot(p.weight, h);
}

// x: how bare the rock is, y: how loose the soil.
vec2 drawnKind(int ring, ivec2 cell) {
    float loose;
    vec2  kind = vec2(meanColour(ringTexel(ring, cell), loose).a, loose);
    float t    = morphOf(ring, cell);
    if (t > 0.0) {
        ivec2 step = uRingOrigins[ring].xy + cell;
        ivec2 c = step >> 1, odd = step & 1;
        float one, two;
        float rock = meanColour(ivec3((c + ivec2(0, odd.y)) & (NV - 1), ring + 1), one).a
                   + meanColour(ivec3((c + ivec2(odd.x, 0)) & (NV - 1), ring + 1), two).a;
        kind = mix(kind, 0.5 * vec2(rock, one + two), t);
    }
    return kind;
}

vec2 patchKind(Patch p) {
    return p.weight.x * drawnKind(p.ring, p.a) + p.weight.y * drawnKind(p.ring, p.b)
         + p.weight.z * drawnKind(p.ring, p.c);
}

// Everything the terrain's own pixel there is given.  facet is the normal of the triangle itself.
Ground patchGround(Patch p, out vec3 facet) {
    Ground a = ringGround(p.ring, p.a);
    Ground b = ringGround(p.ring, p.b);
    Ground c = ringGround(p.ring, p.c);
    vec2 pa = ringPosition(p.ring, p.a), pb = ringPosition(p.ring, p.b), pc = ringPosition(p.ring, p.c);
    facet = normalize(cross(vec3(pb.x, b.height, pb.y) - vec3(pa.x, a.height, pa.y),
                            vec3(pc.x, c.height, pc.y) - vec3(pa.x, a.height, pa.y)));
    if (facet.y < 0.0) facet = -facet;
    vec3 w = p.weight;
    return Ground(w.x * a.height + w.y * b.height + w.z * c.height,
                  normalize(w.x * a.normal + w.y * b.normal + w.z * c.normal),
                  w.x * a.colour + w.y * b.colour + w.z * c.colour,
                  w.x * a.damp + w.y * b.damp + w.z * c.damp,
                  w.x * a.loose + w.y * b.loose + w.z * c.loose,
                  w.x * a.lush + w.y * b.lush + w.z * c.lush);
}

// ---- Against rock -----------------------------------------------------

// How much rock and ground at a place run into each other: not at all on sand, shingle and at the water, where rock
// rises in a sharp line.  soil is how much of it the rock was laid with, which is none on beaches and also none on
// bare mountains, told apart here by their height and rock.
float yielding(float height, float rock, float loose, float soil) {
    float dry  = smoothstep(0.3, 2.0, height);
    float high = smoothstep(6.0, 12.0, height);
    float held = soil > 0.0 ? 1.0 : smoothstep(0.35, 0.7, rock) * high;
    // Bare rock low over the sea is the floor of a beach cliff and ends it as sharply as sand does.
    float shelf = rock * (1.0 - smoothstep(5.0, 11.0, height));
    return dry * held * (1.0 - loose * (1.0 - high)) * (1.0 - shelf);
}
