package com.porcupinestudios.lotrport.faction;

import com.porcupinestudios.lotrport.player.PlayerLotrData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.sound.LotrSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Pledging, with LOTR's rules (LOTRPlayerData): a player with the pledge rank's alignment swears to a faction, unless
 * they stand above 0 with one of its mortal enemies. While pledged, gains with the faction aren't halved and gains
 * with its mortal enemies stop at 0. The pledge breaks on its own when the player no longer qualifies, or after a
 * second kill of the faction's (or its allies') people within {@code pledge_kill_grace}. A broken pledge costs two
 * ranks (never below half the pledge rank) and starts a cooldown before any new pledge. A player who rules a realm
 * swears the realm too, so it becomes the faction's vassal (the same link RingRealms' vassal charters use).
 */
public final class Pledges {
    public enum Result { PLEDGED, UNKNOWN_FACTION, CANNOT_PLEDGE, NOT_ENOUGH_ALIGNMENT, ENEMIES, COOLDOWN }

    private Pledges() {}

    public static Optional<ResourceLocation> pledge(ServerPlayer player) {
        return player.getData(LotrRegistries.PLAYER_DATA).pledge();
    }

    public static boolean pledgedTo(ServerPlayer player, ResourceLocation faction) {
        return pledge(player).filter(faction::equals).isPresent();
    }

    /** Overworld game time, the clock pledge cooldowns run on. */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Ticks before a broken pledge allows a new one (0 = none). */
    public static long cooldownLeft(ServerPlayer player) {
        return player.getData(LotrRegistries.PLAYER_DATA).pledging().cooldownLeft(now(player.server));
    }

    /**
     * The factions keeping the player from pledging to {@code faction}: its mortal enemies they stand above 0 with,
     * highest standing first (LOTR's getFactionsPreventingPledgeTo).
     */
    public static List<Faction> preventing(ServerPlayer player, ResourceLocation faction) {
        MinecraftServer server = player.server;
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        List<Faction> out = new ArrayList<>();
        for (Faction other : Factions.all(server)) {
            if (!other.id().equals(faction) && other.playable() && other.fixedAlignment().isEmpty()
                    && data.alignment(other.id()) > 0
                    && Factions.relation(server, faction, other.id()) == Relation.MORTAL_ENEMY) {
                out.add(other);
            }
        }
        out.sort(Comparator.comparingDouble((Faction f) -> -data.alignment(f.id())));
        return out;
    }

    /** Whether the player meets a faction's pledge rules now (rank and enemies), cooldown aside. */
    public static boolean canPledgeTo(ServerPlayer player, Faction faction) {
        Optional<Float> needed = faction.pledgeAlignment();
        return faction.playable() && faction.fixedAlignment().isEmpty() && needed.isPresent()
                && Alignment.get(player, faction.id()) >= needed.get() && preventing(player, faction.id()).isEmpty();
    }

    /**
     * Whether gains with {@code faction} stop at 0 because the player is pledged to one of its mortal enemies
     * (LOTR's isPledgeEnemyAlignmentLimited).
     */
    public static boolean enemyLimited(ServerPlayer player, ResourceLocation faction) {
        Optional<ResourceLocation> pledged = pledge(player);
        return pledged.isPresent() && !pledged.get().equals(faction)
                && Factions.relation(player.server, pledged.get(), faction) == Relation.MORTAL_ENEMY;
    }

    public static Result pledge(ServerPlayer player, ResourceLocation factionId) {
        MinecraftServer server = player.server;
        Optional<Faction> faction = Factions.get(server, factionId);
        if (faction.isEmpty()) {
            return Result.UNKNOWN_FACTION;
        }
        if (Realms.get(server).get(factionId).flatMap(Realms.Realm::owner).filter(player.getUUID()::equals)
                .isPresent()) {
            return Result.CANNOT_PLEDGE; // a ruler doesn't swear to their own kingdom
        }
        Optional<Float> needed = faction.get().pledgeAlignment();
        if (needed.isEmpty() || !faction.get().playable() || faction.get().fixedAlignment().isPresent()) {
            return Result.CANNOT_PLEDGE;
        }
        if (Alignment.get(player, factionId) < needed.get()) {
            return Result.NOT_ENOUGH_ALIGNMENT;
        }
        if (!preventing(player, factionId).isEmpty()) {
            return Result.ENEMIES;
        }
        if (cooldownLeft(player) > 0) {
            return Result.COOLDOWN;
        }
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        player.setData(LotrRegistries.PLAYER_DATA, data.withPledge(Optional.of(factionId))
                .withPledging(new PlayerLotrData.Pledging(Optional.empty(), 0L, 0, 0L)));
        Realms.get(server).ownedBy(player.getUUID())
                .ifPresent(realm -> Diplomacy.get(server).setOverlord(server, realm.id(), factionId));
        LotrSounds.playTo(player, "event.pledge");
        AlignmentHud.update(player);
        return Result.PLEDGED;
    }

    /** The player breaks their pledge on purpose (the Factions screen): LOTR's penalty and cooldown. */
    public static void unpledge(ServerPlayer player) {
        breakPledge(player, true);
    }

    /**
     * Ends a pledge without penalty or cooldown: founding one's own kingdom, or an admin's command.
     */
    public static void release(ServerPlayer player) {
        Optional<ResourceLocation> old = pledge(player);
        player.setData(LotrRegistries.PLAYER_DATA,
                player.getData(LotrRegistries.PLAYER_DATA).withPledge(Optional.empty()));
        old.ifPresent(o -> clearVassal(player, o));
        AlignmentHud.update(player);
    }

    /**
     * LOTR's revokePledgeFaction: the pledge ends, alignment drops two ranks (to no less than half the pledge rank),
     * and no new pledge is allowed for {@code pledge_break_cooldown} ticks plus up to {@code
     * pledge_break_cooldown_extra} more the higher the player stood.
     *
     * @param intentional the player broke it (else it broke on its own: alignment fell, an enemy rose, a kill)
     */
    public static void breakPledge(ServerPlayer player, boolean intentional) {
        Optional<ResourceLocation> old = pledge(player);
        if (old.isEmpty()) {
            return;
        }
        MinecraftServer server = player.server;
        ResourceLocation id = old.get();
        Optional<Faction> faction = Factions.get(server, id);
        AlignmentSettings s = AlignmentSettings.get();
        float pledgeLevel = faction.flatMap(Faction::pledgeAlignment).orElse(0f);
        float before = Alignment.get(player, id);
        float above = Math.max(0f, Math.min(1f, (before - pledgeLevel) / s.pledgeBreakCooldownAlignment()));
        int cooldown = s.pledgeBreakCooldown() + Math.round(above * s.pledgeBreakCooldownExtra());
        long now = now(server);
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        player.setData(LotrRegistries.PLAYER_DATA, data.withPledge(Optional.empty()).withPledging(
                new PlayerLotrData.Pledging(Optional.of(id), now + cooldown, cooldown, 0L)));
        clearVassal(player, id);
        if (faction.isPresent()) {
            float after = Math.max(twoRanksDown(faction.get(), before), pledgeLevel / 2f);
            if (after < before) {
                Alignment.add(player, id, after - before);
                AlignmentHud.popup(player, lookPoint(player),
                        Component.translatableWithFallback("alignment.lotr_port.break_pledge", "Broken pledge"),
                        Map.of(id, after - before), id);
            }
            player.sendSystemMessage(intentional
                    ? Component.translatableWithFallback("chat.lotr_port.unpledge",
                            "You have broken your pledge to %s", faction.get().name())
                    : Component.translatableWithFallback("chat.lotr_port.auto_unpledge",
                            "Your pledge to %s is broken: you are no longer fit to serve", faction.get().name()));
        }
        LotrSounds.playTo(player, "event.unpledge");
        AlignmentHud.update(player);
    }

    /**
     * LOTR's onPledgeKill: killing one of the pledged faction's people (or an ally's) warns the player; a second
     * within {@code pledge_kill_grace} ticks breaks the pledge.
     */
    public static void onPledgeKill(ServerPlayer player) {
        Optional<ResourceLocation> pledged = pledge(player);
        if (pledged.isEmpty()) {
            return;
        }
        long now = now(player.server);
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        if (data.pledging().killGraceUntil() > now) {
            breakPledge(player, false);
            return;
        }
        PlayerLotrData.Pledging p = data.pledging();
        player.setData(LotrRegistries.PLAYER_DATA, data.withPledging(new PlayerLotrData.Pledging(p.broken(),
                p.cooldownUntil(), p.cooldownLength(), now + AlignmentSettings.get().pledgeKillGrace())));
        Factions.get(player.server, pledged.get()).ifPresent(f -> player.sendSystemMessage(
                Component.translatableWithFallback("chat.lotr_port.pledge_kill_warn",
                        "You have killed one of %s's people. Do it again soon and your pledge is broken", f.name())));
    }

    /** After any alignment change: a pledge the player no longer qualifies for breaks (LOTR's setAlignment). */
    public static void checkStillFit(ServerPlayer player) {
        Optional<ResourceLocation> pledged = pledge(player);
        if (pledged.isEmpty()) {
            return;
        }
        Optional<Faction> faction = Factions.get(player.server, pledged.get());
        if (faction.isPresent() && !faction.get().realm() && !canPledgeTo(player, faction.get())) {
            breakPledge(player, false);
        }
    }

    /**
     * The alignment two ranks below the one {@code alignment} reaches (LOTR: getRankBelow twice; below the lowest rank
     * is neutral, 0).
     */
    static float twoRanksDown(Faction faction, float alignment) {
        List<FactionDef.Rank> ranks = faction.ranks();
        int at = -1;
        for (int i = 0; i < ranks.size(); i++) {
            if (alignment >= ranks.get(i).alignment()) {
                at = i;
            }
        }
        int down = at - 2;
        return down >= 0 ? ranks.get(down).alignment() : 0f;
    }

    private static void clearVassal(ServerPlayer player, ResourceLocation old) {
        MinecraftServer server = player.server;
        Realms.get(server).ownedBy(player.getUUID()).ifPresent(realm -> {
            if (Diplomacy.get(server).overlord(realm.id()).equals(Optional.of(old))) {
                Diplomacy.get(server).setOverlord(server, realm.id(), null);
            }
        });
    }

    /** Where the player looks, two blocks out (or the block in the way), for the penalty's pop-up. */
    private static Vec3 lookPoint(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 sight = eye.add(player.getLookAngle().scale(2));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, sight, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().getCenter() : sight;
    }
}
