package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** What Silurians do. Each goal asks the caste's data whether it is for this one. */
final class SilurianGoals {
    private SilurianGoals() {}

    /**
     * A warrior's fight. At range it aims for a moment (the ray charging is seen and heard), stops following the target
     * just before it fires, so a step aside dodges it, and between shots moves to its own side of the target:
     * warriors on one target spread round it. Up close the tongue strikes, with venom.
     */
    static final class Fight extends Goal {
        private static final int TONGUE_WINDUP = 9;
        private static final double TONGUE_REACH = 3.4;
        private final Silurian self;
        private int rayWait = 20;
        private int tongueWait;
        private int acting;
        private Vec3 aim;

        Fight(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = self.getTarget();
            return t != null && t.isAlive() && self.caste().fights();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            self.setAct(Silurian.Act.NONE);
            self.getNavigation().stop();
            acting = 0;
        }

        @Override
        public void tick() {
            LivingEntity t = self.getTarget();
            if (t == null) {
                return;
            }
            rayWait--;
            tongueWait--;
            Caste caste = self.caste();
            boolean sees = self.getSensing().hasLineOfSight(t);
            double d = self.distanceTo(t);
            switch (self.act()) {
                case TONGUE -> tongue(t, d);
                case AIM -> aim(t, sees);
                default -> {
                    self.getLookControl().setLookAt(t, 40, 40);
                    if (caste.tongue() && tongueWait <= 0 && d < TONGUE_REACH && sees) {
                        begin(Silurian.Act.TONGUE);
                    } else if (caste.ray() && rayWait <= 0 && sees && d > 4 && d < SilurianData.settings().ray().range()) {
                        begin(Silurian.Act.AIM);
                        self.playSound(SoundEvents.BEACON_ACTIVATE, 0.9F, 1.9F);
                    } else {
                        move(t, d, sees);
                    }
                }
            }
        }

        private void begin(Silurian.Act act) {
            self.setAct(act);
            self.getNavigation().stop();
            acting = 0;
            aim = null;
        }

        /** Rays: hold a ring round the target, each warrior at its own angle. Without rays or sight: close in. */
        private void move(LivingEntity t, double d, boolean sees) {
            if (self.tickCount % 8 != 0) {
                return;
            }
            if (!self.caste().ray() || !sees || d < 5.5) {
                self.getNavigation().moveTo(t, 1.1);
                return;
            }
            List<Silurian> squad = self.level().getEntitiesOfClass(Silurian.class, t.getBoundingBox().inflate(20),
                    s -> s.getTarget() == t && !s.torpid());
            squad.sort(java.util.Comparator.comparingInt(Silurian::getId));
            int place = Math.max(0, squad.indexOf(self));
            Vec3 lead = squad.isEmpty() ? self.position() : squad.get(0).position();
            double angle = Math.atan2(lead.z - t.getZ(), lead.x - t.getX()) + place * 2 * Math.PI / Math.max(1, squad.size());
            double ring = 7 + place % 3;
            Vec3 to = t.position().add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
            if (to.distanceToSqr(self.position()) > 4) {
                self.getNavigation().moveTo(to.x, to.y, to.z, 1);
            }
        }

        private void tongue(LivingEntity t, double d) {
            self.getLookControl().setLookAt(t, 40, 40);
            if (++acting == TONGUE_WINDUP) {
                self.playSound(SoundEvents.FROG_TONGUE, 1, 0.7F);
                if (d < TONGUE_REACH + 0.6 && self.getSensing().hasLineOfSight(t) && self.doHurtTarget(t)) {
                    t.addEffect(new MobEffectInstance(Silurians.VENOM, SilurianData.settings().venom().duration()), self);
                }
            }
            if (acting >= TONGUE_WINDUP + 6) {
                self.setAct(Silurian.Act.NONE);
                tongueWait = (int) (45 - 20 * self.heat().vigour());
            }
        }

        private void aim(LivingEntity t, boolean sees) {
            SilurianSettings.Ray ray = SilurianData.settings().ray();
            acting++;
            if (aim == null || acting < ray.aim() - ray.lock()) {
                if (!sees) {
                    self.setAct(Silurian.Act.NONE);
                    rayWait = 10;
                    return;
                }
                aim = t.getEyePosition().subtract(0, t.getBbHeight() * 0.3, 0);
            }
            self.getLookControl().setLookAt(aim.x, aim.y, aim.z, 60, 60);
            Vec3 m = self.muzzle();
            self.server().sendParticles(ParticleTypes.SMALL_FLAME, m.x, m.y, m.z, 1, 0.05, 0.05, 0.05, 0);
            if (acting >= ray.aim()) {
                HeatRay.fire(self.server(), self, m, aim.subtract(m).normalize(), ray.damage());
                self.setAct(Silurian.Act.NONE);
                rayWait = (int) (ray.cooldown() * (1.4F - 0.6F * self.heat().vigour()));
            }
        }
    }

    /**
     * The third eye. A player who keeps looking at it is held: slowed to a crawl and drawn in, until they look away.
     * Only for those the scholar counts as an enemy.
     */
    static final class Gaze extends Goal {
        private final Silurian self;
        private Player held;
        private int looked;
        private int wait;

        Gaze(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!self.caste().eye() || self.sworn().isPresent() || wait-- > 0 || self.tickCount % 5 != 0) {
                return false;
            }
            SilurianSettings.Eye eye = SilurianData.settings().eye();
            held = self.level().getNearestPlayer(self.getX(), self.getY(), self.getZ(), eye.range(),
                    e -> e instanceof ServerPlayer p && self.getSensing().hasLineOfSight(p)
                            && Shelters.enemy(self, self.core().orElse(null), p));
            return held != null;
        }

        @Override
        public boolean canContinueToUse() {
            return held.isAlive() && !held.isSpectator() && self.distanceTo(held) < SilurianData.settings().eye().range() + 2
                    && self.getSensing().hasLineOfSight(held) && looked >= 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            looked = 0;
            self.getNavigation().stop();
            self.setAct(Silurian.Act.EYE);
        }

        @Override
        public void stop() {
            self.setAct(Silurian.Act.NONE);
            wait = SilurianData.settings().eye().cooldown() / 2;
            held = null;
        }

        @Override
        public void tick() {
            SilurianSettings.Eye eye = SilurianData.settings().eye();
            self.getLookControl().setLookAt(held, 40, 40);
            boolean met = meets(held.getViewVector(1), held.getEyePosition(), self.getEyePosition(), eye.angle());
            if (looked >= eye.gaze()) {
                if (!met) {
                    // looking away breaks it
                    looked = -1;
                    return;
                }
                held.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 5, false, false), self);
                held.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 1, false, false), self);
                if (self.distanceTo(held) > 2.5) {
                    Vec3 pull = self.position().subtract(held.position()).normalize().scale(0.06);
                    held.push(pull.x, 0, pull.z);
                    held.hurtMarked = true;
                }
                if (looked++ % 20 == 0) {
                    self.playSound(SoundEvents.CONDUIT_AMBIENT_SHORT, 1, 0.6F);
                }
            } else {
                looked = met ? looked + 1 : Math.max(0, looked - 1);
                if (looked == eye.gaze()) {
                    held.playNotifySound(SoundEvents.ELDER_GUARDIAN_CURSE, net.minecraft.sounds.SoundSource.HOSTILE, 0.5F, 1.4F);
                }
            }
            // a scholar keeps its distance until it holds you
            if (looked < eye.gaze() && self.distanceTo(held) < 5 && self.tickCount % 10 == 0) {
                Vec3 away = self.position().add(self.position().subtract(held.position()).normalize().scale(6));
                self.getNavigation().moveTo(away.x, away.y, away.z, 1.1);
            }
        }
    }

    /** Whether someone looking along {@code view} from {@code from} has {@code at} near the middle of their view. */
    static boolean meets(Vec3 view, Vec3 from, Vec3 at, double cosine) {
        return view.normalize().dot(at.subtract(from).normalize()) >= cosine;
    }

    /** A scholar goes to one of its own that the cold took and warms it with the eye. */
    static final class Revive extends Goal {
        private final Silurian self;
        private Silurian fallen;
        private int warmed;

        Revive(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!self.caste().eye() || self.getRandom().nextInt(10) != 0) {
                return false;
            }
            fallen = self.level().getNearestEntity(Silurian.class, net.minecraft.world.entity.ai.targeting.TargetingConditions
                            .forNonCombat().range(16).ignoreLineOfSight().selector(e -> e instanceof Silurian s && s.torpid()),
                    self, self.getX(), self.getY(), self.getZ(), self.getBoundingBox().inflate(16, 6, 16));
            return fallen != null;
        }

        @Override
        public boolean canContinueToUse() {
            return fallen.isAlive() && fallen.torpid() && self.distanceTo(fallen) < 20;
        }

        @Override
        public void start() {
            warmed = 0;
        }

        @Override
        public void stop() {
            self.setAct(Silurian.Act.NONE);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            self.getLookControl().setLookAt(fallen);
            if (self.distanceTo(fallen) > 3) {
                if (self.tickCount % 10 == 0) {
                    self.getNavigation().moveTo(fallen, 1.1);
                }
                return;
            }
            self.getNavigation().stop();
            self.setAct(Silurian.Act.EYE);
            if (++warmed % 5 == 0) {
                self.server().sendParticles(ParticleTypes.FLAME, fallen.getX(), fallen.getY() + 0.6, fallen.getZ(), 2, 0.3, 0.3, 0.3, 0.005);
            }
            if (warmed >= SilurianData.settings().eye().revive()) {
                fallen.heat().set(SilurianData.settings().heat().full());
                fallen.heal(6);
            }
        }
    }

    /** Getting cold and not fighting: walks to the warmest place it finds near by. */
    static final class SeekWarmth extends Goal {
        private final Silurian self;
        private BlockPos spot;

        SeekWarmth(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (self.heat().vigour() > 0.3F || self.getTarget() != null || self.getRandom().nextInt(20) != 0) {
                return false;
            }
            float best = BodyHeat.ambient(self.level(), self.blockPosition()) + 3;
            spot = null;
            for (int i = 0; i < 24; i++) {
                Vec3 v = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(self, 14, 6);
                if (v != null) {
                    BlockPos p = BlockPos.containing(v);
                    float t = BodyHeat.ambient(self.level(), p);
                    if (t > best) {
                        best = t;
                        spot = p;
                    }
                }
            }
            return spot != null;
        }

        @Override
        public void start() {
            self.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1);
        }

        @Override
        public boolean canContinueToUse() {
            return !self.getNavigation().isDone();
        }
    }

    /** Its shelter is asleep: back to a free pod, and into it. One that can't find its way gets there unseen in the end. */
    static final class ReturnToPod extends Goal {
        private final Silurian self;
        private static final int LOST = 1200;
        private BlockPos pod;
        private int walked;

        ReturnToPod(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        private Optional<ShelterCoreEntity> sleepy() {
            return self.sworn().isPresent() || self.getTarget() != null ? Optional.empty()
                    : self.core().filter(c -> !c.phase().up(self.caste().wakes()));
        }

        @Override
        public boolean canUse() {
            if (self.getRandom().nextInt(20) != 0) {
                return false;
            }
            pod = sleepy().flatMap(c -> c.pods().stream().filter(this::free)
                    .min(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(self.position())))).orElse(null);
            return pod != null;
        }

        private boolean free(BlockPos p) {
            return self.level().getBlockEntity(p) instanceof PodEntity e && !e.cell() && e.occupant().isEmpty();
        }

        @Override
        public boolean canContinueToUse() {
            return sleepy().isPresent() && free(pod);
        }

        @Override
        public void tick() {
            walked++;
            // a path ends up to a block short of the pod's front
            if (pod.distToCenterSqr(self.position()) < 7
                    || walked > adjustedTickDelay(LOST) && self.level().getNearestPlayer(self, 24) == null) {
                if (self.level().getBlockEntity(pod) instanceof PodEntity e) {
                    e.setOccupant(Optional.of(self.casteId()));
                    self.playSound(SoundEvents.PISTON_EXTEND, 0.7F, 0.6F);
                    self.discard();
                }
            } else if (self.tickCount % 10 < 2) {
                BlockPos front = pod.relative(self.level().getBlockState(pod).getOptionalValue(PodBlock.FACING)
                        .orElse(net.minecraft.core.Direction.NORTH));
                self.getNavigation().moveTo(front.getX() + 0.5, front.getY(), front.getZ() + 0.5, 1);
            }
        }
    }

    /** Doesn't wander off from its shelter. */
    static final class StayNearHome extends Goal {
        private final Silurian self;

        StayNearHome(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            int far = self.caste().fights() ? 28 : 10;
            return self.homePos() != null && self.sworn().isEmpty() && self.getTarget() == null
                    && self.homePos().distToCenterSqr(self.position()) > far * far && self.getRandom().nextInt(20) == 0;
        }

        @Override
        public void start() {
            BlockPos h = self.homePos();
            self.getNavigation().moveTo(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, 0.9);
        }

        @Override
        public boolean canContinueToUse() {
            return !self.getNavigation().isDone();
        }
    }

    /** A sworn guard keeps by its player, and catches up when left behind. */
    static final class FollowSworn extends Goal {
        private final Silurian self;
        private Player player;

        FollowSworn(Silurian self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            player = self.sworn().map(self.level()::getPlayerByUUID).orElse(null);
            return player != null && !player.isSpectator() && self.distanceTo(player) > 6;
        }

        @Override
        public boolean canContinueToUse() {
            return player.isAlive() && self.distanceTo(player) > 3;
        }

        @Override
        public void tick() {
            self.getLookControl().setLookAt(player);
            if (self.distanceTo(player) > 24 && player.onGround()) {
                BlockPos p = player.blockPosition();
                for (int i = 0; i < 10; i++) {
                    BlockPos to = p.offset(self.getRandom().nextInt(7) - 3, self.getRandom().nextInt(3) - 1, self.getRandom().nextInt(7) - 3);
                    if (self.level().getBlockState(to.below()).isFaceSturdy(self.level(), to.below(), net.minecraft.core.Direction.UP)
                            && self.level().noCollision(self, self.getBoundingBox().move(Vec3.atBottomCenterOf(to).subtract(self.position())))) {
                        self.moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, self.getYRot(), self.getXRot());
                        self.getNavigation().stop();
                        return;
                    }
                }
            } else if (self.tickCount % 10 < 2) {
                self.getNavigation().moveTo(player, 1.15);
            }
        }
    }

    /** A sworn guard fights what hurts its player and what its player hurts. */
    static final class DefendSworn extends net.minecraft.world.entity.ai.goal.target.TargetGoal {
        private final Silurian self;
        private LivingEntity foe;

        DefendSworn(Silurian self) {
            super(self, false);
            this.self = self;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            Player p = self.sworn().map(self.level()::getPlayerByUUID).orElse(null);
            if (p == null) {
                return false;
            }
            foe = p.getLastHurtByMob() != null ? p.getLastHurtByMob() : p.getLastHurtMob();
            return foe != null && foe.isAlive() && foe != self && self.distanceTo(foe) < 24
                    && !(foe instanceof BodyHeat.ColdBlooded)
                    && !(foe instanceof net.minecraft.world.entity.OwnableEntity o && p.getUUID().equals(o.getOwnerUUID()));
        }

        @Override
        public void start() {
            self.setTarget(foe);
            super.start();
        }
    }
}
