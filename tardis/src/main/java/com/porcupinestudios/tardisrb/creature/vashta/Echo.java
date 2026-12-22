package com.porcupinestudios.tardisrb.creature.vashta;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.RandomSource;

/**
 * A data ghost: the last things someone said, going round and round after they are dead and wearing away. What is left
 * of a line is a function of its words and how far it has faded, so only the line itself is kept.
 */
public final class Echo {
    private static final int LINES = 3;
    private static final int LENGTH = 80;
    /** Players' last public chat lines, newest last. Never saved: only a suit that rises keeps them. */
    private static final Map<UUID, Deque<String>> SAID = new ConcurrentHashMap<>();

    private Echo() {}

    static void heard(UUID who, String line) {
        Deque<String> lines = SAID.computeIfAbsent(who, id -> new ArrayDeque<>());
        synchronized (lines) {
            lines.addLast(line.length() > LENGTH ? line.substring(0, LENGTH) : line);
            while (lines.size() > LINES) {
                lines.removeFirst();
            }
        }
    }

    static List<String> lastWords(UUID who) {
        Deque<String> lines = SAID.get(who);
        if (lines == null) {
            return List.of();
        }
        synchronized (lines) {
            return List.copyOf(lines);
        }
    }

    static void forget(UUID who) {
        SAID.remove(who);
    }

    /**
     * What is left of {@code line} once {@code faded} (0 to 1) of it is gone: whole at first, then its last words
     * over and over, fewer and fewer of them.
     */
    public static String fade(String line, double faded, RandomSource random) {
        String[] words = line.trim().split("\\s+");
        if (faded < 0.3 || words.length == 0) {
            return line.trim();
        }
        int keep = Math.max(1, (int) Math.ceil(words.length * (1 - faded)));
        String left = String.join(" ", Arrays.copyOfRange(words, words.length - keep, words.length));
        int times = 1 + (int) Math.round(faded * 2) + random.nextInt(2);
        return String.join("... ", java.util.Collections.nCopies(times, left)) + "...";
    }
}
