package com.porcupinestudios.lotrport.drink;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.List;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Drunkenness numbers ({@code data/<ns>/drunkenness/settings.json}); reloads with {@code /reload}. */
public final class DrunkData {
    /** Drunken chat: how much of each kind of slurring a fully drunk player gets, per word. */
    public record Speech(int fullIntensityTicks, float maxStretch, float maxSwap, float maxHic, List<String> hic) {
        public static final Speech DEFAULT = new Speech(2400, 0.35f, 0.2f, 0.3f, List.of("*hic*", "*hic!*", "*burp*"));
        public static final Codec<Speech> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("full_intensity_ticks", 2400).forGetter(Speech::fullIntensityTicks),
                Codec.FLOAT.optionalFieldOf("max_stretch", 0.35f).forGetter(Speech::maxStretch),
                Codec.FLOAT.optionalFieldOf("max_swap", 0.2f).forGetter(Speech::maxSwap),
                Codec.FLOAT.optionalFieldOf("max_hic", 0.3f).forGetter(Speech::maxHic),
                Codec.STRING.listOf().optionalFieldOf("hic", DEFAULT.hic()).forGetter(Speech::hic))
                .apply(i, Speech::new));
    }

    public record Settings(float drunkSecondsPerAlcohol, float tolerancePerAlcohol, float highTolerance, float toleranceDecay,
            float minToleranceFactor, float toleranceLoss, int toleranceLossTicks, int getDrunkTicks, float sway,
            int swayInterval, Speech speech, int npcVesselRange, int npcVesselSearchChance,
            boolean poisonKillsNpcs) {
        public static final Settings DEFAULT = new Settings(120f, 1f, 20f, 0.97f, 0.1f, 1f, 6000, 3600, 0.06f, 20,
                Speech.DEFAULT, 8, 10, true);
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("drunk_seconds_per_alcohol", 120f).forGetter(Settings::drunkSecondsPerAlcohol),
                Codec.FLOAT.optionalFieldOf("tolerance_per_alcohol", 1f).forGetter(Settings::tolerancePerAlcohol),
                Codec.FLOAT.optionalFieldOf("high_tolerance", 20f).forGetter(Settings::highTolerance),
                Codec.FLOAT.optionalFieldOf("tolerance_decay", 0.97f).forGetter(Settings::toleranceDecay),
                Codec.FLOAT.optionalFieldOf("min_tolerance_factor", 0.1f).forGetter(Settings::minToleranceFactor),
                Codec.FLOAT.optionalFieldOf("tolerance_loss", 1f).forGetter(Settings::toleranceLoss),
                Codec.INT.optionalFieldOf("tolerance_loss_ticks", 6000).forGetter(Settings::toleranceLossTicks),
                Codec.INT.optionalFieldOf("get_drunk_ticks", 3600).forGetter(Settings::getDrunkTicks),
                Codec.FLOAT.optionalFieldOf("sway", 0.06f).forGetter(Settings::sway),
                Codec.INT.optionalFieldOf("sway_interval", 20).forGetter(Settings::swayInterval),
                Speech.CODEC.optionalFieldOf("speech", Speech.DEFAULT).forGetter(Settings::speech),
                Codec.INT.optionalFieldOf("npc_vessel_range", 8).forGetter(Settings::npcVesselRange),
                Codec.INT.optionalFieldOf("npc_vessel_search_chance", 10).forGetter(Settings::npcVesselSearchChance),
                Codec.BOOL.optionalFieldOf("poison_kills_npcs", true).forGetter(Settings::poisonKillsNpcs))
                .apply(i, Settings::new));
    }

    private static final CodecJsonLoader<Settings> SETTINGS = new CodecJsonLoader<>("drunkenness", Settings.CODEC);

    private DrunkData() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(SETTINGS));
    }

    public static Settings settings() {
        return SETTINGS.entries().getOrDefault(LotrPort.id("settings"), Settings.DEFAULT);
    }
}
