package Ross.Modules.tree;

import java.util.SplittableRandom;

/** A way in which jungle trees grow: a range for each number that matters to its outline. A seed picks from them. */
public enum Habit {

    /** A tall bare column with a wide flat roof. */
    UMBRELLA("Umbrella") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(1.25, 1.5), d.of(1.0, 1.15), d.of(.72, .80), d.of(.4, .9));
            g.low = 16; g.high = 12; g.lowUp = .42; g.highUp = .62; g.turnUp = -.38; g.start = 1.2;
            g.stem = 7; g.steep = .9; g.many = .8; g.naked = .45; g.skyward = 1.6; g.tint = .1;
            return g;
        }
    },
    /** Narrow and tall, its limbs all rising. */
    COLUMN("Column") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(1.2, 1.45), d.of(.50, .60), d.of(.28, .38), d.of(.2, .5));
            g.low = 13; g.high = 7; g.belly = .15; g.lowUp = .75; g.highUp = 1.05; g.turnUp = .2; g.many = 1.35;
            g.thick = .8; g.buttress = .7; g.stem = 9; g.steep = 1.4; g.tint = -.3; g.lianas = .3;
            return g;
        }
    },
    /** Level limbs in storeys with air between. */
    PAGODA("Pagoda") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.95, 1.15), d.of(.9, 1.05), d.of(.26, .34), d.of(.1, .3));
            g.storeys = 5; g.low = 14; g.high = 5; g.lowUp = .02; g.highUp = .12; g.turnUp = .08; g.start = .35;
            g.crooked = .45; g.many = 1.25; g.skyward = 2.2; g.stem = 5; g.steep = 1.45; g.thick = .75; g.buttress = .55; g.lianas = .2;
            return g;
        }
    },
    /** A short thick trunk that parts into three. */
    FORKED("Forked low") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.24, .29), 1, .85, d.of(.3, .6));
            g.mature = true; g.thick = d.of(4.8, 5.6); g.top = 2.1; g.buttress = 7; g.stems = 3; g.stem = d.of(56, 64);
            g.steep = d.of(.92, 1.05); g.many = .4; g.boughs = 1.7; g.bough = .36; g.naked = .26; g.low = g.high = 28; g.lianas = 3;
            return g;
        }
    },
    /** Has slid over and grows on aslant. */
    LEANING("Leaning") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.85, 1.0), d.of(.95, 1.1), d.of(.48, .56), d.of(.8, 1.3));
            g.lean = d.of(.42, .55); g.sided = .35; g.lowUp = .3; g.highUp = .9; g.stem = 8; g.steep = 1.2; g.lianas = 1.5;
            return g;
        }
    },
    /** Everything thin hangs down in curtains. */
    WEEPING("Weeping") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.75, .9), d.of(.85, 1.0), d.of(.45, .55), d.of(.8, 1.4));
            g.low = 13; g.high = 9; g.lowUp = .55; g.highUp = .95; g.turnUp = -1.5; g.hang = d.of(.85, 1); g.bough = .55;
            g.naked = .25; g.skyward = .1; g.leaf = .75; g.strands = d.of(5.5, 8); g.tint = .45; g.stem = 7; g.lianas = .3;
            return g;
        }
    },
    /** Past its best: huge in girth, its top and many limbs gone. */
    OLD_GIANT("Broken old giant") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(1.15, 1.35), d.of(.8, .95), d.of(.40, .48), d.of(1.0, 1.6));
            g.thick = d.of(1.55, 1.8); g.top = 2.2; g.buttress = 1.35; g.twist = 1.8; g.broken = .42; g.many = .8; g.stout = 1.5;
            g.crooked = 1.4; g.dense = .8; g.lianas = 2; g.tint = -.35; g.stem = 7;
            return g;
        }
    },
    /** Young and in a hurry for the light. */
    SAPLING("Skinny young tree") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.44, .49), d.of(.55, .7), d.of(.55, .65), d.of(1.5, 2.5));
            g.thick = .75; g.buttress = .6; g.many = .75; g.lowUp = .5; g.highUp = 1; g.tint = .6; g.stem = 7; g.steep = 1.4;
            return g;
        }
    },
    /** Low and far wider than it is tall. */
    PARASOL("Wide and low") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.50, .56), d.of(1.0, 1.1), d.of(.58, .66), d.of(.6, 1.2));
            g.thick = 1.7; g.top = 1.8; g.buttress = 1.3; g.low = 34; g.high = 23; g.lowUp = .28; g.highUp = .65; g.turnUp = -.25;
            g.mature = true; g.many = 1.05; g.naked = .34; g.bough = .38; g.skyward = 1.5; g.stout = .85; g.stem = 20; g.steep = .4;
            return g;
        }
    },
    /** All of it streams to one side. */
    WINDSWEPT("Windswept") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.65, .8), d.of(1.05, 1.2), d.of(.40, .50), d.of(1.0, 1.8));
            g.lean = d.of(.18, .28); g.sided = 1; g.lowUp = .05; g.highUp = .45; g.turnUp = .1; g.skyward = 1.2; g.stem = 9; g.steep = .75;
            g.crooked = 1.2; g.lianas = .5;
            return g;
        }
    },
    /** Trunk and limbs wind about. */
    TWISTED("Twisted") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.75, .9), d.of(.9, 1.05), d.of(.34, .42), d.of(3.2, 4.2));
            g.twist = d.of(3.5, 4.5); g.crooked = d.of(1.9, 2.3); g.stout = 1.35; g.thick = 1.2; g.many = .8; g.dense = .85; g.tint = -.15;
            g.lianas = 1.6;
            return g;
        }
    },
    /** Limbs from one place, rising outward like a bunch of flowers. */
    VASE("Vase") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.68, .8), d.of(1.0, 1.1), d.of(.72, .80), d.of(.3, .7));
            g.low = 22; g.high = 18; g.lowUp = .78; g.highUp = 1.12; g.turnUp = -.35; g.start = 1.35; g.many = .8; g.naked = .45; g.bough = .36;
            g.stem = 17; g.steep = 1.35; g.thick = 1.25; g.top = 1.7;
            return g;
        }
    },
    /** Two trunks from half way up. */
    TWIN("Twin") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.68, .78), 1, .78, d.of(.3, .6));
            g.mature = true; g.thick = 1.5; g.top = 2.1; g.buttress = 1.2; g.stems = 2; g.stem = d.of(27, 31); g.steep = d.of(1.0, 1.1);
            g.many = .4; g.boughs = 1.8; g.bough = .36; g.naked = .25; g.low = g.high = 13; g.tint = .2;
            return g;
        }
    },
    /** Limbs go out level, then turn straight up. */
    CANDELABRA("Candelabra") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.9, 1.05), d.of(.95, 1.1), d.of(.42, .50), d.of(.2, .6));
            g.lowUp = 0; g.highUp = .25; g.turnUp = 1.4; g.start = .3; g.low = 17; g.high = 9; g.many = .7; g.stout = 1.3; g.naked = .5; g.bough = .30;
            g.crooked = .7; g.storeys = 3; g.stem = 9; g.steep = 1.45; g.tint = -.2;
            return g;
        }
    },
    /** A dense ball on a short trunk. */
    ROUND("Round") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(.62, .72), d.of(.9, 1.0), d.of(.36, .44), d.of(.4, .8));
            g.low = 9; g.high = 9; g.belly = .35; g.lowUp = -.10; g.highUp = 1.15; g.many = 1.5; g.boughs = 1.1; g.leaf = 1.12; g.tint = .3;
            g.stem = 9; g.steep = 1.4; g.lianas = .4;
            return g;
        }
    },
    /** Stands high over all others on huge buttresses. */
    EMERGENT("Emergent") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(1.95, 2.1), d.of(.72, .82), d.of(.72, .78), d.of(.3, .6));
            g.buttress = 1.45; g.many = .7; g.stout = 1.25; g.lowUp = .3; g.highUp = .8; g.belly = .15; g.top = 1.6; g.leaf = 1.15; g.lianas = .8;
            return g;
        }
    },
    /** Hundreds of years old: a trunk like a tower, great crooked limbs far out to all sides, and vines down from all of them. */
    ANCIENT("Ancient") {
        @Override Growth roll(Dice d) {
            Growth g = new Growth(d.of(1.1, 1.25), d.of(1.2, 1.35), d.of(.30, .40), d.of(1.6, 2.4));
            g.thick = d.of(1.85, 2.15); g.top = 2.5; g.buttress = 1.7; g.twist = 2.4; g.low = 24; g.high = 14; g.belly = .15;
            g.lowUp = .08; g.highUp = .75; g.turnUp = .35; g.start = .8; g.many = .75; g.stout = 1.8; g.crooked = 1.8; g.naked = .36;
            g.bough = .42; g.dense = .85; g.stem = 12; g.tint = -.25; g.lianas = 2.2; g.vines = 90; g.climbing = 600; g.ferns = 4;
            return g;
        }
    },
    // Palms have no branches and so no Growth: PalmTree makes them.
    COCONUT("Coconut palm") {
        @Override Growth roll(Dice d) { throw new UnsupportedOperationException(title); }
    },
    CANE("Cane palm") {
        @Override Growth roll(Dice d) { throw new UnsupportedOperationException(title); }
    };

    public final String title;

    Habit(String title) { this.title = title; }

    /** Picks one of the many trees that grow this way. */
    public Growth roll(long seed) {
        Growth  growth = roll(new Dice(new SplittableRandom(seed * 31 + 17)));
        Species kind   = Species.of(this);
        growth.buttress *= kind.buttress;
        growth.furrows  *= kind.furrows;
        return growth;
    }

    abstract Growth roll(Dice dice);

    /** Picks a number between two. */
    record Dice(SplittableRandom random) {
        double of(double from, double to) { return random.nextDouble(from, to); }
    }
}