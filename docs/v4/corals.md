# Corals

A reef is stacked up of placed pieces, as cliffs are of rocks. Nothing of it is painted on the ground.

| Size | Across | Stands on | What |
|---|---|---|---|
| `REEF` | 34 m | the sea bed | rock that corals have grown: boulders, ledges, ridges, flats |
| `HEAD` | 15 m | the bed or a `REEF` | the same smaller, and towers |
| `COLONY` | 6 m | anything above | staghorn, tables, brains, pillars, lettuce, fans |
| `SMALL` | 2.8 m | anything above | the same, and tubes |

The metres are before a copy is scaled by 0.7 to 1.35. There are 42 kinds (`CoralKind.ALL`), 19 of them rock.

## Shapes

`CoralShape` is a solid of simple parts run into each other. The rocks also get gullies, hollows under their overhangs and
knobs of 1 to 2 m. `SolidMesher` makes the levels of detail, `CoralRecipe` keeps them for all worlds (about 3 s, once).
Raise `CoralRecipe.VERSION` when a shape changes.

## Places

`CoralPlacer` is a `Scatter`. A spot gets a coral by the region's reef (`SurfaceProbe.coral`), the depth (from 2.5 m, most
at 5 to 26 m, none below 40 m) and a noise of 75 m that leaves channels of sand. Smaller ones fall onto the real surface
of the rocks around them. Every coral is scaled to stay 1.4 m under the water, and where a kind is too high another is
drawn, so the shallows get flats.

## One rock, one coral

A rock is one type of coral all over, as in nature: one colour (`CoralKind.Grown`), one size of knobs. `CoralPlacer` picks it,
and half of the rocks in a part of the reef of about 40 m share the type of that part. Several patches of colour on one
rock were tried and looked wrong. What breaks it up is bare rock, low down and in a few places. `coral/fragment.glsl` lays bare
places, knobs and grain by the place in the world, not in the mesh, so they run on where rocks of one type meet, and sand
comes up at the foot. Knobs and grain fade out where they get smaller than a pixel.

Give up a pixel (`discard`) only at the end of the shader: before that it left holes in what is compared between neighbouring
pixels, and whole corals turned black while fading in.

## Water

The bed is deep enough for the reefs to stay under. The colour turns with depth between `SHALLOW_UNDER` (14 m) and `DEEP_UNDER`
(110 m) in `sea/fragment.glsl`.
