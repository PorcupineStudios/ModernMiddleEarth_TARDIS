package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What Zygons do: take people, wear them, keep the act up, fight, and keep away from fire. */
final class ZygonGoals {
    private ZygonGoals() {}

    /** Whether no player who could tell is watching. */
    static boolean unseen(Zygon z) {
        double r = ZygonRules.get().infiltration().witnessRadius();
        return z.level().getEntitiesOfClass(Player.class, z.getBoundingBox().inflate(r),
                p -> !p.isSpectator() && p.isAlive() && p.hasLineOfSight(z)).isEmpty();
    }

    /** A walk to a place; subclasses say where and what to do there. Gives up after a minute without arriving. */
    private abstract static class Errand extends Goal {
        protected final Zygon z;
        private final double speed;
        private final double reach;
        private int left;
        @Nullable
        protected BlockPos goal;

        Errand(Zygon z, double speed, double reach) {
            this.z = z;
            this.speed = speed;
            this.reach = reach;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public void start() {
            left = 1200;
            go();
        }

        private void go() {
            if (goal != null) {
                z.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, speed);
            }
        }

        protected boolean there() {
            return goal != null && z.position().distanceToSqr(Vec3.atBottomCenterOf(goal)) < reach * reach;
        }

        protected boolean timedOut() {
            return left <= 0;
        }

        @Override
        public boolean canContinueToUse() {
            return goal != null && left > 0 && z.getTarget() == null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            left--;
            if (goal == null) {
                return;
            }
            z.getLookControl().setLookAt(Vec3.atCenterOf(goal));
            if (there()) {
                arrive();
                goal = null;
            } else if (z.getNavigation().isDone() && left % 20 == 0) {
                go();
            }
        }

        protected abstract void arrive();

        @Override
        public void stop() {
            goal = null;
            z.getNavigation().stop();
        }
    }

    /** Finds a lone specimen, walks up to it, stings it and picks it up. Never where a player can see. */
    static final class Abduct extends Goal {
        private final Zygon z;
        @Nullable
        private LivingEntity victim;
        private int left;

        Abduct(Zygon z) {
            this.z = z;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!z.every(40) || z.isVehicle() || z.print() != null || z.isDisguised() || !z.mayAbduct()
                    || !z.canTakeForms() || z.getTarget() != null) {
                return false;
            }
            ServerLevel level = (ServerLevel) z.level();
            if (ZygonWorld.get(level.getServer()).treaty() && !z.splinter()) {
                return false;
            }
            ZygonRules.Infiltration rules = ZygonRules.get().infiltration();
            long impostors = level.getEntitiesOfClass(Zygon.class, z.getBoundingBox().inflate(rules.impostorRadius()),
                    o -> o.print() != null).size();
            if (impostors >= rules.maxImpostors()) {
                z.waitToAbduct();
                return false;
            }
            victim = level.getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(rules.searchRadius(), 12,
                            rules.searchRadius()), this::suits).stream()
                    .min(Comparator.comparingDouble(z::distanceToSqr)).orElse(null);
            if (victim == null) {
                z.waitToAbduct();
            }
            return victim != null;
        }

        private boolean suits(LivingEntity e) {
            return e.isAlive() && e.getType().is(Zygons.SPECIMENS) && !e.isPassenger() && !e.isBaby()
                    && !Disguises.isDisguised(e);
        }

        @Override
        public void start() {
            left = 1200;
        }

        @Override
        public boolean canContinueToUse() {
            return victim != null && suits(victim) && left > 0 && z.getTarget() == null && !z.isVehicle();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (victim == null) {
                return; // taken last tick: goals are only asked whether to go on every other tick
            }
            left--;
            z.getLookControl().setLookAt(victim);
            if (z.distanceToSqr(victim) > 5) {
                if (left % 10 == 0) {
                    z.getNavigation().moveTo(victim, 1.05);
                }
                return;
            }
            if (!unseen(z)) {
                z.getNavigation().stop(); // it stands about until nobody is looking
                return;
            }
            z.sting(victim);
            if (z.home() == null) {
                z.setHome(z.blockPosition());
            }
            victim.stopSleeping();
            victim.startRiding(z, true);
            victim = null;
        }

        @Override
        public void stop() {
            victim = null;
            z.waitToAbduct();
            z.getNavigation().stop();
        }
    }

    /** Carries its victim home, seals it in a pod (growing one if it must) and takes its form. */
    static final class CarryHome extends Errand {
        private Vec3 takenFrom = Vec3.ZERO;

        CarryHome(Zygon z) {
            super(z, 1.0, 3);
        }

        @Nullable
        private LivingEntity victim() {
            return z.getFirstPassenger() instanceof LivingEntity v && v.getType().is(Zygons.SPECIMENS) ? v : null;
        }

        @Override
        public boolean canUse() {
            if (victim() == null) {
                return false;
            }
            BlockPos home = z.home();
            if (home == null || home.distSqr(z.blockPosition())
                    > Math.pow(ZygonRules.get().infiltration().homeRadius(), 2)) {
                z.setHome(z.blockPosition());
            }
            goal = z.home();
            takenFrom = z.position();
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && victim() != null;
        }

        @Override
        public void tick() {
            LivingEntity v = victim();
            if (v != null && z.every(100)) { // keep it under
                v.addEffect(new MobEffectInstance(Zygons.VENOM, ZygonRules.get().venom().stunMob()));
            }
            super.tick();
            if (timedOut()) { // no way home: make one here
                z.setHome(z.blockPosition());
                arrive();
            }
        }

        @Override
        protected void arrive() {
            LivingEntity v = victim();
            if (v == null || !(z.level() instanceof ServerLevel level)) {
                return;
            }
            v.stopRiding();
            Optional<SpecimenPodBlockEntity> pod = SpecimenPodBlock.emptyPodNear(level, z.blockPosition(), 8)
                    .or(() -> SpecimenPodBlock.grow(level, z.blockPosition()));
            if (pod.isPresent() && pod.get().seal(v)) {
                z.setHome(pod.get().getBlockPos());
                BodyPrint.take(v).ifPresent(p -> z.wear(p, BlockPos.containing(takenFrom)));
            }
        }
    }

    /** Goes back to the pod when its print runs low. Follow it, and it shows you where they are kept. */
    static final class RenewPrint extends Errand {
        RenewPrint(Zygon z) {
            super(z, 0.9, 3);
        }

        @Override
        public boolean canUse() {
            if (!z.every(20) || !z.isDisguised() || z.print() == null
                    || z.freshness() > ZygonRules.get().print().renewAt()) {
                return false;
            }
            ServerLevel level = (ServerLevel) z.level();
            goal = ZygonWorld.get(level.getServer()).podOf(z.print().original())
                    .filter(p -> p.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
            return goal != null;
        }

        @Override
        protected void arrive() {
            z.renew();
        }
    }

    /** In its form, it stays round the place its original lived. */
    static final class KeepPost extends Errand {
        KeepPost(Zygon z) {
            super(z, 0.7, 6);
        }

        @Override
        public boolean canUse() {
            if (!z.isDisguised() || z.post() == null || z.post().distSqr(z.blockPosition()) < 24 * 24) {
                return false;
            }
            goal = z.post();
            return true;
        }

        @Override
        protected void arrive() {}
    }

    /** Hurt, it goes to a vat and drinks. */
    static final class Drink extends Errand {
        Drink(Zygon z) {
            super(z, 1.0, 2.5);
        }

        @Override
        public boolean canUse() {
            if (!z.every(40) || !z.wantsMilk() || z.isDisguised()) {
                return false;
            }
            goal = BlockPos.findClosestMatch(z.blockPosition(), 16, 6,
                    p -> LactoVatBlock.drinkable(z.level().getBlockState(p))).orElse(null);
            return goal != null;
        }

        @Override
        protected void arrive() {
            BlockState vat = z.level().getBlockState(goal);
            if (LactoVatBlock.drinkable(vat)) {
                z.drink(vat.getValue(LactoVatBlock.POISONED));
            }
        }
    }

    /** Backs away from burning things in players' hands and from being on fire's edge; brave castes don't. */
    static final class FearFire extends Goal {
        private final Zygon z;
        @Nullable
        private Entity from;

        FearFire(Zygon z) {
            this.z = z;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!z.every(4) || !z.casteData().fearsFire()) {
                return false;
            }
            double r = ZygonRules.get().tells().fireRadius();
            from = z.level().getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(r),
                    e -> e != z && (e.isOnFire() || e.isHolding(s -> s.is(Zygons.FIRE))) && z.hasLineOfSight(e))
                    .stream().min(Comparator.comparingDouble(z::distanceToSqr)).orElse(null);
            return from != null;
        }

        @Override
        public void start() {
            Vec3 away = DefaultRandomPos.getPosAway(z, 12, 6, from.position());
            if (away != null) {
                z.getNavigation().moveTo(away.x, away.y, away.z, z.isDisguised() ? 0.9 : 1.25);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return !z.getNavigation().isDone() && from != null && from.isAlive();
        }

        @Override
        public void stop() {
            from = null;
        }
    }

    /** The sting, up close. A disguised one doesn't fight as itself until it has dropped the form. */
    static final class Sting extends MeleeAttackGoal {
        private final Zygon z;

        Sting(Zygon z) {
            super(z, 1.15, true);
            this.z = z;
        }

        @Override
        public boolean canUse() {
            return !z.isVehicle() && super.canUse();
        }
    }

    /**
     * The discharge: stands still with its hands lit for the charge time, then the bolt lands on its target if it can
     * still see it in range. Whoever breaks its sight or hurts it badly enough gets away.
     */
    static final class Discharge extends Goal {
        private final Zygon z;
        private int charged;
        private long next;
        private float health;

        Discharge(Zygon z) {
            this.z = z;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = z.getTarget();
            var d = z.casteData().discharge();
            return t != null && t.isAlive() && d.isPresent() && z.level().getGameTime() >= next
                    && !z.isDisguised() && z.distanceToSqr(t) > 9
                    && z.distanceToSqr(t) < d.get().range() * d.get().range() && z.hasLineOfSight(t);
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity t = z.getTarget();
            return charged >= 0 && t != null && t.isAlive() && z.casteData().discharge().isPresent()
                    && z.getHealth() > health - z.getMaxHealth() * 0.15f;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            charged = 0;
            health = z.getHealth();
            z.getNavigation().stop();
            z.playSound(Zygons.CHARGE.get(), 1.2f, 1);
        }

        @Override
        public void tick() {
            LivingEntity t = z.getTarget();
            ZygonCaste.Discharge d = z.casteData().discharge().orElse(null);
            if (t == null || d == null || charged < 0) {
                return; // over, or its target went, since it was last asked whether to go on
            }
            z.getLookControl().setLookAt(t, 30, 30);
            z.setCharge(Math.min(1, (float) ++charged / d.charge()));
            if (charged < d.charge()) {
                return;
            }
            charged = -1;
            if (z.hasLineOfSight(t) && z.distanceToSqr(t) < d.range() * d.range() * 1.3) {
                bolt((ServerLevel) z.level(), t);
                t.hurt(z.damageSources().indirectMagic(z, z), d.damage());
                if (!t.isAlive() && !(t instanceof Player)) {
                    t.spawnAtLocation(Zygons.HAIR_BALL.get());
                }
            }
            z.playSound(Zygons.DISCHARGE.get(), 1.5f, 1);
        }

        private void bolt(ServerLevel level, LivingEntity t) {
            Vec3 a = z.position().add(0, z.getBbHeight() * 0.7, 0);
            Vec3 b = t.position().add(0, t.getBbHeight() * 0.6, 0);
            int n = (int) (a.distanceTo(b) * 5);
            for (int i = 0; i <= n; i++) {
                Vec3 p = a.lerp(b, (double) i / n);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0);
            }
            level.sendParticles(ParticleTypes.LARGE_SMOKE, b.x, b.y, b.z, 8, 0.2, 0.4, 0.2, 0.01);
        }

        @Override
        public void stop() {
            z.setCharge(0);
            next = z.level().getGameTime() + z.casteData().discharge().map(ZygonCaste.Discharge::cooldown).orElse(100);
            LivingEntity t = z.getTarget();
            if (t != null && z.casteData().signals()) {
                TrilanicActivatorItem.signal(t, z);
            }
        }
    }
}
