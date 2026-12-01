package com.porcupinestudios.lotrport.faction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The alignment numbers a pack maker tunes, from {@code data/lotr_port/alignment/settings.json} (reloads with
 * /reload). Every default is LOTR's own.
 *
 * @param npcRadius blocks round one of a faction's NPCs where its word reaches (LOTR's 24)
 * @param zoneKillsCount kills inside a faction's control zones count with it
 * @param npcKillsCount kills near a faction's NPCs count with it, in any dimension
 * @param showBarNearNpcs the alignment bar shows outside Middle-earth while a faction NPC is near
 * @param zoneFadeRange map pixels outside a control zone over which a kill's worth fades from full to nothing
 *     (LOTR's getControlZoneReducedRange; isolationist factions have none)
 * @param unpledgedBonusFactor what a gain is multiplied by at or above a faction's pledge rank while not pledged to it
 * @param penaltyScaleAlignment a kill penalty is multiplied by alignment / this, between 1 and {@code penaltyScaleMax}
 *     (LOTR's scalePenalty: losing standing hurts more the higher it is)
 * @param penaltyScaleMax the most a kill penalty is multiplied by
 * @param pledgeBreakCooldown ticks before a broken pledge allows a new one
 * @param pledgeBreakCooldownExtra extra ticks, scaled by how far above the pledge rank the player stood
 * @param pledgeBreakCooldownAlignment alignment above the pledge rank that gives the whole extra cooldown
 * @param pledgeKillGrace ticks after killing one of your pledged faction (or its allies) in which a second kill breaks
 *     the pledge
 * @param drain whether factions slowly forget a player who stands well with their mortal enemies (LOTR's alignment
 *     drain)
 * @param drainInterval ticks between drains
 * @param drainAmount alignment each such faction loses per drain (never below 0)
 */
public record AlignmentSettings(int npcRadius, boolean zoneKillsCount, boolean npcKillsCount, boolean showBarNearNpcs,
        int zoneFadeRange, float unpledgedBonusFactor, float penaltyScaleAlignment, float penaltyScaleMax,
        int pledgeBreakCooldown, int pledgeBreakCooldownExtra, float pledgeBreakCooldownAlignment,
        int pledgeKillGrace, boolean drain, int drainInterval, float drainAmount) {

    public static final AlignmentSettings DEFAULT = new AlignmentSettings(24, true, true, true, 50, 0.5f, 50f, 20f,
            36000, 180000, 5000f, 24000, true, 1000, 5f);

    public static final Codec<AlignmentSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("npc_radius", DEFAULT.npcRadius).forGetter(AlignmentSettings::npcRadius),
            Codec.BOOL.optionalFieldOf("zone_kills_count", DEFAULT.zoneKillsCount)
                    .forGetter(AlignmentSettings::zoneKillsCount),
            Codec.BOOL.optionalFieldOf("npc_kills_count", DEFAULT.npcKillsCount)
                    .forGetter(AlignmentSettings::npcKillsCount),
            Codec.BOOL.optionalFieldOf("show_bar_near_npcs", DEFAULT.showBarNearNpcs)
                    .forGetter(AlignmentSettings::showBarNearNpcs),
            Codec.INT.optionalFieldOf("zone_fade_range", DEFAULT.zoneFadeRange)
                    .forGetter(AlignmentSettings::zoneFadeRange),
            Codec.FLOAT.optionalFieldOf("unpledged_bonus_factor", DEFAULT.unpledgedBonusFactor)
                    .forGetter(AlignmentSettings::unpledgedBonusFactor),
            Codec.FLOAT.optionalFieldOf("penalty_scale_alignment", DEFAULT.penaltyScaleAlignment)
                    .forGetter(AlignmentSettings::penaltyScaleAlignment),
            Codec.FLOAT.optionalFieldOf("penalty_scale_max", DEFAULT.penaltyScaleMax)
                    .forGetter(AlignmentSettings::penaltyScaleMax),
            Codec.INT.optionalFieldOf("pledge_break_cooldown", DEFAULT.pledgeBreakCooldown)
                    .forGetter(AlignmentSettings::pledgeBreakCooldown),
            Codec.INT.optionalFieldOf("pledge_break_cooldown_extra", DEFAULT.pledgeBreakCooldownExtra)
                    .forGetter(AlignmentSettings::pledgeBreakCooldownExtra),
            Codec.FLOAT.optionalFieldOf("pledge_break_cooldown_alignment", DEFAULT.pledgeBreakCooldownAlignment)
                    .forGetter(AlignmentSettings::pledgeBreakCooldownAlignment),
            Codec.INT.optionalFieldOf("pledge_kill_grace", DEFAULT.pledgeKillGrace)
                    .forGetter(AlignmentSettings::pledgeKillGrace),
            Codec.BOOL.optionalFieldOf("drain", DEFAULT.drain).forGetter(AlignmentSettings::drain),
            Codec.INT.optionalFieldOf("drain_interval", DEFAULT.drainInterval)
                    .forGetter(AlignmentSettings::drainInterval),
            Codec.FLOAT.optionalFieldOf("drain_amount", DEFAULT.drainAmount).forGetter(AlignmentSettings::drainAmount))
            .apply(i, AlignmentSettings::new));

    private static final CodecJsonLoader<AlignmentSettings> LOADER = new CodecJsonLoader<>("alignment", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static AlignmentSettings get() {
        return LOADER.entries().getOrDefault(ResourceLocation.fromNamespaceAndPath("lotr_port", "settings"), DEFAULT);
    }

    /**
     * LOTR's scalePenalty: a loss from a kill grows with the standing it comes off, alignment / {@code
     * penaltyScaleAlignment} times, from 1 to {@code penaltyScaleMax}.
     */
    public float scalePenalty(float penalty, float alignment) {
        if (alignment > 0 && penalty < 0) {
            float factor = Math.max(1f, Math.min(penaltyScaleMax, alignment / penaltyScaleAlignment));
            return penalty * factor;
        }
        return penalty;
    }
}
