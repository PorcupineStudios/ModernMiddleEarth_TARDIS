package com.porcupinestudios.tardisrb.compat.cyberman;

import com.google.gson.JsonElement;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.ringbearer.api.variant.VariantMark;
import com.porcupinestudios.tardisrb.TardisRB;
import com.sapphic.zetaverse.cybus.mod.faction.Factions;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Mobs our mob variants turned (Cyber-Hobbits, Cyber-Cows) join a faction of The Cyberman Mod, so its Cybermen treat
 * them as their own and its Daleks as enemies. Which variant joins which faction is data:
 * {@code data/<ns>/tardis/cyberman_faction/*.json} = {@code {"variant": "tardis_rb:cyber", "faction": "cybermanmod:cybermen"}}.
 */
final class CybermanFactions {

    private static volatile Map<ResourceLocation, ResourceLocation> byVariant = Map.of();

    private CybermanFactions() {}

    static void register() {
        Factions.registerResolver(TardisRB.id("mob_variant"), CybermanFactions::faction);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Loader()));
    }

    static Optional<ResourceLocation> faction(Entity entity) {
        Map<ResourceLocation, ResourceLocation> map = byVariant;
        if (map.isEmpty()) {
            return Optional.empty();
        }
        VariantMark mark = MobVariants.get(entity);
        return mark.isNone() ? Optional.empty() : Optional.ofNullable(map.get(mark.variant()));
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "tardis/cyberman_faction");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, ResourceLocation> next = new HashMap<>();
            files.forEach((file, json) -> {
                try {
                    var obj = GsonHelper.convertToJsonObject(json, file.toString());
                    next.put(ResourceLocation.parse(GsonHelper.getAsString(obj, "variant")),
                            ResourceLocation.parse(GsonHelper.getAsString(obj, "faction")));
                } catch (RuntimeException e) {
                    TardisRB.LOG.warn("Bad Cyberman faction file {}: {}", file, e.getMessage());
                }
            });
            byVariant = Map.copyOf(next);
        }
    }
}
