package com.porcupinestudios.lotrport.faction;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * Kills change alignment, by LOTR's rules (LOTRPlayerData.addAlignment for a kill). A kill is worth the victim's
 * {@code alignment_bonus} (its NPC type; LOTR's per-entity value), else its faction's {@code kill_value}:
 * <ul>
 * <li>the victim's own faction always loses it, and its allies and friends lose it where their word reaches the
 * player; a loss grows with the standing it comes off ({@link AlignmentSettings#scalePenalty});</li>
 * <li>its enemies and mortal enemies gain it where their word reaches, unless the victim was a civilian and they
 * don't approve of war crimes; gains are halved at the pledge rank when not pledged and stop at 0 with the pledged
 * faction's mortal enemies ({@link Alignment#adjustGain});</li>
 * <li>"where their word reaches" is {@link FactionInfluence#multiplier}: full in a control zone or near their
 * people, fading over 50 map pixels round a zone, nothing further off.</li>
 * </ul>
 * Members are marked with the {@code lotr_port:faction} attachment (NPCs set it when they spawn). Every kill of a
 * faction's people is also counted for the Factions screen, and killing the pledged faction's (or its allies') people
 * twice in a day breaks the pledge.
 */
public final class FactionKills {
    private FactionKills() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(FactionKills::onDeath);
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            killed(player, event.getEntity());
        }
    }

    /** The faction an entity belongs to, if any. */
    public static Optional<ResourceLocation> factionOf(Entity entity) {
        String id = entity.getData(LotrRegistries.ENTITY_FACTION);
        return id.isEmpty() ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(id));
    }

    public static void setFaction(Entity entity, ResourceLocation faction) {
        entity.setData(LotrRegistries.ENTITY_FACTION, faction == null ? "" : faction.toString());
    }

    /** What killing the entity moves: its NPC type's alignment_bonus, else its faction's kill_value. */
    public static float worth(LivingEntity victim, Faction faction) {
        if (victim instanceof LotrNpc npc && npc.npcType() != null) {
            Optional<Float> bonus = npc.npcType().conduct().alignmentBonus();
            if (bonus.isPresent()) {
                return bonus.get();
            }
        }
        return faction.killValue();
    }

    private static boolean civilian(LivingEntity victim) {
        return victim instanceof LotrNpc npc && npc.npcType() != null && npc.npcType().conduct().civilian();
    }

    /** Applies the alignment changes for {@code player} killing {@code victim}; returns them (faction to change). */
    public static Map<ResourceLocation, Float> killed(ServerPlayer player, LivingEntity victim) {
        Map<ResourceLocation, Float> changes = new LinkedHashMap<>();
        Optional<ResourceLocation> victimFaction = factionOf(victim);
        if (victimFaction.isEmpty()) {
            return changes;
        }
        MinecraftServer server = player.server;
        Optional<Faction> killedFaction = Factions.get(server, victimFaction.get());
        if (killedFaction.isEmpty()) {
            return changes;
        }
        Faction killed = killedFaction.get();
        ResourceLocation killedId = killed.id();
        // LOTR: a player's own hired unit set on someone who stands well with them is self-defence, not a crime
        boolean selfDefence = victim instanceof LotrNpc npc && npc.owner().isPresent()
                && !npc.owner().get().equals(player.getUUID()) && npc.getTarget() == player
                && Alignment.get(player, killedId) > 0;
        float value = Math.abs(worth(victim, killed));
        boolean civilian = civilian(victim);
        AlignmentSettings settings = AlignmentSettings.get();
        if (value > 0 && !selfDefence) {
            for (Faction other : Factions.all(server)) {
                if (!other.playable() || other.fixedAlignment().isPresent()) {
                    continue;
                }
                boolean self = other.id().equals(killedId);
                Relation relation = self ? Relation.ALLY : Factions.relation(server, killedId, other.id());
                if (!self && relation.isBad()) {
                    if (civilian && !approvesWarCrimes(other)) {
                        continue;
                    }
                    float m = FactionInfluence.multiplier(player, other.id());
                    if (m <= 0) {
                        continue;
                    }
                    float gain = Alignment.adjustGain(player, other.id(), value * m);
                    Alignment.add(player, other.id(), gain);
                    changes.put(other.id(), gain);
                } else if (self || relation.isGood()) {
                    float m = self ? 1f : FactionInfluence.multiplier(player, other.id());
                    if (m <= 0) {
                        continue;
                    }
                    float loss = settings.scalePenalty(-value * m, Alignment.get(player, other.id()));
                    Alignment.add(player, other.id(), loss);
                    changes.put(other.id(), loss);
                }
            }
        }
        if (killed.playable()) {
            Alignment.record(player, killedId, s -> s.addNpcKill());
            for (Faction other : Factions.all(server)) {
                if (!other.id().equals(killedId) && Factions.relation(server, killedId, other.id()).isBad()) {
                    Alignment.record(player, other.id(), s -> s.addEnemyKill());
                }
            }
            Optional<ResourceLocation> pledged = Pledges.pledge(player);
            if (pledged.isPresent() && (pledged.get().equals(killedId)
                    || Factions.relation(server, pledged.get(), killedId) == Relation.ALLY)) {
                Pledges.onPledgeKill(player);
            }
        }
        // LOTR's pop-up sits at 70% of the victim's height
        Vec3 at = victim.position().add(0, victim.getBbHeight() * 0.7, 0);
        AlignmentHud.popup(player, at, victim.getDisplayName(), changes, killedId);
        return changes;
    }

    private static boolean approvesWarCrimes(Faction faction) {
        FactionDef def = Factions.definitions().get(faction.id());
        return def != null && def.approvesWarCrimes();
    }
}
