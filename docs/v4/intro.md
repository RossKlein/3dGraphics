# v4 The opening: from space into the egg

**A plan, of which the flight past the planets, the fade, the dive and a first nest are built.** What the game is about stands in [game-vision.md](game-vision.md).

## What is seen

One shot without a visible cut, under a minute long, until the screen goes black in the nest.

| | What | Metres to the nest |
|---|---|---|
| 1 | Stars. Saturn goes by, then Jupiter, then Mars | 1,400,000,000,000 |
| 2 | Past the sun, close enough to fill much of the screen | 150,000,000,000 |
| 3 | The moon goes by, the Earth behind it | 400,000,000 |
| 4 | The Earth grows until it fills the screen, with its thin blue edge of air | 10,000,000 |
| 5 | Into the clouds: white | 4,800 |
| 6 | Out of the clouds, over the real jungle, down to one tree and through its crown | 1,500 |
| 7 | The nest with its eggs, closer and closer to one. Black | 0.3 |
| 8 | Inside the egg: dark, red light through the shell. The player pecks, and it cracks | |
| 9 | Very bright daylight. You are born | |

**The way past the planets.** A made-up solar system: Jupiter, a belt of rocks, Mars, another belt, Neptune, the sun, the moon, the Earth, 18 to 36 km from one to the next, but for 150 km from Neptune to the sun, and 1 to 4 km wide. Until 2026-12-30 it was 240 to 500 km, and the next one could not be seen. A version with all of it 100 times closer together and at an even speed was tried on 2026-12-29 after a sketch of the user, and looked like toys. True distances would leave nothing to see. The camera passes each body at about 1.3 radii, after a picture of the user from a film, in which the edge of Jupiter stands two thirds of the way from the middle to the side, and the next body is a small ball, some 4 % of the picture high. So most are 35 of their radii from the one before. What it passes, on which side and how far on is the table `SpacePath.PASSES`; sizes and colours are in `Body`.

**The curve** is a cubic B-spline, as the user wanted. Before, the way was straight lines with their corners rounded over half a second, and the camera was shoved aside at Neptune. A B-spline does not go through the points that draw it, so each body is placed beside the finished curve. It has no number for how smooth it is: that comes from where its points stand. From Neptune to the sun it is one long sweep by 186 degrees (`SpacePath.sweep`), and it goes on turning to the right round the sun and the moon by 41 more. From there it is straight: bends by 55 and by 27 degrees on the way to the Earth were tried, and the user did not want them. The user likes these turns best. The first half bends gently the other way, by some 5 degrees in each second, as the user wants constant movement; it was straight between the planets before. The planets are by turns a little below and above the way. A spiral to the right from the very start was tried on 2026-12-30, and the user liked it less. It turns by the same angle at each of its ten points, and they stand farther apart where the camera is faster (`widens`, `leans`), so that the view turns evenly, by 16 degrees in each second at first and 35 at the sun. With points at even distances it turned, went straight and turned again. The sweep also has the sun light the planets from the side; with the sun straight ahead one saw their night. The camera looks along the curve, a quarter of a second ahead.

**The speed** went by how far off the nearest thing was, always the same share of it. The user did not like how hard that brakes beside each body, down to a twentieth. Now it goes by about the root of that (`SpacePath.BRAKES`), and at any moment it is the mean of 0.8 s before and after (`SpacePath.EASES`), but not in the last seconds, where the Earth still counts in full, as it has to rush at the camera. The metres along the curve are averaged and not places, so that this cuts no corners. It starts slowly, as if it had just passed something 300 m off (`BEGINS`), and gains speed. The user wanted it to snowball, with a shorter second half: so it also gains by itself all along the way, to 2.2 times as fast at the end (`SNOWBALLS`). Only bodies slow it, Neptune a little more than by its distance (`NEPTUNE_NEARER`), and not the belts of rocks. All of it takes 17.5 s, about half of them to Neptune.

**The field of view** widens from 70 degrees to the 110 that the dive begins with (`SpacePath.high`), gently at both ends. The later a body comes, the smaller it is in the picture for that, and the more it is drawn out near the sides. The flight ends, and the fade begins, when the Earth is 72 % of the picture high (`ENDS`): the user wanted that sooner than when it fills it. The old picture grows so fast that the black round the Earth is out of it before the land shows through.

**The end.** The Earth has to grow in `Fade` as fast as it did in the last moment before (`Fade.GROWS`), or one feels a brake. `SpacePath.AIMS_BELOW` and `AS_EARTH` set the latter, but anything else that is changed about the way does too: it has to be looked at again each time.

**The surfaces** are maps of the true ones, `res/space/*.jpg`, whose origin is in `credits.txt`: Jupiter by Cassini, 3600 pixels wide, Mars by Viking and the moon by Lunar Reconnaissance Orbiter, 8192. There is none of all of Neptune, so `NeptunePainter` paints one. More than 8192 would not be seen: that is about one pixel of the map to one of the screen at 1440 rows. Mars and the moon are packed as they are loaded (`ColourBlocks`), 45 MB of graphics memory each and not 180. How colourful and bright each map is drawn is in `Body`, and which place of it one flies over in `Globe`: the Great Red Spot, Valles Marineris, the dark spot of Neptune, and the side of the moon that we know.

**The sun** has a map too, of 2012 in extreme ultraviolet by STEREO and SDO. The user wanted it as a map of light and not of colour: painted on in its own red it looked like a planet. So `sun.jpg` is grey and says how much light comes from each place, and the hotter that is, the whiter (`SUN_COOL`, `SUN_HOT`, `SUN_PATCHY` in `body.glsl`). From close by the sun is darker than from afar (`SUN_BRIGHT`), or it would be a white disc.

**One light.** The sun lights planets, rocks and dust from where it stands (`space/body.glsl`, `asteroid.glsl`, `dust.glsl`).

**The rocks** are 13 of the small and medium ones of the world that the opening leads to, 14 times larger (`Asteroids`, `AsteroidRenderer`). There are 1000 in each of the two belts, one between Jupiter and Mars and one between Mars and Neptune, clear of the planets as the user wanted it. `SpacePath.BELTS` says where they are, which changes nothing about the flight. Until 2026-12-30 it was slower in them; the user likes that beside planets only. The dust between them is 20 round clouds in each whose thickness before a pixel is worked out and not sampled, so it has no grain.

**Dust near planets** lies close to the ground, as the user wanted it (`DUST_HIGH`), hides a little of what is behind it and is lit like anything else (`DUST` in `body.glsl`). A haze that only adds light glows, which the user did not want. The Earth has a thin line of air instead.

**Depth.** Planets write their depth, so rocks pass before and behind them, and the smoothing over time finds them again like anything solid.
## How it can work

**The zoom.** From Saturn to the nest is a factor of about 5,000,000,000,000, or 42 halvings of the distance. If each second takes away the same share of what is left, the speed always feels the same: 42 halvings in
some 55 seconds. The path is a list of moments (time, distance, where it looks), so that a joke can hold it up and a dull part can go faster.

**Numbers too large for the graphics card.** (No longer needed since the solar system is a small one.) At Saturn's distance a `float` cannot tell places apart that are closer than 131 km. So space is worked out in `double` on the processor. The shader only gets, for each body, which way it lies,
how large it looks and how far off its surface is. Each is a true ball worked out for each pixel, not a mesh, so its edge is round at any size and it needs no levels of detail.

**The levels of detail are in the surfaces.** A picture of the whole Earth 8,192 pixels wide has 4.9 km to a pixel, so from about 7,000 km on it is blurred, and there are still ten halvings to go to the clouds. Finer and finer
layers of clouds and land have to come in on the way. **This is the hardest part.**

**From the ball to the real world.** The real land is loaded up to 4 km to each side of the camera, so from high up it would be a small square. The clouds hide the change: they reach from 1,500 to 4,800 m,
the screen is white in them, and below them everything is in reach.

**It is the loading screen too. Built:** the opening is a scene of its own, and the land it leads to gets ready behind it (`SceneDefinition.next`). When its 17.5 s are over and the land is ready, the dive begins by itself. Nothing brakes at the Earth then: it grows faster and faster until the change (`SpacePath.AIMS_BELOW`), the last picture goes on growing as fast (`Fade.GROWS`), and the dive starts higher up and faster than on N, until it is the same after 1.5 s (`Dive.moving`). If the land is not ready, the opening comes to rest 0.3 s before its end, and picks up speed again once it is (`Sequence.setWaits`). On this
laptop it is ready after some 17 s.

**The stars** are NASA's Deep Star Maps 2020, 16,384 x 8,192, drawn as a map of all directions that only moves as the camera turns: even the nearest star is far too far off to shift as it flies. The 423 MB picture is not in git. `Ross.Instance.FetchStars` or `scripts/fetch-stars.bat` gets it once on each computer and makes `fetched/stars.bin` of it, 170 MB in a form that the graphics card reads as it is (`StarMap`, `LightBlocks`). Only the copy of half the size and those below it are loaded, 42 MB, unless the picture is drawn with more than 1440 rows (`StarMap.finest`). The stars grow by 1.3 over the opening, so that the sky drifts a little (`SpaceRenderer.STARS_GROW`). The smoothing over time knows of that (`RenderFeature.skyZoom`). Without that file the sky is black. To tune: `BRIGHT` and `FINER` in `space/starmap.glsl`, and how the Milky Way lies in `Globe`: across the picture behind Jupiter, Mars and Neptune, as the user wants it, and so only a fainter part of it near the moon and the Earth. A game that is given to players has to have the file with it.

**No hitch at the change:** the first frame of a world, or from a new place, took 70 to 150 ms, as all the ground there went to the graphics card and much of the program ran for the first time. So the world behind draws 12 frames, spread over the whole dive, that are not shown (`Scene.REHEARSALS`, `Renderer.rehearse`). It does so in the second after the moon (`SpacePath.QUIET_FROM`). Next to nothing moves then, or if it is not ready by then, while the opening waits before the Earth. The dive only begins after that. The card saves power among the planets and would need a quarter of a second to get up to speed, so it is kept busy for the last 4 s, without a limit to the frame rate (`Scene.WAKES`). For finding faults here, O plays the last 3 s of the opening once the land is ready (`Worlds.debugOpening`). The very first start makes all textures and shapes, 77 s on this laptop and more on a slower machine. Whether that
work makes the opening stutter has to be tried.

**The night sky gets the stars.** The game has neither stars nor a moon at night. Both are made here so that the normal sky can use them.

**Brightness.** The eye's adaptation would brighten black space until it is grey, so the opening sets its own. The values of the game stay as they are. At the birth it is the other way round: far too bright, and then the eye gets used to it.

**From the planet into the world.** The planet of the opening fades into the overworld high above the clouds, which looks round itself from there and gets flat on the way down, while the field of view goes from 110 to 50 degrees. **Built:** the
rounding, for every world (`view/Rounding.java`, `exposure/round.glsl`). The world is drawn flat, in a wider picture, and that is bent as it goes to the screen. The fade (`render/Fade.java`): the last picture of the opening is laid over the dive and goes on growing while it gets thinner, for 1.5 s. The dive has the screen to itself: map and HUD come back at its end (`WorldView.isLed`). The planet is the real Earth (`res/space/earth.jpg`, NASA's Blue Marble, 5400 x 2700), turned so that the camera comes down on the Amazon in the northwest of Brazil (`space/Globe.java`). **Not yet:** its clouds and the thin blue edge of air.

**The dive.** From 12,000 m above a tall tree some 300 m behind a coast, in from the sea and 80 degrees down: 4 s to 30 m before the nest, 0.65 s from there until it is nearly at rest before the nest, and 1.5 s from there into an egg (`view/Dive.java`). It begins gently and keeps more of its speed close to the tree than a zoom that takes the same share off the way each second. Every world
has its own tree, which `terrain/LandingPlace.java` looks for. The land is drawn around that tree and not around the camera (`FrameSnapshot.centre`, which the `Led` that moves the camera says), and all of it is there before the dive begins.

**The nest.** Twigs with three eggs 23 cm long (`nest/NestModel.java`, `nest/Egg.java`), in two sizes that B changes between: 1.2 m across, and a third larger (`nest/NestSize.java`). The eggs are the same in both and lie at the same place, so the dive is the same too. A bowl (`Bowl`) is covered with a picture of twigs, one that go round for its wall and one that lie in all directions for its floor (`NestTexture`, painted once and kept in `worlds/shared/made/nest`). Over it are real ones with bark of their own (`Twigs`, where their number, thickness, colours and loose ends are to tune): about 850 in the small nest and 1,500 in the large one, drawn up to 120 m off. It is on one of the tallest trees there, on the limb from which the view up along the dive is the freest, then the higher and the thicker the better (`nest/NestSite.java`). It is there once the dive was asked for. It sways with its limb, and the camera with it (`weather/Wind.java`, which has to stay the same as `common/wind.glsl`): the wind moves it by up to half a metre, far more than an egg is wide.

The last 30 m are slowest at 2.2 m from the egg, where the nest is about half as high as the picture, and then get faster and faster (`SEES`, `LINGERS`). The user likes that pause and all after it, but wanted the braking before it short (`BRAKES`). The egg covers the picture from 4 cm on. It gets black in the last 0.25 s, stays so for 0.5 s, and gets light within 3 s, with a look out to the sea over the nest. This part after the dive is only there until the hatching takes its place: `view/Waking.java`, which `view/Arrival.java` puts behind the dive.

The dive is no scene of its own: every overworld can play it (`DiveFeature`, `scene/Staged.java`). On N the world stays as it is and adds what is missing, the land around the tree and the map beyond, while the player goes on; then the dive begins. The land around the tree stays loaded from then on, so that N begins it at once the next time. While the opening plays, the land gets ready behind it, and an overworld that was there before is kept for that.

Still to do for a game that begins with the opening: setting up a world for the first time takes some 40 frames of 25 to 260 ms (shaders and textures), which would show as jolts among the planets. There are none if an overworld was there before.

It is built in four pieces:

1. The landing place, the way and the field of view, on N. **Built.**
2. The shadows of all trees there are, from the start. **Built** (`render/ShadowMap.java`): on the way down the boxes of the shadow map lie around the tree and not around the camera, so that no edge runs over the forest, and a fourth one, 4,100 m to each side, is drawn at the beginning and then kept. It fades out from 600 m to 150 m before the end, when nothing so far off is in the picture. The painted forests beyond get as much darker as the real ones do, `FOREST_SHADED` in `farland/fragment.glsl` and `common/soil.glsl`.
3. A coarse map of the land, 65 km wide and at least 28 km to each side of the tree, with a point every 32 m: height, colour and shadows of the land. Made once for each world and kept (`made/far`, 40 MB), by `terrain/far/FarLand.java`, and drawn by `FarLandRenderer` around the ground that is there anyway. Only once a dive was asked for. High up the haze gives way to it, from 250 m to 2,500 m; further down it is as everywhere. **Built.** To be made anew by raising `FarPiece.Made.version()` whenever the land or its colours change.
4. The planet and the fade. **Built**, but for clouds and air on the planet. It was to be painted with that same map where one comes down, but the real Earth is known at once, and the map would be a speck on it.

## In which order

Each step can be looked at before the next one begins.

1. **Space:** a scene of its own on a free key, with stars, the sun, the planets, the moon and the whole zoom, ending before a simple Earth. The path can be stopped and wound back and forth, or tuning it would take forever. **Begun:** the timeline (`view/Sequence.java`) and the way (`space/SpacePath.java`, 17.5 s) on F12, with the true stars and maps of the planets.
2. **The Earth:** land, sea, moving clouds, the blue edge, the night side, and detail down to the clouds.
3. **Through the clouds:** the change to the overworld, and the way down to a chosen tree. **Begun:** see the dive, above.
4. **The nest:** the nest and the eggs, the last metres, black. **Begun:** all of it but the hatching.
5. **The egg:** light through the shell, cracks where the player pecks, the birth.
6. **The narrator:** first as text on the screen, already from step 1 on if there are lines, since the jokes set the timing. Sound afterwards: the game has none yet, but the library for it (OpenAL) is there with LWJGL.

The opening can be skipped with a key, at the latest from the second time on.

## To decide

1. **The Earth: the real one, or one made by us?** Decided: the real one for now, and at some point one of our own with far more islands, so that it looks like the world one comes down to. A picture of the same kind in place of `res/space/earth.jpg`, made once by our own code for all worlds and kept in the project, in the colours of the game's own ground. What was said for the real one: Everybody has to recognise it at once, or the joke is lost. It needs pictures to be downloaded, for example NASA's. Planets and the moon can
   be painted by our own code at first.
2. **The stars: real or made up?** Decided: real, from NASA's picture of the whole sky, see above.
3. **Which bird?** Only needed from step 4 on.
