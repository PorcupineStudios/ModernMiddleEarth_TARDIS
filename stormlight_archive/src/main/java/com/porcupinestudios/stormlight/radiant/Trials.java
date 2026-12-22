package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.radiant.RadiantDefs.Ideal;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.Trial;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The situations the world sets up so an Ideal's quest can be met ({@code radiant/trials/}): now and then, out of sight
 * but not far, someone who needs what the player's next Ideal (or, before a bond, any order) is about. The player is told
 * only which way the cry came from; going is up to them.
 */
public final class Trials {
    /** On everyone a trial placed. */
    static final String TAG = "stormlight_archive.trial";

    private Trials() {}

    static void second(ServerPlayer player) {
        var t = RadiantDefs.settings().trials();
        RadiantData d = Radiant.data(player);
        long now = player.serverLevel().getGameTime();
        if (d.nextTrial == 0) {
            d.nextTrial = now + t.every() / 4;
        }
        if (now < d.nextTrial || !t.dimensions().contains(player.level().dimension().location())
                || !player.gameMode.isSurvival()) {
            return;
        }
        d.nextTrial = now + t.every() / 10; // try again soon if there was no room for one
        List<Trial> fit = fitting(player);
        if (!fit.isEmpty() && set(player, fit.get(player.getRandom().nextInt(fit.size()))) != null) {
            d.nextTrial = now + t.every();
        }
    }

    /** The trials that give a player a chance at what they still need. */
    static List<Trial> fitting(ServerPlayer player) {
        Set<String> wanted = new HashSet<>();
        RadiantData d = Radiant.data(player);
        Ideal next = Bond.next(player);
        if (d.order.isPresent()) {
            if (next != null) {
                RadiantConditions.deeds(next.condition()).stream().filter(c -> d.count(c.deed(), c.ever()) < c.count())
                        .forEach(c -> wanted.add(c.deed()));
            }
            if (d.strain > d.amends) {
                RadiantDefs.order(d.order).ifPresent(o -> wanted.addAll(o.amends().keySet()));
            }
        } else if (d.courting.isEmpty()) {
            RadiantDefs.orders().values().forEach(o -> wanted.addAll(o.drawnBy().keySet()));
        }
        if (d.count("lost_someone", false) == 0) {
            wanted.remove("carried_on"); // only someone who has lost a person can carry on
        }
        return RadiantDefs.trials().values().stream().filter(x -> wanted.contains(x.deed())).toList();
    }

    @Nullable
    private static LivingEntity set(ServerPlayer player, Trial trial) {
        ServerLevel level = player.serverLevel();
        var t = RadiantDefs.settings().trials();
        if (!level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(t.far() * 2),
                e -> e.getTags().contains(TAG)).isEmpty()) {
            return null;
        }
        for (int i = 0; i < 16; i++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            double r = t.near() + player.getRandom().nextDouble() * (t.far() - t.near());
            BlockPos at = BlockPos.containing(player.getX() + Math.cos(a) * r, 0, player.getZ() + Math.sin(a) * r);
            if (!level.hasChunkAt(at)) {
                continue;
            }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            if (Math.abs(top.getY() - player.getY()) < 16 && level.getFluidState(top.below()).isEmpty()
                    && !byDrop(level, top)) {
                LivingEntity person = place(level, top, trial);
                if (person != null) {
                    Direction way = Direction.getNearest(top.getX() - player.getX(), 0, top.getZ() - player.getZ());
                    player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.trial", trial.call(),
                            Component.translatable("radiant.stormlight_archive.way." + way.getName())));
                }
                return person;
            }
        }
        return null;
    }

    /**
     * Whether the ground falls away within a few steps, before any wall: a roof, or a chasm's edge, where nobody could
     * get to them.
     */
    static boolean byDrop(ServerLevel level, BlockPos top) {
        for (Direction way : Direction.Plane.HORIZONTAL) {
            int y = top.getY();
            for (int i = 1; i <= 10; i++) {
                BlockPos at = top.relative(way, i);
                int next = level.hasChunkAt(at) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) : y;
                if (next < y - 2) {
                    return true;
                }
                if (next > y + 1) {
                    break; // a wall: what is past it doesn't matter
                }
                y = next;
            }
        }
        return false;
    }

    /** Ground for a foe a few steps from someone, on their level; beside them when there is none. */
    private static BlockPos foeGround(ServerLevel level, BlockPos at) {
        for (int i = 0; i < 12; i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            int r = 6 + level.random.nextInt(4);
            BlockPos by = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    at.offset((int) Math.round(Math.cos(a) * r), 0, (int) Math.round(Math.sin(a) * r)));
            if (Math.abs(by.getY() - at.getY()) <= 3) {
                return by;
            }
        }
        return at;
    }

    /** Puts a trial's person and foes at a place. */
    @Nullable
    static LivingEntity place(ServerLevel level, BlockPos at, Trial trial) {
        if (!(BuiltInRegistries.ENTITY_TYPE.get(trial.person()).spawn(level, at, MobSpawnType.EVENT) instanceof Mob person)) {
            return null;
        }
        person.addTag(TAG);
        person.setPersistenceRequired();
        var health = person.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(trial.maxHealth());
        }
        person.setHealth((float) (trial.maxHealth() * trial.health()));
        if (trial.doomed()) {
            person.setData(Deeds.DOOMED, level.getGameTime() + trial.doomedTicks());
        }
        for (var foe : trial.foes()) {
            if (BuiltInRegistries.ENTITY_TYPE.get(foe).spawn(level, foeGround(level, at), MobSpawnType.EVENT) instanceof Mob mob) {
                mob.addTag(TAG);
                mob.setTarget(person);
            }
        }
        return person;
    }
}
