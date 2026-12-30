package Ross.Instance;

import Ross.Instance.features.clouds.CloudFeature;
import Ross.Instance.features.mist.MistRenderer;
import Ross.Instance.features.mist.ShaftRenderer;
import Ross.Instance.features.corals.CoralFeature;
import Ross.Instance.features.dive.BlackRenderer;
import Ross.Instance.features.dive.DiveFeature;
import Ross.Instance.features.accents.AccentFeature;
import Ross.Instance.features.accents.AccentGalleryFeature;
import Ross.Instance.features.grass.GrassGalleryFeature;
import Ross.Instance.features.grass.GrassGalleryRenderer;
import Ross.Instance.features.grass.GrassRenderer;
import Ross.Instance.features.minimap.MinimapFeature;
import Ross.Instance.features.rocks.AsteroidFeature;
import Ross.Instance.features.rocks.RockFeature;
import Ross.Instance.features.rocks.RockGalleryFeature;
import Ross.Instance.features.rocks.StoneGalleryFeature;
import Ross.Instance.features.sea.SeaRenderer;
import Ross.Instance.features.sky.SkyRenderer;
import Ross.Instance.features.space.DustRenderer;
import Ross.Instance.features.space.SpaceFeature;
import Ross.Instance.features.teapot.TeapotFeature;
import Ross.Instance.features.terrain.FarLandFeature;
import Ross.Instance.features.terrain.SurroundingsRenderer;
import Ross.Instance.features.terrain.TerrainFeature;
import Ross.Instance.features.trees.ForestFeature;
import Ross.Instance.features.trees.TreeGalleryFeature;
import Ross.Modules.accent.AccentGallery;
import Ross.Modules.Job;
import Ross.Modules.config.SceneConfig;
import Ross.Modules.made.MadeStore;
import Ross.Modules.math.Vec3f;
import Ross.Modules.render.GodRaysPass;
import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scene.Scene;
import Ross.Modules.scene.SceneDefinition;
import Ross.Modules.scene.SceneFeature;
import Ross.Modules.space.SpacePath;
import Ross.Modules.view.Dive;
import Ross.Modules.view.FreeFly;
import Ross.Modules.view.HandOver;
import Ross.Modules.view.Led;
import Ross.Modules.view.Modes;
import Ross.Modules.view.Orbit;
import Ross.Modules.view.Sequence;
import Ross.Modules.view.Tick;
import Ross.Modules.world.terrain.LandingPlace;
import Ross.Modules.world.terrain.TerrainPipeline;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * The worlds that can be loaded. Adding one means adding a recipe here and an entry
 * in {@code WorldKeys.WORLDS}, which gives it a key, a line in the HUD and a button
 * in the pause menu.
 */
public final class Worlds {

    /** The overworld of the usual seed. */
    public static final SceneDefinition OVERWORLD = overworld(SceneConfig.OVERWORLD.seed());

    /**
     * The overworld made from {@code seed}. The usual seed starts in its usual place; for any other a place is looked
     * for before the world is loaded, the same one every time.
     */
    public static SceneDefinition overworld(long seed) {
        if (seed == SceneConfig.OVERWORLD.seed()) return overworld(SceneConfig.OVERWORLD, null);

        SceneConfig config = SceneConfig.OVERWORLD.withSeed(seed);
        return new SceneDefinition(
                "overworld",
                config,
                settings -> new Modes(config.flySpeed(), settings),
                List::of,
                List::of,
                cancelled -> overworld(config.withStartPosition(startPlace(seed, cancelled)), null));
    }

    /** @param landing where the dive leads to, or null if that is still to be looked for once it is wanted */
    private static SceneDefinition overworld(SceneConfig config, LandingPlace landing) {
        return new SceneDefinition(
                "overworld",
                config,
                settings -> new HandOver(new Modes(config.flySpeed(), settings), settings),
                () -> overworldFeatures(config, landing),
                () -> List.of(new GodRaysPass()));
    }

    /**
     * New each time. The rocks, trees, bushes and corals lie and stand where the ground's streaming has them placed, so they share its store.
     */
    private static List<SceneFeature> overworldFeatures(SceneConfig config, LandingPlace landing) {
        MadeStore      made    = MadeStore.of(Long.toHexString(config.seed()));
        TerrainFeature terrain = new TerrainFeature(sharedStore(), config);
        FarLandFeature beyond  = terrain.farLand(made);
        MistRenderer   mist    = new MistRenderer(terrain.drawnGround());
        DiveFeature    dive    = new DiveFeature(sharedStore(), terrain, beyond, landing, cancelled -> findLanding(config.seed(), cancelled));
        return List.of(
                SceneFeature.drawing(new SkyRenderer()),
                // before the ground, much of which they hide, so that it is not lit there
                new ForestFeature(sharedStore(), terrain.squares()),
                new AccentFeature(sharedStore(), terrain.squares()),
                SceneFeature.drawing(new GrassRenderer(terrain.drawnGround())),
                terrain,
                beyond,
                SceneFeature.drawing(new SurroundingsRenderer(terrain.drawnGround())),
                new RockFeature(made, sharedStore(), terrain.rocks(), terrain.squares(), terrain.drawnGround(), terrain::below),
                new CoralFeature(sharedStore(), terrain.squares(), terrain.drawnGround()),
                SceneFeature.drawing(new SeaRenderer(terrain.drawnGround())),
                SceneFeature.drawing(terrain.water()),
                new CloudFeature(),    // over all water
                SceneFeature.drawing(mist),
                SceneFeature.drawing(new ShaftRenderer(terrain.drawnGround(), mist)),
                new MinimapFeature(terrain.regions(), dive::isPlaying),
                dive,
                SceneFeature.drawing(new BlackRenderer(dive::black)),
                clearingOut(made));
    }

    /**
     * Deletes what the world's store holds that no recipe asked for, at the first tick of the world: by then all of its
     * loading is done.
     */
    private static SceneFeature clearingOut(MadeStore made) {
        return new SceneFeature() {
            private boolean done;

            @Override
            public List<Job> update(Tick tick) {
                if (done) return List.of();
                done = true;
                Job job = new Job() {
                    @Override public void code() { made.deleteLeftOvers(); }
                };
                job.name = "made:left-overs";
                return List.of(job);
            }
        };
    }

    // ---- Where to start in an overworld ------------------------------------

    /** Regions searched in this order, until one of them offers a good enough view. */
    private static final List<RegionCoord> SEARCHED = List.of(
            new RegionCoord(0, 0), new RegionCoord(-1, 0), new RegionCoord(0, -1), new RegionCoord(-1, -1),
            new RegionCoord(1, 0), new RegionCoord(0, 1), new RegionCoord(1, -1), new RegionCoord(-1, 1),
            new RegionCoord(1, 1));

    /** How far the view reaches that is judged, and the margin that keeps it inside one region, in region cells. */
    private static final int VIEW = 40;

    /** A view with this much cliff in it, as {@link #cliffAhead} counts, is not worth looking further for. */
    private static final float GOOD_VIEW = 50f;

    /** Above the sea: well clear of the water, and low enough that cliffs still stand up against the sky. */
    private static final float START_HEIGHT = 90f;

    /**
     * A place over open water with as much coastal cliff as possible ahead of it, which for a camera that has not
     * turned yet is towards -z. Takes up to a few seconds, so it belongs on a worker.
     *
     * @return the place, or null if cancelled
     */
    private static Vec3f startPlace(long seed, BooleanSupplier cancelled) {
        TerrainPipeline pipeline = new TerrainPipeline(seed);
        Vec3f best      = null;
        Vec3f overLand  = null;
        float bestScore = -1f;
        for (RegionCoord where : SEARCHED) {
            Region region = pipeline.regions.generate(where, cancelled);
            if (region == null) return null;
            for (int z = VIEW + 8; z < RegionCoord.CELLS; z += 12) {
                for (int x = VIEW; x < RegionCoord.CELLS - VIEW; x += 12) {
                    // At least 100 m of water all round, so that nothing stands right in front of the camera.
                    if (region.shoreDistance(x, z) > -100f) continue;
                    float score = cliffAhead(region, x, z);
                    if (score > bestScore) {
                        bestScore = score;
                        best      = place(region, x, z, START_HEIGHT);
                    }
                }
            }
            if (bestScore >= GOOD_VIEW) return best;
            if (overLand == null) {
                int middle = RegionCoord.CELLS / 2;
                // Generous, because a region only knows the rough height.
                overLand = place(region, middle, middle, region.height(middle, middle) + 150f);
            }
        }
        return best != null ? best : overLand;
    }

    /** The strength of the coastal cliffs in the wedge ahead of a cell, near and central ones counting for more. */
    private static float cliffAhead(Region region, int x, int z) {
        float sum = 0f;
        for (int ahead = 8; ahead <= VIEW; ahead += 2) {
            float nearness = 1f - ahead / (1.5f * VIEW);
            for (int side = -ahead * 3 / 4; side <= ahead * 3 / 4; side += 2) {
                if ((region.flags(x + side, z - ahead) & (Region.SEA_CLIFF | Region.BEACH_CLIFF)) != 0) {
                    float central = 1f - Math.abs(side) / (float) ahead;
                    sum += nearness * central * region.cliffStrength(x + side, z - ahead);
                }
            }
        }
        return sum;
    }

    private static Vec3f place(Region region, int x, int z, float height) {
        return new Vec3f((region.firstCellX + x) * (float) RegionCoord.CELL_SIZE, height,
                         (region.firstCellZ + z) * (float) RegionCoord.CELL_SIZE);
    }

    // ---- The way down to the nest ------------------------------------------

    /** What the dive is called, which is no scene of its own. */
    public static final String DIVE = "dive";

    /** Whether a scene of this name is land made from its seed, and not a gallery or space. */
    public static boolean isLand(String name) { return name.equals(OVERWORLD.name()); }

    /**
     * An overworld for whoever begins with the dive in it: it is loaded around the tree by the coast that this leads to, the same one every
     * time. One that is there already can play it as well, see {@link DiveFeature}.
     */
    public static SceneDefinition dive(long seed) {
        SceneConfig config = SceneConfig.OVERWORLD.withSeed(seed);
        return new SceneDefinition(
                OVERWORLD.name(),
                config,
                settings -> new Modes(config.flySpeed(), settings),
                List::of,
                List::of,
                cancelled -> {
                    LandingPlace landing = findLanding(seed, cancelled);
                    if (landing != null) return overworld(config.withStartPosition(landing.nest().place().toVec3f()), landing);
                    if (cancelled.getAsBoolean()) return null;
                    throw new IllegalStateException("No tree by a coast to come down to in the world of seed " + Long.toHexString(seed));
                });
    }

    /** With a pipeline of its own, as this may run beside those of a world. */
    private static LandingPlace findLanding(long seed, BooleanSupplier cancelled) {
        return LandingPlace.find(new TerrainPipeline(seed), SEARCHED, Dive::ahead, cancelled);
    }

    /** {@link SceneDefinition#name} of the opening. */
    public static final String OPENING = "opening";

    /** The flight through space that the game is to begin with, from its start. The land of the seed gets ready for the dive meanwhile. */
    public static SceneDefinition opening(long seed) { return opening(seed, 0); }

    /** Seconds of the opening that the one for finding faults leaves out. */
    private static final double DEBUG_BEGINS = SpacePath.SECONDS - 3;

    /** For finding faults in how it changes to the dive: it gets the land ready first, as the dive alone does, and then begins shortly before that. */
    public static SceneDefinition debugOpening(long seed) { return opening(seed, DEBUG_BEGINS).onceNextIsReady(); }

    private static SceneDefinition opening(long seed, double begins) {
        Sequence sequence = new Sequence(begins, SpacePath.SECONDS, SpacePath.QUIET_FROM, SpacePath.QUIET_UNTIL);
        return new SceneDefinition(
                OPENING,
                SceneConfig.OPENING.withSeed(seed),
                settings -> Led.flying(sequence, SpacePath::eye, SpacePath::ahead, SpacePath::high),
                () -> List.of(new SpaceFeature(sequence), new AsteroidFeature(MadeStore.of(Long.toHexString(seed)), sharedStore(), new RockCatalog(seed), sequence),
                              SceneFeature.drawing(new DustRenderer())),
                List::of).followedBy(() -> dive(seed));
    }

    /** The seed of the land that a scene shows or leads to, or the usual one. */
    public static long seedOf(Scene scene) {
        return isLand(scene.name()) || scene.name().equals(OPENING) ? scene.view().config().seed() : OVERWORLD.config().seed();
    }
    public static final SceneDefinition TEAPOT = new SceneDefinition(
            "teapot",
            SceneConfig.TEAPOT,
            settings -> new Orbit(new Vec3f(0f, 0f, 0f), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new TeapotFeature()),
            () -> List.of());

    public static final SceneDefinition GALLERY = new SceneDefinition(
            "gallery",
            SceneConfig.GALLERY,
            settings -> new FreeFly(SceneConfig.GALLERY.flySpeed(), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new RockGalleryFeature(galleryStore(), galleryRocks())),
            () -> List.of());

    /** Every stone texture on the same rocks, to choose from. */
    public static final SceneDefinition STONES = new SceneDefinition(
            "stones",
            SceneConfig.STONES,
            settings -> new FreeFly(SceneConfig.STONES.flySpeed(), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new StoneGalleryFeature(galleryStore(), sharedStore())),
            () -> List.of());

    /** Every bark and its leaves, and the tree that is being worked on. */
    public static final SceneDefinition TREES = new SceneDefinition(
            "trees",
            SceneConfig.TREES,
            settings -> new FreeFly(SceneConfig.TREES.flySpeed(), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new TreeGalleryFeature(sharedStore())),
            () -> List.of());

    /** Every kind of grass, and a meadow to see from afar. */
    public static final SceneDefinition GRASSES = new SceneDefinition(
            "grasses",
            SceneConfig.GRASSES,
            settings -> new FreeFly(SceneConfig.GRASSES.flySpeed(), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new GrassGalleryFeature()),
            () -> List.of());

    /** Bushes, bramble, moss and dead wood, in a slot for every biome with a dry and a wet side. */
    public static final SceneDefinition ACCENTS = new SceneDefinition(
            "accents",
            SceneConfig.ACCENTS,
            settings -> new FreeFly(SceneConfig.ACCENTS.flySpeed(), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    new AccentGalleryFeature(sharedStore()),
                    SceneFeature.drawing(new GrassGalleryRenderer(AccentGallery.BEDS))),
            () -> List.of());

    /** Old jungle on level ground, to see how it looks and what it costs. */
    public static final SceneDefinition FOREST = new SceneDefinition(
            "forest",
            SceneConfig.FOREST,
            settings -> new FreeFly(SceneConfig.FOREST.flySpeed(), settings),
            () -> List.of(
                    SceneFeature.drawing(new SkyRenderer()),
                    ForestFeature.test(sharedStore())),
            () -> List.of());

    /** For what does not depend on a world's seed, so that it is made once for all of them. Nothing clears it out. */
    private static MadeStore sharedStore() {
        return MadeStore.of("shared");
    }

    /** Shared by the galleries, which each ask for part of it only and so must not clear anything out. */
    private static MadeStore galleryStore() {
        return MadeStore.of("gallery");
    }

    private Worlds() { }

    /** Any seed; this one shows a good spread. */
    private static final long GALLERY_SEED = 12345;

    /**
     * About a hundred of one world's rocks, smallest first. Each size is taken in turn from every form and style, so
     * that neighbours differ.
     */
    private static List<RockKind> galleryRocks() {
        RockCatalog catalog = new RockCatalog(GALLERY_SEED);
        List<RockKind> rocks = new ArrayList<>();
        addRocks(rocks, catalog, RockSize.SMALL, 30);
        addRocks(rocks, catalog, RockSize.MEDIUM, 33);
        addRocks(rocks, catalog, RockSize.LARGE, 27);
        addRocks(rocks, catalog, RockSize.HUGE, 12);
        addRocks(rocks, catalog, RockSize.COLOSSAL, 6);
        return rocks;
    }

    private static void addRocks(List<RockKind> rocks, RockCatalog catalog, RockSize size, int count) {
        RockKind.Style[] styles = RockKind.Style.values();
        // one queue per form and style
        Map<RockKind.Form, List<Deque<RockKind>>> queues = new EnumMap<>(RockKind.Form.class);
        for (int s = 0; s < styles.length; s++) {
            for (RockKind kind : catalog.kinds(size, styles[s])) {
                queues.computeIfAbsent(kind.form(), form -> Stream.<Deque<RockKind>>generate(ArrayDeque::new)
                        .limit(styles.length).toList()).get(s).add(kind);
            }
        }
        List<RockKind.Form> forms = List.copyOf(queues.keySet());
        for (int i = 0, taken = 0; taken < count && i < count * 4; i++) {
            // the style moves on one step more than the form each round, so that all pairs come up
            RockKind kind = queues.get(forms.get(i % forms.size())).get((i + i / forms.size()) % styles.length).poll();
            if (kind != null) {
                rocks.add(kind);
                taken++;
            }
        }
    }
}
