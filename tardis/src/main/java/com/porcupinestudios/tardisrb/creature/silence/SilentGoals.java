package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.core.TardisRecord;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** What a Silent does: sleep, strike, whisper, slip away, loom. */
final class SilentGoals {
    private SilentGoals() {}

    /** Hangs from its nest's ceiling until light, noise or a stare wakes it, and goes back when all is quiet. */
    static final class Roost extends Goal {
        private final SilentEntity mob;
        private int stared;

        Roost(SilentEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (mob.mode() == SilentEntity.Mode.ROOST) {
                return true;
            }
            // back to sleep: at home, nothing going on, nobody looking
            if (mob.nest() == null || mob.getTarget() != null || mob.unseenTicks() < 200
                    || mob.getRandom().nextInt(reducedTickDelay(40)) != 0
                    || !mob.nest().closerToCenterThan(mob.position(), SilenceTuning.get().nest().radius() + 4)
                    || mob.level().hasNearbyAlivePlayer(mob.getX(), mob.getY(), mob.getZ(), 16)) {
                return false;
            }
            BlockPos ceiling = Nests.ceilingOver((ServerLevel) mob.level(), mob.blockPosition());
            if (ceiling == null) {
                return false;
            }
            mob.roost(ceiling);
            return true;
        }

        @Override
        public void start() {
            stared = 0;
            mob.getNavigation().stop();
        }

        @Override
        public boolean canContinueToUse() {
            return mob.mode() == SilentEntity.Mode.ROOST;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            mob.setDeltaMovement(Vec3.ZERO);
            BlockPos above = BlockPos.containing(mob.getX(), mob.getY() + mob.getBbHeight() + 0.1, mob.getZ());
            stared = mob.observed() ? stared + 1 : Math.max(0, stared - 1);
            boolean loose = !mob.level().getBlockState(above).isFaceSturdy(mob.level(), above, Direction.DOWN);
            if (loose || mob.getTarget() != null || stared > 100 || disturbed()) {
                mob.wake();
            }
        }

        private boolean disturbed() {
            if (mob.tickCount % 5 != 0) {
                return false;
            }
            double wake = SilenceTuning.get().nest().wakeDistance();
            for (ServerPlayer p : ((ServerLevel) mob.level()).players()) {
                if (!p.isSpectator() && !p.isCreative() && p.distanceToSqr(mob) < wake * wake
                        && (!p.isShiftKeyDown() || p.isSprinting())
                        && p.walkDist != p.walkDistO) {
                    mob.setTarget(p);
                    return true;
                }
            }
            return false;
        }

        @Override
        public void stop() {
            mob.wake();
        }
    }

    /** Closes in, draws the light out of the room, and strikes. A hard enough blow while it charges breaks it. */
    static final class Discharge extends Goal {
        private final SilentEntity mob;
        private int charge;
        private float health;

        Discharge(SilentEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mob.getTarget() != null && mob.getTarget().isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            charge = 0;
        }

        @Override
        public void tick() {
            LivingEntity t = mob.getTarget();
            if (t == null) {
                return;
            }
            SilenceTuning.Discharge s = SilenceTuning.get().discharge();
            mob.getLookControl().setLookAt(t, 30, 30);
            boolean reach = mob.distanceToSqr(t) < s.range() * s.range() && mob.getSensing().hasLineOfSight(t);
            if (charge > 0) {
                mob.getNavigation().stop();
                if (health - mob.getHealth() >= s.flinch() || !reach && mob.distanceToSqr(t) > s.range() * s.range()
                        * 2.25) {
                    charge = 0;
                    mob.setMode(SilentEntity.Mode.STAND);
                    return;
                }
                charge++;
                if (charge > s.chargeTicks()) {
                    charge = 0;
                    mob.setMode(SilentEntity.Mode.STAND);
                    if (reach) {
                        mob.discharge(t);
                    }
                }
                return;
            }
            if (reach && mob.canDischarge()) {
                charge = 1;
                health = mob.getHealth();
                mob.setMode(SilentEntity.Mode.CHARGE);
                ServerLevel level = (ServerLevel) mob.level();
                if (mob.mayTouch()) {
                    Pranks.drain(level, mob.blockPosition(), s.lightRadius(), s.lightTicks());
                }
                level.playSound(null, mob.getX(), mob.getEyeY(), mob.getZ(), Silence.CHARGE.get(),
                        net.minecraft.sounds.SoundSource.HOSTILE, 1.2F, 1);
            } else if (mob.distanceToSqr(t) > 20 || !reach) {
                if (mob.tickCount % 5 == 0) {
                    mob.getNavigation().moveTo(t, mob.observed() ? 1 : SilenceTuning.get().stalk().speed());
                }
            } else {
                mob.getNavigation().stop();
            }
        }

        @Override
        public void stop() {
            charge = 0;
            if (mob.mode() == SilentEntity.Mode.CHARGE) {
                mob.setMode(SilentEntity.Mode.STAND);
            }
        }
    }

    /** Speaks to somebody who looks at it: an opening, then the suggestion. Look away in time and it never takes. */
    static final class Whisper extends Goal {
        private final SilentEntity mob;
        private ServerPlayer to;
        private ResourceLocation what;
        private int spoken;

        Whisper(SilentEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (mob.getTarget() != null || mob.observedTicks() < 15) {
                return false;
            }
            double r = SilenceTuning.get().whisper().range();
            for (ServerPlayer p : mob.watchers()) {
                Perception.Witness w = Perception.witness(p);
                if (w != null && w.suggestion == null && !Perception.remembers(p) && Suggestions.open(p)
                        && p.distanceToSqr(mob) < r * r) {
                    to = p;
                    what = Suggestion.pick(mob.getRandom()).orElse(null);
                    return what != null;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return to != null && to.isAlive() && mob.getTarget() == null && mob.seenRecently(to, 4)
                    && spoken <= SilenceTuning.get().whisper().ticks();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            spoken = 0;
            mob.getNavigation().stop();
            mob.setMode(SilentEntity.Mode.WHISPER);
            List<String> openings = SilenceTuning.get().whisper().openings();
            Perception.say(mob, openings.get(mob.getRandom().nextInt(openings.size())), half());
        }

        private int half() {
            return Math.max(1, SilenceTuning.get().whisper().ticks() / 2);
        }

        @Override
        public void tick() {
            mob.getLookControl().setLookAt(to, 30, 30);
            spoken++;
            if (spoken == half()) {
                Suggestion.get(what).ifPresent(s -> Perception.say(mob, s.said(), half() + 60));
            }
            if (spoken == SilenceTuning.get().whisper().ticks()) {
                Perception.Witness w = Perception.witness(to);
                if (w != null) {
                    w.suggestion = what;
                    Silence.memory(to).whisperedAt = to.serverLevel().getGameTime();
                    // it has what it came for
                    mob.setLeaving(true);
                }
            }
        }

        @Override
        public void stop() {
            to = null;
            if (mob.mode() == SilentEntity.Mode.WHISPER) {
                mob.setMode(SilentEntity.Mode.STAND);
            }
        }
    }

    /** Doors standing open on a blue box, and nobody looking: goes aboard and stays ({@link Stowaways}). */
    static final class Board extends Goal {
        private final SilentEntity mob;
        private TardisRecord box;

        Board(SilentEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        private boolean free() {
            return mob.getTarget() == null && !mob.observed() && mob.nest() == null && mob.tardis() == null
                    && mob.roams();
        }

        @Override
        public boolean canUse() {
            if (!free() || mob.getRandom().nextInt(reducedTickDelay(20)) != 0) {
                return false;
            }
            box = Stowaways.open((ServerLevel) mob.level(), mob.position(), SilenceTuning.get().aboard().range())
                    .orElse(null);
            return box != null;
        }

        @Override
        public boolean canContinueToUse() {
            return free() && box != null && com.porcupinestudios.tardisrb.door.Doors.isOpen(box);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            BlockPos at = box.location().map(net.minecraft.core.GlobalPos::pos).orElse(null);
            if (at == null) {
                return;
            }
            if (at.closerToCenterThan(mob.position(), 2.6)) {
                if (mob.unseenTicks() > 10 && com.porcupinestudios.tardisrb.door.Doors.isOpen(box)
                        && Stowaways.room(box)) {
                    Stowaways.board(mob, box);
                }
            } else if (mob.tickCount % 10 == 0) {
                mob.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                        SilenceTuning.get().stalk().speed());
            }
        }
    }

    /** Done here: walks out of sight, and is gone as soon as nobody looks (one with a nest goes home instead). */
    static final class SlipAway extends Goal {
        private final SilentEntity mob;

        SlipAway(SilentEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (mob.observedTicks() > SilenceTuning.get().stalk().stareTicks()) {
                mob.setLeaving(true);
            }
            return mob.leaving() && mob.getTarget() == null;
        }

        @Override
        public void tick() {
            if (mob.unseenTicks() > 60) {
                if (mob.nest() == null) {
                    mob.discard();
                    return;
                }
                if (mob.nest().closerToCenterThan(mob.position(), 6)) {
                    mob.setLeaving(false);
                    return;
                }
                if (mob.getNavigation().isDone()) {
                    mob.getNavigation().moveTo(mob.nest().getX() + 0.5, mob.nest().getY(), mob.nest().getZ() + 0.5,
                            SilenceTuning.get().stalk().speed());
                }
                return;
            }
            if (mob.getNavigation().isDone()) {
                var p = mob.level().getNearestPlayer(mob, 48);
                Vec3 to = p == null ? null : DefaultRandomPos.getPosAway(mob, 16, 7, p.position());
                if (to != null) {
                    mob.getNavigation().moveTo(to.x, to.y, to.z, 1);
                }
            }
        }
    }

    /** Stands behind somebody. Seen, it stops and stares back; unseen, it comes closer and meddles. */
    static final class Loom extends Goal {
        private final SilentEntity mob;
        private ServerPlayer mark;
        private int patience;

        Loom(SilentEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (mob.getTarget() != null || mob.getRandom().nextInt(reducedTickDelay(10)) != 0) {
                return false;
            }
            double r = SilenceTuning.get().stalk().range();
            if (mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), r,
                    e -> e instanceof ServerPlayer p && !p.isSpectator() && p.isAlive()
                            && !Broadcasts.reaches(p.level(), p.position())) instanceof ServerPlayer p) {
                mark = p;
                return true;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            double r = SilenceTuning.get().stalk().range() * 1.5;
            return mark != null && mark.isAlive() && mark.level() == mob.level() && mob.getTarget() == null
                    && !mob.leaving() && mark.distanceToSqr(mob) < r * r;
        }

        @Override
        public void start() {
            patience = SilenceTuning.get().stalk().patience();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            SilenceTuning.Stalk s = SilenceTuning.get().stalk();
            mob.getLookControl().setLookAt(mark, 30, 30);
            if (mob.observed()) {
                mob.getNavigation().stop();
                return;
            }
            if (--patience <= 0) {
                mob.setLeaving(true);
                return;
            }
            if (mob.tickCount % 10 == 0) {
                Vec3 look = Vec3.directionFromRotation(0, mark.getYHeadRot());
                Vec3 spot = mark.position().subtract(look.scale(s.distance()));
                if (mob.position().distanceToSqr(spot) > 2) {
                    mob.getNavigation().moveTo(spot.x, spot.y, spot.z, s.speed());
                } else {
                    mob.getNavigation().stop();
                }
            }
            if (mob.getRandom().nextInt(s.prankTicks()) == 0 && mob.mayTouch()) {
                ServerLevel level = (ServerLevel) mob.level();
                if (mob.getRandom().nextBoolean() || !Pranks.douseOne(level, mob.blockPosition(), 4)) {
                    Pranks.openDoor(level, mob.blockPosition(), 3, mob);
                }
            }
        }

        @Override
        public void stop() {
            mark = null;
            mob.getNavigation().stop();
        }
    }
}
