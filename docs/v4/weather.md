# Weather: clouds, their shade and wind

One small thing, the `Weather` (`Modules/weather`), says what the sky and the wind do. Clouds, shade, trees, bushes and grass all go by it.

## How the noise works

- **Over time.** Six slow lines of noise, each with a pace of its own (170 to 600 s from one value to the next): how much low cloud, how tall,
  how much cirrus, how many ripples, how hard the wind blows and where to. As they do not keep step, all mixtures come up. `Weather.wanted`
  turns them into the sky. Mostly there is some cumulus with sun between; a grey sky is rare.
- **Over whole lands.** `WeatherMap` is noise with two axes of ground and one of time. Stretched over 256 km it says what there is of each sort
  over a land (`landsAt`): a fifth has no low cloud at all, and from there it is one long slope up to many. From one to the other
  it is some 50 km. High clouds are only over the share of the lands that the `Weather` gives them.
- **Over some kilometres and less.** The same map over 25.6 km and over 8.7 km, each with three octaves (5 km down to 400 m), multiplied: where
  either is low the sky is open, so clouds stand in groups and alone, with gaps. All of it drifts with the wind.
- The shape of a single cloud is 3D noise, made on the graphics card as a world loads (`clouds/noise.glsl`). Nothing is kept on disk.

Key **K** goes through the kinds of `Sky`: by itself, clear, cumulus, towering cumulus, cirrus, mackerel sky, overcast. A change takes some 15 s.

## Clouds

| Sort | Height | Looks like |
|---|---|---|
| Cumulus | 1500 to 2200 m | fluffy, flat below; can be flown through |
| Towering cumulus | 1500 to 4800 m | the same, tall; can be flown through |
| Overcast | from 1500 m | a closed grey layer, over all lands |
| Mackerel sky | 7000 m, 160 m deep | rows of ripples, in patches |
| Cirrus | 9500 m, 420 m deep | wisps, drawn out by the wind, in patches |

The highest summits are about 600 m, so no mountain reaches into a cloud. `clouds/show.glsl` and `march.glsl` count on that: solid things hide
either all of the cloud behind them or none.

`clouds/march.glsl` goes along the view rays of a picture with a quarter of the pixels. `blend.glsl` blends it with those before, each point
looked up where its cloud was, and `show.glsl` lays it over the world. Undersides are bright in fair weather and grey only when there is much
cloud or tall cloud.

To change: the amounts in `Weather.wanted` and `Sky`, how lands differ by `LANDS`, `NONE_TO`, `MUCH`, `SLOPE`, `GROUPS` in `clouds/field.glsl`, shapes and heights in `clouds/field.glsl` (`common/cloudshade.glsl` shares four numbers
with `CloudRenderer`), light at the top of `clouds/march.glsl`.

Water mirrors them from a small picture of their own, see "What water mirrors" in `water.md`.

## Shade

A map of 1024 x 1024 says how much sun gets through, for every place in the air at the height of the undersides, along the way to the sun. It
spans 25.6 km round the camera and stands still in the drifting air, so 16 rows a frame keep it up to date; 128 while the light or the weather
changes. `sunShadow` looks it up.

In full shade (less than 18 % of the sun) there are no shadows: the shadow maps are not looked at, and `SunShade.dark` lets trees and other
scattered things out of them. For that the processor gets a copy with the lightest value of every 200 m. What a tree would cast its
shadow on lies on the same ray to the sun as the tree, so it is just as dark.

What lies in the shade of a cloud has a light of its own (`common/light.glsl`, "In the shade of a cloud"): more of it, a little bluer, and more from
above than from the sides, so that shapes still show.

## Wind

`common/wind.glsl`: gusts travel over the land. Trunks hardly move. Branches and their leaves
go with the gusts, more the further out they reach, and leaves tremble. Of bushes only
leaves move. Every pass moves a thing alike, so shadows sway too.

## Horizon and haze

The sky is palest at the horizon, which is where haze has hidden land and sea, some 4.5 km off. From high up that lies below eye level:
`horizonDip` in `common/atmosphere.glsl` lowers it by the camera's height above the sea, 5 degrees at 400 m. Haze (`horizonColor`) ends in the
colour that the sky has there, with the wide glare of the sun, so that no line shows between them. The sun itself still sets at eye level.

**From high up there is less haze** (`Haze`), or all the land below would be pale. From sea level it begins at 1,000 m and thickens evenly; the higher
up, the more it is only a breath at first and thickens ever faster: from 1,200 m, 5 % at 1,500 m and 15 % at 2,000 m. It always hides 93 % where the
land ends, 4 km to the side. Shaders ask `hazeOver` in `common/atmosphere.glsl`, none has a formula of its own.

**Hills turn blue before they turn pale.** From 150 m on the clear air itself shows, most in blue and least in red, so `hazeOver` gives one share for each
colour. Seen from near the sea it hides about 3 % of red, 8 % of green and 20 % of blue at 1,000 m, and a little less from higher up. It takes the colour of the horizon as
the haze does, so it is warm towards a low sun. Worlds without haze have none, nor is there any under water.

- **To change:** `AIR_THICK` first, then `AIR_TINT` for how blue it is. With 0.00016 and more red and green in it, forests close by lost their green.
- **Mist** is laid over it and was left as it is: in the first 500 m the air hides too little to make forests milky.
- **Cost:** too little to measure, over a swamp at 2560 x 1351 on an RTX 4080 Super.

## Mist on the ground

Shows how far off things in a forest are, long before the haze of the whole world begins at 1,000 m. `MistRenderer`, `res/shaders/mist`.

- **Where:** by the kind of ground, `GroundType.misty`: most in swamp and cloud forest, then dense jungle, less under light canopy and in
  clearings, a trace on grassland, none on coasts and dry land. `map.glsl` writes that for every 16 m up to 2 km, smoothed over some 60 m, with
  thicker and thinner patches that drift slowly.
- **How:** `lay.glsl` goes along the view to what each pixel shows, in 12 steps. Mist gets thinner upwards from the ground (`DEEP`), so
  crowns stand out of it. It begins 12 to 45 m from the camera and is thicker while the sun is low and at night.
- **Order:** last of what is seen through, over water and clouds. It knows only the depth of solid things, so on water it reaches down to the bed.
- **To change:** `THICK` first, then `SHADE` for its colour. Shadows do not show in it; beams of light between the trees are drawn by themselves, see [shadows-and-shafts.md](shadows-and-shafts.md).

## Cost

2560 x 1440, RTX 3080 Laptop. Clouds 1.6 to 2.6 ms with nothing before the sky, up to 3.2 ms inside one, 0.5 ms or less in a forest. Keeping the
map of shade: 0.04 ms. Wind: too little to measure. At branch height in dense jungle an overcast sky took a frame from 25.8 to 22.4 ms.
Under cumulus nothing was saved there, as few blocks of 200 m are wholly dark.

## Not done

- Rain, fog over the whole land, lightning.
- `TemporalBlend` takes the sky to be endlessly far, so clouds near by may smear a little in fast flight.
