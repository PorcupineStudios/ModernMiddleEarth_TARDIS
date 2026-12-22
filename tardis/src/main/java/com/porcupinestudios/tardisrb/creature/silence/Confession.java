package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import net.minecraft.server.level.ServerPlayer;

/**
 * They were made to be confessed to: priests nobody remembers having told. A player who holds out a bare hand to a
 * calm Silent gives up some memories (experience levels) and their tally marks, and leaves some of the paradox they
 * carry ({@link Paradox#instability}) behind with it. Then they forget they ever did.
 */
final class Confession {
    private Confession() {}

    static boolean hear(SilentEntity priest, ServerPlayer p) {
        SilenceTuning.Gear g = SilenceTuning.get().gear();
        if (priest.leaving()) {
            return false;
        }
        Paradox paradox = Paradox.get(p.server);
        double carried = paradox.instability(p.server, p.getUUID());
        if (p.experienceLevel < g.confessLevels() && !p.isCreative()) {
            Perception.tell(p, "silence.tardis_rb.confess.nothing", 60);
            return false;
        }
        if (!p.isCreative()) {
            p.giveExperienceLevels(-g.confessLevels());
        }
        paradox.setInstability(p.server, p.getUUID(), carried * (1 - g.confessShare()));
        SilenceMemory m = Silence.memory(p);
        m.pending.clear();
        m.attention *= 0.5F;
        Silence.setTally(p, 0);
        Perception.tell(p, "silence.tardis_rb.confess.heard", 80);
        priest.setLeaving(true);
        Suggestions.think(p, carried > 0.01 ? "silence.tardis_rb.lighter" : "silence.tardis_rb.emptier");
        return true;
    }
}
