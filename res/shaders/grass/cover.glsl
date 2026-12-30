// Grass as it is seen from further off: pictures of a field of it, taken from several angles, that lie on the ground.  The blades
// themselves stand over them until they end.
// Needs common/ground.glsl, common/soil.glsl, grass/noise.glsl, grass/crest.glsl.  Defines supplied by GrassViews: VIEW_METRES that a picture is wide,
// VIEW_WAYS that are looked along, VIEW_A to VIEW_C, how steeply down in radians, and a row for each kind of GRASS_GROWS, GRASS_HEEDS
// and GRASS_ENDS.

// Colour times cover, and cover.  To a kind the one from straight above, then for each steepness one for each way.
layout(binding = 9) uniform sampler2DArray grassViews;

const vec2  LAID_FROM  = vec2(40.0, 115.0);    // metres off over which they begin
const float OPEN_FROM  = 0.60, OPEN_TO = 0.95; // the same for grass with bare soil between its clumps, by how far off its blades end
const float SPOTS      = 2.6;                  // metres across the spots in which that comes
const int   VIEWS      = 1 + 3 * VIEW_WAYS;
const float VIEW_AT[4] = float[](1.5707963, VIEW_A, VIEW_B, VIEW_C);
const float SAME_AGAIN = 21.0;                 // metres after which another part of a picture is taken, or one would see it repeat
const float SHARPER    = 0.7;                  // by how much finer than the pixels they are read, which the smoothing over time allows
// To a kind: density, how much it gathers, metres across its patches and the share of the ground that has them;
// and 1 or 0 for whether it heeds how well things grow, is toned, stands where tall grass does, and rather on crests.
const vec4  GROWS[GRASSES] = GRASS_GROWS, MORE[GRASSES] = GRASS_HEEDS;
// Metres off at which its blades end, and 1 if there is bare soil between its clumps.
const vec4  ENDS[GRASSES] = GRASS_ENDS;
const vec3  PLAIN_TONE = vec3(0.90);           // what the colour of the pictures of those that are not toned is multiplied with
const float PLAIN_GRAIN = 1.6;                 // and GRAIN for those: their own patches stand out enough
const float GRAIN      = 2.5;                  // how much stronger they come out than they are, as blades give each other no shadow in them
const float GRAIN_LIGHT = 1.0;                 // the same of what is lighter than the mean, which would come out yellow
const float ALL_ONE    = 1.3;                  // metres to a pixel from which on pictures have nothing in them but their colour

// What the tone of the field multiplies the colour of the pictures with: less than that of the blades, see tonedBy, as whole stretches of
// it are seen at once, whose light parts would look yellow.
vec3 laidTone(float tone) { return mix(vec3(0.68, 0.76, 0.76), vec3(1.00, 1.06, 1.02), tone); }

struct Look { vec2 uv, dx, dy; float steep, way; };

// The mean of all the pictures that are mixed at one steepness, to which mixing flattens them.
vec4 meanOf(int first, int row) { return textureLod(grassViews, vec3(0.5, 0.5, first + (row == 0 ? 0 : 1 + (row - 1) * VIEW_WAYS)), 20.0); }

// How much of its strength is left to what is mixed of two that have nothing in common.
float leftOf(float past) { return sqrt(past * past + (1.0 - past) * (1.0 - past)); }

// The pictures of one steepness, between the two ways next to the one looked along.
vec4 viewsOf(int first, int row, Look look) {
    if (row == 0) return textureGrad(grassViews, vec3(look.uv, first), look.dx, look.dy);
    int   low  = int(floor(look.way));
    float past = smoothstep(0.2, 0.8, look.way - float(low));
    first += 1 + (row - 1) * VIEW_WAYS;
    vec4 mean = textureLod(grassViews, vec3(0.5, 0.5, first), 20.0);
    vec4 view = mix(textureGrad(grassViews, vec3(look.uv, first + low % VIEW_WAYS), look.dx, look.dy),
                    textureGrad(grassViews, vec3(look.uv, first + (low + 1) % VIEW_WAYS), look.dx, look.dy), past);
    return mean + (view - mean) / leftOf(past);
}

vec4 viewOf(int kind, Look look, out vec4 mean) {
    int   row  = look.steep > VIEW_A ? 0 : look.steep > VIEW_B ? 1 : 2;
    float past = clamp((VIEW_AT[row] - look.steep) / (VIEW_AT[row] - VIEW_AT[row + 1]), 0.0, 1.0);
    vec4  view = vec4(0.0);
    if (past < 0.99) view += (1.0 - past) * viewsOf(kind * VIEWS, row, look);
    else past = 1.0;
    if (past > 0.01) view += past * viewsOf(kind * VIEWS, row + 1, look);
    else view /= 1.0 - past;
    mean = mix(meanOf(kind * VIEWS, row), meanOf(kind * VIEWS, row + 1), past);
    return mean + (view - mean) / leftOf(past);
}

// How much of the picture of a kind there is at a distance.  Where soil shows between the clumps the picture would lie on that soil
// under the blades, so it only comes as those go, in spots of the size of clumps, each of which is there or not.
float laidAt(int kind, float dist, vec2 pos, float footprint) {
    if (ENDS[kind].y < 0.5) return smoothstep(LAID_FROM.x, LAID_FROM.y, dist);
    float come = smoothstep(OPEN_FROM, OPEN_TO, dist / ENDS[kind].x);
    if (come <= 0.0 || come >= 1.0) return come;
    float seen = 1.0 - smoothstep(0.4 * SPOTS, 1.2 * SPOTS, footprint);
    if (seen <= 0.0) return come;
    return mix(come, smoothstep(-0.12, 0.12, 1.24 * come - 0.12 - noise(pos / SPOTS, 917)), seen);
}

// The share of the clumps of a kind that stand at a place by its patches and stands, as gather in placing.glsl and place.glsl have it.
// Where a pixel is too wide to show those it is what they come to on the whole.
float laidPatches(int kind, vec2 pos, float crest, float lush, float footprint) {
    float some = 1.0, wide = GROWS[kind].z, share = GROWS[kind].w;
    if (share < 1.0) {
        float seen = 1.0 - smoothstep(0.35 * wide, 1.1 * wide, footprint), whole = mix(STRAYED, 1.0, share);
        if (seen > 0.0) {
            float soft = 0.25 * footprint / wide;
            float over = patchField(pos, wide, share, MORE[kind].w * CRESTS * crest);
            whole = mix(whole, mix(STRAYED, 1.0, smoothstep(-0.02 - soft, 0.05 + soft, over)), seen);
        }
        // a few strays would be no more than a tint, and have to be paid for everywhere
        some *= clamp((whole - 0.05) / 0.95, 0.0, 1.0);
    }
    if (MORE[kind].z > 0.0) {
        float more = STANDS_BY * (lush - STANDS_AT), seen = 1.0 - smoothstep(9.0, 30.0, footprint), whole = clamp(0.23 + 1.86 * more, 0.0, 1.0);
        if (seen > 0.0) {
            float soft = 0.012 * footprint;
            whole = mix(whole, smoothstep(0.56 - soft, 0.68 + soft, standsField(pos, more)), seen);
        }
        some *= whole;
    }
    return some;
}

// Lays the grass over the soil, and says how much of it that covers.  n is the ground's normal and rel where it is from the camera.
// lushHere has to be set.
float grassOver(inout Soil soil, SoilPlace at, vec3 n, vec3 rel, float footprint) {
    float dist = length(rel);
    float here = smoothstep(0.62, 0.78, n.y) * smoothstep(0.4, 1.0, at.height);
    if (dist <= LAID_FROM.x || here <= 0.0) return 0.0;
    vec2  pos  = vec2(at.anchor * 4096) + at.local;
    float laid[GRASSES], any = 0.0, crested = 0.0;
    for (int kind = 0; kind < GRASSES; kind++) {
        laid[kind] = soil.grows[kind] <= 0.004 ? 0.0 : laidAt(kind, dist, pos, footprint);
        any       += laid[kind] * soil.grows[kind];
        crested   += laid[kind] * soil.grows[kind] * MORE[kind].w;
    }
    if (any <= 0.004) return 0.0;
    // On dunes one looks at their broad shape, or the pictures would change with the ring that is drawn
    Broad broad = Broad(0.0, n, 0.0);
    if (crested > 0.004) broad = broadAt(rel.xz);
    vec3 face = normalize(mix(n, broad.normal, broad.known * smoothstep(0.0, 0.3, crested)));

    Look look;
    look.dx    = at.dx * (SHARPER / VIEW_METRES);
    look.dy    = at.dy * (SHARPER / VIEW_METRES);
    look.steep = asin(clamp(dot(-rel / dist, face), 0.02, 1.0));
    look.way   = fract(atan(rel.z, rel.x) / 6.2831853 + 1.0) * float(VIEW_WAYS);

    // Which two parts of the pictures, and how much of the second.
    float part = 6.0 * soilNoise(at, vec2(0.0), SAME_AGAIN, 171).x;
    int   low  = int(floor(part));
    float next = footprint > ALL_ONE ? 0.0 : smoothstep(0.25, 0.75, part - float(low));
    vec2  uv   = at.local / VIEW_METRES;
    vec2  one  = uv + vec2(rnd(ivec2(low, 0), 31), rnd(ivec2(low, 1), 31));
    vec2  two  = uv + vec2(rnd(ivec2(low + 1, 0), 31), rnd(ivec2(low + 1, 1), 31));

    float gathered = gatheredAt(pos);
    // the flatter one looks, the more of the gaps between clumps are hidden by those before them
    float hides = 1.0 + 0.5 / tan(look.steep);
    vec3  toned = laidTone(toneAt(pos, footprint));
    vec4  cover = vec4(0.0);
    for (int kind = 0; kind < GRASSES; kind++) {
        float some = soil.grows[kind];
        if (some <= 0.004 || laid[kind] <= 0.0) continue;
        float lush = mix(1.0, lushHere, MORE[kind].x);
        some *= laidPatches(kind, pos, broad.crest, lush, footprint);
        if (some <= 0.004) continue;
        some = clamp(some * GROWS[kind].x * mix(1.0, 2.0 * gathered, GROWS[kind].y) * sparseAt(lush), 0.0, 1.0);
        some = 1.0 - pow(1.0 - some, hides);
        vec4 view = vec4(0.0), mean;
        if (next < 1.0) {
            look.uv = one;
            view   += (1.0 - next) * viewOf(kind, look, mean);
        }
        if (next > 0.0) {
            look.uv = two;
            view   += next * viewOf(kind, look, mean);
        }
        bool tones = MORE[kind].y > 0.0;
        vec4 off   = view - mean;
        view = some * clamp(mean + off * ((off.g > 0.0 ? GRAIN_LIGHT : tones ? GRAIN : PLAIN_GRAIN) / leftOf(next)), 0.0, 1.0);
        // Where little grows it is of the colour of the withered ground, as the blades are
        view.rgb = mix(view.rgb * (tones ? toned : PLAIN_TONE), 1.05 * soil.colour * view.a, 0.65 * (1.0 - lush));
        cover   += laid[kind] * view;
    }
    cover *= here;
    if (cover.a <= 0.001) return 0.0;
    vec3 colour = cover.rgb / cover.a;
    cover.a     = min(cover.a, 1.0);
    soil.colour = mix(soil.colour, colour, cover.a);
    soil.normal = normalize(mix(soil.normal, n, cover.a));
    return cover.a;
}