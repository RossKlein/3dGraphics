# v4 The opening: from space into the egg

**A plan, of which the flight past the planets, the fade and the dive are built.** What the game is about stands in [game-vision.md](game-vision.md).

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

**The way past the planets.** A made-up solar system: Jupiter, Mars, Neptune in a field of rocks, the sun, the moon, the Earth, some 300 to 500 km from one to the next and 1 to 4 km wide. A version with all of it 100 times closer together and at an even speed was tried on 2026-12-29 after a sketch of the user, and looked like toys. True distances would leave nothing to see. The camera falls steeply at first and then ever more level, and begins each turn long before it has gone by something. Its speed is always the same share of how far off the nearest thing is (`SpacePath`), so it races through the emptiness and slows down to pass each body, the sun too, at about 1.35 radii. What it passes, on which side and how far on is the table `SpacePath.PASSES`; sizes and colours are in `Body`.

**The end.** The Earth has to grow in `Fade` as fast as it did in the last moment before (`Fade.GROWS`), or one feels a brake. `SpacePath.AIMS_BELOW` sets the latter.

**One light.** The sun lights planets, rocks and dust from where it stands (`space/body.glsl`, `asteroid.glsl`, `dust.glsl`).

**The rocks** are 13 of the small and medium ones of the world that the opening leads to, 14 times larger (`Asteroids`, `AsteroidRenderer`). The dust between them is 14 round clouds whose thickness before a pixel is worked out and not sampled, so it has no grain.

**Dust near planets** hides a little of what is behind it and is lit like anything else (`DUST` in `body.glsl`). A haze that only adds light glows, which the user did not want. The Earth has a thin line of air instead.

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

**It is the loading screen too. Built:** the opening is a scene of its own, and the land it leads to gets ready behind it (`SceneDefinition.next`). When its 20 s are over and the land is ready, the dive begins by itself. Nothing brakes at the Earth then: it grows faster and faster until the change (`SpacePath.AIMS_BELOW`), the last picture goes on growing as fast (`Fade.GROWS`), and the dive starts higher up and faster than on N, until it is the same after 1.5 s (`Dive.moving`). If the land is not ready, the opening comes to rest half a second before its end, and picks up speed again once it is (`Sequence.setWaits`). On this
laptop it is ready after some 17 s.

**The stars** are NASA's Deep Star Maps 2020, 16,384 x 8,192, drawn as a map of all directions that only moves as the camera turns: even the nearest star is far too far off to shift as it flies. The 423 MB picture is not in git. `Ross.Instance.FetchStars` or `scripts/fetch-stars.bat` gets it once on each computer and makes `fetched/stars.bin` of it, 170 MB in a form that the graphics card reads as it is (`StarMap`, `LightBlocks`). Only the copy of half the size and those below it are loaded, 42 MB, unless the picture is drawn with more than 1440 rows (`StarMap.finest`). The stars grow by 1.3 over the opening, so that the sky drifts a little (`SpaceRenderer.STARS_GROW`). The smoothing over time knows of that (`RenderFeature.skyZoom`). Without that file the stars are made up. To tune: `BRIGHT` and `FINER` in `space/starmap.glsl`, and how the Milky Way lies in `Globe`. A game that is given to players has to have the file with it.

**No hitch at the change:** the first frame of a world, or from a new place, took 70 to 150 ms, as all the ground there went to the graphics card and much of the program ran for the first time. So the world behind draws 12 frames, spread over the whole dive, that are not shown (`Scene.REHEARSALS`, `Renderer.rehearse`). It does so in the second after the moon, when next to nothing moves (`SpacePath.QUIET_FROM`), or if it is not ready by then, while the opening waits before the Earth. The dive only begins after that. The card saves power among the planets and would need a quarter of a second to get up to speed, so it is kept busy for the last 4 s, without a limit to the frame rate (`Scene.WAKES`). For finding faults here, O plays the opening from its 14th second once the land is ready (`Worlds.debugOpening`). The very first start makes all textures and shapes, 77 s on this laptop and more on a slower machine. Whether that
work makes the opening stutter has to be tried.

**The night sky gets the stars.** The game has neither stars nor a moon at night. Both are made here so that the normal sky can use them.

**Brightness.** The eye's adaptation would brighten black space until it is grey, so the opening sets its own. The values of the game stay as they are. At the birth it is the other way round: far too bright, and then the eye gets used to it.

**From the planet into the world.** The planet of the opening fades into the overworld high above the clouds, which looks round itself from there and gets flat on the way down, while the field of view goes from 110 to 50 degrees. **Built:** the
rounding, for every world (`view/Rounding.java`, `exposure/round.glsl`). The world is drawn flat, in a wider picture, and that is bent as it goes to the screen. The fade (`render/Fade.java`): the last picture of the opening is laid over the dive and goes on growing while it gets thinner, for 1.5 s. The dive has the screen to itself: map and HUD come back at its end (`WorldView.isLed`). The planet is the real Earth (`res/space/earth.jpg`, NASA's Blue Marble, 5400 x 2700), turned so that the camera comes down on the Amazon in the northwest of Brazil (`space/Globe.java`). **Not yet:** its clouds and the thin blue edge of air.

**The dive.** From 12,000 m above a tall tree some 300 m behind a coast, in from the sea and 80 degrees down, 6 s, to 15 m before its crown (`view/Dive.java`). It begins gently and keeps more of its speed close to the tree than a zoom that takes the same share off the way each second. Every world
has its own tree, which `terrain/LandingPlace.java` looks for. The land is drawn around that tree and not around the camera (`FrameSnapshot.centre`, which the `Led` that moves the camera says), and all of it is there before the dive begins.

The dive is no scene of its own: every overworld can play it (`DiveFeature`, `scene/Staged.java`). On N the world stays as it is and adds what is missing, the land around the tree and the map beyond, while the player goes on; then the dive begins. The land around the tree stays loaded from then on, so that N begins it at once the next time. While the opening plays, the land gets ready behind it, and an overworld that was there before is kept for that.

Still to do for a game that begins with the opening: setting up a world for the first time takes some 40 frames of 25 to 260 ms (shaders and textures), which would show as jolts among the planets. There are none if an overworld was there before.

It is built in four pieces:

1. The landing place, the way and the field of view, on N. **Built.**
2. The shadows of all trees there are, from the start. **Built** (`render/ShadowMap.java`): on the way down the boxes of the shadow map lie around the tree and not around the camera, so that no edge runs over the forest, and a fourth one, 4,100 m to each side, is drawn at the beginning and then kept. It fades out from 600 m to 150 m before the end, when nothing so far off is in the picture. The painted forests beyond get as much darker as the real ones do, `FOREST_SHADED` in `farland/fragment.glsl` and `common/soil.glsl`.
3. A coarse map of the land, 65 km wide and at least 28 km to each side of the tree, with a point every 32 m: height, colour and shadows of the land. Made once for each world and kept (`made/far`, 40 MB), by `terrain/far/FarLand.java`, and drawn by `FarLandRenderer` around the ground that is there anyway. Only once a dive was asked for. High up the haze gives way to it, from 250 m to 2,500 m; further down it is as everywhere. **Built.** To be made anew by raising `FarPiece.Made.version()` whenever the land or its colours change.
4. The planet and the fade. **Built**, but for clouds and air on the planet. It was to be painted with that same map where one comes down, but the real Earth is known at once, and the map would be a speck on it.

## In which order

Each step can be looked at before the next one begins.

1. **Space:** a scene of its own on a free key, with stars, the sun, the planets, the moon and the whole zoom, ending before a simple Earth. The path can be stopped and wound back and forth, or tuning it would take forever. **Begun:** the timeline (`view/Sequence.java`) and the way (`space/SpacePath.java`, 20 s) on F12, with made-up stars and plain balls.
2. **The Earth:** land, sea, moving clouds, the blue edge, the night side, and detail down to the clouds.
3. **Through the clouds:** the change to the overworld, and the way down to a chosen tree. **Begun:** see the dive, above.
4. **The nest:** the nest and the eggs, the last metres, black.
5. **The egg:** light through the shell, cracks where the player pecks, the birth.
6. **The narrator:** first as text on the screen, already from step 1 on if there are lines, since the jokes set the timing. Sound afterwards: the game has none yet, but the library for it (OpenAL) is there with LWJGL.

The opening can be skipped with a key, at the latest from the second time on.

## To decide

1. **The Earth: the real one, or one made by us?** Decided: the real one for now, and at some point one of our own with far more islands, so that it looks like the world one comes down to. A picture of the same kind in place of `res/space/earth.jpg`, made once by our own code for all worlds and kept in the project, in the colours of the game's own ground. What was said for the real one: Everybody has to recognise it at once, or the joke is lost. It needs pictures to be downloaded, for example NASA's. Planets and the moon can
   be painted by our own code at first.
2. **The stars: real or made up?** Decided: real, from NASA's picture of the whole sky, see above.
3. **Which bird?** Only needed from step 4 on.
