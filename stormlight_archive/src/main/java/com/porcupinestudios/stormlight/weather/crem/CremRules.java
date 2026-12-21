package com.porcupinestudios.stormlight.weather.crem;

/**
 * How crem gathers, free of Minecraft so it can be tested on its own (design: docs/plans/crem.md). Two parts:
 * <ul>
 * <li><b>Soft crem</b>, a level 0-15 on a face: each storm lays some, up to what the face can hold for its depth in the
 * storm shadow ({@link #hold}), and it thins between storms.</li>
 * <li><b>Banks</b> of crem-stone behind what stands in the wind: a crag and its tail. How high a bank ends is worked out
 * from the land without any crem-stone ({@link #bankEnd}), so a bank never makes room for more bank, and from fixed
 * reaches, so it is the same whatever order chunks load in.</li>
 * </ul>
 */
public final class CremRules {
    public static final int MAX_LEVEL = 15;
    /** How far east and to the sides {@link #bankEnd} may look, in blocks: one chunk. */
    public static final int REACH = 16;

    private CremRules() {}

    /** The land's surface (block y + 1) without crem-stone. */
    @FunctionalInterface
    public interface Ground {
        int at(int x, int z);
    }

    /** The most soft crem a face can hold {@code depth} blocks under the lee line (0 out of the shadow). */
    public static int hold(CremSettings s, double depth) {
        if (depth <= 0.01) {
            return 0;
        }
        return (int) Math.min(MAX_LEVEL, Math.round(s.depthBase() + s.depthLevels() * depth));
    }

    /** A face's level after a storm: more crem up to what it holds; what it can no longer hold is scoured off. */
    public static int storm(CremSettings s, int level, int hold) {
        return Math.min(hold, level + s.gain());
    }

    /** How many of its thinning steps a coat has been through {@code since} ticks after the storm that laid it. */
    public static int thinSteps(CremSettings s, long since) {
        return since <= 0 ? 0 : (int) Math.min(s.thin(), since / s.thinTicks());
    }

    /**
     * How many blocks high the bank in a column ends up. Something {@code h} blocks above this column, {@code d} blocks
     * east, holds a bank that starts a block under its top and drops {@code bank_fall} a block; the wind wraps round thin
     * things, so a pillar holds next to nothing.
     */
    public static int bankEnd(CremSettings s, Ground ground, int x, int z) {
        return bank(s, ground, x, z).end();
    }

    /** A column's bank: how high it ends up, and how many blocks east stands what holds it. */
    public record Bank(int end, int distance) {}

    /** {@link #bankEnd} with what holds the bank. */
    public static Bank bank(CremSettings s, Ground ground, int x, int z) {
        int here = ground.at(x, z);
        double best = 0;
        int holder = 1;
        for (int d = 1; d <= REACH; d++) {
            double fall = s.bankFall() * (d - 1);
            if (s.bankMax() - fall < 1) {
                break;
            }
            int h = ground.at(x + d, z) - here - 1;
            if (h - fall < 1) {
                continue;
            }
            for (int j = 1; j <= s.bankMax(); j++) { // how wide it is: j blocks to a side, at most j above what is there
                int side = Math.max(ground.at(x + d, z - j), ground.at(x + d, z + j)) - here - 1;
                h = Math.min(h, side + j);
            }
            double height = Math.min(h, s.bankMax()) - fall;
            if (height > best) {
                best = height;
                holder = d;
            }
        }
        return new Bank((int) Math.floor(best + 1e-6), holder);
    }

    /**
     * Whether storm {@code index} adds a block to a bank {@code d} blocks from what holds it. Columns take turns by their
     * distance, once each in {@code bank_storms}, so a layer spreads west from the wall a strip a storm.
     */
    public static boolean bankGrows(CremSettings s, long index, int d) {
        int turn = (d - 1) * s.bankStorms() / bankReach(s) % s.bankStorms();
        return Math.floorMod(index, (long) s.bankStorms()) == turn;
    }

    /** How far west of what holds it a bank can lie. */
    static int bankReach(CremSettings s) {
        return Math.min(REACH, 1 + (int) Math.floor((s.bankMax() - 1) / s.bankFall()));
    }
}
