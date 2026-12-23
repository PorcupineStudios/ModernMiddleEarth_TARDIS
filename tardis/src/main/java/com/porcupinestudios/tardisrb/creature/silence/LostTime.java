package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * Coming round. A real person can't be made to forget, so the game takes the moment away instead: whoever looks at a
 * Silent for {@code wake.glimpse_ticks} without a way of remembering it finds everything dark, and then stands
 * somewhere else near by, where they might well have walked to by themselves ({@link WakeSpots}), some time later
 * and hungrier. What it told them and did to them happened in between. They never get to see one; they only notice
 * that they keep waking up where they shouldn't be.
 *
 * <p>Nobody comes round in reach of a broadcast (those words hold them there) or from the Confessor alone.
 */
public final class LostTime {
    /** Ticks after the dark begins at which the player is moved: the screen has to be black by then, lag or not. */
    private static final int MOVE_AT = 5;
    private static final int THOUGHTS = 8;

    private static final class Gone {
        final int dark;
        final List<SilentEntity> from;
        int ticks;

        Gone(int dark, List<SilentEntity> from) {
            this.dark = dark;
            this.from = from;
        }
    }

    private static final Map<UUID, Gone> GONE = new HashMap<>();
    private static final List<Predicate<ServerPlayer>> KEPT = new CopyOnWriteArrayList<>();

    private LostTime() {}

    /** Adds somebody who forgets but loses no time over it (they stay where they are, as if nothing happened). */
    public static void unless(Predicate<ServerPlayer> test) {
        KEPT.add(test);
    }

    /** Whether a player is away right now: the dark between looking and coming round. */
    public static boolean gone(ServerPlayer p) {
        return GONE.containsKey(p.getUUID());
    }

    /** Whether looking at these takes time from a player. */
    static boolean takes(ServerPlayer p, List<SilentEntity> seen) {
        return SilenceTuning.get().wake().enabled() && seen.stream().anyMatch(SilentEntity::roams)
                && !Perception.remembers(p) && !Broadcasts.reaches(p.level(), p.position())
                && KEPT.stream().noneMatch(k -> k.test(p));
    }

    /** It starts: what the Silents in view want done is done, the encounter ends, and the screen goes dark. */
    static void begin(ServerPlayer p, List<SilentEntity> seen) {
        SilenceTuning t = SilenceTuning.get();
        Perception.Witness w = Perception.witness(p);
        for (SilentEntity s : seen) {
            if (w != null && w.suggestion == null && s.getTarget() == null && s.mode() != SilentEntity.Mode.ROOST
                    && Suggestions.open(p) && s.distanceTo(p) < t.whisper().range()
                    && p.getRandom().nextDouble() < t.wake().whisperChance()) {
                w.suggestion = Suggestion.pick(p.getRandom()).orElse(null);
                Silence.memory(p).whisperedAt = p.serverLevel().getGameTime();
            }
            if (s.getTarget() == p) {
                // it struck, and that is all you will know of it: never enough to kill
                float most = p.getHealth() - p.getMaxHealth() * t.wake().spare();
                if (most > 0) {
                    p.hurt(Silence.damage(p.serverLevel(), s), Math.min(most, t.discharge().damage()));
                }
            }
        }
        if (!p.isAlive()) {
            return;
        }
        GONE.put(p.getUUID(), new Gone(t.wake().darkTicks(), List.copyOf(seen)));
        if (w != null) {
            Perception.forget(p);
        } else {
            SilenceNet.forget(p, 0, t.wake().darkTicks());
        }
    }

    static void tick(MinecraftServer server) {
        for (UUID id : List.copyOf(GONE.keySet())) {
            Gone g = GONE.get(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) {
                GONE.remove(id);
                continue;
            }
            g.ticks++;
            if (g.ticks == Math.min(MOVE_AT, g.dark)) {
                away(p, g.from);
            }
            if (g.ticks >= g.dark) {
                GONE.remove(id);
                if (p.getRandom().nextDouble() < SilenceTuning.get().wake().thoughtChance()) {
                    Suggestions.think(p, "silence.tardis_rb.wake." + (1 + p.getRandom().nextInt(THOUGHTS)));
                }
            }
        }
    }

    /** The part nobody saw: moves the player, lets the time pass, and sends the Silents on their way. */
    private static void away(ServerPlayer p, List<SilentEntity> from) {
        SilenceTuning.Wake t = SilenceTuning.get().wake();
        // aboard, in a saddle or on a ship they stay: it is the ride that would be lost
        WakeSpots.Spot to = p.isPassenger() ? null : WakeSpots.find(p, SilentEntity.in(p.level()));
        int walked = 0;
        if (to != null) {
            walked = to.steps() * 5;
            Vec3 at = to.at();
            put(p, at, to.yaw(), to.pitch());
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
        } else if (!p.isPassenger()) {
            // shut in with it: at least they come round looking the other way
            put(p, p.position(), p.getYRot() + 180, 0);
        }
        int lost = Math.max(walked, t.lost().min() + p.getRandom().nextInt(Math.max(1, t.lost().max() - t.lost().min() + 1)));
        pass(p, lost, t);
        for (SilentEntity s : from) {
            s.finish(p);
        }
    }

    private static void put(ServerPlayer p, Vec3 at, float yaw, float pitch) {
        p.teleportTo(p.serverLevel(), at.x, at.y, at.z, Mth.wrapDegrees(yaw), pitch);
        p.setYHeadRot(p.getYRot());
    }

    /** Lost time: the clock, if it is this player's alone to lose, and their stomach. */
    private static void pass(ServerPlayer p, int ticks, SilenceTuning.Wake t) {
        ServerLevel clock = p.server.overworld();
        boolean alone = p.server.getPlayerList().getPlayerCount() == 1;
        if ((alone || t.lost().clockForAll()) && TimeTravel.timeOf(p).isEmpty()
                && clock.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
            clock.setDayTime(clock.getDayTime() + ticks);
        }
        FoodData food = p.getFoodData();
        if (!p.isCreative() && food.getFoodLevel() > t.lost().foodFloor()) {
            food.setFoodLevel(Math.max(t.lost().foodFloor(), food.getFoodLevel() - ticks / t.lost().foodTicks()));
            food.setSaturation(Math.min(food.getSaturationLevel(), food.getFoodLevel()));
        }
    }

    static void drop(ServerPlayer p) {
        GONE.remove(p.getUUID());
        WakeSpots.drop(p);
    }

    static void clear() {
        GONE.clear();
        WakeSpots.clear();
    }
}
