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

## Shade

A map of 1024 x 1024 says how much sun gets through, for every place in the air at the height of the undersides, along the way to the sun. It
spans 25.6 km round the camera and stands still in the drifting air, so 16 rows a frame keep it up to date; 128 while the light or the weather
changes. `sunShadow` looks it up.

In full shade (less than 18 % of the sun) there are no shadows: the shadow maps are not looked at, and `SunShade.dark` lets trees and other
scattered things out of them. For that the processor gets a copy with the lightest value of every 200 m. What a tree would cast its
shadow on lies on the same ray to the sun as the tree, so it is just as dark.

## Wind

`common/wind.glsl`: gusts travel over the land. Trunks hardly move. Branches and their leaves
go with the gusts, more the further out they reach, and leaves tremble. Of bushes only
leaves move. Every pass moves a thing alike, so shadows sway too.

## Cost

2560 x 1440, RTX 3080 Laptop. Clouds 1.6 to 2.6 ms with nothing before the sky, up to 3.2 ms inside one, 0.5 ms or less in a forest. Keeping the
map of shade: 0.04 ms. Wind: too little to measure. At branch height in dense jungle an overcast sky took a frame from 25.8 to 22.4 ms.
Under cumulus nothing was saved there, as few blocks of 200 m are wholly dark.

## Not done

- Rain, fog, lightning.
- Clouds do not show one by one in water, only as a grey tint.
- `TemporalBlend` takes the sky to be endlessly far, so clouds near by may smear a little in fast flight.
