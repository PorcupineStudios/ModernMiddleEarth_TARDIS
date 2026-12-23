package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;

/**
 * Crabs that come to a bed. In a world they live in ({@code worlds} in the settings), every full sleep may end with one
 * on the sleeper's face: they wake as on any morning, and it is a dream.
 */
public final class NightCrabs {
    private NightCrabs() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(NightCrabs::maySleep);
        bus.addListener(EventPriority.LOW, NightCrabs::slept);
        bus.addListener((PlayerWakeUpEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.isSleepingLongEnough()
                    && p.getRandom().nextDouble() < chance(p)) {
                Dreams.get(p.server).caughtInBed(p);
            }
        });
    }

    /** The chance that a crab finds a player asleep where they are. */
    public static double chance(ServerPlayer p) {
        KantrofarriTuning t = KantrofarriTuning.get();
        if (!Thoughts.open(p) || !t.livesIn(p.level().dimension())) {
            return 0;
        }
        return t.night().chance() * (p.getItemBySlot(EquipmentSlot.HEAD).is(Kantrofarri.HIDES_THOUGHTS)
                ? t.night().hidden() : 1);
    }

    /** Beds work in a TARDIS: vanilla refuses to let anyone sleep, or make it their home, in an unnatural dimension. */
    private static void maySleep(CanPlayerSleepEvent e) {
        ServerPlayer p = e.getEntity();
        if (e.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_HERE && p.level().dimensionType().bedWorks()
                && !p.level().dimensionType().natural() && KantrofarriTuning.get().livesIn(p.level().dimension())) {
            e.setProblem(null);
            p.setRespawnPosition(p.level().dimension(), e.getPos(), p.getYRot(), false, true);
        }
    }

    /** A world with no night of its own doesn't end everybody else's when somebody sleeps in it. */
    private static void slept(SleepFinishedTimeEvent e) {
        if (e.getLevel() instanceof ServerLevel l && l.dimensionType().hasFixedTime()
                && KantrofarriTuning.get().livesIn(l.dimension())) {
            e.setTimeAddition(l.getDayTime());
        }
    }
}
