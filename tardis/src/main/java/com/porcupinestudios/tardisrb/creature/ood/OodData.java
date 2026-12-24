package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.task.OodOrder;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** The Ood's data files, {@code data/<ns>/tardis/ood/...}; all reload with {@code /reload}. */
public final class OodData {
    public static final CodecJsonLoader<OodRole> ROLES = new CodecJsonLoader<>("tardis/ood/role", OodRole.CODEC);
    public static final CodecJsonLoader<Influence> INFLUENCES =
            new CodecJsonLoader<>("tardis/ood/influence", Influence.CODEC);
    public static final CodecJsonLoader<OodOrder> ORDERS = new CodecJsonLoader<>("tardis/ood/order", OodOrder.CODEC);
    public static final CodecJsonLoader<Dream> DREAMS = new CodecJsonLoader<>("tardis/ood/dream", Dream.CODEC);
    public static final ResourceLocation WORKER = TardisRB.id("worker");
    private static volatile OodTuning tuning = OodTuning.DEFAULT;

    private OodData() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(ROLES);
            e.addListener(INFLUENCES);
            e.addListener(ORDERS);
            e.addListener(DREAMS);
            e.addListener(new MergedJsonLoader("tardis/ood/tuning", "main", json -> tuning =
                    OodTuning.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(
                            err -> TardisRB.LOG.error("[tardis/ood/tuning] {}", err)).orElse(OodTuning.DEFAULT)));
        });
    }

    public static OodTuning tuning() {
        return tuning;
    }

    public static Optional<OodRole> role(ResourceLocation id) {
        return Optional.ofNullable(ROLES.entries().get(id));
    }

    public static Optional<Influence> influence(ResourceLocation id) {
        return Optional.ofNullable(INFLUENCES.entries().get(id));
    }

    /** Entries in id order, so rolls and lists don't depend on the map's order. */
    static <T> List<Map.Entry<ResourceLocation, T>> sorted(CodecJsonLoader<T> loader) {
        return loader.entries().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString))).toList();
    }

    static ResourceLocation rollRole(RandomSource random) {
        var all = sorted(ROLES);
        int total = all.stream().mapToInt(e -> e.getValue().weight()).sum();
        int at = total <= 0 ? 0 : random.nextInt(total);
        for (var e : all) {
            at -= e.getValue().weight();
            if (at < 0) {
                return e.getKey();
            }
        }
        return WORKER;
    }
}
