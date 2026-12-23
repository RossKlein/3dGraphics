// The colour, broken surface and light of rock, shared so that the ground between rocks matches them.
//
// Needs common/frame.glsl, and defines the including shader must have:
//   ROCK_LIGHT, ROCK_DARK  (vec3)  the stone of humid places
//   DRY_LIGHT, DRY_DARK    (vec3)  the stone of arid ones

// ---- Value noise ----------------------------------------------------
// Hashes whole cell numbers as integers: the usual fract(sin()) hash breaks down far from the origin.

float rockHash(ivec3 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u ^ uint(cell.z) * 2798796415u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float(n >> 8u) / 16777216.0;
}

// In [0, 1), one random value per unit cell, smoothly blended.  p is counted from the cell called origin, which keeps
// its fraction exact however far out that is.
float rockNoiseAt(vec3 p, ivec3 origin) {
    vec3  corner = floor(p);
    ivec3 c      = ivec3(corner) + origin;
    vec3  f      = p - corner;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(rockHash(c),                  rockHash(c + ivec3(1, 0, 0)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 0)), rockHash(c + ivec3(1, 1, 0)), f.x), f.y),
               mix(mix(rockHash(c + ivec3(0, 0, 1)), rockHash(c + ivec3(1, 0, 1)), f.x),
                   mix(rockHash(c + ivec3(0, 1, 1)), rockHash(c + ivec3(1, 1, 1)), f.x), f.y), f.z);
}

float rockNoise(vec3 p) {
    return rockNoiseAt(p, ivec3(0));
}

// ---- Broken surface -------------------------------------------------
// Steep faces are broken into chips: space is cut into cells around scattered points, and each cell is a flat face
// tilted its own way, which is what reads as angular rock from a distance.  Only the one large size, of cliffs and
// of mountains: smaller ones make rock look crumbly.
//
// Close by, stone also splits into thin sheets: level layers of uneven thickness, each broken into pieces that are much wider than
// they are thick.  Seen from the side they stack up with broken ends; from above they are plates.  Only patches of a
// surface are broken like this, at cracks and here and there; between them it is left quiet, so that the big planes of
// the meshes and of the ground are what is read.

// Metres across of the chips, of rock in general and of mountains.  4096 metres must hold a whole number of each.
const float CHIP_SIZE[2]  = float[](2.56, 5.12);
const float CHIP_TILT     = 0.4;
const float CHIP_CALM     = 0.45;    // of that for the larger size: a mountain side is so wide that it would look speckled
const float CHIP_FLAT     = 1.7;     // times as wide as high, as rock breaks along its beds
const float CRACK_SHARE   = 0.14;    // of the borders between chips that are open
const float CRACK_WIDTH   = 0.025;   // half of it, as a share of a chip

// Metres across of the pieces of sheets, larger first.  4096 metres must hold a whole number of each.
const float SHEET_WIDTH[2]  = float[](1.0, 0.25);
// Metres of surface to a pixel at which each size begins to fade and is gone: some 40 and 15 metres away.
const float SHEET_FAR[2]    = float[](0.045, 0.016);
const float SHEET_FLAT      = 6.0;    // times as wide as thick
const float SHEET_TILT[2]   = float[](0.24, 0.16);
const float SHEET_EDGE      = 0.12;   // width of the dark line under an edge, as a share of the thickness
const float SHEET_BEVEL     = 0.3;    // share of the thickness over which an edge is rounded off
const float BED_THICKNESS   = 1.7;    // metres between the long cracks, not all of which are there
const vec3  RUST            = vec3(1.22, 0.94, 0.72);

uint chipHash(ivec3 cell) {
    uint n = uint(cell.x) * 1597334677u ^ uint(cell.y) * 3812015801u ^ uint(cell.z) * 2798796415u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    n = (n ^ (n >> 13u)) * 3266489917u;
    return n ^ (n >> 16u);
}

// A line of the given width in metres at distance d; narrower than a pixel, it is as wide as one and much fainter.
float fineLine(float d, float width, float pixel) {
    float drawn = max(width, pixel);
    return (1.0 - smoothstep(0.4 * drawn, drawn, d)) * (width / drawn);
}

// One size of sheets.  p is in metres from origin, and is moved on for the next size down.  Adds the tilt of the piece
// to slope and darkens shade along its edges.  side is 1 on a steep face and 0 on a flat top.
void sheets(inout vec3 p, ivec3 origin, int size, float pixel, float side, float strength,
            inout vec3 slope, inout float shade) {
    float width = SHEET_WIDTH[size];
    float thick = width / SHEET_FLAT;

    // Layer k begins at k, moved up or down by chance, so that no two are alike.
    float y     = p.y / thick;
    int   k     = int(floor(y));
    uint  under = chipHash(ivec3(k, size, 57));
    float low   = float(k) + (float(under >> 24u) / 255.0 - 0.5) * 0.85;
    uint  over;
    float high;
    if (y < low) {
        over  = under;
        high  = low;
        k    -= 1;
        under = chipHash(ivec3(k, size, 57));
        low   = float(k) + (float(under >> 24u) / 255.0 - 0.5) * 0.85;
    } else {
        over = chipHash(ivec3(k + 1, size, 57));
        high = float(k + 1) + (float(over >> 24u) / 255.0 - 0.5) * 0.85;
        if (y >= high) {
            k    += 1;
            low   = high;
            under = over;
            over  = chipHash(ivec3(k + 1, size, 57));
            high  = float(k + 1) + (float(over >> 24u) / 255.0 - 0.5) * 0.85;
        }
    }

    // The piece of this layer: the nearest of the four scattered points around, in the plane of the layer.  Every
    // layer has them elsewhere.
    // Leaning, so that the breaks of a stack do not run plumb.
    vec2  q      = (p.xz + p.y * vec2(0.55, -0.35)) / width + vec2(under & 255u, under >> 8u & 255u) / 256.0;
    vec2  corner = floor(q - 0.5);
    ivec2 first  = ivec2(corner) + ivec2(vec2(origin.xz) / width);
    vec2  f      = q - corner;

    float near = 1e9, next = 1e9;
    vec2  toNear = vec2(0.0), toNext = vec2(0.0);
    uint  nearId = 0u;
    for (int i = 0; i < 4; i++) {
        ivec2 step = ivec2(i & 1, i >> 1);
        uint  id   = chipHash(ivec3(first + step, k * 3 + size));
        vec2  to   = vec2(step) + 0.5 + (unpackUnorm4x8(id).xy - 0.5) * 0.8 - f;
        float d    = dot(to, to);
        if (d < near) {
            next = near; toNext = toNear;
            near = d;    toNear = to;     nearId = id;
        } else if (d < next) {
            next = d;    toNext = to;
        }
    }
    float end = dot(0.5 * (toNear + toNext), normalize(toNext - toNear)) * width;   // metres to the piece's end

    float above = (y - low) * thick;      // metres from the edge below, and to the one above
    float below = (high - y) * thick;
    vec4  own   = unpackUnorm4x8(nearId * 2654435761u);

    // Flat towards the edges within a pixel, where a sudden turn of the normal would crawl.
    float inside = smoothstep(0.0, max(pixel, 0.02 * thick), min(end, min(above, below) + (1.0 - side)));
    vec3  turn   = (own.xyz - 0.5) * (SHEET_TILT[size] * strength * inside);
    // The layer above overhangs this one, and this one's own edge is worn round.
    float bevel  = SHEET_BEVEL * thick;
    turn.y += SHEET_TILT[size] * strength * side
            * (0.4 * max(1.0 - above / bevel, 0.0) - 0.8 * max(1.0 - below / bevel, 0.0));
    slope += turn;
    shade *= 1.0 + 0.08 * turn.y + 0.02 * (own.w - 0.5) * strength;

    // Dark under the edge of the layer above, not equally everywhere; finer and fainter where the piece breaks off.
    float wide = SHEET_EDGE * thick;
    float open = smoothstep(0.3, 0.85, float(over >> 16u & 255u) / 255.0);
    shade *= 1.0 - 0.32 * open * side * strength * fineLine(below, wide, pixel);
    if (own.w < 0.45) {
        shade *= 1.0 - mix(0.1, 0.18, side) * strength * fineLine(end, 0.7 * wide, pixel);
    }

    // The thinner sheets of each piece lie at their own height, which steps their edges where it ends.  Only as far as
    // the step cannot be seen to tear: at the end itself neighbours are level.
    p.y += (own.w - 0.5) * thick * smoothstep(0.0, 0.3 * thick, end);
}

// The chips at q, in cells from the cell called origin.  soft is how far a pixel reaches, in cells.
// Adds the tilt of the chip to slope and darkens or lightens shade.
void chips(vec3 q, ivec3 origin, float soft, float strength, inout vec3 slope, inout float shade) {
    // The eight cells whose points can be nearest.
    vec3  corner = floor(q - 0.5);
    ivec3 first  = ivec3(corner) + origin;
    vec3  f      = q - corner;

    float near = 1e9, next = 1e9;
    vec3  toNear = vec3(0.0), toNext = vec3(0.0);
    uint  nearId = 0u, nextId = 0u;
    for (int i = 0; i < 8; i++) {
        ivec3 step = ivec3(i & 1, i >> 1 & 1, i >> 2);
        uint  id   = chipHash(first + step);
        vec3  to   = vec3(step) + 0.5 + (unpackUnorm4x8(id).xyz - 0.5) * 0.75 - f;
        float d    = dot(to, to);
        if (d < near) {
            next = near; toNext = toNear; nextId = nearId;
            near = d;    toNear = to;     nearId = id;
        } else if (d < next) {
            next = d;    toNext = to;     nextId = id;
        }
    }

    // Cells to the border between the two nearest chips.
    float border = dot(0.5 * (toNear + toNext), normalize(toNext - toNear));
    vec4  own    = unpackUnorm4x8(nearId * 2654435761u);
    vec4  other  = unpackUnorm4x8(nextId * 2654435761u);

    // Blended over a pixel at the border, where a sudden turn of the normal would crawl.
    float inside = 0.5 + 0.5 * smoothstep(0.0, max(soft, 0.03), border);
    vec3  turn   = (mix(other.xyz, own.xyz, inside) - 0.5) * (CHIP_TILT * strength);
    slope += turn;
    // Chips that face down are darker even out of the sun, where their tilt alone would hardly show.
    shade *= 1.0 + 0.1 * turn.y;

    shade *= 1.0 + (mix(other.w, own.w, inside) - 0.5) * 0.05 * strength;
    if (fract(own.w + other.w) < CRACK_SHARE) {
        // Narrower than a pixel, it is drawn as wide as one and as much fainter.
        float width = max(CRACK_WIDTH, soft);
        float line  = (1.0 - smoothstep(0.4 * width, width, border)) * (CRACK_WIDTH / width);
        shade *= 1.0 - 0.28 * line * strength;
    }
}

// Detail too small for the triangles.
//
// p        x, metres above sea level, z, counted from origin, which is in whole metres and a multiple of 4096
// n        the unit normal before the detail
// pixel    metres of surface that one pixel covers: from afar nothing is added at all
// strength of the chips, sheets and cracks, 1 for freshly broken rock
// mountain 0 to 1: how far the chips are of the size of mountains
// Returns the new normal, and in shade a factor for the colour.
vec3 rockDetail(vec3 p, ivec3 origin, vec3 n, float pixel, float strength, float mountain, out vec3 shade) {
    vec3  slope = vec3(0.0);
    float dark  = 1.0;
    float rust  = 0.0;
    float side  = 1.0 - smoothstep(0.6, 0.9, abs(n.y));

    // Both sizes only where the one gives way to the other.  Each is gone before it gets down to a few pixels.
    for (int i = 0; i < 2 && side > 0.0; i++) {
        float size = CHIP_SIZE[i];
        float part = (i == 0 ? 1.0 - mountain : CHIP_CALM * mountain) * side * (1.0 - smoothstep(0.17 * size, 0.4 * size, pixel));
        if (part <= 0.0) continue;
        // Close by the shapes of the mesh are enough, and whole chips in view would look like paving.
        part *= mix(0.25, 1.0, smoothstep(0.004 * size, 0.03 * size, pixel));
        // In patches, with whole planes left between them.
        part *= smoothstep(0.35, 0.65, rockNoiseAt(p / (4.0 * size) , ivec3(vec3(origin) / (4.0 * size))));
        vec3 perMetre = vec3(1.0, CHIP_FLAT, 1.0) / size;
        chips(p * perMetre, ivec3(vec3(origin) * perMetre), pixel / size, strength * part, slope, dark);
    }

    // How far off the long cracks are still drawn.
    float seen = 1.0 - smoothstep(0.1, 0.25, pixel);
    if (seen > 0.0) {
        // The beds are not quite level.
        float bend = rockNoiseAt(p / 8.0, origin / 8);
        vec3  bent = vec3(p.x, p.y + 1.6 * bend, p.z);

        // A few long cracks along the beds, some with rust washed out of them.  Not on tops, where a level line would
        // spread into a blot.
        float broken = 0.0;   // how close a crack is, around which the rock is broken up
        float level  = (1.0 - smoothstep(0.6, 0.8, abs(n.y))) * seen;
        float bed    = bent.y / BED_THICKNESS;
        int   at     = int(floor(bed + 0.5));
        float kind   = rockHash(ivec3(at, 71, 13));
        if (level > 0.0 && kind > 0.6) {
            float from  = (float(at) - bed) * BED_THICKNESS;   // metres below the crack
            bool  rusty = kind > 0.94 && from > 0.0 && from < 0.7;
            if (abs(from) < 0.7) {
                // In stretches, as a bed seldom shows all the way along.
                float stretch = smoothstep(0.4, 0.6, rockNoiseAt(p / 4.0, origin / 4));
                dark  *= 1.0 - 0.34 * fineLine(abs(from), 0.05, pixel) * stretch * level;
                broken = (1.0 - smoothstep(0.15, 0.5, abs(from))) * stretch;
                if (rusty) {
                    float streak = rockNoiseAt(p * vec3(3.0, 0.5, 3.0), origin * ivec3(3, 0, 3));
                    rust = smoothstep(0.55, 0.8, streak) * (1.0 - from / 0.7) * stretch * level;
                }
            }
        }

        if (pixel < SHEET_FAR[0] * 2.0) {
            // Patches that run along the beds, on about a third of the surface.
            float patches = rockNoiseAt(bent * vec3(0.5, 1.0, 0.5), origin / 2 * ivec3(1, 0, 1));
            broken = max(broken, smoothstep(0.56, 0.66, patches));
            for (int i = 0; i < 2 && broken > 0.0; i++) {
                float fade = 1.0 - smoothstep(SHEET_FAR[i], SHEET_FAR[i] * 2.0, pixel);
                if (fade <= 0.0) break;   // the smaller one is gone too
                sheets(bent, origin, i, pixel, side, strength * fade * broken, slope, dark);
            }
        }
    }

    shade = max(dark, 0.45) * mix(vec3(1.0), RUST, 0.35 * rust);
    // Only the part along the surface tilts the normal.
    return normalize(n + slope - dot(slope, n) * n);
}

// ---- Light ----------------------------------------------------------

// As sunAndSky, with more between sun and shade, so that the shapes of bare rock read.
float rockLight(vec3 n, float open) {
    float sky    = (0.24 + 0.1 * n.y) * open;
    float bounce = 0.035;
    float sun    = 0.9 * max(dot(n, uSunDir), 0.0) * mix(0.3, 1.0, open);
    float day    = mix(0.36, 1.0, smoothstep(-0.2, 0.25, uSunDir.y));
    sun *= smoothstep(-0.1, 0.05, uSunDir.y);
    return pow((sky + bounce) * day + sun, 1.0 / 2.2);
}

// ---- Colour ---------------------------------------------------------

// tone: 0 the darkest of a rock to 1 the lightest.  world: x, metres above sea level, z.  damp: of the climate, 0 to 1.
vec3 rockColour(float tone, vec3 world, float damp) {
    // Metres of surface that one pixel covers.
    float pixel = length(fwidth(world));

    // Whole stretches of rock lighter or darker than others.
    float patches = 0.65 * rockNoise(world / 85.0) + 0.35 * rockNoise(world / 41.0);

    // Faint beds of uneven thickness, somewhat tilted, bent, and only showing here and there: strong level stripes
    // make a large face look like corduroy.  They fade out before they get thinner than a pixel or two.
    float bed   = world.y + dot(world.xz, vec2(0.23, -0.14)) + 22.0 * rockNoise(world / 70.0);
    float thick = rockNoise(vec3(bed / 11.0, 0.5, 0.5));
    float thin  = rockNoise(vec3(bed / 3.7, 7.5, 0.5));
    float bands = mix(0.6 * thick + 0.4 * thin, 0.5, smoothstep(0.5, 2.0, pixel));
    float shows = smoothstep(0.35, 0.75, rockNoise(world / 29.0));

    float light  = clamp(tone + 0.9 * (patches - 0.5) - 0.35 * shows * (bands - 0.5), 0.0, 1.0);
    // Which stone, with the same limits as the shingle has.
    float slate  = smoothstep(0.35, 0.6, damp);
    vec3  dark   = mix(DRY_DARK, ROCK_DARK, slate);
    vec3  colour = mix(dark, mix(DRY_LIGHT, ROCK_LIGHT, slate), light);

    // Over metres the grey leans to blue here and to green there.
    float local = rockNoise(world / 6.0);
    colour *= mix(vec3(0.975, 0.995, 1.025), vec3(0.99, 1.012, 0.98), smoothstep(0.3, 0.7, local));

    // Wet and dark just above the sea, up to an uneven line.
    float wet = 1.0 - smoothstep(0.3, 2.5, world.y - 1.5 * local);
    return mix(colour, dark * 0.55, 0.8 * wet);
}
