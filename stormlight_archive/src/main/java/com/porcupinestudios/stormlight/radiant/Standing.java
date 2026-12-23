package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.radiant.RadiantDefs.Faction;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.WayStep;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * How each people of spren sees a player, -1000 to 1000 ({@code radiant/factions/<kind>.json}). In the pit a betrayal
 * digs, ordinary deeds no longer count: the people's way back must be walked, step by step.
 */
public final class Standing {
    public static final int MIN = -1000;
    public static final int MAX = 1000;

    private Standing() {}

    public static int get(ServerPlayer player, ResourceLocation people) {
        return Radiant.data(player).standing.getOrDefault(people, 0);
    }

    static void set(ServerPlayer player, ResourceLocation people, int value) {
        Radiant.data(player).standing.put(people, Math.clamp(value, MIN, MAX));
    }

    /** Moves standing by an ordinary amount; a gain does nothing in the pit. */
    public static void add(ServerPlayer player, ResourceLocation people, int amount) {
        if (amount > 0 && inPit(player, people)) {
            return;
        }
        set(player, people, get(player, people) + amount);
    }

    public static boolean inPit(ServerPlayer player, ResourceLocation people) {
        Faction f = RadiantDefs.factions().get(people);
        return f != null && get(player, people) <= f.pit();
    }

    /** Whether a people would let one of theirs bond this player. */
    static boolean refuses(ServerPlayer player, ResourceLocation people) {
        Faction f = RadiantDefs.factions().get(people);
        return f != null && get(player, people) <= f.refuse();
    }

    /** The next step of the way back to a people, or null when none is needed (or there is none). */
    @Nullable
    static WayStep nextStep(ServerPlayer player, ResourceLocation people) {
        Faction f = RadiantDefs.factions().get(people);
        int at = Radiant.data(player).wayBack.getOrDefault(people, 0);
        return f == null || !inPit(player, people) || at >= f.wayBack().size() ? null : f.wayBack().get(at);
    }

    /** What a deed does to every people's standing; {@code only}: a deed that concerns one people alone. */
    static void onDeed(ServerPlayer player, String deed, @Nullable ResourceLocation only) {
        RadiantData d = Radiant.data(player);
        RadiantDefs.factions().forEach((people, f) -> {
            if (only != null && !only.equals(people)) {
                return;
            }
            WayStep step = nextStep(player, people);
            if (step != null && step.deed().equals(deed)) {
                String key = people + "|" + deed;
                if (d.wayDeeds.merge(key, 1, Integer::sum) >= step.count()) {
                    d.wayDeeds.remove(key);
                    int done = d.wayBack.merge(people, 1, Integer::sum);
                    if (done >= f.wayBack().size()) {
                        d.wayBack.remove(people);
                        set(player, people, f.wayBackTo());
                        player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.way_back.done", f.name()));
                    } else {
                        player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.way_back.step", f.name(),
                                f.wayBack().get(done).text()));
                    }
                }
            } else {
                add(player, people, f.deeds().getOrDefault(deed, 0));
            }
        });
    }
}
