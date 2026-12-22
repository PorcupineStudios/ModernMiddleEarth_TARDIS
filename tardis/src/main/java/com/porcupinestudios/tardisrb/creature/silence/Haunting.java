package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * Brings Silents to players. There is no natural spawning in the wild: they come for people. Each player draws their
 * attention over time, faster near a nest and in the past; the more of it, the likelier and the more of them. They
 * appear only in dark places nobody is looking at, and an encounter uses some of their interest up.
 */
public final class Haunting {
    private Haunting() {}

    static void tick(MinecraftServer server) {
        SilenceTuning.Haunt t = SilenceTuning.get().haunt();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if ((server.getTickCount() + p.getId() * 37L) % t.checkTicks() == 0) {
                check(p, t);
            }
        }
    }

    private static void check(ServerPlayer p, SilenceTuning.Haunt t) {
        ServerLevel level = p.serverLevel();
        if (p.isCreative() || p.isSpectator() || !p.isAlive() || level.getDifficulty() == Difficulty.PEACEFUL
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || t.notIn().contains(level.dimension().location())
                || p.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < t.graceTicks()
                || Broadcasts.reaches(level, p.position())) {
            return;
        }
        SilenceMemory m = Silence.memory(p);
        float gain = t.perCheck() * (TimeTravel.timeOf(p).isPresent() ? t.pastFactor() : 1);
        m.addAttention(gain + (Nests.near(level, p.position()) ? t.nestPerCheck() : 0));
        if (Order.watched(p)) {
            m.addAttention(SilenceTuning.get().cover().reports());
        }
        Order.plant(p, m.attention);
        int count = t.count(m.attention);
        if (Order.roll(p, m.attention)) {
            m.addAttention(-t.encounterCost());
        } else if (count > 0 && p.getRandom().nextDouble() < t.chance() * m.attention / 100) {
            // no way into a TARDIS but its doors
            Interiors.at(level, p.blockPosition()).ifPresentOrElse(in -> Stowaways.haunt(p, in), () -> come(p, count));
        }
    }

    /** Sends up to {@code count} Silents to a player. Gives how many found a place. */
    public static int come(ServerPlayer p, int count) {
        ServerLevel level = p.serverLevel();
        int there = level.getEntitiesOfClass(SilentEntity.class, p.getBoundingBox().inflate(48),
                s -> s.nest() == null).size();
        int n = 0;
        for (int i = there; i < count; i++) {
            BlockPos at = spot(p);
            if (at == null) {
                break;
            }
            SilentEntity s = Silence.SILENT.get().create(level);
            if (s == null) {
                break;
            }
            stand(s, at, p);
            add(s, level);
            n++;
        }
        if (n > 0) {
            TardisRB.LOG.debug("[silence] {} came for {}", n, p.getGameProfile().getName());
        }
        return n;
    }

    /** Puts one at a spot, facing a player. */
    static void stand(SilentEntity s, BlockPos at, ServerPlayer p) {
        s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                (float) (Mth.atan2(p.getZ() - at.getZ(), p.getX() - at.getX()) * Mth.RAD_TO_DEG) - 90, 0);
    }

    static void add(SilentEntity s, ServerLevel level) {
        s.finalizeSpawn(level, level.getCurrentDifficultyAt(s.blockPosition()), MobSpawnType.EVENT, null);
        level.addFreshEntity(s);
    }

    /** A dark place to stand near a player that nobody is looking at, or null. */
    static BlockPos spot(ServerPlayer p) {
        SilenceTuning.Haunt t = SilenceTuning.get().haunt();
        return spot(p, t.minDistance(), t.maxDistance(), t.maxLight());
    }

    static BlockPos spot(ServerPlayer p, double min, double max, int light) {
        ServerLevel level = p.serverLevel();
        RandomSource r = p.getRandom();
        for (int i = 0; i < 32; i++) {
            double a = r.nextDouble() * Mth.TWO_PI;
            double d = min + r.nextDouble() * Math.max(0, max - min);
            BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * d, p.getY() + 3, p.getZ() + Math.sin(a) * d);
            if (!level.isLoaded(at)) {
                continue;
            }
            for (int y = 0; y < 10; y++, at = at.below()) {
                BlockPos floor = at.below();
                if (level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
                    Vec3 spot = Vec3.atBottomCenterOf(at);
                    if (level.getMaxLocalRawBrightness(at) <= light
                            && level.noCollision(Silence.SILENT.get().getSpawnAABB(spot.x, spot.y, spot.z))
                            && level.getFluidState(at).isEmpty() && !Perception.spotSeen(level, spot, 48)) {
                        return at;
                    }
                    break;
                }
            }
        }
        return null;
    }
}
