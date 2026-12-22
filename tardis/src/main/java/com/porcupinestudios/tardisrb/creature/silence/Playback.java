package com.porcupinestudios.tardisrb.creature.silence;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/** Plays a nano recorder back: the player's own voice telling them what they saw. */
public final class Playback {
    private Playback() {}

    /** Plays what hasn't been heard, or everything ({@code all}); if all has been heard, the last one again. */
    public static void play(ServerPlayer p, Recordings r, boolean all) {
        List<Recordings.Entry> l = r.entries();
        int from = all ? 0 : Math.max(0, l.size() - Math.max(1, r.unheard()));
        p.sendSystemMessage(Component.translatable("silence.tardis_rb.playback.header")
                .withStyle(ChatFormatting.DARK_RED));
        for (Recordings.Entry e : l.subList(from, l.size())) {
            p.sendSystemMessage(line(e).withStyle(ChatFormatting.GRAY));
            e.suggestion().flatMap(Suggestion::get).ifPresent(s -> {
                p.sendSystemMessage(Component.translatable("silence.tardis_rb.playback.told",
                        Component.translatable(s.said()).withStyle(ChatFormatting.WHITE)).withStyle(
                                ChatFormatting.GRAY));
                if (Suggestions.expose(p, e.suggestion().get())) {
                    p.sendSystemMessage(Component.translatable("silence.tardis_rb.playback.freed")
                            .withStyle(ChatFormatting.GREEN));
                }
            });
            if (e.order()) {
                p.sendSystemMessage(Component.translatable("silence.tardis_rb.playback.order",
                        Component.translatable("silence.tardis_rb.order").withStyle(ChatFormatting.GOLD))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static MutableComponent line(Recordings.Entry e) {
        long day = Math.floorDiv(e.day(), 24_000L) + 1;
        long t = Math.floorMod(e.day() + 6000, 24_000L);
        String clock = String.format("%02d:%02d", t / 1000, t % 1000 * 60 / 1000);
        MutableComponent c = Component.translatable("silence.tardis_rb.playback.time", day, clock)
                .append(" ").append(e.count() > 1
                        ? Component.translatable("silence.tardis_rb.playback.many", e.count(), e.distance())
                        : Component.translatable("silence.tardis_rb.playback.one", e.distance()))
                .append(" ").append(Component.translatable("silence.tardis_rb.playback.length", e.seconds()));
        if (e.wounds() > 0) {
            c.append(" ").append(Component.translatable("silence.tardis_rb.playback.hurt"));
        }
        return c;
    }
}
