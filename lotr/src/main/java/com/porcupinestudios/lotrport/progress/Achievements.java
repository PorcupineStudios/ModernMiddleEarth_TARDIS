package com.porcupinestudios.lotrport.progress;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.content.ContentData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * LOTR's achievements as advancements ({@code advancement/<category>/<name>}, one tab per LOTR category, generated
 * by {@code converter/extra.py}). Their criteria are {@code minecraft:impossible}: code grants them by LOTR name with
 * {@link #grant}. Granted here: entering Middle-earth and each biome's own achievement (biome_achievements.json), the
 * alignment rank achievements (reaching each rank of a faction; ranks above its pledge rank only while pledged to it,
 * as LOTR's LOTRAchievementRank; written by {@code converter/rank_achievements.py}) and the kill achievements
 * ({@code data/<ns>/kill_achievements/*.json}: LOTR's getKillAchievement of each NPC, Orc Slayer, Warg Slayer).
 */
public final class Achievements {
    private static final JsonObject INDEX = ContentData.readObject("achievements.json");
    private static final JsonObject BIOMES = ContentData.readObject("biome_achievements.json");
    /** The alignment rank achievements, from the index entries that name a faction. */
    private static final List<Rank> RANKS = ranks();
    /** How often (ticks) a player's ranks are checked: alignment moves by kills, quests, the drain and commands. */
    private static final int RANK_CHECK_TICKS = 100;

    private record Rank(String name, ResourceLocation faction, float alignment, boolean pledge) {}

    /** Which achievements killing an NPC type (or entity type) grants. */
    public record Kills(Map<ResourceLocation, List<String>> npcs) {
        public static final Codec<Kills> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.STRING.listOf()).fieldOf("npcs")
                        .forGetter(Kills::npcs))
                .apply(i, Kills::new));
    }

    private static final CodecJsonLoader<Kills> KILLS = new CodecJsonLoader<>("kill_achievements", Kills.CODEC);

    private Achievements() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Achievements::onTick);
        NeoForge.EVENT_BUS.addListener(Achievements::onKill);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(KILLS));
    }

    private static List<Rank> ranks() {
        List<Rank> out = new ArrayList<>();
        for (String name : INDEX.keySet()) {
            JsonObject e = INDEX.getAsJsonObject(name);
            if (e.has("faction") && e.has("alignment")) {
                out.add(new Rank(name, ResourceLocation.parse(e.get("faction").getAsString()),
                        e.get("alignment").getAsFloat(), e.has("pledge") && e.get("pledge").getAsBoolean()));
            }
        }
        return List.copyOf(out);
    }

    /** Grants every alignment rank achievement the player now holds (LOTR's checkAlignmentAchievements). */
    public static void checkRanks(ServerPlayer player) {
        var data = player.getData(LotrRegistries.PLAYER_DATA);
        for (Rank r : RANKS) {
            float align = data.alignment(r.faction());
            if (align >= 0 && align >= r.alignment()
                    && (!r.pledge() || data.pledge().filter(r.faction()::equals).isPresent())) {
                grant(player, r.name());
            }
        }
    }

    /** The kill achievements of an NPC type or entity type, from every kill_achievements file. */
    public static List<String> killAchievements(ResourceLocation type) {
        List<String> out = new ArrayList<>();
        for (Kills k : KILLS.entries().values()) {
            out.addAll(k.npcs().getOrDefault(type, List.of()));
        }
        return out;
    }

    private static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player) {
            return;
        }
        ResourceLocation type = event.getEntity() instanceof com.porcupinestudios.lotrport.npc.LotrNpc npc
                ? npc.typeId() : BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        for (String name : killAchievements(type)) {
            grant(player, name);
        }
    }

    /** Awards LOTR achievement {@code name} (e.g. "enterRohan"); false if there's no such achievement. */
    public static boolean grant(ServerPlayer player, String name) {
        if (!INDEX.has(name)) {
            return false;
        }
        ResourceLocation id = ResourceLocation.parse(INDEX.getAsJsonObject(name).get("id").getAsString());
        AdvancementHolder adv = player.server.getAdvancements().get(id);
        if (adv == null) {
            return false;
        }
        if (!player.getAdvancements().getOrStartProgress(adv).isDone()) {
            player.getAdvancements().award(adv, "lotr");
        }
        return true;
    }

    public static boolean has(ServerPlayer player, String name) {
        if (!INDEX.has(name)) {
            return false;
        }
        AdvancementHolder adv = player.server.getAdvancements().get(
                ResourceLocation.parse(INDEX.getAsJsonObject(name).get("id").getAsString()));
        return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
    }

    /** Every LOTR achievement that has an advancement, by LOTR name, in LOTR's order (for the Red Book). */
    public static java.util.Map<String, AdvancementHolder> all(net.minecraft.server.MinecraftServer server) {
        java.util.Map<String, AdvancementHolder> out = new java.util.LinkedHashMap<>();
        for (String name : INDEX.keySet()) {
            AdvancementHolder adv = server.getAdvancements().get(
                    ResourceLocation.parse(INDEX.getAsJsonObject(name).get("id").getAsString()));
            if (adv != null) {
                out.put(name, adv);
            }
        }
        return out;
    }

    /** How many of LOTR's achievements the player has earned (LOTR's shields and fellowship limits count them). */
    public static int count(ServerPlayer player) {
        int n = 0;
        for (AdvancementHolder adv : all(player.server).values()) {
            if (player.getAdvancements().getOrStartProgress(adv).isDone()) {
                n++;
            }
        }
        return n;
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        if (player.tickCount % RANK_CHECK_TICKS == 0) {
            checkRanks(player);
        }
        player.level().getBiome(player.blockPosition()).unwrapKey().ifPresent(key -> {
            ResourceLocation b = key.location();
            if (!b.getNamespace().equals("lotr_port")) {
                return;
            }
            grant(player, "enterMiddleEarth");
            if (BIOMES.has(b.getPath())) {
                grant(player, BIOMES.get(b.getPath()).getAsString());
            }
        });
    }
}
