package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.interior.Interiors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/** Where the Order's agents come from: guards for a nest, and squads after a player who holds evidence. */
public final class Order {
    private Order() {}

    /** Rolls for a squad instead of a haunting. Gives whether one came. */
    static boolean roll(ServerPlayer p, float attention) {
        SilenceTuning.Order o = SilenceTuning.get().order();
        return attention >= o.attention() && (OrderAgent.hasRecordings(p) || Silence.tally(p) >= o.marks())
                && p.getRandom().nextDouble() < o.chance()
                // they walk the world like anyone: there is no way for them into a TARDIS
                && Interiors.at(p.serverLevel(), p.blockPosition()).isEmpty() && come(p, o.squad()) > 0;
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
