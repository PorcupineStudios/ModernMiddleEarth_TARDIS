package com.porcupinestudios.ringbearer.api.time;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Played time of any game tick: ticks during which at least one player was online, counted from the world's first
 * tick. Kept as anchors written only when the first player joins or the last leaves (a few per session), so the played
 * age of any past tick is worked out, never stored per tick. Before the first anchor, and before tick 0 (deep time),
 * played time is the game time itself. Immutable; thread-safe.
 *
 * @see PlayedClock the saved, driven clock of a running world
 */
public final class PlayedTime {
    /** From {@code gameTime} on, played time is {@code played} and runs while {@code online}. */
    public record Anchor(long gameTime, long played, boolean online) {}

    public static final PlayedTime EMPTY = new PlayedTime(List.of());

    private final List<Anchor> anchors;

    private PlayedTime(List<Anchor> sorted) {
        this.anchors = sorted;
    }

    /** From anchors in time order (later ones at the same game time replace earlier ones). */
    public static PlayedTime of(List<Anchor> anchors) {
        List<Anchor> out = new ArrayList<>();
        for (Anchor a : anchors) {
            if (!out.isEmpty() && out.get(out.size() - 1).gameTime() >= a.gameTime()) {
                while (!out.isEmpty() && out.get(out.size() - 1).gameTime() >= a.gameTime()) {
                    out.remove(out.size() - 1);
                }
            }
            out.add(a);
        }
        return new PlayedTime(Collections.unmodifiableList(out));
    }

    public List<Anchor> anchors() {
        return anchors;
    }

    public Anchor last() {
        return anchors.isEmpty() ? null : anchors.get(anchors.size() - 1);
    }

    /** These anchors and one more (it must not be earlier than the last). */
    public PlayedTime with(Anchor a) {
        List<Anchor> list = new ArrayList<>(anchors);
        list.add(a);
        return of(list);
    }

    /** Only the anchors at or before {@code gameTime} (the world was rewound). */
    public PlayedTime upTo(long gameTime) {
        List<Anchor> list = new ArrayList<>();
        for (Anchor a : anchors) {
            if (a.gameTime() <= gameTime) {
                list.add(a);
            }
        }
        return new PlayedTime(Collections.unmodifiableList(list));
    }

    /** The played age at a game tick. */
    public long playedAt(long gameTime) {
        if (gameTime < 0 || anchors.isEmpty() || gameTime < anchors.get(0).gameTime()) {
            return gameTime;
        }
        int lo = 0;
        int hi = anchors.size() - 1;
        while (lo < hi) { // the last anchor at or before gameTime
            int mid = (lo + hi + 1) >>> 1;
            if (anchors.get(mid).gameTime() <= gameTime) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        Anchor a = anchors.get(lo);
        return a.online() ? a.played() + (gameTime - a.gameTime()) : a.played();
    }
}
