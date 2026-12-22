package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** The Silurians' data files, reloaded with {@code /reload}. */
public final class SilurianData {
    private static final ResourceLocation MAIN = TardisRB.id("main");
    private static final CodecJsonLoader<SilurianSettings> SETTINGS =
            new CodecJsonLoader<>("tardis/silurian/settings", SilurianSettings.CODEC);
    private static final CodecJsonLoader<Caste> CASTES = new CodecJsonLoader<>("tardis/silurian/caste", Caste.CODEC);
    private static final CodecJsonLoader<Caste.Trade> TRADES =
            new CodecJsonLoader<>("tardis/silurian/trade", Caste.Trade.CODEC);
    /** Used when a caste's file is missing: a plain, harmless Silurian. */
    private static final Caste PLAIN = new Caste(24, 0, 3, 0.3F,
            false, false, false, false, false, false, ShelterPhase.AWAKE, java.util.Optional.empty());

    private SilurianData() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> {
            event.addListener(SETTINGS);
            event.addListener(CASTES);
            event.addListener(TRADES);
        });
    }

    public static SilurianSettings settings() {
        return SETTINGS.entries().getOrDefault(MAIN, SilurianSettings.DEFAULT);
    }

    public static Map<ResourceLocation, Caste> castes() {
        return CASTES.entries();
    }

    public static Caste caste(ResourceLocation id) {
        return CASTES.entries().getOrDefault(id, PLAIN);
    }

    /** The trades in the order they are shown: the easiest to get first. */
    public static List<Caste.Trade> trades() {
        return TRADES.entries().entrySet().stream()
                .sorted(Comparator.<Map.Entry<ResourceLocation, Caste.Trade>>comparingInt(e -> e.getValue().standing())
                        .thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getValue).toList();
    }
}
