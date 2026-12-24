// The ground between the rocks, worked out for every pixel: which kind of ground it is, and the flecks, ripples or
// pebbles of that kind.  Needs common/ground.glsl, which holds the table of kinds.
//
// Everything is a function of the place in the world.  All of it is noise, thresholded so that pieces have edges, and
// each size of noise is left out once a pixel cannot see it, leaving its share of each colour, so that the colour of a
// stretch of ground is the same from any distance.  Nothing is shaded here: the relief only tilts the normal.

struct Soil {
    vec3 colour;    // gamma-encoded, as it is in the light
    vec3 normal;
};

// A point of the drawn ground.
struct SoilPlace {
    int   ring;
    vec2  cell;     // in the ring's cells, fractions and all
    ivec2 anchor;   // whole stretches of 4096 m
    vec2  local;    // metres from the anchor, small enough to be exact
};

SoilPlace soilPlace(int ring, vec2 cell) {
    int   spacing = int(uRings[ring].z);
    ivec2 origin  = uRingOrigins[ring].xy * spacing;
    ivec2 anchor  = origin >> 12;
    return SoilPlace(ring, cell, anchor, vec2(origin - (anchor << 12)) + cell * float(spacing));
}

// ---- Strength --------------------------------------------------------

const vec2  WARP        = vec2(3.4, 2.4);        // metres that borders between kinds wander, broad and fine
const float BORDER      = 3.0;               // how much noise counts against the nearness of a kind
const vec2  FAR         = vec2(0.35, 1.2);   // metres to a pixel over which borders turn into blended mean colours
const float PATCHES     = 0.6;               // of a kind's share: how much more or less of it a patch has
const float BARE        = 0.3;               // of a kind's share: taken by patches that are all but the second colour
const float BARE_SHARE  = 0.9;               // of the second colour in those
const float SAND_PATCH  = 0.18;              // of the second colour: how much broad patches of sand differ
const float BLADES      = 0.13;              // how much lighter and darker one blade or leaf is than the next
const vec3  SHELL       = vec3(0.98, 0.95, 0.86);
const float SHELL_SHARE = 0.02;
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

// Four noises at once, for where the smoothness of the filter is good enough.
vec4 soilFour(SoilPlace at, float size, int salt) {
    vec2  f;
    ivec2 i = soilCell(at, vec2(0.0), size, 0.0, f);
    vec2  u = f * f * (3.0 - 2.0 * f);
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

    vec3  n     = soilNoise(at, vec2(0.0), size, 40);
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

// Growth: patches of two colours, with blades and leaves of both lying on them close by.
vec3 soilGrown(SoilPlace at, float size, float share, vec3 first, vec3 second, float footprint, out vec2 slope) {
    vec3  colour = mix(first, second, soilMask(at, 0.4 * size, share, footprint, slope));
    float stroke = 0.2 * size;
    float seen   = 1.0 - smoothstep(0.25 * stroke, 0.7 * stroke, footprint);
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

// Loose stones of mixed sizes on finer grit.
vec3 soilPebbles(SoilPlace at, float size, float share, vec3 first, vec3 second, float footprint, out vec2 slope) {
    slope = vec2(0.0);
    vec3  mean = mix(first, second, share);
    float seen = 1.0 - smoothstep(0.35 * size, 1.1 * size, footprint);
    if (seen <= 0.0) return mean;

    // the grit is as much darker than the whole as the stones are lighter
    vec3  colour = mix(first, second, clamp(1.45 * share, 0.0, 1.0));
    float grit   = soilVisible(0.16 * size, footprint);
    if (grit > 0.0) {
        float n = soilNoise(at, vec2(0.0), 0.16 * size, 51).x;
        float e = 0.02 + 2.0 * footprint / size;
        colour *= 1.0 + 0.11 * grit * (2.0 * smoothstep(0.5 - e, 0.5 + e, n) - 1.0);
    }
    soilStones(at, 0.7 * size, vec2(0.2, 0.6), 0.75, first, second, 52, footprint, colour, slope);
    soilStones(at, 2.1 * size, vec2(0.2, 0.33), 0.3, first, second, 53, footprint, colour, slope);
    slope *= seen;
    return mix(mean, colour, seen);
}

// Ripples in sand, grains of its second colour, and bits of shell.
vec3 soilRipples(SoilPlace at, float size, float share, vec3 first, vec3 second, float footprint, out vec2 slope) {
    vec2  grain;
    float mask   = soilMask(at, 0.2 * size, share, footprint, grain);
    vec3  colour = mix(first, second, mask);
    float shells = soilVisible(0.05, footprint);
    if (shells > 0.0) {
        float bit = smoothstep(0.84, 0.87, soilNoise(at, vec2(0.0), 0.05, 61).x);
        colour = mix(colour, SHELL, shells * (bit - SHELL_SHARE));
    }
    slope = vec2(0.0);
    float seen = soilVisible(0.5 * size, footprint);
    if (seen > 0.0) {
        // Whole waves in 4096 m each way, so that they run on across anchors
        vec2  waves = round(vec2(0.92, 0.39) * (4096.0 / size));
        float bend  = soilNoise(at, vec2(0.0), 1.9, 62).x;
        float phase = fract(dot(at.local, waves / 4096.0) + 1.6 * bend);
        // A long gentle side and a short steep one
        float rise  = smoothstep(0.0, 0.15, phase) - smoothstep(0.62, 0.77, phase);
        // Here and there only: all over, they look like corrugated iron
        float some  = smoothstep(0.4, 0.7, soilNoise(at, vec2(0.0), 6.0, 63).x);
        slope = normalize(waves) * (2.2 * rise - 1.3) * some * seen;
    }
    return colour;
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
        colour = soilPebbles(at, look.y, left, first, other, footprint, slope);
    } else if (look.w > 0.5) {
        colour = soilRipples(at, look.y, clamp(share + SAND_PATCH * growth.rich, 0.0, 1.0), first, other,
                             footprint, slope);
    } else {
        colour = soilGrown(at, look.y, left, first, other, footprint, slope);
    }
    slope *= look.z;
    return colour;
}

// ---- Which kind -------------------------------------------------------

// The kinds at the four points of a ring around a place, in one fetch, and the weight of each.
void soilAround(int ring, vec2 cell, out ivec4 kinds, out vec4 weights) {
    vec2  low  = clamp(floor(cell), vec2(0.0), vec2(NQ - 1));
    vec2  f    = clamp(cell - low, 0.0, 1.0);
    ivec2 step = (uRingOrigins[ring].xy + ivec2(low)) & (NV - 1);
    kinds   = ivec4(textureGather(groundColour, vec3(vec2(step + 1) / float(NV), ring), 0) * 255.0 + 0.5);
    weights = vec4((1.0 - f.x) * f.y, f.x * f.y, f.x * (1.0 - f.y), (1.0 - f.x) * (1.0 - f.y));
}

// The colour of a kind from too far off to tell its pieces apart.
vec3 soilMean(int type, float damp, Growth growth) {
    vec3 first, second;
    groundColours(type, damp, first, second);
    float share = soilShare(uColours[type].w, growth);
    if (uLooks[type].y == 1.0) share += SAND_PATCH * growth.rich;
    return mix(first, second, share);
}

// The two kinds that count most at a pixel so far.
struct Contest {
    int   winner, runner;
    float best, second;
};

// Each kind has its own mix of the four noises, so that one look-up serves them all.
void soilContend(inout Contest c, int type, float weight, vec4 clumps) {
    vec4  signs = 1.0 - 2.0 * vec4(type & 1, type >> 1 & 1, type >> 2 & 1, type >> 3 & 1);
    float score = weight * exp(BORDER * dot(clumps, signs));
    if (score > c.best) {
        c.second = c.best;
        c.runner = c.winner;
        c.best   = score;
        c.winner = type;
    } else if (score > c.second) {
        c.second = score;
        c.runner = type;
    }
}

// The soil at a place of the drawn ground.  n is the smooth normal there, footprint the metres of map that one pixel
// covers, which the caller takes where all pixels of a block still do the same.
Soil soilAt(SoilPlace at, vec3 n, float damp, float footprint) {
    // ---- the kinds around, looked up a little to the side so that borders wander and break into specks
    vec2  warp  = vec2(0.0);
    float broad = soilVisible(3.2, footprint), fine = soilVisible(0.8, footprint);
    if (broad > 0.0) warp  = WARP.x * broad * (soilFour(at, 3.2, 1).rg - 0.5);
    if (fine > 0.0)  warp += WARP.y * fine * (soilFour(at, 0.6, 3).rg - 0.5);
    float spacing = uRings[at.ring].z;
    vec2  cell    = at.cell + warp / spacing;

    // Over its outer part a ring turns into the next coarser one, the colour as the shape does
    float morph = 0.0;
    if (at.ring + 1 < LOD_COUNT) {
        vec2 off = abs(uRings[at.ring].xy + (at.cell - float(NV / 2)) * spacing);
        morph = smoothstep(MORPH_START, MORPH_END, max(off.x, off.y) / spacing);
    }
    ivec4 kinds, coarseKinds;
    vec4  weights, coarseWeights = vec4(0.0);
    soilAround(at.ring, cell, kinds, weights);
    coarseKinds = kinds;
    if (morph > 0.0) {
        vec2 coarse = (vec2(uRingOrigins[at.ring].xy - 2 * uRingOrigins[at.ring + 1].xy) + cell) * 0.5;
        soilAround(at.ring + 1, coarse, coarseKinds, coarseWeights);
        weights       *= 1.0 - morph;
        coarseWeights *= morph;
    }

    // ---- the mean colour of what is around, and the kind that wins the pixel
    Growth growth = soilGrowth(at, footprint);
    float far     = smoothstep(FAR.x, FAR.y, footprint);
    int   winner = kinds.x, runner = kinds.x;
    float best   = 1.0, second = 0.0;
    vec3  mean   = vec3(0.0);
    // Nearly everywhere there is but one kind around, and nothing to settle
    if (morph <= 0.0 && kinds == ivec4(kinds.x)) {
        mean = soilMean(winner, damp, growth);
    } else {
        // Where two kinds are near each other, noise settles which of them a pixel is
        vec4 clumps = vec4(0.0);
        if (far < 1.0) {
            float large = soilVisible(0.7, footprint), small = soilVisible(0.14, footprint);
            if (large > 0.0) clumps  = 0.65 * large * (soilFour(at, 0.7, 100) - 0.5);
            if (small > 0.0) clumps += 0.45 * small * (soilFour(at, 0.14, 120) - 0.5);
        }
        Contest contest = Contest(kinds.x, kinds.x, 0.0, 0.0);
        for (int k = 0; k < 4; k++) {
            // each kind once, with the weight of all the points that are of it
            int   type  = kinds[k];
            bvec4 same  = equal(kinds, ivec4(type));
            if (k > 0 && (same.x || (k > 1 && same.y) || (k > 2 && same.z))) continue;
            float total = dot(weights, vec4(same)) + dot(coarseWeights, vec4(equal(coarseKinds, ivec4(type))));
            if (total <= 0.0) continue;
            mean += total * soilMean(type, damp, growth);
            soilContend(contest, type, total, clumps);
        }
        if (morph > 0.0) {
            // and those that only the coarser ring has
            for (int k = 0; k < 4; k++) {
                int   type = coarseKinds[k];
                bvec4 same = equal(coarseKinds, ivec4(type));
                if (any(equal(kinds, ivec4(type))) || (k > 0 && (same.x || (k > 1 && same.y) || (k > 2 && same.z)))) continue;
                float total = dot(coarseWeights, vec4(same));
                if (total <= 0.0) continue;
                mean += total * soilMean(type, damp, growth);
                soilContend(contest, type, total, clumps);
            }
        }
        winner = contest.winner;
        runner = contest.runner;
        best   = contest.best;
        second = contest.second;
    }

    vec3 colour = mean;
    vec2 slope  = vec2(0.0);
    if (far < 1.0) {
        vec3 near = soilLook(at, winner, damp, growth, footprint, slope);

        if (second > 0.0) {
            // Where two kinds meet, an edge a pixel wide
            float margin = (best - second) / (best + second);
            float soft   = clamp(3.0 * footprint, 0.02, 1.0);
            near = mix(soilMean(runner, damp, growth), near, 0.5 + 0.5 * clamp(margin / soft, 0.0, 1.0));
        }
        colour = mix(near, mean, far);
        slope *= 1.0 - far;
    }
    return Soil(colour, normalize(n - vec3(slope.x, 0.0, slope.y)));
}
