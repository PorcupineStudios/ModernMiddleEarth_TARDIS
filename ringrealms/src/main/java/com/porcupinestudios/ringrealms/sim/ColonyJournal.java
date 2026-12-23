package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.LevelDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.ResearchDef;
import com.porcupinestudios.ringrealms.net.JournalLine;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Journal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/**
 * A colony's events reach the player (audit B1, 2026-12-04: "events only reach the history log"): every event
 * {@link Events#log} writes to the history log also goes in the colony's {@link Journal}, shown on the colony screen.
 * Nothing goes to chat and there is no "while you were away" line (Aaron, 2026-12-08). Bodies near a fresh event
 * react to it ({@link Barks#react}); whether anyone watches never changes what is written.
 */
public final class ColonyJournal {
    private ColonyJournal() {}

    /** Writes an event to the colony's journal; bodies near it react if it is fresh. */
    static void record(MinecraftServer server, Colony colony, ResourceLocation type,
            com.porcupinestudios.ringrealms.state.Colonist colonist, String detail, long tick) {
        var life = Defs.settings().life();
        String who = colonist == null ? null : colonist.name();
        Journal.Entry e = new Journal.Entry(tick, type.toString(), colonist == null ? "" : colonist.id().toString(),
                who == null ? "" : who, words(type, detail));
        if (!colony.journal.add(e, life.journalKeep(), life.journalRepeatTicks())) {
            return;
        }
        long now = server.overworld().getGameTime();
        // a step run late (catch-up) is history, not news: nobody reacts to it
        if (now - tick <= 2L * Math.max(1, Defs.settings().sim().periodTicks())) {
            Barks.react(server, colony, type, colonist);
        }
    }

    /** The colony's year at a tick: one in-game day is one year (Aaron, 2026-12-03), the founding year is 1. */
    public static int year(Colony colony, long tick) {
        return (int) Math.max(0, Math.floorDiv(tick - colony.charter.founded(), ColonySim.DAY)) + 1;
    }

    public static JournalLine line(Colony colony, Journal.Entry e) {
        return new JournalLine(year(colony, e.tick()), e.type(), e.who(), e.detail());
    }

    /** The latest {@code n} entries as the screen shows them, newest first. */
    public static List<JournalLine> latest(Colony colony, int n) {
        List<JournalLine> out = new ArrayList<>();
        for (Journal.Entry e : colony.journal.latest(n)) {
            out.add(line(colony, e));
        }
        return out;
    }

    /** An event's detail in words: ids become names, bookkeeping goes. */
    static String words(ResourceLocation type, String detail) {
        if (detail == null) {
            return "";
        }
        if (type.equals(Events.STARVING)) {
            return "";
        }
        if (type.equals(Events.MISSING)) {
            return net.minecraft.network.chat.Component.translatable(detail).getString();
        }
        if (type.equals(Events.ARRIVED) || type.equals(Events.APPLIED) || type.equals(Events.TURNED_AWAY)) {
            ResourceLocation race = ResourceLocation.tryParse(detail);
            return race == null ? detail : Defs.race(race).map(RaceDef::name).orElse(race.getPath());
        }
        if (type.equals(Events.RESEARCH)) {
            ResourceLocation id = ResourceLocation.tryParse(detail);
            ResearchDef r = id == null ? null : Defs.RESEARCH.entries().get(id);
            return r == null ? detail : r.name();
        }
        if (type.equals(Events.LEVEL)) {
            int arrow = detail.indexOf("->");
            try {
                int reached = Integer.parseInt(detail.substring(arrow + 2).trim());
                for (LevelDef l : Defs.LEVELS.entries().values()) {
                    if (l.level() == reached) {
                        return l.name();
                    }
                }
                return Integer.toString(reached);
            } catch (RuntimeException ex) {
                return detail;
            }
        }
        return detail;
    }
}
