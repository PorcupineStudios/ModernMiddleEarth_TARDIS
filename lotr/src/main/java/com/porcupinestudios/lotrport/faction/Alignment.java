package com.porcupinestudios.lotrport.faction;

import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.event.AlignmentChangeEvent;
import com.porcupinestudios.lotrport.player.PlayerLotrData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Reads and changes alignment. Every change goes through {@link #set}, which fires {@link AlignmentChangeEvent},
 * writes the change to the world history log (not while the player is in another moment) and breaks a pledge the player no longer qualifies for. Alignment stays
 * within +-{@link #MAX}, as in LOTR. Rewards (quests, gifts) go through {@link #earn}, which applies LOTR's rules for
 * gains; kills through {@link FactionKills}.
 */
public final class Alignment {
    public static final ResourceLocation HISTORY_TYPE = LotrPort.id("alignment_change");
    public static final float MAX = 10000f;

    private Alignment() {}

    public static float get(Player player, ResourceLocation faction) {
        return player.getData(LotrRegistries.PLAYER_DATA).alignment(faction);
    }

    public static void set(ServerPlayer player, ResourceLocation faction, float value) {
        value = Math.max(-MAX, Math.min(MAX, value));
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        float old = data.alignment(faction);
        if (old == value) {
            return;
        }
        player.setData(LotrRegistries.PLAYER_DATA, data.withAlignment(faction, value));
        // a time traveller's changes are carried home as one change dated to their moment (time/AlignmentThroughTime);
        // logging them now would put the past's values into the present's record
        if (LotrConfig.RECORD_ALIGNMENT_HISTORY.get()
                && com.porcupinestudios.ringbearer.api.provider.Providers.timeOf(player).isEmpty()) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("player", player.getUUID());
            tag.putString("faction", faction.toString());
            tag.putFloat("old", old);
            tag.putFloat("new", value);
            long time = player.server.overworld().getGameTime();
            HistoryLog.get(player.server).append(new HistoryEntry(time, HISTORY_TYPE,
                    player.level().dimension(), Optional.of(player.blockPosition()), tag));
        }
        NeoForge.EVENT_BUS.post(new AlignmentChangeEvent(player, faction, old, value));
        Pledges.checkStillFit(player);
    }

    public static void add(ServerPlayer player, ResourceLocation faction, float amount) {
        set(player, faction, get(player, faction) + amount);
    }

    /**
     * A reward that isn't a kill (a mini-quest, a gift), with LOTR's rules for gains (LOTRPlayerData.addAlignment):
     * see {@link #adjustGain}. Losses go through unchanged. Returns the change made.
     */
    public static float earn(ServerPlayer player, ResourceLocation faction, float amount) {
        float change = amount > 0 ? adjustGain(player, faction, amount) : amount;
        if (change != 0) {
            add(player, faction, change);
        }
        return change;
    }

    /**
     * LOTR's rules for a gain with a faction: halved ({@code unpledged_bonus_factor}) once the player has its pledge
     * rank but hasn't pledged, and never past 0 with a mortal enemy of the faction they are pledged to.
     */
    public static float adjustGain(ServerPlayer player, ResourceLocation faction, float gain) {
        if (gain <= 0) {
            return gain;
        }
        float current = get(player, faction);
        Optional<Float> pledgeLevel = Factions.get(player.server, faction).flatMap(Faction::pledgeAlignment);
        if (pledgeLevel.isPresent() && current >= pledgeLevel.get() && !Pledges.pledgedTo(player, faction)) {
            gain *= AlignmentSettings.get().unpledgedBonusFactor();
        }
        if (Pledges.enemyLimited(player, faction)) {
            float limit = 0f;
            gain = current >= limit ? 0f : Math.min(gain, limit - current);
        }
        return gain;
    }

    /**
     * LOTRAlignmentValues.formatAlignForDisplay: one decimal, grouped thousands, a + on anything not negative
     * ("+1,250.0").
     */
    public static String format(float alignment) {
        java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.0",
                java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT));
        String s = f.format(alignment);
        return s.startsWith("-") ? s : "+" + s;
    }

    /** Counts something the player did for or against a faction (the Factions screen's record). */
    public static void record(ServerPlayer player, ResourceLocation faction,
            UnaryOperator<PlayerLotrData.FactionStats> change) {
        player.setData(LotrRegistries.PLAYER_DATA,
                player.getData(LotrRegistries.PLAYER_DATA).withStats(faction, change));
    }
}
