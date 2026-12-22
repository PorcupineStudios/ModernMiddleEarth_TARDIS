package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.interior.Interiors;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/** Where the Order's agents come from: guards for a nest, squads after a player who holds evidence, and
 * neighbours in a town who aren't. */
public final class Order {
    private Order() {}

    /** Rolls for a squad instead of a haunting. Gives whether one came. */
    static boolean roll(ServerPlayer p, float attention) {
        SilenceTuning.Order o = SilenceTuning.get().order();
        return attention >= o.attention() && evidence(p)
                && p.getRandom().nextDouble() < o.chance()
                // they walk the world like anyone: there is no way for them into a TARDIS
                && Interiors.at(p.serverLevel(), p.blockPosition()).isEmpty() && come(p, o.squad()) > 0;
    }

    /** Whether a player carries what the Order comes for: recordings, or an arm full of marks. */
    static boolean evidence(ServerPlayer p) {
        return OrderAgent.hasRecordings(p) || Silence.tally(p) >= SilenceTuning.get().order().marks();
    }

    /** Whether one of theirs lives near a player under cover. */
    static boolean watched(ServerPlayer p) {
        return covers(p, SilenceTuning.get().cover().range()) > 0;
    }

    private static int covers(ServerPlayer p, double range) {
        return p.serverLevel().getEntitiesOfClass(OrderAgent.class, p.getBoundingBox().inflate(range),
                OrderAgent::covered).size();
    }

    private static List<LivingEntity> townsfolk(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(SilenceTuning.get()
                .cover().range()), e -> e.isAlive() && !e.isBaby() && e.getType().is(Silence.TOWNSFOLK));
    }

    /** Rolls for an agent among the people of a town a player is in. */
    static void plant(ServerPlayer p, float attention) {
        SilenceTuning.Cover c = SilenceTuning.get().cover();
        if (attention >= c.attention() && p.getRandom().nextDouble() < c.chance()
                && covers(p, c.range() * 2) < c.max() && townsfolk(p).size() >= c.townsfolk()) {
            cover(p);
        }
    }

    /** Puts an agent among the people near a player, looking like one of them. Gives it, or null without room. */
    public static OrderAgent cover(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<LivingEntity> folk = townsfolk(p);
        LivingEntity like = folk.isEmpty() ? EntityType.VILLAGER.create(level)
                : folk.get(p.getRandom().nextInt(folk.size()));
        BlockPos town = folk.isEmpty() ? p.blockPosition() : like.blockPosition();
        OrderAgent a = null;
        for (int i = 0; i < 4 && a == null; i++) {
            BlockPos by = i == 0 || folk.isEmpty() ? town
                    : folk.get(p.getRandom().nextInt(folk.size())).blockPosition();
            a = place(level, by, 4 + 4 * i);
        }
        if (a != null) {
            a.disguise(like, town);
        }
        return a;
    }

    /** Sends a squad after a player. They arrive together, out of sight. Gives how many. */
    public static int come(ServerPlayer p, int count) {
        SilenceTuning.Order o = SilenceTuning.get().order();
        BlockPos first = Haunting.spot(p, o.minDistance(), o.maxDistance(), 15);
        if (first == null) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < count; i++) {
            OrderAgent a = place(p.serverLevel(), first, i == 0 ? 0 : 3);
            if (a != null) {
                a.send(p);
                n++;
            }
        }
        return n;
    }

    /** Adds one guard to a nest. Gives it, or null if there was no room this time. */
    public static OrderAgent guard(ServerLevel level, BlockPos core) {
        OrderAgent a = place(level, core, 7);
        if (a != null) {
            a.guard(core);
        }
        return a;
    }

    private static OrderAgent place(ServerLevel level, BlockPos round, int reach) {
        RandomSource r = level.random;
        for (int i = 0; i < 40; i++) {
            BlockPos at = round.offset(Mth.nextInt(r, -reach, reach), Mth.nextInt(r, -2, 2),
                    Mth.nextInt(r, -reach, reach));
            if (reach == 0) {
                at = round;
            }
            Vec3 spot = Vec3.atBottomCenterOf(at);
            if (!level.isLoaded(at) || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    || !level.getFluidState(at).isEmpty()
                    || !level.noCollision(Silence.ORDER_AGENT.get().getSpawnAABB(spot.x, spot.y, spot.z))
                    || Perception.spotSeen(level, spot, 48)) {
                continue;
            }
            OrderAgent a = Silence.ORDER_AGENT.get().create(level);
            if (a == null) {
                return null;
            }
            a.moveTo(spot.x, spot.y, spot.z, r.nextFloat() * 360, 0);
            a.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            level.addFreshEntity(a);
            return a;
        }
        return null;
    }
}
