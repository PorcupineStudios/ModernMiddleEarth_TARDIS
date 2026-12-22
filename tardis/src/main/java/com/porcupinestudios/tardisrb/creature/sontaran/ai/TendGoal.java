package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Barks;
import com.porcupinestudios.tardisrb.creature.sontaran.Rank;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/**
 * A field medic's work: runs to a stunned or badly hurt comrade, plugs into the vent and gets it back on its feet. A
 * loyal one nurses its owner as well.
 */
public final class TendGoal extends Goal {
    private static final double REACH = 2.2;
    private static final double LOOK_ROUND = 18;
    private final Sontaran mob;
    @Nullable
    private LivingEntity patient;
    private int work;
    private long ready;

    public TendGoal(Sontaran mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private static boolean ill(LivingEntity e) {
        return e.isAlive() && (e instanceof Sontaran s && s.isStunned() || e.getHealth() < e.getMaxHealth() * 0.6f);
    }

    @Override
    public boolean canUse() {
        if (mob.duty() != Rank.Duty.MEDIC || mob.squad() == null || mob.squad().duel() != null
                || mob.level().getGameTime() < ready) {
            return false;
        }
        patient = mob.squad().members().stream().filter(s -> s != mob && ill(s) && s.distanceTo(mob) < LOOK_ROUND)
                .min(Comparator.comparingDouble(mob::distanceToSqr)).map(s -> (LivingEntity) s).orElse(null);
        Player owner = mob.owner();
        if (owner != null && ill(owner) && owner.distanceTo(mob) < LOOK_ROUND) {
            patient = owner;
        }
        return patient != null;
    }

    @Override
    public boolean canContinueToUse() {
        return patient != null && patient.isAlive() && work >= 0 && patient.distanceTo(mob) < LOOK_ROUND;
    }

    @Override
    public void start() {
        work = SontaranData.settings().squad().tendTicks();
    }

    @Override
    public void stop() {
        patient = null;
        ready = mob.level().getGameTime() + 60;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        mob.getLookControl().setLookAt(patient);
        if (mob.distanceTo(patient) > REACH) {
            if (mob.tickCount % 8 == 0 || mob.getNavigation().isDone()) {
                mob.getNavigation().moveTo(patient, 1.25);
            }
            return;
        }
        mob.getNavigation().stop();
        if (mob.gesture() != Sontaran.Gesture.TEND) {
            mob.gesture(Sontaran.Gesture.TEND, work + 1);
            Barks.say(mob, patient instanceof Player ? "nurse" : "tend");
        }
        if (work-- == 0) {
            if (patient instanceof Sontaran s) {
                s.stun(0);
            }
            patient.heal(SontaranData.settings().squad().tendHeal());
            ((ServerLevel) mob.level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, patient.getX(),
                    patient.getY(0.8), patient.getZ(), 8, 0.3, 0.3, 0.3, 0);
        }
    }
}
