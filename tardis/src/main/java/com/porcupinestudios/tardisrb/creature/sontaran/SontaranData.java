package com.porcupinestudios.tardisrb.creature.sontaran;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneTemplate;
import com.porcupinestudios.tardisrb.creature.sontaran.war.CampaignPlan;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** The Sontarans' data files: ranks and settings. Reloads with {@code /reload}. */
public final class SontaranData {
    public static final ResourceLocation TROOPER = TardisRB.id("trooper");
    private static final String FOLDER = "tardis/sontaran";

    private static final CodecJsonLoader<Rank> RANKS = new CodecJsonLoader<>(FOLDER + "/rank", Rank.CODEC);
    private static final CodecJsonLoader<CloneTemplate> CLONES = new CodecJsonLoader<>(FOLDER + "/clone",
            CloneTemplate.CODEC);
    private static volatile SontaranSettings settings;
    private static volatile CampaignPlan campaign;

    private SontaranData() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(RANKS);
            e.addListener(CLONES);
            e.addListener(new MergedJsonLoader(FOLDER, "settings", SontaranData::readSettings));
            e.addListener(new MergedJsonLoader(FOLDER, "campaign", SontaranData::readCampaign));
        });
    }

    private static void readSettings(JsonObject json) {
        SontaranSettings.CODEC.parse(JsonOps.INSTANCE, json).ifSuccess(s -> settings = s)
                .ifError(e -> TardisRB.LOG.error("[{}] settings: {}", FOLDER, e.message()));
    }

    private static void readCampaign(JsonObject json) {
        CampaignPlan.CODEC.parse(JsonOps.INSTANCE, json).ifSuccess(c -> campaign = c)
                .ifError(e -> TardisRB.LOG.error("[{}] campaign: {}", FOLDER, e.message()));
    }

    public static CampaignPlan campaign() {
        CampaignPlan c = campaign;
        if (c == null) {
            throw new IllegalStateException("Sontaran campaign asked for before the world's data loaded");
        }
        return c;
    }

    /** The settings. Server side only: they are loaded with the world's data, before anything ticks. */
    public static SontaranSettings settings() {
        SontaranSettings s = settings;
        if (s == null) {
            throw new IllegalStateException("Sontaran settings asked for before the world's data loaded");
        }
        return s;
    }

    public static Map<ResourceLocation, Rank> ranks() {
        return RANKS.entries();
    }

    /** What vats can grow. */
    public static Map<ResourceLocation, CloneTemplate> clones() {
        return CLONES.entries();
    }

    public static Optional<Rank> rank(ResourceLocation id) {
        return Optional.ofNullable(RANKS.entries().get(id));
    }

    /** A rank at random by weight. The files are put in order first, so a seed always gives the same rank. */
    public static Optional<ResourceLocation> randomRank(RandomSource random) {
        List<Map.Entry<ResourceLocation, Rank>> all = RANKS.entries().entrySet().stream()
                .filter(e -> e.getValue().weight() > 0)
                .sorted(Comparator.comparing(Map.Entry::getKey)).toList();
        int total = all.stream().mapToInt(e -> e.getValue().weight()).sum();
        if (total == 0) {
            return Optional.empty();
        }
        int roll = random.nextInt(total);
        for (var e : all) {
            roll -= e.getValue().weight();
            if (roll < 0) {
                return Optional.of(e.getKey());
            }
        }
        return Optional.empty();
    }
}
