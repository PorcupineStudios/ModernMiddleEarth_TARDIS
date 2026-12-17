package com.porcupinestudios.stormlight.weather;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Thin air on Roshar's high peaks ({@code data/stormlight_archive/stormlight/thin_air.json}, a reload listener;
 * docs/plans/roshar-regions/urithiru.md). Canon: lowlanders at Urithiru find the air thin and cold, and Horneaters say
 * the lowlands' air is thick (Rock). Ours: in the listed biomes above {@code min_y}, sprinting tires a player faster
 * (extra food exhaustion each tick) and a long sprint leaves them winded (slowness) for a while. Creative and spectator
 * players are spared.
 */
public final class ThinAir {
    public record Settings(List<ResourceKey<Biome>> biomes, int minY, float sprintExhaustion, int windedAfterTicks,
                           int windedTicks, int windedLevel) {
        static Settings of(JsonObject o) {
            List<ResourceKey<Biome>> biomes = new ArrayList<>();
            if (o.has("biomes")) {
                for (JsonElement e : GsonHelper.getAsJsonArray(o, "biomes")) {
                    biomes.add(ResourceKey.create(Registries.BIOME, ResourceLocation.parse(e.getAsString())));
                }
            } else {
                biomes.add(ResourceKey.create(Registries.BIOME, StormlightArchive.id("urithiru_peaks")));
            }
            return new Settings(List.copyOf(biomes), GsonHelper.getAsInt(o, "min_y", 200),
                    GsonHelper.getAsFloat(o, "sprint_exhaustion", 0.02f),
                    Math.max(1, GsonHelper.getAsInt(o, "winded_after_ticks", 200)),
                    Math.max(1, GsonHelper.getAsInt(o, "winded_ticks", 100)),
                    Math.max(0, GsonHelper.getAsInt(o, "winded_level", 0)));
        }
    }

    private static volatile Settings settings = Settings.of(new JsonObject());
    private static final Map<UUID, Integer> SPRINTING = new HashMap<>();

    private ThinAir() {
    }

    public static Settings settings() {
        return settings;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ThinAir::onPlayerTick);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new SimpleJsonResourceReloadListener(
                new com.google.gson.Gson(), "stormlight") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
                JsonElement f = files.get(StormlightArchive.id("thin_air"));
                settings = Settings.of(f != null && f.isJsonObject() ? f.getAsJsonObject() : new JsonObject());
            }
        }));
    }

    /** Whether the air is thin for this player where they stand. */
    public static boolean thinAt(ServerPlayer player, Settings s) {
        if (!Realms.isRoshar(player.serverLevel()) || player.getY() < s.minY()) {
            return false;
        }
        var biome = player.serverLevel().getBiome(player.blockPosition());
        return s.biomes().stream().anyMatch(biome::is);
    }

    /** One tick of a player's sprint count in thin air: up while sprinting, down twice as fast at rest. */
    public static int step(int sprintTicks, boolean sprinting, Settings s) {
        return sprinting ? sprintTicks + 1 : Math.max(0, sprintTicks - 2);    // breath comes back twice as fast
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        Settings s = settings;
        if (!thinAt(player, s)) {
            SPRINTING.remove(player.getUUID());
            return;
        }
        boolean sprinting = player.isSprinting();
        if (sprinting) {
            player.causeFoodExhaustion(s.sprintExhaustion());
        }
        int n = step(SPRINTING.getOrDefault(player.getUUID(), 0), sprinting, s);
        if (n >= s.windedAfterTicks()) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, s.windedTicks(), s.windedLevel(), true, false, true));
            player.setSprinting(false);
            n = 0;
        }
        SPRINTING.put(player.getUUID(), n);
    }
}
