package com.porcupinestudios.tardisrb.creature.silence;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Plays a nano recorder back: the player's own voice telling them what they saw. */
public final class Playback {
    private Playback() {}

    /**
     * Opens the recorder at what hasn't been heard; at the start ({@code all}); or, if all has been heard, at the last
     * one. Suggestions on the entries from there on let go of the player.
     */
    public static void play(ServerPlayer p, Recordings r, boolean all) {
        int size = r.entries().size();
        int from = all ? 0 : Math.max(0, size - Math.max(1, r.unheard()));
        List<ResourceLocation> freed = new ArrayList<>();
        for (Recordings.Entry e : r.entries().subList(from, size)) {
            e.suggestion().filter(s -> Suggestions.expose(p, s)).ifPresent(freed::add);
        }
        // what each was told, as the server's files have it: a client doesn't know them
        List<String> said = r.entries().stream().map(e -> e.suggestion().flatMap(Suggestion::get)
                .map(Suggestion::said).orElse("")).toList();
        SilenceNet.play(p, new SilenceNet.Play(r.entries(), said, from, freed));
    }

    /** When it was: day and clock. */
    public static MutableComponent time(Recordings.Entry e) {
        long day = Math.floorDiv(e.day(), 24_000L) + 1;
        long t = Math.floorMod(e.day() + 6000, 24_000L);
        return Component.translatable("silence.tardis_rb.playback.time", day,
                String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000));
    }

    /** What the player's voice says of one encounter, a line each. */
    public static List<Component> lines(Recordings.Entry e) {
        List<Component> out = new ArrayList<>();
        out.add(e.count() > 1 ? Component.translatable("silence.tardis_rb.playback.many", e.count(), e.distance())
                : Component.translatable("silence.tardis_rb.playback.one", e.distance()));
        out.add(Component.translatable("silence.tardis_rb.playback.length", e.seconds()));
        if (e.wounds() > 0) {
            out.add(Component.translatable("silence.tardis_rb.playback.hurt"));
        }
        return out;
    }
}
