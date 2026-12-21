package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.provider.Wind;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The scent players leave behind them, for the creatures that hunt by smell (whitespines: tiny eyes, big nostrils).
 * Every {@code drop_ticks} a player on the ground leaves a mark where they stand, as strong as they smell then
 * (crouching leaves less, water and rain wash it out) and fading over {@code mark_ticks}. A sniffer smells a mark from
 * as far as its own range, carried further downwind of it and less far upwind ({@link #reach}): come at a den from
 * upwind, quietly, and it won't know. Numbers: {@code fauna/whitespine.json} (the scent_ keys). Server only.
 */
public final class ScentTrails {
    private static final FaunaTuning T = FaunaTuning.of("whitespine");

    /** A mark: where, the game tick it was left, how strong it was then (0..1). */
    public record Mark(UUID who, Vec3 at, long tick, double strength) {}

    private static final Map<UUID, ArrayDeque<Mark>> TRAILS = new HashMap<>();

    private ScentTrails() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                drop(p);
            }
        });
    }

    private static void drop(ServerPlayer p) {
        int every = Math.max(1, T.ticks("scent_drop_ticks", 10));
        if (p.tickCount % every != 0 || p.isSpectator()) {
            return;
        }
        ArrayDeque<Mark> trail = TRAILS.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        long now = p.level().getGameTime();
        double strength = p.isCrouching() ? T.num("scent_sneak", 0.45) : 1.0;
        if (p.isInWater()) {
            strength = 0;
        } else if (p.level().isRainingAt(p.blockPosition())) {
            strength *= T.num("scent_rain", 0.6);
        }
        Mark last = trail.peekLast();
        if (last != null && last.at.distanceToSqr(p.position()) > 64 * 64) {
            trail.clear(); // a teleport or a change of world: no trail joins the two
        }
        if (strength > 0) {
            trail.addLast(new Mark(p.getUUID(), p.position(), now, strength));
        }
        long keep = T.ticks("scent_mark_ticks", 1200);
        while (!trail.isEmpty() && (now - trail.peekFirst().tick > keep || trail.size() > 400)) {
            trail.removeFirst();
        }
    }

    /** Forget a trail (tests; a player who left). */
    public static void clear(UUID who) {
        TRAILS.remove(who);
    }

    /** Leave a mark by hand (tests; a bleeding creature could). */
    public static void mark(Player p, Vec3 at, long tick, double strength) {
        TRAILS.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>()).addLast(new Mark(p.getUUID(), at, tick, strength));
    }

    /**
     * How far a mark of strength 1 carries to a sniffer standing {@code dx, dz} from it (blocks), with the wind
     * blowing toward {@code windEast, windSouth} (m/s): {@code range} in still air, more downwind of the mark (the
     * sniffer the way the wind blows), less upwind; {@code carry} is the share added or taken at {@code full} m/s.
     */
    public static double reach(double range, double carry, double full, double windEast, double windSouth,
            double dx, double dz) {
        double speed = Math.hypot(windEast, windSouth);
        double d = Math.hypot(dx, dz);
        if (speed < 1e-6 || d < 1e-6) {
            return range;
        }
        double along = (windEast * dx + windSouth * dz) / (speed * d); // +1: the sniffer straight downwind
        double k = Math.min(1, speed / Math.max(0.1, full));
        return range * Math.max(0.15, 1 + carry * k * along);
    }

    /** The reach at a place now, by the world's wind. */
    public static double reachAt(Level level, Vec3 mark, Vec3 sniffer, double range) {
        Wind w = Providers.wind(level, mark.x, mark.y, mark.z);
        return reach(range, T.num("scent_wind_carry", 0.8), T.num("scent_wind_full", 8), w.east(), w.south(),
                sniffer.x - mark.x, sniffer.z - mark.z);
    }

    /**
     * The freshest mark a sniffer at {@code at} can smell with its {@code range}, of anyone but those {@code skip}
     * rejects, or null. Age fades a mark; the wind carries it.
     */
    @Nullable
    public static Mark smell(Level level, Vec3 at, double range, java.util.function.Predicate<UUID> skip) {
        long now = level.getGameTime();
        double life = Math.max(1, T.num("scent_mark_ticks", 1200));
        Mark best = null;
        for (var entry : TRAILS.entrySet()) {
            if (skip.test(entry.getKey())) {
                continue;
            }
            Iterator<Mark> it = entry.getValue().descendingIterator();
            int looked = 0;
            while (it.hasNext() && looked++ < 120) {
                Mark m = it.next();
                double fade = m.strength * (1 - (now - m.tick) / life);
                if (fade <= 0) {
                    break;
                }
                double d = m.at.distanceTo(at);
                if (d > range * 2.5) {
                    continue;
                }
                if (d <= reachAt(level, m.at, at, range) * fade) {
                    if (best == null || m.tick > best.tick) {
                        best = m;
                    }
                    break; // the freshest of this trail it can smell
                }
            }
        }
        return best;
    }
}
