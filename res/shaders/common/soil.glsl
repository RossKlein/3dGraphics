// The ground between the rocks, worked out for every pixel: which kind of ground it is, and the flecks, ripples or
// pebbles of that kind.  Needs common/ground.glsl, which holds the table of kinds.
//
// Everything is a function of the place in the world.  All of it is noise, thresholded so that pieces have edges, and
// each size of noise is left out once a pixel cannot see it, leaving its share of each colour, so that the colour of a
// stretch of ground is the same from any distance.  Nothing is shaded here: the relief only tilts the normal.

struct Soil {
    vec3 colour;    // gamma-encoded, as it is in the light
    vec3 normal;
    vec3 blade;     // what a single blade of it is coloured, if it grows
    float grows[GRASSES];    // how dense there grow the grasses that grass/cover.glsl lays over it
};

// A point of the drawn ground.
struct SoilPlace {
    int   ring;
    vec2  cell;     // in the ring's cells, fractions and all
    ivec2 anchor;   // whole stretches of 4096 m
    vec2  local;    // metres from the anchor, small enough to be exact
    float height;   // metres above sea level
    vec2  dx, dy;   // metres to the next pixel across and up
};

SoilPlace soilPlace(int ring, vec2 cell, float height, vec2 dx, vec2 dy) {
    int   spacing = int(uRings[ring].z);
    ivec2 origin  = uRingOrigins[ring].xy * spacing;
    ivec2 anchor  = origin >> 12;
    return SoilPlace(ring, cell, anchor, vec2(origin - (anchor << 12)) + cell * float(spacing), height, dx, dy);
}

// ---- Strength --------------------------------------------------------

const vec2  FAR         = vec2(0.35, 1.2);   // metres to a pixel over which borders turn into blended mean colours
const int   FADE_RING   = 2;                 // the finest ring whose points set the borders: kinds fade over two cells of it
// Loose ground, as pebbles on sand
const vec3  LOOSE_CLUMPS = vec3(1.6, 0.55, 0.14); // metres across: clumps, the clusters in them, and their frayed edges
const float LOOSE_CLUMPY = 1.9;              // how strongly it gathers in them
const vec2  BLADES_END  = vec2(0.5, 1.4);    // widths of a blade to a pixel over which blades turn into an even fade
const vec2  STONES_END  = vec2(0.4, 1.0);    // the same for scattered pebbles
const float GROWN_TIGHT = 1.5;               // how many times shorter the fade of something that grows is, which has no specks
const int   GROWN_WIDER = 2;                 // rings coarser from which two that grow take their shares: twice as far for each
// Mud runs out into sand and shingle as far as into what grows
const vec2  MUD_LOW     = vec2(2.0, 5.0);    // metres above the sea over which it no longer does: higher up there are only narrow strips of it
const vec2  MUD_BROAD   = vec2(0.20, 0.45);  // share of the wider ground around that is mud, over which it thins out itself: narrow strips stay whole
const vec2  MUD_PATCHES = vec2(9.0, 2.3);    // metres across the damp patches in between, large and small
const float MUD_PATCHY  = 0.9;               // how strongly it gathers in them
const float PATCHES     = 0.6;               // of a kind's share: how much more or less of it a patch has
const float BARE        = 0.3;               // of a kind's share: taken by patches that are all but the second colour
const float BARE_SHARE  = 0.9;               // of the second colour in those
const float BLADES      = 0.13;              // how much lighter and darker one blade or leaf is than the next
// Sand, all of which goes by the height above the water
const vec2  SOAKED      = vec2(0.05, 0.35);  // metres up over which sand stops being soaked
const vec2  DAMP_SAND   = vec2(0.35, 0.65);  // and over which it is dry
const vec2  SUNKEN      = vec2(-1.8, -0.5);  // metres below which it is as pale as dry sand, seen through the water
const vec3  DAMP_TONE   = vec3(0.91, 0.89, 0.86);
const vec3  SOAKED_TONE = vec3(0.88, 0.87, 0.87);    // on top of that
const float TIDE_MARK   = 1.1;               // metres up: a faint line that a higher tide has left
const vec2  RIPPLED     = vec2(0.6, 1.4);    // metres up over which the ripples lie less and less thick
const vec2  RIPPLES_END = vec2(12.0, 30.0);  // metres from the water over which they fade into plain sand
const vec2  WASHED_SAND = vec2(0.2, 0.5);    // metres up over which washed sand ends
const float WASHED_MOST = 0.6;               // share of the sand below that is washed
const vec2  SHELLS_FROM = vec2(0.15, 0.4);   // metres up over which sand with shells begins
const vec2  SHELLS_END  = vec2(12.0, 40.0);  // metres from the water over which most of it ends
const vec2  SHELLS_MOST = vec2(0.5, 0.1);    // its share close to the water, and inland
const float SAND_OVER   = 0.6;               // how much of these is seen, over the loose sand and its ripples
const vec2  SHELL_TELLS = vec2(0.12, 0.25);  // how far the colour of a shell is from that of sand: those are whole
const float SAND_PATCH  = 9.0;               // metres across the patches of these
const vec2  SAND_FAR    = vec2(0.05, 0.15);  // metres to a pixel over which sand turns into its mean colour
const int   SAND_WAYS   = 32;                // directions that ripples can run in
const float DUST_TONE   = 0.22;              // the same for blades scattered over other ground, at most
const vec2  DUST_CLUMPS = vec2(0.45, 1.7);   // metres over which those lie closer and further apart
const float DUST_UNEVEN = 1.3;               // how much
const vec3  STRAW       = vec3(0.76, 0.68, 0.43);
const float STRAW_SIZE  = 0.4;               // as the size of the flecks of a grass
const float PEBBLE_TONE  = 0.07;              // how much one stone is lighter or darker than the next

// ---- Noise ------------------------------------------------------------

// Random numbers from the integer hash, made once: 256 by 256, repeating, four to a texel.
layout(binding = 2) uniform sampler2D soilLattice;

// Cells of noise to 4096 m for cells about this big: a whole number, so that they run on across anchors.
int soilCells(float size) {
    return int(4096.0 / size + 0.5);
}

// The cell of the lattice that a place is in, and where in it.  The number of the cell is exact.
ivec2 soilCell(SoilPlace at, vec2 warp, float size, float shift, out vec2 within) {
    int  cells = soilCells(size);
    vec2 q     = (at.local + warp) * (float(cells) / 4096.0) - shift;
    vec2 low   = floor(q);
    within = q - low;
    return ivec2(low) + at.anchor * cells;
}

// The four random numbers of one cell.  Each use has a salt, which takes it elsewhere in the lattice.
vec4 soilRandom(ivec2 cell, int salt) {
    return texelFetch(soilLattice, (cell + salt * ivec2(37, 91)) & 255, 0);
}

// Value noise in x, in 0 to 1, and its rise per cell in yz.  One fetch gets the four corners.
vec3 soilNoise(SoilPlace at, vec2 warp, float size, int salt) {
    vec2  f;
    ivec2 i    = soilCell(at, warp, size, 0.0, f);
    vec4  four = textureGather(soilLattice, vec2(((i + salt * ivec2(37, 91)) & 255) + 1) / 256.0, 0);
    float a    = four.w, b = four.z, c = four.x, d = four.y;
    vec2  u    = f * f * (3.0 - 2.0 * f);
    vec2  du   = 6.0 * f * (1.0 - f);
    float k    = a - b - c + d;
    return vec3(a + (b - a) * u.x + (c - a) * u.y + k * u.x * u.y,
                du * vec2(b - a + k * u.y, c - a + k * u.x));
}

// The same on a grid that is turned against the axes.  The turn is by whole numbers, so that it runs on across anchors.
vec3 soilTurned(SoilPlace at, float size, int salt) {
    const float SCALE = 2.2360680;     // of the turn below
    int   cells = soilCells(size * SCALE);
    vec2  p     = at.local * (float(cells) / 4096.0);
    vec2  q     = vec2(2.0 * p.x + p.y, 2.0 * p.y - p.x);
    vec2  low   = floor(q);
    vec2  f     = q - low;
    ivec2 i     = ivec2(low) + ivec2(2 * at.anchor.x + at.anchor.y, 2 * at.anchor.y - at.anchor.x) * cells;
    vec4  four  = textureGather(soilLattice, vec2(((i + salt * ivec2(37, 91)) & 255) + 1) / 256.0, 0);
    float a     = four.w, b = four.z, c = four.x, d = four.y;
    vec2  u     = f * f * (3.0 - 2.0 * f);
    vec2  du    = 6.0 * f * (1.0 - f);
    float k     = a - b - c + d;
    vec2  rise  = du * vec2(b - a + k * u.y, c - a + k * u.x);
    return vec3(a + (b - a) * u.x + (c - a) * u.y + k * u.x * u.y,
                vec2(2.0 * rise.x - rise.y, rise.x + 2.0 * rise.y) / SCALE);
}

// Four noises at once, for where the smoothness of the filter is good enough.
vec4 soilFour(SoilPlace at, float size, int salt) {
    vec2  f;
    ivec2 i = soilCell(at, vec2(0.0), size, 0.0, f);
    vec2  u = f * f * (3.0 - 2.0 * f);
    return textureLod(soilLattice, (vec2((i + salt * ivec2(37, 91)) & 255) + 0.5 + u) / 256.0, 0.0);
}

// The same on a turned grid, see soilTurned.
vec4 soilFourTurned(SoilPlace at, float size, int salt) {
    int   cells = soilCells(size * 2.2360680);
    vec2  p     = at.local * (float(cells) / 4096.0);
    vec2  q     = vec2(2.0 * p.x + p.y, 2.0 * p.y - p.x);
    vec2  low   = floor(q);
    vec2  f     = q - low;
    ivec2 i     = ivec2(low) + ivec2(2 * at.anchor.x + at.anchor.y, 2 * at.anchor.y - at.anchor.x) * cells;
    vec2  u     = f * f * (3.0 - 2.0 * f);
    return textureLod(soilLattice, (vec2((i + salt * ivec2(37, 91)) & 255) + 0.5 + u) / 256.0, 0.0);
}

// How much of noise of this size a pixel can still see.
float soilVisible(float size, float footprint) {
    return 1.0 - smoothstep(0.5 * size, 1.5 * size, footprint);
}

// Where a sum of noises, scaled to a steady spread, has to be cut for this share of the ground to lie above.
float soilCut(float share) {
    share = clamp(share, 0.001, 0.999);
    return 0.5 + 0.275 * log((1.0 - share) / share);
}

// What the larger sizes of noise say of a place, the same for every kind, so that patches run on across borders.
struct Growth {
    float rich;     // -1 to 1: less or more of the second colour
    float bare;     // above the kind's cut, there is nothing but the second colour
    float seen;     // how much of the bare patches a pixel can see
};

Growth soilGrowth(SoilPlace at, float footprint) {
    const vec3 SIZES = vec3(13.0, 4.0, 1.15), RICH = vec3(0.45, 0.35, 0.25), OPEN = vec3(0.25, 0.5, 0.3);
    vec2 sum = vec2(0.0), square = vec2(0.0);
    for (int i = 0; i < 3; i++) {
        float shown = soilVisible(SIZES[i], footprint);
        if (shown <= 0.0) continue;
        vec2 w = vec2(RICH[i], OPEN[i]) * shown;
        sum    += w * (soilFour(at, SIZES[i], 20 + i).rg - 0.5);
        square += w * w;
    }
    // the spread stays the same as the finer sizes drop out
    vec2 both = 0.5 + 2.0 * sum / max(sqrt(square), 0.1);
    return Growth(clamp(2.5 * (both.x - 0.5), -1.0, 1.0), both.y, soilVisible(SIZES.y, footprint));
}

// The share of a kind's second colour around a place, bare patches and all.
float soilShare(float share, Growth growth) {
    return share + PATCHES * min(share, 1.0 - share) * growth.rich;
}

// ---- One kind of ground -----------------------------------------------

// Patches of the second colour among the first, with hard edges.  Returns how much of the second colour is at the
// place, which is share on average.  slope is that of the larger noise.
float soilMask(SoilPlace at, float size, float share, float footprint, out vec2 slope) {
    slope = vec2(0.0);
    float seen = 1.0 - smoothstep(0.5 * size, 1.5 * size, footprint);
    if (seen <= 0.0) return share;

    // Two grids that lie askew, or the patches would have the straight sides and square corners of one
    vec3  n     = 0.5 + 0.7071 * (soilNoise(at, vec2(0.0), size, 40) + soilTurned(at, 0.83 * size, 44) - vec3(1.0, 0.0, 0.0));
    n.yz -= 0.5;
    float value = 0.5 + 2.0 * (n.x - 0.5);
    float edge  = 0.25 * footprint / size + 0.01;
    float cut   = soilCut(share);
    slope = n.yz * seen;
    return mix(share, smoothstep(cut - edge, cut + edge, value), seen);
}

// Blades and leaves: short strokes lying every way, each of one colour, over what is already there.
vec3 soilStrokes(SoilPlace at, float size, float share, vec3 first, vec3 second, vec3 under, int salt, float shift,
                 float footprint) {
    vec2  f;
    ivec2 i     = soilCell(at, vec2(0.0), size, shift, f);
    float edge  = footprint / size;
    float best  = 0.0;
    vec3  found = under;
    for (int k = 0; k < 4; k++) {
        ivec2 o   = ivec2(k & 1, k >> 1);
        vec4  r   = soilRandom(i + o, salt);
        vec4  r2  = r.wzyx * 7.31;
        vec2  d   = f - vec2(o) - 0.6 * (r.xy - 0.5);
        vec2  way = normalize(fract(r2.xy) - 0.5 + 0.001);
        // within a narrow ellipse, so long as it is wide enough to be seen
        float out_ = length(vec2(dot(d, way) / 0.72, dot(d, vec2(-way.y, way.x)) / 0.22));
        float in_  = 1.0 - smoothstep(1.0 - 3.0 * edge, 1.0 + 3.0 * edge, out_);
        float lies = in_ * (0.5 + 0.5 * r.z);    // which lies on top
        if (lies > best) {
            best = lies;
            float tone = 1.0 + (r.w > 0.5 ? BLADES : -BLADES);
            found = mix(under, (r.z < share ? second : first) * tone, in_);
        }
    }
    return found;
}

// How much of the blades of one grass a pixel can see.
float soilBladesSeen(float size, float footprint) {
    float stroke = 0.2 * size;
    return 1.0 - smoothstep(BLADES_END.x * stroke, BLADES_END.y * stroke, footprint);
}

// Single blades of a grass, scattered over other ground where it gives way to that.  Each is there or not, as a half
// transparent one would look out of focus, and is of the one colour of its own grass.  Lays them over colour.
//
// size is that of the flecks of the grass, share how much of the ground is of it, strength 0 to 1 how much they show.
void soilDust(SoilPlace at, float size, vec3 blade, float share, float strength, int salt, float footprint,
              inout vec3 colour) {
    if (share <= 0.0 || strength <= 0.0) return;
    // Closer here and further apart there
    float uneven = 0.5 * (soilFour(at, DUST_CLUMPS.x, salt + 2).r + soilFour(at, DUST_CLUMPS.y, salt + 3).r) - 0.5;
    share = clamp(share + DUST_UNEVEN * 4.0 * share * (1.0 - share) * uneven, 0.0, 1.0);
    // Two sizes, whose grids do not line up
    for (int layer = 0; layer < 2; layer++) {
        float stroke = 0.2 * size * (layer == 0 ? 1.45 : 0.9);
        vec2  f;
        ivec2 i    = soilCell(at, vec2(0.0), stroke, layer == 0 ? 0.21 : 0.5, f);
        float edge = 3.0 * footprint / stroke;
        for (int k = 0; k < 4; k++) {
            ivec2 o = ivec2(k & 1, k >> 1);
            vec4  r = soilRandom(i + o, salt + layer);
            if (r.z > share) continue;
            vec4  r2   = fract(r.wzyx * 7.31 + 0.37 * r.yxwz);
            vec2  way  = normalize(r2.xy - 0.5 + 0.001);
            vec2  d    = f - vec2(o) - 0.6 * (r.xy - 0.5);
            vec2  half_ = vec2(mix(0.3, 0.72, r2.z), mix(0.09, 0.22, r2.w));
            // bent a little, one way or the other
            float along = dot(d, way);
            float side  = dot(d, vec2(-way.y, way.x)) + (r2.w - 0.5) * 0.5 * along * along / half_.x;
            float in_   = 1.0 - smoothstep(1.0 - edge, 1.0 + edge, length(vec2(along, side) / half_));
            colour = mix(colour, blade * (1.0 + DUST_TONE * (2.0 * r.w - 1.0)), in_ * strength);
        }
    }
}

// Growth: patches of two colours, with blades and leaves of both lying on them close by.
vec3 soilGrown(SoilPlace at, float size, float share, vec3 first, vec3 second, float footprint, out vec2 slope) {
    vec3  colour = mix(first, second, soilMask(at, 0.4 * size, share, footprint, slope));
    float stroke = 0.2 * size;
    float seen   = soilBladesSeen(size, footprint);
    if (seen > 0.0) {
        vec3 blades = soilStrokes(at, stroke, share, first, second, colour, 42, 0.5, footprint);
        colour      = mix(colour, blades, seen);
    }
    return colour;
}

// The stones of one size that lie at a place: rounded, longer one way than the other, each of one tone.  Puts them on
// what is under them.
void soilStones(SoilPlace at, float size, vec2 radius, float presence, vec3 first, vec3 second, int salt,
                float footprint, inout vec3 colour, inout vec2 slope) {
    vec2  f;
    ivec2 i    = soilCell(at, vec2(0.0), size, 0.5, f);
    float edge = 0.6 * footprint / size;
    float best = 0.0;
    for (int k = 0; k < 4; k++) {
        ivec2 o = ivec2(k & 1, k >> 1);
        vec4  r = soilRandom(i + o, salt);
        if (r.z > presence) continue;
        vec4  r2  = fract(r.wzyx * 7.31);
        vec2  way = normalize(r2.xy - 0.5 + 0.001);
        vec2  d   = f - vec2(o) - 0.6 * (r.xy - 0.5);
        vec2  e   = vec2(dot(d, way) * 0.8, dot(d, vec2(-way.y, way.x)) * 1.25);
        float rad = mix(radius.x, radius.y, r.w * r.w);
        float far = length(e) / rad;
        float in_ = 1.0 - smoothstep(1.0 - edge / rad, 1.0 + edge / rad, far);
        float high = in_ * rad * (1.2 - min(far * far, 1.0));    // which lies on top
        if (high > best) {
            best = high;
            // a few are of the other colour, and every one a little its own
            vec3 stone = mix(first, second, r2.z < 0.2 ? 0.75 : 0.0) * (1.0 + PEBBLE_TONE * (2.0 * r2.w - 1.0));
            colour = mix(colour, stone, in_);
            // domed, so that the light rounds it
            vec2 up = e * vec2(0.8, 1.25) / rad;
            slope = mix(slope, (way * up.x + vec2(-way.y, way.x) * up.y) * (0.5 + far * far) * 1.4, in_);
        }
    }
}

// How far up the beach a place is, in metres: its height, swaying so that what goes by it does not follow a contour.
float soilBeach(SoilPlace at, float footprint) {
    vec2 seen = vec2(soilVisible(9.0, footprint), soilVisible(2.3, footprint));
    float sway = 0.0;
    if (seen.x > 0.0) sway  = 0.2 * seen.x * (soilFourTurned(at, 9.0, 60).r - 0.5);
    if (seen.y > 0.0) sway += 0.08 * seen.y * (soilFour(at, 2.3, 61).r - 0.5);
    return at.height + sway;
}

// Sand, wet by the water and dry further up.  colour is that of dry sand.
vec3 soilWet(vec3 colour, float beach) {
    float shown  = smoothstep(SUNKEN.x, SUNKEN.y, beach);
    float damp   = 1.0 - smoothstep(DAMP_SAND.x, DAMP_SAND.y, beach);
    float soaked = 1.0 - smoothstep(SOAKED.x, SOAKED.y, beach);
    float mark   = 0.25 * (1.0 - smoothstep(0.0, 0.12, abs(beach - TIDE_MARK)));
    return colour * mix(vec3(1.0), DAMP_TONE, max(damp, mark) * shown) * mix(vec3(1.0), SOAKED_TONE, soaked * shown);
}

// Which way the water lies, in xy, and how many metres off it is, from the four points around a place.
vec3 soilSeaward(SoilPlace at) {
    vec2  low  = floor(at.cell), f = at.cell - low;
    ivec2 step = (uRingOrigins[at.ring].xy + ivec2(low)) & (NV - 1);
    vec3  here = vec3(vec2(step + 1) / float(NV), at.ring);
    vec4  turn = 6.2831853 * 255.0 / 256.0 * textureGather(groundColour, here, 2);
    vec4  w    = vec4((1.0 - f.x) * f.y, f.x * f.y, f.x * (1.0 - f.y), (1.0 - f.x) * (1.0 - f.y));
    return vec3(dot(cos(turn), w), dot(sin(turn), w), dot(max(textureGather(groundHeight, here, 2), 0.0), w));
}

// The slope of ripples that run in one of the directions there are.
vec2 soilWaves(SoilPlace at, int way, float size, float bend) {
    float turn  = 6.2831853 * float(way) / float(SAND_WAYS);
    // Whole waves in 4096 m each way, so that they run on across anchors
    vec2  waves = round(vec2(cos(turn), sin(turn)) * (4096.0 / size));
    float phase = fract(dot(at.local, waves / 4096.0) + bend);
    // A long gentle side and a short steep one
    float rise  = smoothstep(0.0, 0.15, phase) - smoothstep(0.62, 0.77, phase);
    return normalize(waves) * (2.2 * rise - 1.3);
}

// The textures of sand and of dead leaves, of SOIL_METRES a side: two layers to each, see uSoils.
layout(binding = 4) uniform sampler2DArray soilTextures;

const int WASHED = 0, SHELLS = 1, LOOSE = 2, LEAVES = 3, ROTTED = 4;    // as in Soil

// Reads one of them, so many times as large as it was painted, with its upward side in one of SAND_WAYS directions, and its height in w.  slope is that of the height over xz.
vec4 soilTexture(SoilPlace at, int which, float larger, int way, out vec2 slope) {
    float turn = 6.2831853 * float(way) / float(SAND_WAYS);
    // Whole repeats in 4096 m each way, so that they run on across anchors
    vec2  up    = round(vec2(cos(turn), sin(turn)) * (4096.0 / (SOIL_METRES * larger)));
    mat2  m     = transpose(mat2(vec2(up.y, -up.x), up)) / 4096.0;
    vec2  uv    = m * at.local, dx = m * at.dx, dy = m * at.dy;
    vec2  tilt  = (textureGrad(soilTextures, vec3(uv, uSoils[which].y), dx, dy).rg * 255.0 - 128.0) / 127.5 * SOIL_SLOPE;
    slope = (vec2(up.y, -up.x) * tilt.x + up * tilt.y) / length(up);
    return textureGrad(soilTextures, vec3(uv, uSoils[which].x), dx, dy);
}

// How much of a place is in patches that take up this share of the ground, with frayed edges.
float soilPatches(SoilPlace at, float share, int salt, float footprint) {
    if (share <= 0.0) return 0.0;
    float n = 0.45 * soilFourTurned(at, SAND_PATCH, salt).r + 0.3 * soilFour(at, 0.6 * SAND_PATCH, salt + 1).g
            + 0.25 * soilFourTurned(at, 0.27 * SAND_PATCH, salt + 1).b;
    float seen = soilVisible(0.35, footprint);
    if (seen > 0.0) n += 0.16 * seen * (soilFour(at, 0.35, salt + 2).r - 0.5);
    // The spread of the sum is less than half of what soilCut goes by
    float cut = 0.5 + 0.42 * (soilCut(share) - 0.5);
    return smoothstep(cut - 0.07, cut + 0.07, n);
}

// Sand: washed smooth in the shallows, with shells above that in places, and else dry and loose.  It is darker where it is
// wet, and has ripples that run along the water.  relief is that of the ripples.
vec3 soilRipples(SoilPlace at, float size, vec3 mean, float relief, float footprint, out vec2 slope) {
    slope = vec2(0.0);
    float beach = soilBeach(at, footprint);
    float close = 1.0 - smoothstep(SAND_FAR.x, SAND_FAR.y, footprint);
    if (close <= 0.0) return soilWet(mean, beach);

    vec3  sea   = soilSeaward(at);
    float land  = sea.z + 14.0 * (soilFour(at, 13.0, 66).r - 0.5);    // uneven, or all would end in lines along the coast

    // ---- Which way: in the nearest of some directions, forking where that changes, as what turned with the coast would tear
    float turn = atan(sea.y, sea.x) / 6.2831853 + 0.07 * (soilFour(at, 17.0, 65).r - 0.5);
    float way  = turn * float(SAND_WAYS);
    int   low  = int(floor(way));
    float next = smoothstep(0.35, 0.65, way - float(low));

    // ---- Which sand
    float washed = soilPatches(at, WASHED_MOST * (1.0 - smoothstep(WASHED_SAND.x, WASHED_SAND.y, beach)), 67, footprint);
    float shelly = soilPatches(at, mix(SHELLS_MOST.x, SHELLS_MOST.y, smoothstep(SHELLS_END.x, SHELLS_END.y, land))
                                   * smoothstep(SHELLS_FROM.x, SHELLS_FROM.y, beach), 70, footprint);
    shelly *= 1.0 - washed;
    float weight[2] = float[2](washed, shelly);
    float left   = 1.0;      // for the loose sand under the others
    vec3  colour = vec3(0.0);
    vec2  tilt;
    for (int sand = 0; sand < LOOSE; sand++) {
        if (weight[sand] <= 0.0 || uSoils[sand].x < 0) continue;
        for (int k = 0; k < 2; k++) {
            float part = weight[sand] * (k == 0 ? 1.0 - next : next);
            if (part <= 0.0) continue;
            vec3 one = soilTexture(at, sand, 1.0, low + k, tilt).rgb;
            part   *= mix(SAND_OVER, 1.0, smoothstep(SHELL_TELLS.x, SHELL_TELLS.y, distance(one, mean)));
            colour += part * one;
            slope  += part * tilt;
            left   -= part;
        }
    }
    // It has no direction
    tilt = vec2(0.0);
    colour += left * (uSoils[LOOSE].x < 0 ? mean : soilTexture(at, LOOSE, 1.0, 3, tilt).rgb);
    slope  += left * tilt;
    colour = mix(mean, colour, close);
    slope *= close;

    // ---- Ripples: close to the water in most places, and fainter and only here and there further up
    float dry  = smoothstep(RIPPLED.x, RIPPLED.y, beach);
    float some = soilFourTurned(at, 11.0, 63).r;
    some = mix(0.7 * smoothstep(0.25, 0.6, some), 0.45 * smoothstep(0.5, 0.75, some), dry);
    // Under the other sands as much as is seen of the loose one
    some *= soilVisible(0.5 * size, footprint) * left * (1.0 - smoothstep(RIPPLES_END.x, RIPPLES_END.y, land));
    if (some > 0.0) {
        float bend = 1.1 * soilNoise(at, vec2(0.0), 2.6, 62).x;
        if (next < 1.0) slope += relief * some * (1.0 - next) * soilWaves(at, low, size, bend);
        if (next > 0.0) slope += relief * some * next * soilWaves(at, low + 1, size, bend);
    }
    return soilWet(colour, beach);
}

// ---- Shingle ------------------------------------------------------------

const int SAND_KIND = 1;    // GroundType.SAND

// Metres above the sea up to which stones are wet through, and from where on they are dry.
const vec2  STONE_DRY    = vec2(0.1, 0.8);
const vec3  STONE_WET    = vec3(0.71, 0.71, 0.70);
const vec2  STONE_GROWN  = vec2(-1.6, -0.3);    // metres up below which weed grows on them
const vec3  STONE_WEED   = vec3(0.90, 0.98, 0.82);
const float STONE_BLOTCH = 0.35;                // how much of the patches of other ground it has
const vec3  COBBLES      = vec3(2.1, 5.0, 11.0);    // sizes of the larger stones, in those of the small ones
const vec3  COBBLY       = vec3(0.42, 0.40, 0.26);  // and how thick each lies in the middle of a drift
const float COBBLE_DRIFT = 7.0;                 // metres across the drifts
const float DUSTING      = 6.0;                 // and from where there is more sand to where there is less

vec3 soilStoneWet(float beach) {
    return mix(STONE_WET, vec3(1.0), smoothstep(STONE_DRY.x, STONE_DRY.y, beach))
         * mix(STONE_WEED, vec3(1.0), smoothstep(STONE_GROWN.x, STONE_GROWN.y, beach));
}

// The sand that is dusted over it, from too far off to see its ripples.
vec3 soilShingleSand(float beach) {
    return soilWet(mix(uColours[SAND_KIND].rgb, uSeconds[SAND_KIND].rgb, uColours[SAND_KIND].w), beach);
}

// The larger stones, on top of what is there, each size for as long as a pixel can see it.  presence is times COBBLY.
void soilCobbles(SoilPlace at, float size, float presence, vec3 first, vec3 second, float footprint,
                 inout vec3 colour, inout vec2 slope) {
    for (int i = 0; i < 3; i++) {
        float one  = COBBLES[i] * size;
        float seen = 1.0 - smoothstep(0.35 * one, 0.9 * one, footprint);
        if (seen <= 0.0 || presence <= 0.0) continue;
        vec3 stones = colour;
        vec2 domed  = slope;
        soilStones(at, one, vec2(0.16, 0.36), COBBLY[i] * presence, first, second, 53 + i, footprint, stones, domed);
        colour = mix(colour, stones, seen);
        slope  = mix(slope, domed, seen);
    }
}

// Loose stones of mixed sizes on finer grit, with a little sand dusted over them and the larger ones in drifts.
vec3 soilPebbles(SoilPlace at, float size, float share, vec3 first, vec3 second, float footprint, out vec2 slope) {
    slope = vec2(0.0);
    float beach = soilBeach(at, footprint);
    vec3  wet   = soilStoneWet(beach);
    first  *= wet;
    second *= wet;
    vec3  colour = mix(first, second, share);

    float seen = 1.0 - smoothstep(0.35 * size, 1.1 * size, footprint);
    if (seen > 0.0) {
        // the grit is as much darker than the whole as the stones are lighter
        vec3  close = mix(first, second, clamp(1.45 * share, 0.0, 1.0));
        float grit  = soilVisible(0.16 * size, footprint);
        if (grit > 0.0) {
            float n = soilNoise(at, vec2(0.0), 0.16 * size, 51).x;
            float e = 0.02 + 2.0 * footprint / size;
            close *= 1.0 + 0.11 * grit * (2.0 * smoothstep(0.5 - e, 0.5 + e, n) - 1.0);
        }
        soilStones(at, 0.7 * size, vec2(0.2, 0.6), 0.75, first, second, 52, footprint, close, slope);
        slope *= seen;
        colour = mix(colour, close, seen);
    }

    // Soft, or it would show as patches
    float sandy = uShingleDampSecond.w * mix(1.0, 2.0 * soilFourTurned(at, DUSTING, 56).r, soilVisible(DUSTING, footprint));
    colour = mix(colour, soilShingleSand(beach), sandy);

    float drift = mix(0.5, smoothstep(0.3, 0.7, soilFourTurned(at, COBBLE_DRIFT, 59).r), soilVisible(COBBLE_DRIFT, footprint));
    soilCobbles(at, size, mix(0.15, 1.0, drift), first, second, footprint, colour, slope);
    return colour;
}

// ---- Dead leaves --------------------------------------------------------

// Metres from the camera of what is asked about: to be set before, as lushHere.
float awayHere = 0.0;

const float LITTER_LARGER = 4.0;                // times the size that the leaves are painted in
const vec2  LITTER_FAR   = vec2(0.35, 1.00);    // metres to a pixel over which leaves turn into their mean colour
const float LITTER_PART  = 38.0;                // metres after which the leaves are turned another way, or one would see them repeat
const float LITTER_TURNS = 9.0;                 // how many ways there are
const float LITTER_OVER  = 14.0;                // how sharply the higher of two leaves hides the lower where two of these meet
const float ROTTED_DARK  = 0.80;                // times the colour of whole leaves
const vec2  MOSS_PIECES  = vec2(3.40, 0.48);    // metres across the pieces of moss, and across their frayed edges
const float MOSS_SOFT    = 0.20;                // how gradually it ends
const float MOSS_UNDER   = 1.6;                 // how much leaves that stand out of it keep clear of it
const float MOSS_THIN    = 0.45;                // how much of the light and dark of the leaves under it is seen
const vec3  MOSS_YOUNG   = vec3(1.12, 1.05, 0.90), MOSS_OLD = vec3(0.88, 0.95, 1.10);    // times its colour
const vec2  CANOPY       = vec2(0.35, 0.95);    // of the way to where trees end: over this the floor takes the colour of the forest

float soilLight(vec3 colour) { return dot(colour, vec3(0.30, 0.59, 0.11)); }

// Dead leaves of one mean colour, in patches rotted, with pieces of moss between them.
vec3 soilLitter(SoilPlace at, float rotten, float mossy, vec3 mean, vec3 moss, float footprint, out vec2 slope) {
    slope = vec2(0.0);
    float close = 1.0 - smoothstep(LITTER_FAR.x, LITTER_FAR.y, footprint);
    vec3  whole = mix(mean, moss, mossy);
    if (close <= 0.0) return whole;

    float part   = LITTER_TURNS * soilFourTurned(at, LITTER_PART, 195).r;
    int   low    = int(floor(part));
    float next   = smoothstep(0.35, 0.65, part - float(low));
    float rotted = soilPatches(at, rotten, 196, footprint);

    // Of those that meet at a place the one that lies highest, so that leaves lie over leaves
    vec4  found = vec4(0.0);    // w: how far it stands above the mean
    float sum   = 0.0;
    for (int i = 0; i < 4; i++) {
        int   which = LEAVES + (i >> 1), side = i & 1;
        float share = (which == LEAVES ? 1.0 - rotted : rotted) * (side == 0 ? 1.0 - next : next);
        if (share <= 0.001) continue;
        vec2 tilt;
        vec4 one   = soilTexture(at, which, LITTER_LARGER, 7 * (low + side), tilt);
        vec4 all  = textureLod(soilTextures, vec3(0.5, 0.5, uSoils[which].x), 20.0);
        one.rgb   *= mean / all.rgb * (which == LEAVES ? 1.0 : ROTTED_DARK) / (1.0 - rotten * (1.0 - ROTTED_DARK));
        one.a     -= all.a;
        share     *= exp(LITTER_OVER * one.a);
        found     += share * one;
        slope     += share * tilt;
        sum       += share;
    }
    found /= sum;
    slope /= sum;

    float shown = soilVisible(MOSS_PIECES.x, footprint), green = mossy;
    if (shown > 0.0) {
        float n = 0.5 + 1.4142 * (soilNoise(at, vec2(0.0), MOSS_PIECES.x, 199).x + soilTurned(at, 0.6 * MOSS_PIECES.x, 200).x - 1.0);
        float fine = soilVisible(MOSS_PIECES.y, footprint);
        if (fine > 0.0) n += 0.5 * fine * (soilNoise(at, vec2(0.0), MOSS_PIECES.y, 201).x - 0.5);
        float cut = soilCut(mossy);
        green = mix(mossy, smoothstep(cut - MOSS_SOFT, cut + MOSS_SOFT, n - MOSS_UNDER * found.a), shown);
    }
    if (green > 0.0) {
        moss *= mix(MOSS_OLD, MOSS_YOUNG, soilFour(at, 11.0, 202).r);
        moss *= mix(1.0, min(soilLight(found.rgb) / soilLight(mean), 1.6), MOSS_THIN);
        float shoots = soilVisible(0.09, footprint);
        if (shoots > 0.0) moss *= 1.0 + 0.45 * shoots * (soilNoise(at, vec2(0.0), 0.09, 203).x - 0.5);
        found.rgb = mix(found.rgb, moss, green);
        slope    *= 1.0 - 0.6 * green;
    }
    slope *= close;
    return mix(whole, found.rgb, close);
}

// ---- The look of a kind -------------------------------------------------

// What one kind of ground looks like close up at a place: its colour, and the slope of its unevenness.  All that sets
// one kind apart from another is here.
vec3 soilLook(SoilPlace at, int kind, float damp, Growth growth, float footprint, out vec2 slope) {
    vec4  look = vec4(uColours[kind].w, uSeconds[kind].w, uLooks[kind].xy);    // share, size, relief, style
    vec3  first, other;
    groundColours(kind, damp, first, other);

    // Bare patches take some of the share, and the ground around them the rest
    float share = soilShare(look.x, growth);
    float bare  = BARE * min(look.x, share);
    float cut   = soilCut(bare);
    float edge  = 0.02 + 0.4 * footprint;
    // Frayed by finer noise, or the patches would be smooth blots
    float frayed = growth.bare;
    float ragged = soilVisible(0.3, footprint);
    if (ragged > 0.0) frayed += 0.6 * ragged * (soilNoise(at, vec2(0.0), 0.3, 46).x - 0.5);
    float patched = mix(bare, smoothstep(cut - edge, cut + edge, frayed), growth.seen);
    float left    = mix(max(share - BARE_SHARE * bare, 0.0) / (1.0 - bare), BARE_SHARE, patched);

    vec3 colour;
    if (look.w > 1.5) {
        colour = soilPebbles(at, look.y, mix(look.x, left, STONE_BLOTCH), first, other, footprint, slope);
    } else if (look.w > 0.5) {
        colour = soilRipples(at, look.y, mix(first, other, look.x), look.z, footprint, slope);
        // in loose patches, as wind leaves it
        float straw = uLooks[kind].w;
        if (straw > 0.0) soilDust(at, STRAW_SIZE, STRAW, clamp(straw * (1.0 + growth.rich), 0.0, 1.0), soilBladesSeen(STRAW_SIZE, footprint), 170, footprint, colour);
        return colour;     // its slope is whole already
    } else if (uLitter[kind].w >= 0.0 && min(uSoils[LEAVES].x, uSoils[ROTTED].x) >= 0) {
        return soilLitter(at, uLitter[kind].w, left, first, other, footprint, slope);    // and so is this
    } else {
        colour = soilGrown(at, look.y, left, first, other, footprint, slope);
    }
    slope *= look.z;
    return colour;
}

// ---- Which kind -------------------------------------------------------

// How much of the ground around a place is of each kind, which comes to 1 in all.
struct Kinds {
    float share[GROUND_TYPES];
    int   first;        // one that is there
    bool  mixed;        // whether there are others
};

// Adds what a ring has around a place: its sixteen nearest points, weighted by a cubic B-spline, which leaves neither
// corners nor lines where one cell ends.
void soilAround(inout Kinds kinds, int ring, vec2 cell, float weight) {
    vec2 low = clamp(floor(cell), vec2(1.0), vec2(NQ - 2));
    vec2 f   = clamp(cell - low, 0.0, 1.0), g = 1.0 - f;
    vec2 w[4] = vec2[4](g * g * g / 6.0, (4.0 - 6.0 * f * f + 3.0 * f * f * f) / 6.0,
                        (4.0 - 6.0 * g * g + 3.0 * g * g * g) / 6.0, f * f * f / 6.0);
    for (int k = 0; k < 4; k++) {
        ivec2 o    = 2 * ivec2(k & 1, k >> 1);
        ivec2 step = (uRingOrigins[ring].xy + ivec2(low) + o - 1) & (NV - 1);
        ivec4 four = ivec4(textureGather(groundColour, vec3(vec2(step + 1) / float(NV), ring), 0) * 255.0 + 0.5);
        if (kinds.first < 0) kinds.first = four.x;
        kinds.mixed = kinds.mixed || four != ivec4(kinds.first);
        vec4  part = weight * vec4(w[o.x].x * w[o.y + 1].y, w[o.x + 1].x * w[o.y + 1].y,
                                   w[o.x + 1].x * w[o.y].y, w[o.x].x * w[o.y].y);
        for (int i = 0; i < 4; i++) kinds.share[four[i]] += part[i];
    }
}

// Whether a kind is mud: the only one that is neither loose nor any different under water.
bool soilMud(int kind) { return uLooks[kind].y < 0.5 && uBeds[kind].w < 0.0; }

// Lets mud run out over a wider stretch, whatever lies beside it.  around is what there is in that, height metres above the sea.
void soilMudOut(inout Kinds kinds, Kinds around, float height) {
    float here = 0.0, wide = 0.0, rest = 0.0;
    int   mud  = -1;
    for (int i = 0; i < GROUND_TYPES; i++) {
        if (soilMud(i)) {
            mud  = i;
            here = kinds.share[i];
            wide = around.share[i];
        } else {
            // A little of what is around, for where there is nothing but mud here
            around.share[i] = kinds.share[i] + 0.05 * around.share[i];
            rest += around.share[i];
        }
    }
    float share = mix(here, wide, here < wide ? 1.0 - smoothstep(MUD_LOW.x, MUD_LOW.y, height) : smoothstep(MUD_BROAD.x, MUD_BROAD.y, wide));
    if (mud < 0 || rest <= 0.0 || abs(share - here) < 0.001) return;
    for (int i = 0; i < GROUND_TYPES; i++) kinds.share[i] = i == mud ? share : (1.0 - share) * around.share[i] / rest;
    kinds.mixed = true;
}

// Shares out what of a place grows among the kinds that do as it is over a wider stretch around, so that they run
// into each other over a longer way than into bare ground, and mud into that as well.  ring and cell are those of the
// kinds, morph how far that ring has turned into the next, height the metres above the sea.
void soilWiden(inout Kinds kinds, int ring, vec2 cell, float morph, float height) {
    float grown = 0.0;
    for (int i = 0; i < GROUND_TYPES; i++) if (uLooks[i].y < 0.5) grown += kinds.share[i];
    if (grown <= 0.0 && height > MUD_LOW.y) return;

    int wide = min(ring + GROWN_WIDER, LOD_COUNT - 1);
    for (int finer = ring; finer < wide; finer++) {
        cell = (vec2(uRingOrigins[finer].xy - 2 * uRingOrigins[finer + 1].xy) + cell) * 0.5;
    }
    Kinds around;
    for (int i = 0; i < GROUND_TYPES; i++) around.share[i] = 0.0;
    around.first = -1;
    around.mixed = false;
    if (wide + 1 >= LOD_COUNT) morph = 0.0;
    if (morph < 1.0) soilAround(around, wide, cell, 1.0 - morph);
    if (morph > 0.0) {
        soilAround(around, wide + 1, (vec2(uRingOrigins[wide].xy - 2 * uRingOrigins[wide + 1].xy) + cell) * 0.5, morph);
    }
    if (!kinds.mixed && !around.mixed && kinds.first == around.first) return;
    Kinds all = around;

    // A little of what is here, for where nothing around grows
    float sum = 0.0;
    for (int i = 0; i < GROUND_TYPES; i++) {
        if (uLooks[i].y >= 0.5) continue;
        around.share[i] += 0.05 * kinds.share[i];
        sum += around.share[i];
    }
    if (grown > 0.0) {
        for (int i = 0; i < GROUND_TYPES; i++) if (uLooks[i].y < 0.5) kinds.share[i] = grown * around.share[i] / sum;
        kinds.mixed = true;
    }
    soilMudOut(kinds, all, height);
}

// Loose ground that lies on other loose ground: in clumps, and pebbles one by one beyond them.  share is that of the
// kind over, whose look is in colour and slope to begin with; what comes out there is both.
void soilScattered(SoilPlace at, int over, float damp, float share, float footprint, vec3 below, vec2 belowSlope,
                   inout vec3 colour, inout vec2 slope) {
    vec3 seen = vec3(soilVisible(LOOSE_CLUMPS.x, footprint), soilVisible(LOOSE_CLUMPS.y, footprint),
                     soilVisible(LOOSE_CLUMPS.z, footprint));
    float clump = 0.5 * seen.x * (soilFourTurned(at, LOOSE_CLUMPS.x, 150).r - 0.5)
                + 0.35 * seen.y * (soilFour(at, LOOSE_CLUMPS.y, 151).r + soilFourTurned(at, 0.7 * LOOSE_CLUMPS.y, 152).r - 1.0);
    float frayed = 0.15 * seen.z * (soilFour(at, LOOSE_CLUMPS.z, 153).r + soilFourTurned(at, 0.7 * LOOSE_CLUMPS.z, 154).r - 1.0);
    float sway   = LOOSE_CLUMPY * 4.0 * share * (1.0 - share);
    float here   = share + sway * clump;
    float whole  = smoothstep(0.42, 0.78, here + 1.6 * sway * frayed);
    colour = mix(below, colour, whole);
    slope  = mix(belowSlope, slope, whole);

    // The pebbles of the bed go on where the grit between them has ended
    float size  = uSeconds[over].w;
    float loose = smoothstep(0.02, 0.45, share + 0.6 * sway * clump) * (1.0 - whole);
    if (uLooks[over].y < 1.5 || loose <= 0.0 || footprint > COBBLES.z * size) return;
    vec3 first, second;
    groundColours(over, damp, first, second);
    vec3 wet = soilStoneWet(soilBeach(at, footprint));
    first  *= wet;
    second *= wet;
    float shown = 1.0 - smoothstep(STONES_END.x * size, STONES_END.y * size, footprint);
    if (shown > 0.0) {
        vec3 stones = colour;
        vec2 domed  = slope;
        soilStones(at, 0.7 * size, vec2(0.2, 0.6), 0.75 * loose, first, second, 52, footprint, stones, domed);
        colour = mix(colour, stones, shown);
        slope  = mix(slope, domed, shown);
    }
    soilCobbles(at, size, 0.7 * loose, first, second, footprint, colour, slope);
}

// The colour of a kind from too far off to tell its pieces apart.
vec3 soilMean(SoilPlace at, int type, float damp, Growth growth, float footprint) {
    vec3 first, second;
    groundColours(type, damp, first, second);
    float share = uColours[type].w;
    if (uLooks[type].y == 1.0) return soilWet(mix(first, second, share), soilBeach(at, footprint));
    if (uLooks[type].y > 1.5) {
        float beach = soilBeach(at, footprint);
        vec3  stone = mix(first, second, mix(share, soilShare(share, growth), STONE_BLOTCH)) * soilStoneWet(beach);
        return mix(stone, soilShingleSand(beach), uShingleDampSecond.w);
    }
    vec3 whole = mix(first, second, soilShare(share, growth));
    if (uLitter[type].w < 0.0) return whole;
    return mix(whole, uLitter[type].rgb, smoothstep(CANOPY.x, CANOPY.y, awayHere / uWitheredSecond.w));
}

// How two kinds of ground run into each other: the one place that says which pair does it how.  a is the one there is more
// of, share that of b.  The same comes out with the two the other way round.
vec3 soilMeeting(SoilPlace at, int a, int b, float damp, float share, float footprint, vec3 lookA, vec2 slopeA,
                 vec3 lookB, vec2 slopeB, out vec2 slope) {
    float styleA = uLooks[a].y, styleB = uLooks[b].y;
    bool  growsA = styleA < 0.5, growsB = styleB < 0.5;

    // Sand of the sea bed and of the beach are one
    if (styleA == 1.0 && styleB == 1.0) {
        slope = mix(slopeA, slopeB, share);
        return mix(lookA, lookB, share);
    }

    if (!growsA && !growsB) {
        // Loose ground: clumps of one on the other
        bool over = styleA > styleB || (styleA == styleB && a < b);
        vec3 colour = over ? lookA : lookB;
        slope       = over ? slopeA : slopeB;
        soilScattered(at, over ? a : b, damp, over ? 1.0 - share : share, footprint,
                      over ? lookB : lookA, over ? slopeB : slopeA, colour, slope);
        return colour;
    }

    // Mud on loose ground: a long fade, in damp patches
    if ((soilMud(a) && !growsB) || (soilMud(b) && !growsA)) {
        float patchy = soilVisible(MUD_PATCHES.x, footprint) * (soilFourTurned(at, MUD_PATCHES.x, 155).r - 0.5)
                     + 0.6 * soilVisible(MUD_PATCHES.y, footprint) * (soilFour(at, MUD_PATCHES.y, 156).r - 0.5);
        share = clamp(share + (growsA ? -1.0 : 1.0) * MUD_PATCHY * 4.0 * share * (1.0 - share) * patchy, 0.0, 1.0);
        slope = mix(slopeA, slopeB, share);
        return mix(lookA, lookB, share);
    }

    // Something that grows: single blades, and an even fade from where they cannot be seen
    share = clamp(0.5 + (share - 0.5) * GROWN_TIGHT, 0.0, 1.0);
    slope = mix(slopeA, slopeB, share);
    vec3  even = mix(lookA, lookB, share);
    float seen = soilBladesSeen(min(growsA ? uSeconds[a].w : 1e9, growsB ? uSeconds[b].w : 1e9), footprint);
    if (seen <= 0.0) return even;

    // The ground under them changes over a short way, and they lie far out over the other
    vec2 turn = growsA && growsB ? vec2(0.35, 0.65) : growsA ? vec2(0.05, 0.4) : vec2(0.6, 0.95);
    vec3 dust = mix(lookA, lookB, smoothstep(turn.x, turn.y, share));
    vec3 bladeA, bladeB, rest;
    groundColours(a, damp, bladeA, rest);
    groundColours(b, damp, bladeB, rest);
    // Salted by their kinds and laid in the order of those, so that nothing changes where the two change places
    float strongA = smoothstep(0.1, 0.4, share), strongB = 1.0 - smoothstep(0.6, 0.9, share);
    int   saltA = 130 + 4 * a, saltB = 130 + 4 * b;
    if (growsA && a > b) soilDust(at, uSeconds[a].w, bladeA, 1.0 - share, strongA, saltA, footprint, dust);
    if (growsB)          soilDust(at, uSeconds[b].w, bladeB, share, strongB, saltB, footprint, dust);
    if (growsA && a < b) soilDust(at, uSeconds[a].w, bladeA, 1.0 - share, strongA, saltA, footprint, dust);
    return mix(even, dust, seen);
}

// ---- Under fresh water ------------------------------------------------

layout(binding = 8) uniform sampler2DArray groundWater;    // x: metres above the ground, yz: flow, metres a second

const vec2  BED_FROM   = vec2(-0.30, 0.08);  // metres of water over which the bed begins: a wet strip of the bank is part of it
const float BED_PATCH  = 1.7;                // metres across the patches of the two silts
const float BED_DRIFTS = 3.4;                // and across the drifts that its stones lie in
const vec2  BED_STONES = vec2(0.30, 0.85);   // metres from one stone to the next, of the small and the large
const float BED_SILTED = 0.35;               // how much of the colour of the silt the stones have
const vec3  BED_LEAVES = vec3(0.50, 0.35, 0.19);

float soilWaterOf(int ring, vec2 cell) {
    vec2  low  = floor(cell), f = cell - low;
    ivec2 step = (uRingOrigins[ring].xy + ivec2(low)) & (NV - 1);
    vec4  four = max(textureGather(groundWater, vec3(vec2(step + 1) / float(NV), ring), 0), -2.0);
    return dot(four, vec4((1.0 - f.x) * f.y, f.x * f.y, f.x * (1.0 - f.y), (1.0 - f.x) * (1.0 - f.y)));
}

// How much of a place is the bed of a stream, 0 to 1.  From the points of the drawn ring itself, unlike the kinds: a stream is
// narrower than what those go by.
float soilUnder(SoilPlace at, float footprint) {
    float water = soilWaterOf(at.ring, at.cell);
    if (at.ring + 1 < LOD_COUNT) {
        vec2  off   = abs(uRings[at.ring].xy / uRings[at.ring].z + at.cell - float(NV / 2));
        float morph = smoothstep(MORPH_START, MORPH_END, max(off.x, off.y));
        if (morph > 0.0) {
            vec2 cell = (vec2(uRingOrigins[at.ring].xy - 2 * uRingOrigins[at.ring + 1].xy) + at.cell) * 0.5;
            water = mix(water, soilWaterOf(at.ring + 1, cell), morph);
        }
    }
    if (water < -0.7) return 0.0;
    vec2 seen = vec2(soilVisible(1.3, footprint), soilVisible(0.3, footprint));
    if (seen.x > 0.0) water += 0.45 * seen.x * (soilFourTurned(at, 1.3, 180).r - 0.5);
    if (seen.y > 0.0) water += 0.20 * seen.y * (soilFour(at, 0.3, 181).r - 0.5);
    return smoothstep(BED_FROM.x, BED_FROM.y, water);
}

// The bed itself: bed and other are as in uBeds and uBedSeconds.
vec3 soilBed(SoilPlace at, vec4 bed, vec4 other, float damp, float footprint, out vec2 slope) {
    vec3 stone, stoneOther;
    groundColours(int(uShingleDamp.w), damp, stone, stoneOther);
    stone      = mix(stone, bed.rgb, BED_SILTED);
    stoneOther = mix(stoneOther, bed.rgb, BED_SILTED);

    vec3  colour = mix(bed.rgb, other.rgb, soilMask(at, BED_PATCH, 0.42, footprint, slope));
    slope *= 0.15;
    float grain = soilVisible(0.09, footprint);
    if (grain > 0.0) colour *= 1.0 + 0.10 * grain * (soilNoise(at, vec2(0.0), 0.09, 182).x - 0.5);
    if (other.w > 0.0) soilDust(at, 0.75, BED_LEAVES, other.w, soilBladesSeen(0.75, footprint), 183, footprint, colour);

    float drift = smoothstep(0.30, 0.70, soilFourTurned(at, BED_DRIFTS, 188).r);
    float some  = clamp(bed.w * mix(0.35, 1.65, drift), 0.0, 1.0);
    float near  = 1.0 - smoothstep(0.35 * BED_STONES.y, 1.1 * BED_STONES.y, footprint);
    vec3  mean  = mix(colour, mix(stone, stoneOther, 0.15), 0.45 * some);
    if (near <= 0.0) return mean;
    soilStones(at, BED_STONES.x, vec2(0.2, 0.55), some, stone, stoneOther, 189, footprint, colour, slope);
    soilStones(at, BED_STONES.y, vec2(0.16, 0.36), 0.7 * some, stone, stoneOther, 190, footprint, colour, slope);
    slope *= near;
    return mix(mean, colour, near);
}

// The soil at a place of the drawn ground.  n is the smooth normal there, footprint the metres of map that one pixel
// covers, which the caller takes where all pixels of a block still do the same.  lushHere has to be set.
Soil soilAt(SoilPlace at, vec3 n, float damp, float footprint) {
    // ---- the kinds around, close by from a coarser ring than is drawn, whose points lie far enough apart for a fade
    int  ring = max(at.ring, FADE_RING);
    vec2 cell = at.cell;
    for (int finer = at.ring; finer < ring; finer++) {
        cell = (vec2(uRingOrigins[finer].xy - 2 * uRingOrigins[finer + 1].xy) + cell) * 0.5;
    }

    // Over its outer part a ring turns into the next coarser one, the colour as the shape does
    float morph = 0.0;
    if (at.ring == ring && ring + 1 < LOD_COUNT) {
        vec2 off = abs(uRings[ring].xy / uRings[ring].z + cell - float(NV / 2));
        morph = smoothstep(MORPH_START, MORPH_END, max(off.x, off.y));
    }
    Kinds kinds;
    for (int i = 0; i < GROUND_TYPES; i++) kinds.share[i] = 0.0;
    kinds.first = -1;
    kinds.mixed = false;
    if (morph < 1.0) soilAround(kinds, ring, cell, 1.0 - morph);
    if (morph > 0.0) {
        soilAround(kinds, ring + 1, (vec2(uRingOrigins[ring].xy - 2 * uRingOrigins[ring + 1].xy) + cell) * 0.5, morph);
    }

    soilWiden(kinds, ring, cell, morph, at.height);

    // ---- the mean colour of what is around, and the kinds there is most of
    Growth growth = soilGrowth(at, footprint);
    float far     = smoothstep(FAR.x, FAR.y, footprint);
    int   winner = kinds.first, runner = kinds.first, last = kinds.first;
    float best   = 1.0, second = 0.0, third = 0.0, fourth = 0.0;
    vec3  mean   = vec3(0.0);
    float grows[GRASSES];
    for (int i = 0; i < GRASSES; i++) grows[i] = kinds.mixed ? 0.0 : uGrass[2 * winner + i / 4][i % 4];
    // Nearly everywhere there is but one kind around
    if (!kinds.mixed) {
        mean = soilMean(at, winner, damp, growth, footprint);
    } else {
        best = 0.0;
        for (int type = 0; type < GROUND_TYPES; type++) {
            float share = kinds.share[type];
            if (share <= 0.0) continue;
            mean  += share * soilMean(at, type, damp, growth, footprint);
            for (int i = 0; i < GRASSES; i++) grows[i] += share * uGrass[2 * type + i / 4][i % 4];
            if (share > best) {
                fourth = third;
                third  = second;
                last   = runner;
                second = best;
                runner = winner;
                best   = share;
                winner = type;
            } else if (share > second) {
                fourth = third;
                third  = second;
                last   = runner;
                second = share;
                runner = type;
            } else if (share > third) {
                fourth = third;
                third  = share;
                last   = type;
            } else {
                fourth = max(fourth, share);
            }
        }
    }

    vec3 colour = mean;
    vec2 slope  = vec2(0.0);
    if (far < 1.0) {
        vec3 near = soilLook(at, winner, damp, growth, footprint, slope);
        // Counted from the fourth, so that it can take the place of the third without a jump
        float other = second - fourth;
        if (other > 0.004) {
            float share = other / (best + second - 2.0 * fourth);
            vec2  under;
            vec3  beside = soilLook(at, runner, damp, growth, footprint, under);
            float rest   = max(third - fourth, 0.0);

            // The two there is most of, each running into the other in its own way
            vec2 pairSlope;
            vec3 pair = soilMeeting(at, winner, runner, damp, share, footprint, near, slope, beside, under, pairSlope);
            // Where a third is about to take the place of the second, an even mix of all: the pairs would not agree
            if (rest > 0.004) {
                vec2  thirdSlope;
                vec3  thirdLook = soilLook(at, last, damp, growth, footprint, thirdSlope);
                float sum  = best + second + third - 3.0 * fourth;
                vec3  part = vec3(best - fourth, other, rest) / sum;
                float even = smoothstep(0.0, 1.0, rest / other);
                pair      = mix(mix(pair, thirdLook, part.z), near * part.x + beside * part.y + thirdLook * part.z, even);
                pairSlope = slope * part.x + under * part.y + thirdSlope * part.z;
            }
            near  = pair;
            slope = pairSlope;
        }
        colour = mix(near, mean, far);
        slope *= 1.0 - far;
    }
    // ---- the bed of a stream, of what the kinds around leave there
    float under = soilUnder(at, footprint);
    if (under > 0.0) {
        vec4  bed = vec4(0.0), other = vec4(0.0);
        float has = 0.0;
        for (int type = 0; type < GROUND_TYPES; type++) {
            float share = kinds.share[type];
            if (share <= 0.0 || uBeds[type].w < 0.0) continue;
            has   += share;
            bed   += share * uBeds[type];
            other += share * uBedSeconds[type];
        }
        if (has > 0.004) {
            vec2 bedSlope;
            vec3 bedColour = soilBed(at, bed / has, other / has, damp, footprint, bedSlope);
            under *= has;
            colour = mix(colour, bedColour, under);
            slope  = mix(slope, bedSlope, under);
            for (int i = 0; i < GRASSES; i++) grows[i] *= 1.0 - under;
        }
    }

    vec3 blade, rest;
    groundColours(winner, damp, blade, rest);
    return Soil(colour, normalize(n - vec3(slope.x, 0.0, slope.y)), blade, grows);
}