package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/**
 * Colony events in the world history log (recording from day one, root CLAUDE.md), each with the colony id and,
 * where it matters, the colonist. Each also goes in the colony's journal for the player ({@link ColonyJournal}).
 */
public final class Events {
    public static final ResourceLocation FOUNDED = RingRealms.id("colony_founded");
    public static final ResourceLocation ARRIVED = RingRealms.id("colonist_arrived");
    /** A newcomer came to the Hall asking to join (an applicant, not yet one of the colony). */
    public static final ResourceLocation APPLIED = RingRealms.id("colonist_applied");
    /** The owner turned an applicant away. */
    public static final ResourceLocation TURNED_AWAY = RingRealms.id("colonist_turned_away");
    public static final ResourceLocation DIED = RingRealms.id("colonist_died");
    public static final ResourceLocation STARVING = RingRealms.id("colonist_starving");
    public static final ResourceLocation BREAK = RingRealms.id("mental_break");
    public static final ResourceLocation INSPIRED = RingRealms.id("inspired");
    public static final ResourceLocation LEVEL = RingRealms.id("colony_level");
    public static final ResourceLocation POLICY = RingRealms.id("policy_changed");
    public static final ResourceLocation BUILT = RingRealms.id("blueprint_built");
    public static final ResourceLocation RESEARCH = RingRealms.id("research_done");
    public static final ResourceLocation CRIME = RingRealms.id("crime");
    public static final ResourceLocation VERDICT = RingRealms.id("verdict");
    public static final ResourceLocation LEFT = RingRealms.id("colonist_left");
    public static final ResourceLocation CARAVAN = RingRealms.id("caravan");
    public static final ResourceLocation QUARREL = RingRealms.id("quarrel");

    /** Something outside the colony has a colonist, and the colony knows. */
    public static final ResourceLocation MISSING = RingRealms.id("colonist_missing");
    /** One who was missing is home, or free and on their way. */
    public static final ResourceLocation FOUND = RingRealms.id("colonist_found");
    /** Only for barks, never logged: a neighbour isn't themselves (someone else wears their face). */
    public static final ResourceLocation ODD = RingRealms.id("colonist_odd");

    /** The simulated time events are stamped with while a step runs (catch-up steps are in the past); -1 = now. */
    private static long at = -1;

    private Events() {}

    static void at(long tick) {
        at = tick;
    }

    public static void log(MinecraftServer server, Colony colony, ResourceLocation type, Colonist who, String detail) {
        if (server == null) {
            return;
        }
        CompoundTag data = new CompoundTag();
        data.putUUID("colony", colony.id());
        data.putString("colony_name", colony.name);
        if (who != null) {
            data.putUUID("colonist", who.id());
            data.putString("name", who.name());
        }
        if (detail != null && !detail.isEmpty()) {
            data.putString("detail", detail);
        }
        long tick = at >= 0 ? at : server.overworld().getGameTime();
        HistoryLog.get(server).append(new HistoryEntry(tick, type,
                colony.charter.dimension(), Optional.of(colony.hall()), data));
        ColonyJournal.record(server, colony, type, who, detail, tick);
    }
}
