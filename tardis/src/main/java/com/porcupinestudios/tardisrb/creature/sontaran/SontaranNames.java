package com.porcupinestudios.tardisrb.creature.sontaran;

import java.util.UUID;

/** A Sontaran's name, worked out from its id: short, hard and never stored. */
public final class SontaranNames {
    private static final String[] START = {"St", "Sk", "Str", "Sl", "Sn", "V", "Sh", "K", "Skr", "Sv"};
    private static final String[] MIDDLE = {"a", "o", "e", "aa", "i", "ee", "u", "oa", "y"};
    private static final String[] END = {"rl", "nk", "x", "rr", "ke", "rg", "v", "lk", "nt", "rd", "sk", "gg"};

    private SontaranNames() {}

    public static String of(UUID id) {
        long h = id.getLeastSignificantBits() * 0x9E3779B97F4A7C15L;
        return pick(START, h >>> 8) + pick(MIDDLE, h >>> 24) + pick(END, h >>> 40);
    }

    private static String pick(String[] from, long bits) {
        return from[(int) ((bits & 0xFFFF) % from.length)];
    }
}
