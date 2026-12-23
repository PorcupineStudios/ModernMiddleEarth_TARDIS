package com.porcupinestudios.ringbearer.api.disguise;

import com.porcupinestudios.ringbearer.api.mixin.NearestTargetGoalAccessor;
import com.porcupinestudios.ringbearer.api.mixin.TargetGoalInvoker;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Mobs believe disguises: one that hunts by kind ("nearest villager") hunts what a creature looks like, not what it
 * is. A golem goes for a player who looks like a zombie; zombies walk past one. Asked of the mob's own targeting goals
 * with the puppet in the wearer's place, so it holds for any mod's mobs that use vanilla's goal. A mob that was hit by
 * the wearer, watched it change up close, or sees through it ({@link Disguises#addSeer}) isn't fooled.
 */
final class DisguisePerception {
    private DisguisePerception() {}

    static void register(IEventBus gameBus) {
        gameBus.addListener(DisguisePerception::onTick);
        gameBus.addListener(DisguisePerception::onTarget);
    }

    /** Whether {@code mob} hunts what {@code wearer} looks like, and could see it from where it is. */
    static boolean hunts(Mob mob, LivingEntity wearer) {
        boolean asPlayer = Puppets.isPlayer(Disguises.get(wearer));
        LivingEntity puppet = asPlayer ? null : Puppets.of(wearer);
        if (puppet != null) {
            Puppets.place(puppet, wearer);
        } else if (!asPlayer) {
            return false;
        }
        for (WrappedGoal w : mob.targetSelector.getAvailableGoals()) {
            if (!(w.getGoal() instanceof NearestAttackableTargetGoal<?> goal)) {
                continue;
            }
            NearestTargetGoalAccessor a = (NearestTargetGoalAccessor) goal;
            double range = ((TargetGoalInvoker) goal).ringbearer$followDistance();
            // no player's body can be made without a connection: a mob that hunts players hunts what looks like one
            if (asPlayer ? a.ringbearer$targetType().isAssignableFrom(ServerPlayer.class)
                    && mob.distanceToSqr(wearer) <= range * range && mob.getSensing().hasLineOfSight(wearer)
                    : a.ringbearer$targetType().isInstance(puppet) && mob.canAttackType(puppet.getType())
                            && a.ringbearer$conditions().range(range).test(mob, puppet)) {
                return true;
            }
        }
        return false;
    }

    private static boolean provoked(Mob mob, LivingEntity wearer) {
        return mob.getLastHurtByMob() == wearer;
    }

    private static void onTick(EntityTickEvent.Post e) {
        int every = Disguises.settings().perceptionTicks();
        if (every <= 0 || e.getEntity().level().isClientSide || !(e.getEntity() instanceof LivingEntity wearer)
                || (wearer.tickCount + wearer.getId()) % every != 0 || !Disguises.isDisguised(wearer)
                || !wearer.isAlive() || wearer.isInvulnerable()
                || wearer instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return;
        }
        List<Mob> near = wearer.level().getEntitiesOfClass(Mob.class,
                wearer.getBoundingBox().inflate(Disguises.settings().perceptionRange()),
                m -> m != wearer && m.isAlive() && m.getTarget() == null && !m.isNoAi() && !m.isAlliedTo(wearer));
        for (Mob mob : near) {
            if (!Disguises.seesThrough(mob, wearer) && hunts(mob, wearer)) {
                mob.setTarget(wearer);
            }
        }
    }

    /** A mob about to hunt a wearer for what it is, when it looks like something the mob leaves alone, doesn't. */
    private static void onTarget(LivingChangeTargetEvent e) {
        LivingEntity target = e.getNewAboutToBeSetTarget();
        if (target == null || !(e.getEntity() instanceof Mob mob) || mob.level().isClientSide
                || !Disguises.isDisguised(target) || mob.getTarget() == target) {
            return;
        }
        if (provoked(mob, target) || Disguises.seesThrough(mob, target)) {
            return;
        }
        boolean huntsByKind = mob.targetSelector.getAvailableGoals().stream()
                .anyMatch(w -> w.getGoal() instanceof NearestAttackableTargetGoal<?> g
                        && ((NearestTargetGoalAccessor) g).ringbearer$targetType().isInstance(target));
        if (huntsByKind && !hunts(mob, target)) {
            e.setCanceled(true);
        }
    }

    /** A disguise went on: hunters that didn't see it lose the trail. */
    static void changed(LivingEntity wearer) {
        if (!Disguises.isDisguised(wearer)) {
            return;
        }
        double witness = Disguises.settings().witnessRange();
        for (Mob mob : wearer.level().getEntitiesOfClass(Mob.class, wearer.getBoundingBox().inflate(48),
                m -> m.getTarget() == wearer)) {
            boolean saw = mob.distanceTo(wearer) <= witness && mob.hasLineOfSight(wearer);
            if (!saw && !Disguises.seesThrough(mob, wearer) && !hunts(mob, wearer)) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
            }
        }
    }
}
