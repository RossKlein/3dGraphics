# Terrain prototype

Reference code for checking the port. It is a prototype, not production code.

## Run it
Needs Python 3, numpy, scipy, pillow and gcc.

    sh build.sh
    python3 demo.py          # draws a terrain map
    python3 test_edges.py    # checks rivers across region edges

## Files
| File | What it is |
| --- | --- |
| terrain_prototype.py | The noise function and every terrain rule except rivers (`world`) |
| drainage.c | Recommended river routing: one drainage map per region, on 64 m cells |
| drainage_map.py | Python wrapper for drainage.c |
| region_rivers.py | Merges 9 drainage maps into one region's rivers, widths and lakes |
| test_edges.py | Compares each region with one big map |
| rivers_original_16m.py, priority_flood.c | The first river version, on one 20 km map. Still the reference for ponds and greener riverbanks |

## What n(L) means
`n(L) = simplex(x / L, y / L)`, with x and y in meters. No other scaling.

Match the output range too, because every threshold depends on it:
- kernel 0.5 - r^2 to the 4th power, 16 unit gradients, sum multiplied by 99
- range about -1 to 1, standard deviation 0.537
- 5th, 25th, 75th and 95th percentiles: -0.835, -0.466, 0.465, 0.834

If your noise has a different spread, multiply it to match before using any threshold.
Each layer uses `seed + offset`. The offsets are the second argument of each `ns(...)` call.
