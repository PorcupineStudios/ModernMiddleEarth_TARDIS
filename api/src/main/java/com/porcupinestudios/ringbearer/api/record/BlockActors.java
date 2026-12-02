package com.porcupinestudios.ringbearer.api.record;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Tells the {@link BlockLog} who made a change: players breaking and placing, explosions (by whoever lit or fired
 * them), and players taking from or filling containers (recorded as a change of contents with the data before). The
 * change itself is always recorded by the chunk; these only name the actor. Runs last, so cancelled events are skipped.
 */
public final class BlockActors {
    /** A container a player opened, and its contents then. */
    private record Opened(ServerLevel level, BlockPos pos, CompoundTag before) {}

    private static final Map<UUID, Opened> OPEN = new HashMap<>();

    private BlockActors() {}

    static void register(IEventBus gameBus) {
        gameBus.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent e) -> {
            if (!e.isCanceled() && e.getLevel() instanceof ServerLevel level && e.getPlayer() != null) {
                claim(level, e.getPos(), actor(e.getPlayer()));
            }
        });
        gameBus.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent e) -> {
            if (e.isCanceled() || !(e.getLevel() instanceof ServerLevel level) || e.getEntity() == null) {
                return;
            }
            String who = actor(e.getEntity());
            if (e instanceof BlockEvent.EntityMultiPlaceEvent multi) {
                multi.getReplacedBlockSnapshots().forEach(s -> claim(level, s.getPos(), who));
            } else {
                claim(level, e.getPos(), who);
            }
        });
        gameBus.addListener(EventPriority.LOWEST, (ExplosionEvent.Detonate e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                String who = actor(e.getExplosion().getIndirectSourceEntity() != null
                        ? e.getExplosion().getIndirectSourceEntity() : e.getExplosion().getDirectSourceEntity());
                if (!who.equals(BlockLog.NATURAL)) {
                    e.getAffectedBlocks().forEach(p -> claim(level, p, who));
                }
            }
        });
        gameBus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.RightClickBlock e) -> {
            if (e.isCanceled() || !(e.getLevel() instanceof ServerLevel level)) {
                return;
            }
            BlockEntity be = level.getBlockEntity(e.getPos());
            if (be instanceof Container && BlockLog.active() != null && BlockLog.recorded(level)) {
                OPEN.put(e.getEntity().getUUID(),
                        new Opened(level, e.getPos().immutable(), be.saveWithoutMetadata(level.registryAccess())));
            }
        });
        gameBus.addListener((PlayerContainerEvent.Close e) -> {
            Opened o = OPEN.remove(e.getEntity().getUUID());
            BlockLog log = BlockLog.active();
            if (o == null || log == null || !o.level().isLoaded(o.pos())) {
                return;
            }
            BlockEntity be = o.level().getBlockEntity(o.pos());
            if (be instanceof Container) {
                CompoundTag now = be.saveWithoutMetadata(o.level().registryAccess());
                if (!now.equals(o.before())) {
                    log.contentsChanged(o.level(), o.pos(), be.getBlockState(), o.before(), actor(e.getEntity()));
                }
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) ->
                OPEN.remove(e.getEntity().getUUID()));
    }

    private static void claim(ServerLevel level, BlockPos pos, String who) {
        BlockLog log = BlockLog.active();
        if (log != null && BlockLog.recorded(level)) {
            log.claim(level, pos, who);
        }
    }

    /**
     * How the log names an entity: {@code p:<uuid>} for a player (or a tamed animal's or projectile's player owner),
     * {@code e:<type id>} for anything else, {@link BlockLog#NATURAL} for none.
     */
    public static String actor(@Nullable Entity entity) {
        for (int depth = 0; entity != null && depth < 4; depth++) {
            if (entity instanceof Player p) {
                return BlockLog.player(p.getUUID());
            }
            Entity owner = entity instanceof Projectile pr ? pr.getOwner()
                    : entity instanceof OwnableEntity o ? o.getOwner() : null;
            if (owner == null) {
                return "e:" + BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            }
            entity = owner;
        }
        return BlockLog.NATURAL;
    }
}
