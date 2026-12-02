package com.porcupinestudios.tardisrb.time;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.paradox.EntityRules;
import com.porcupinestudios.ringbearer.api.record.EntityLog;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The creatures of a past world (Kayla 2026-12-02: "Ordinary mobs should be recorded and mob spawning should be
 * disabled in the past"). The shared API's entity recorder knows where every creature was; round each player in a
 * past this puts a copy of each one there at the past's moment and walks it along its recorded track as the moment
 * moves on. Copies of mobs keep the original's uuid; a player's past self is a stand-in (an armour stand wearing their
 * head). The past's own spawning is refused for the reasons in {@code creatures.blocked_spawns}; what the crew spawns
 * themselves (eggs, breeding, buckets, commands) still comes.
 *
 * <p>A copy the crew hurts is let go: it stops following the record and lives its own life. One they kill is gone
 * from that past for good (and the paradox meter prices it: the API's {@code EntityRules}). Both are remembered while
 * the server runs.
 */
public final class PastEntities {
    /**
     * Past level -> original uuid -> its copy. Held by reference: a copy in a chunk the past level hasn't made
     * entity-visible yet (a forced or freshly built chunk) isn't found by {@code level.getEntity(uuid)}, and looking it
     * up that way spawned a second one each pass.
     */
    private static final Map<ResourceKey<Level>, Map<UUID, Entity>> COPIES = new HashMap<>();
    /** Past level -> originals no longer shown (killed or let go by the crew). */
    private static final Map<ResourceKey<Level>, Set<UUID>> DONE = new HashMap<>();

    private PastEntities() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            PastTuning.Creatures c = PastTuning.get().creatures();
            if (c.enabled() && e.getServer().getTickCount() % Math.max(1, c.every()) == 0) {
                tick(e.getServer(), c);
            }
        });
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent e) -> {
            if (e.getLevel() instanceof ServerLevel l && PastWorlds.isPast(l.dimension())
                    && PastTuning.get().creatures().blockedSpawns().contains(e.getSpawnType().name())) {
                e.setSpawnCancelled(true);
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (e.getEntity().level() instanceof ServerLevel l && PastWorlds.isPast(l.dimension())
                    && e.getSource().getEntity() instanceof ServerPlayer p) {
                Optional<UUID> original = EntityRules.original(e.getEntity());
                if (original.isPresent() && e.getEntity().getPersistentData().getBoolean(EntityRules.PAST_SELF_KEY)
                        && !DONE.getOrDefault(l.dimension(), Set.of()).contains(original.get())) {
                    // a stand-in never dies like a creature: striking one's past self is the deed
                    com.porcupinestudios.ringbearer.api.provider.Providers.pastOf(p).ifPresent(past ->
                            com.porcupinestudios.ringbearer.api.paradox.Paradox.get(l.getServer()).judge(l.getServer(),
                                    com.porcupinestudios.ringbearer.api.paradox.ParadoxAction.other(p, past,
                                            com.porcupinestudios.ringbearer.api.paradox.ParadoxAction.KILL, 1,
                                            com.porcupinestudios.ringbearer.api.paradox.ParadoxAction.killSubject(
                                                    e.getEntity()))));
                }
                original.ifPresent(o -> letGo(l, o));
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity().level() instanceof ServerLevel l && PastWorlds.isPast(l.dimension())) {
                EntityRules.original(e.getEntity()).ifPresent(o -> letGo(l, o));
            }
        });
    }

    private static void letGo(ServerLevel level, UUID original) {
        DONE.computeIfAbsent(level.dimension(), k -> new HashSet<>()).add(original);
        Map<UUID, Entity> m = COPIES.get(level.dimension());
        if (m != null) {
            m.remove(original);
        }
    }

    public static void tick(MinecraftServer server, PastTuning.Creatures c) {
        long now = TimeTravel.now(server);
        COPIES.keySet().removeIf(k -> server.getLevel(k) == null);
        DONE.keySet().removeIf(k -> server.getLevel(k) == null);
        EntityLog log = EntityLog.get(server);
        for (PastWorlds.Info info : PastWorlds.all(server)) {
            ServerLevel level = server.getLevel(info.key());
            if (level == null || level.players().isEmpty()) {
                continue;
            }
            long moment = info.moment(now);
            Map<UUID, EntityLog.Seen> want = new HashMap<>();
            for (ServerPlayer p : level.players()) {
                for (EntityLog.Seen s : log.at(info.source(), p.getX(), p.getZ(), c.radius(), moment)) {
                    want.put(s.uuid(), s);
                }
            }
            Set<UUID> done = DONE.getOrDefault(info.key(), Set.of());
            Map<UUID, Entity> copies = COPIES.computeIfAbsent(info.key(), k -> new HashMap<>());
            for (EntityLog.Seen s : want.values()) {
                if (done.contains(s.uuid()) || !level.isLoaded(net.minecraft.core.BlockPos.containing(s.x(), s.y(),
                        s.z()))) {
                    continue;
                }
                Entity copy = copies.get(s.uuid());
                if (copy == null || copy.isRemoved()) {
                    spawn(level, s).ifPresent(e -> copies.put(s.uuid(), e));
                } else {
                    steer(copy, s, c);
                }
            }
            // copies whose original isn't there at this moment (died, despawned, walked off): gone
            copies.entrySet().removeIf(e -> {
                if (want.containsKey(e.getKey())) {
                    return false;
                }
                Entity copy = e.getValue();
                if (!copy.isRemoved() && !nearAnyPlayer(level, copy, c.radius() * 0.9)) {
                    return false; // out of sight of the query's edge: leave it until a player comes
                }
                copy.discard();
                return true;
            });
        }
    }

    private static boolean nearAnyPlayer(ServerLevel level, Entity e, double r) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(e) <= r * r) {
                return true;
            }
        }
        return false;
    }

    static Optional<Entity> spawn(ServerLevel level, EntityLog.Seen s) {
        Entity e;
        if (s.player()) {
            ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, level);
            String name = s.snapshot() != null ? s.snapshot().getString("name") : "?";
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            head.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(s.uuid(), name)));
            stand.setItemSlot(EquipmentSlot.HEAD, head);
            stand.setCustomName(Component.translatableWithFallback("tardis_rb.time.past_self", "%s, back then", name));
            stand.setCustomNameVisible(true);
            stand.getPersistentData().putBoolean(EntityRules.PAST_SELF_KEY, true);
            e = stand;
        } else {
            Optional<EntityType<?>> type = EntityType.byString(s.type().toString());
            if (type.isEmpty()) {
                return Optional.empty();
            }
            if (s.snapshot() != null) {
                CompoundTag tag = s.snapshot().copy();
                tag.putString("id", s.type().toString());
                e = EntityType.create(tag, level).orElse(null);
            } else {
                e = type.get().create(level);
            }
            if (e == null) {
                return Optional.empty();
            }
            e.setUUID(s.uuid()); // the copy is the creature itself, in its own past
            if (e instanceof Mob m) {
                m.setPersistenceRequired();
            }
        }
        e.getPersistentData().putUUID(EntityLog.ORIGINAL, s.uuid());
        e.moveTo(s.x(), s.y(), s.z(), s.yaw(), 0);
        if (!level.addFreshEntity(e)) {
            TardisRB.LOG.debug("Could not show {} in {}", s.uuid(), level.dimension().location());
            return Optional.empty();
        }
        return Optional.of(e);
    }

    private static void steer(Entity copy, EntityLog.Seen s, PastTuning.Creatures c) {
        double d2 = copy.distanceToSqr(s.x(), s.y(), s.z());
        if (d2 > c.teleport() * c.teleport() || !(copy instanceof Mob)) {
            if (d2 > 0.01) {
                copy.moveTo(s.x(), s.y(), s.z(), s.yaw(), copy.getXRot());
            }
        } else if (d2 > 1 && copy instanceof Mob m) {
            m.getNavigation().moveTo(s.x(), s.y(), s.z(), 1.0);
        }
    }

    /** Copies shown in a past level (tests). */
    public static int copies(ResourceKey<Level> past) {
        return COPIES.getOrDefault(past, Map.of()).size();
    }

    /** The copy of {@code original} shown in a past level, if any (tests). */
    public static Optional<Entity> copyOf(ResourceKey<Level> past, UUID original) {
        return Optional.ofNullable(COPIES.getOrDefault(past, Map.of()).get(original)).filter(e -> !e.isRemoved());
    }
}
