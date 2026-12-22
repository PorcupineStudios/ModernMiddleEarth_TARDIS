package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * The suggestions players carry: armed when they forget, waiting out their delay, then obeyed. A player with tally
 * marks on their arm may shrug one off, and one who hears it back on a recorder knows where the thought came from
 * and is free of it ({@link #expose}).
 */
public final class Suggestions {
    private Suggestions() {}

    /** Whether a Silent may plant another in this player now. */
    static boolean open(ServerPlayer p) {
        SilenceTuning.Whisper t = SilenceTuning.get().whisper();
        SilenceMemory m = Silence.memory(p);
        return m.pending.size() < t.maxPending() && p.serverLevel().getGameTime() - m.whisperedAt >= t.cooldown();
    }

    static void arm(ServerPlayer p, ResourceLocation id, GlobalPos where) {
        Suggestion s = Suggestion.get(id).orElse(null);
        if (s == null) {
            return;
        }
        SilenceMemory m = Silence.memory(p);
        m.pending.add(new SilenceMemory.Pending(id, where, s.delay(p.getRandom()), 0));
    }

    /** Chance (0-1) that this player shakes a suggestion off. */
    public static double resistance(ServerPlayer p) {
        SilenceTuning.Whisper t = SilenceTuning.get().whisper();
        return Math.min(t.resistMax(), Silence.tally(p) * t.resistPerMark());
    }

    /** Whether a suggestion in force keeps this player from hurting Silents. */
    static boolean pacified(ServerPlayer p) {
        for (SilenceMemory.Pending q : Silence.memory(p).pending) {
            if (q.delay <= 0 && Suggestion.get(q.suggestion).map(s -> s.action().pacifies()).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    /** Frees a player of a suggestion they now know was put there. Gives whether they carried it. */
    static boolean expose(ServerPlayer p, ResourceLocation id) {
        return Silence.memory(p).pending.removeIf(q -> q.suggestion.equals(id));
    }

    static void tick(ServerPlayer p) {
        SilenceMemory m = Silence.memory(p);
        if (m.pending.isEmpty() || !p.isAlive() || p.isSpectator()) {
            return;
        }
        for (SilenceMemory.Pending q : List.copyOf(m.pending)) {
            if (q.delay > 0) {
                q.delay--;
                continue;
            }
            Suggestion s = Suggestion.get(q.suggestion).orElse(null);
            if (s == null) {
                m.pending.remove(q);
                continue;
            }
            if (q.age == 0) {
                if (p.getRandom().nextDouble() < resistance(p)) {
                    m.pending.remove(q);
                    think(p, "silence.tardis_rb.resisted");
                    continue;
                }
                think(p, s.thought());
            }
            boolean done;
            try {
                done = s.action().tick(p, q.where, q.age);
            } catch (RuntimeException e) {
                TardisRB.LOG.error("[silence] suggestion {} failed", q.suggestion, e);
                done = true;
            }
            q.age++;
            if (done) {
                m.pending.remove(q);
            }
        }
    }

    /** A thought of the player's own, as far as they know. */
    public static void think(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY),
                true);
    }
}
