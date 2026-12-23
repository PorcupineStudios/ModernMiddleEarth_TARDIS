package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import com.porcupinestudios.tardisrb.time.gear.TimeTransit;
import com.porcupinestudios.tardisrb.time.gear.WatchTravel;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The touch: thrown days into the past (a past world of the victim's own, {@link TimeTravel#send}), or a broken neck
 * where there is no past to be thrown into. The stranded get home by any time machine, by dying, or by the slow path:
 * a night's sleep for every day they were thrown back. Any mob in {@code #tardis_rb:angel_touch} touches the same way
 * when it would have hurt someone.
 */
public final class AngelTouch {
    /** History entry: someone was thrown into the past ({@code player}, {@code moment}). */
    public static final ResourceLocation HISTORY = TardisRB.id("angel_touch");

    /** The game tick until which nothing takes someone who has just come through time. */
    private static final Map<UUID, Long> SAFE = new HashMap<>();

    private AngelTouch() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getSource().getEntity() instanceof LivingEntity by
                    && !(by instanceof WeepingAngel) && by.getType().is(AngelContent.TOUCHES) && canTake(p)
                    && moment(p, AngelTuning.get().touch().days().at(0.5F)).isPresent()) {
                e.setCanceled(true);
                displace(by, p, 0.5F);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> SAFE.clear());
        // the stranded sleep whenever they like: they have nothing but time
        NeoForge.EVENT_BUS.addListener((CanPlayerSleepEvent e) -> {
            if (stranded(e.getEntity()) && e.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_NOW) {
                e.setProblem(null);
            }
        });
        NeoForge.EVENT_BUS.addListener((CanContinueSleepingEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && stranded(p)
                    && e.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_NOW) {
                e.setContinueSleeping(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                tick(p);
            }
        });
    }

    public static AngelVictim victim(Player p) {
        return p.getData(AngelContent.VICTIM);
    }

    /** Whether a player is in a past an angel threw them into. */
    public static boolean stranded(Player p) {
        return p.hasData(AngelContent.VICTIM) && victim(p).isStranded();
    }

    /** Whether an angel would go for this player. */
    static boolean canTake(ServerPlayer p) {
        return WeepingAngel.free(p) && p.level().getGameTime() >= SAFE.getOrDefault(p.getUUID(), 0L);
    }

    /**
     * An angel takes someone: it feeds, and they are gone into the past, or die of it where there is none. False when
     * they can't be taken.
     *
     * @param fed how well fed the one that touches is (0-1): the better, the further back
     */
    public static boolean take(WeepingAngel angel, ServerPlayer p, float fed) {
        if (!canTake(p)) {
            return false;
        }
        AngelTuning t = AngelTuning.get();
        int days = displace(angel, p, fed);
        if (days > 0) {
            angel.setFed((float) (fed + days * t.hunger().perDay()));
            return true;
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.TURTLE_EGG_CRACK, SoundSource.HOSTILE, 1, 0.5F);
        String name = p.getGameProfile().getName();
        p.hurt(p.level().damageSources().source(AngelContent.NECK, angel), t.touch().snap());
        if (p.isDeadOrDying()) {
            angel.setFed((float) (fed + t.hunger().kill()));
            angel.setVoice(name);
        }
        return true;
    }

    /** The moment a touch {@code days} strong throws a player to, or empty where there is no past to go to. */
    static OptionalLong moment(ServerPlayer p, double days) {
        AngelTuning.Touch t = AngelTuning.get().touch();
        MinecraftServer server = p.server;
        ServerLevel here = p.serverLevel();
        if (!t.displace() || !PastWorlds.isPast(here.dimension()) && PastWorlds.timeless(server, here)) {
            return OptionalLong.empty();
        }
        long from = TimeTravel.timeOf(p).orElse(TimeTravel.now(server));
        // days on the world's clock, whatever a day's length is here
        long to = WorldClock.gameTimeAt(server, WorldClock.dayTimeAt(server, from) - Math.round(days * 24_000));
        to = Math.max(0, Math.min(from, to));
        long least = Math.max(t.minSpan(), TardisContent.tuning().timeTravel().presentWithin() + 1);
        return from - to < least ? OptionalLong.empty() : OptionalLong.of(to);
    }

    /** Throws a player into the past. Gives the days, or 0 if it couldn't. */
    static int displace(LivingEntity by, ServerPlayer p, float fed) {
        AngelTuning.Touch t = AngelTuning.get().touch();
        OptionalLong to = moment(p, t.days().at(fed));
        if (to.isEmpty()) {
            return 0;
        }
        ServerLevel here = p.serverLevel();
        long moment = to.getAsLong();
        ServerLevel past = WatchTravel.destination(p, moment);
        if (past == here) {
            return 0; // past worlds are off
        }
        long from = TimeTravel.timeOf(p).orElse(TimeTravel.now(p.server));
        long span = from - moment;
        // a young world has fewer to throw them back than the angel could
        int days = Math.max(1, (int) Math.round((WorldClock.dayTimeAt(p.server, from)
                - WorldClock.dayTimeAt(p.server, moment)) / 24_000.0));
        p.stopRiding();
        boolean off = TimeTransit.begin(p, past, Optional.of(moment), who -> {
            TimeTravel.send(who, moment, Optional.empty());
            settle(who);
            AngelVictim v = victim(who);
            // thrown back again from a past: the nights add up
            int left = v.isStranded() ? v.nights() - v.slept() : 0;
            who.setData(AngelContent.VICTIM, new AngelVictim(left + days, 0));
            who.sendSystemMessage(Component.translatable("tardis_angels.taken", left + days)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (t.slowPath()) {
                who.sendSystemMessage(Component.translatable("tardis_angels.slow_path", left + days)
                        .withStyle(ChatFormatting.GRAY));
            }
            return Optional.empty();
        });
        if (!off) {
            return 0;
        }
        here.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY(0.5), p.getZ(), 60, 0.3, 0.7, 0.3, 0.05);
        here.playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1, 0.5F);
        CompoundTag tag = new CompoundTag();
        tag.putUUID("player", p.getUUID());
        tag.putLong("moment", moment);
        tag.putLong("span", span);
        HistoryLog.get(p.server).append(new HistoryEntry(TimeTravel.now(p.server), HISTORY, here.dimension(),
                Optional.of(p.blockPosition()), tag));
        return days;
    }

    /** Puts someone who came through time on their own feet: out of solid ground, down from thin air. */
    static void settle(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos at = p.blockPosition();
        level.getChunk(at);
        if (!stands(p, level, at)) {
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            BlockPos found = null;
            for (int d = 1; d <= 24 && found == null; d++) {
                for (int s : new int[] {-d, d}) {
                    if (stands(p, level, at.above(s))) {
                        found = at.above(s);
                        break;
                    }
                }
            }
            BlockPos to = found != null ? found : new BlockPos(at.getX(), Math.max(top, level.getMinBuildHeight() + 1),
                    at.getZ());
            p.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        }
        // still shimmering with the journey: an angel waiting where they left has to let them get their bearings
        SAFE.put(p.getUUID(), level.getGameTime() + AngelTuning.get().touch().grace());
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }

    private static boolean stands(ServerPlayer p, ServerLevel level, BlockPos feet) {
        return !level.isOutsideBuildHeight(feet) && !level.getBlockState(feet.below())
                .getCollisionShape(level, feet.below()).isEmpty() && level.noCollision(p, p.getDimensions(p.getPose())
                        .makeBoundingBox(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5));
    }

    /** The slow path: each night slept is a day nearer; after the last, the present. */
    private static void tick(ServerPlayer p) {
        if (!stranded(p) || TimeTransit.travelling(p)) {
            return;
        }
        AngelVictim v = victim(p);
        if (TimeTravel.timeOf(p).isEmpty()) {
            p.setData(AngelContent.VICTIM, new AngelVictim(0, 0)); // home, however they did it
            return;
        }
        AngelTuning.Touch t = AngelTuning.get().touch();
        // a tick before the level counts them as fast asleep and wakes everyone itself
        if (t.slowPath() && p.isSleeping() && p.getSleepTimer() >= 99) {
            p.stopSleepInBed(false, true);
            sleptANight(p);
        }
    }

    /** A night of the slow path is over. */
    static void sleptANight(ServerPlayer p) {
        AngelTuning.Touch t = AngelTuning.get().touch();
        AngelVictim v = victim(p);
        int slept = v.slept() + 1;
        p.causeFoodExhaustion(t.nightHunger());
        if (slept < v.nights()) {
            p.setData(AngelContent.VICTIM, new AngelVictim(v.nights(), slept));
            p.sendSystemMessage(Component.translatable("tardis_angels.night", v.nights() - slept)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        p.setData(AngelContent.VICTIM, new AngelVictim(v.nights(), slept));
        ServerLevel present = p.server.getLevel(PastWorlds.present(p.server, p.level().dimension()));
        TimeTransit.begin(p, present != null ? present : p.server.overworld(), Optional.empty(), who -> {
            TimeTravel.home(who);
            settle(who);
            who.setData(AngelContent.VICTIM, new AngelVictim(0, 0));
            who.sendSystemMessage(Component.translatable("tardis_angels.home")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return Optional.empty();
        });
    }
}
