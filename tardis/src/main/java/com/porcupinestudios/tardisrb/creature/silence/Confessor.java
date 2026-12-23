package com.porcupinestudios.tardisrb.creature.silence;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Confessor: the one the others answer to. It comes when somebody plays the Silence's own words inside a nest. The
 * fight is about where you look. Look away, and it is gone from your screen, bar and all, and steps up behind you.
 * Keep looking, and it commands: whoever still watches when it has finished speaking lets go of what they hold and
 * can hardly move. Twice, as it weakens, it calls others.
 */
public class Confessor extends SilentEntity {
    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.WHITE,
            BossEvent.BossBarOverlay.NOTCHED_6);
    private int called;
    private int stepWait;

    public Confessor(EntityType<? extends Confessor> type, Level level) {
        super(type, level);
        xpReward = 120;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return SilentEntity.attributes().add(Attributes.MAX_HEALTH, 180).add(Attributes.ARMOR, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9).add(Attributes.MOVEMENT_SPEED, 0.29);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new Command(this));
        // it came for whoever is here, and remembers them if they come back
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    /** Whether somebody stands in this nest playing the words that end them. */
    public static boolean called(ServerLevel level, BlockPos core) {
        double r = SilenceTuning.get().confessor().callRange();
        Vec3 at = Vec3.atCenterOf(core);
        return Broadcasts.within(level, at, r) && level.getNearestPlayer(at.x, at.y, at.z, r, false) != null;
    }

    /** Has it answer a broadcast at a nest. Gives it, or null if there is no room. */
    public static Confessor answer(ServerLevel level, BlockPos core) {
        for (int i = 0; i < 60; i++) {
            BlockPos at = core.offset(level.random.nextInt(13) - 6, level.random.nextInt(4) - 2,
                    level.random.nextInt(13) - 6);
            Vec3 spot = Vec3.atBottomCenterOf(at);
            if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    && level.noCollision(Silence.CONFESSOR.get().getSpawnAABB(spot.x, spot.y, spot.z))
                    && !Perception.spotSeen(level, spot, 48)) {
                Confessor c = Silence.CONFESSOR.get().create(level);
                if (c == null) {
                    return null;
                }
                c.moveTo(spot.x, spot.y, spot.z, level.random.nextFloat() * 360, 0);
                c.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
                level.addFreshEntity(c);
                Pranks.drain(level, core, 16, 100);
                level.playSound(null, core, Silence.CHARGE.get(), net.minecraft.sounds.SoundSource.HOSTILE, 2, 0.6F);
                if (level.getNearestPlayer(spot.x, spot.y, spot.z, 40, true) instanceof ServerPlayer p) {
                    c.setTarget(p);
                }
                return c;
            }
        }
        return null;
    }

    @Override
    protected boolean roams() {
        return false;
    }

    @Override
    void setLeaving(boolean l) {
        // it doesn't leave
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) {
            return;
        }
        if (tickCount % 4 == 0) {
            // a bar over the screen is something to remember it by: only those who see it have one
            bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
            List<ServerPlayer> see = watchers();
            for (ServerPlayer p : List.copyOf(bar.getPlayers())) {
                if (!see.contains(p)) {
                    bar.removePlayer(p);
                }
            }
            see.forEach(bar::addPlayer);
        }
        stepWait = Math.max(0, stepWait - 1);
        LivingEntity t = getTarget();
        if (t != null && stepWait == 0 && mode() == Mode.STAND
                && unseenTicks() >= SilenceTuning.get().confessor().stepTicks()) {
            stepBehind(level, t);
        }
    }

    /** Nobody looks: it is behind them. */
    boolean stepBehind(ServerLevel level, LivingEntity t) {
        Vec3 back = Vec3.directionFromRotation(0, t.getYHeadRot()).scale(-3);
        for (int dy : new int[] {0, 1, -1, 2, -2}) {
            BlockPos at = BlockPos.containing(t.getX() + back.x, t.getY() + dy + 0.1, t.getZ() + back.z);
            Vec3 spot = Vec3.atBottomCenterOf(at);
            if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    && level.noCollision(this, getDimensions(getPose()).makeBoundingBox(spot))
                    && !Perception.spotSeen(level, spot, 48)) {
                getNavigation().stop();
                teleportTo(spot.x, spot.y, spot.z);
                lookAt(t, 360, 90);
                stepWait = SilenceTuning.get().confessor().stepCooldown();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && level() instanceof ServerLevel level && isAlive() && called < 2
                && getHealth() < getMaxHealth() * (called == 0 ? 0.66F : 0.33F)) {
            called++;
            call(level);
        }
        return hurt;
    }

    /** Wakes every sleeper near, or brings new ones if there are none. */
    private void call(ServerLevel level) {
        int n = 0;
        for (SilentEntity s : Set.copyOf(SilentEntity.in(level))) {
            if (s != this && s.isAlive() && s.distanceToSqr(this) < 32 * 32) {
                s.wake();
                s.setTarget(getTarget());
                n++;
            }
        }
        int want = SilenceTuning.get().confessor().calls();
        if (n < want && getTarget() instanceof ServerPlayer p) {
            for (int i = n; i < want; i++) {
                BlockPos at = Haunting.spot(p, 5, 14, 15);
                SilentEntity s = at == null ? null : Silence.SILENT.get().create(level);
                if (s != null) {
                    Haunting.stand(s, at, p);
                    Haunting.add(s, level);
                    s.setTarget(p);
                }
            }
        }
    }

    /** Everyone still looking when it has spoken obeys. Gives how many did. */
    int command(ServerLevel level) {
        int n = 0;
        double r = SilenceTuning.get().confessor().commandRange();
        for (ServerPlayer p : watchers()) {
            if (p.isCreative() || Perception.remembers(p) || p.distanceToSqr(this) > r * r) {
                continue;
            }
            if (!p.getMainHandItem().isEmpty()) {
                var held = p.getMainHandItem().copy();
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                var drop = p.drop(held, false, true);
                if (drop != null) {
                    drop.setPickUpDelay(30);
                }
            }
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, false, false));
            n++;
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getEyeY(), getZ(), 12, 0.4, 0.3, 0.4, 0.02);
        return n;
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        bar.removeAllPlayers();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("called", called);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        called = tag.getInt("called");
    }

    /** Speaks one word to all who watch, and means it. */
    private static final class Command extends Goal {
        private final Confessor mob;
        private int spoken;
        private int wait = 100;

        Command(Confessor mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            wait -= 2;
            return wait <= 0 && mob.getTarget() != null && mob.observedTicks() > 20 && mob.mode() == Mode.STAND;
        }

        @Override
        public boolean canContinueToUse() {
            return spoken < SilenceTuning.get().confessor().commandTicks();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            spoken = 0;
            mob.getNavigation().stop();
            mob.setMode(Mode.WHISPER);
            Perception.say(mob, "silence.tardis_rb.command", SilenceTuning.get().confessor().commandTicks() + 20);
        }

        @Override
        public void tick() {
            if (mob.getTarget() != null) {
                mob.getLookControl().setLookAt(mob.getTarget(), 30, 30);
            }
            if (++spoken == SilenceTuning.get().confessor().commandTicks()) {
                mob.command((ServerLevel) mob.level());
            }
        }

        @Override
        public void stop() {
            wait = SilenceTuning.get().confessor().commandCooldown();
            if (mob.mode() == Mode.WHISPER) {
                mob.setMode(Mode.STAND);
            }
        }
    }
}
