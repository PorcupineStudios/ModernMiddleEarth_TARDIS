package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * What happened in a colony, newest last, for the player (the colony screen's journal, chat, {@code /ringrealms colony
 * journal}). The world history log keeps every event for good; this keeps the last {@code life.journal_keep}.
 */
public final class Journal {
    /**
     * One entry.
     *
     * @param tick when it happened (a catch-up step's entries carry the step's time)
     * @param type the event's id ({@code ringrealms:colonist_died})
     * @param whoId the colonist's id, or "" (two colonists may share a name)
     * @param who the colonist's name, or ""
     * @param detail what more there is to say, in words, or ""
     */
    public record Entry(long tick, String type, String whoId, String who, String detail) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("tick").forGetter(Entry::tick),
                Codec.STRING.fieldOf("type").forGetter(Entry::type),
                Codec.STRING.optionalFieldOf("who_id", "").forGetter(Entry::whoId),
                Codec.STRING.optionalFieldOf("who", "").forGetter(Entry::who),
                Codec.STRING.optionalFieldOf("detail", "").forGetter(Entry::detail))
                .apply(i, Entry::new));
    }

    public static final Codec<Journal> CODEC = Entry.CODEC.listOf().xmap(Journal::new, j -> j.entries);

    private final List<Entry> entries;

    public Journal() {
        this(List.of());
    }

    private Journal(List<Entry> entries) {
        this.entries = new ArrayList<>(entries);
    }

    public List<Entry> entries() {
        return java.util.Collections.unmodifiableList(entries);
    }

    /**
     * Adds an entry unless the same event about the same colonist was written less than {@code repeat} ticks before;
     * keeps the last {@code keep}. Returns whether it was added.
     */
    public boolean add(Entry e, int keep, long repeat) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry o = entries.get(i);
            if (e.tick() - o.tick() >= repeat) {
                break;
            }
            if (o.type().equals(e.type()) && o.whoId().equals(e.whoId()) && !e.whoId().isEmpty()) {
                return false;
            }
        }
        entries.add(e);
        while (entries.size() > Math.max(1, keep)) {
            entries.remove(0);
        }
        return true;
    }

    /** The last {@code n} entries, newest first. */
    public List<Entry> latest(int n) {
        List<Entry> out = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && out.size() < n; i--) {
            out.add(entries.get(i));
        }
        return out;
    }
}
