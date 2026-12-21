package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.weather.Highstorms;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * A larkin (canon, WoR Interludes 3 and 9, TWoK Interlude 8, Dawnshard: very rare, thought wiped out with Aimia, their
 * ancestral home Akinah; worth a fortune even
 * dead; about palm-sized, like a cremling with wings that fold out of its back, eyes of solid silver and a snout like an
 * axehound's; it feeds on Stormlight, even drawing it out of people; the Reshi gave one to Rysn). How it lives here is
 * our guess: it scents infused spheres, loose or carried, flies to them and drinks one dun at a time; a wild one handed
 * an infused sphere may take to the giver, and a tame larkin follows its owner, sits when told, and drinks its owner's
 * spheres only when it is hurt (canon: gemstones are its food; this restraint is ours, so a purse isn't emptied). Numbers: creature/larkin.json.
 */
public class Larkin extends TamableAnimal implements FlyingAnimal {
    private static final CreatureStats STATS = CreatureStats.load("larkin");
    private int drinkCooldown;

    public Larkin(EntityType<? extends Larkin> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl(this, 10, false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return TamableAnimal.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.FLYING_SPEED, STATS.get("flying_speed"))
                .add(Attributes.FOLLOW_RANGE, STATS.get("sense_range"));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.4));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new SeekStormlightGoal());
        goalSelector.addGoal(4, new FollowOwnerGoal(this, 1.0, 5.0f, 1.0f));
        goalSelector.addGoal(6, new WaterAvoidingRandomFlyingGoal(this, 1.0));
    }

    @Override
    public boolean isFlying() {
        return !onGround();
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    /** Whether {@code stack} is a sphere with Stormlight in it now. */
    public boolean infused(ItemStack stack) {
        return stack.is(Highstorms.SPHERE.get()) && Highstorms.infused(stack, level().getGameTime());
    }

    /** Drinks one sphere of {@code stack} dun: the dun one is split off and handed to {@code giveBack} if the stack held more. */
    public boolean drink(ItemStack stack, java.util.function.Consumer<ItemStack> giveBack) {
        if (!infused(stack)) {
            return false;
        }
        if (stack.getCount() == 1) {
            stack.remove(Highstorms.STORMLIGHT.get());
        } else {
            ItemStack dun = stack.copyWithCount(1);
            dun.remove(Highstorms.STORMLIGHT.get());
            stack.shrink(1);
            giveBack.accept(dun);
        }
        drinkCooldown = (int) STATS.get("drink_ticks");
        heal((float) STATS.get("drink_heal"));
        level().playSound(null, blockPosition(), SoundEvents.ALLAY_ITEM_TAKEN, SoundSource.NEUTRAL, 0.6f, 1.6f);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.2, getZ(), 6, 0.15, 0.15, 0.15, 0.02);
        }
        return true;
    }

    /** Whether {@code player} is this larkin's owner (by id, so it holds wherever the owner is). */
    public boolean ownedBy(Player player) {
        return isTame() && player.getUUID().equals(getOwnerUUID());
    }

    /** Drinks one infused sphere a player carries (its owner's only when it is hurt and needs it); whether there was one. */
    public boolean drinkFrom(Player player) {
        if (ownedBy(player) && getHealth() >= getMaxHealth()) {
            return false;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (infused(s)) {
                return drink(s, dun -> {
                    if (!inv.add(dun)) {
                        player.drop(dun, false);
                    }
                });
            }
        }
        return false;
    }

    /** Drinks one sphere of a loose infused stack. */
    public boolean drinkFrom(ItemEntity item) {
        return drink(item.getItem(), dun -> level().addFreshEntity(new ItemEntity(level(), item.getX(), item.getY(), item.getZ(), dun)));
    }

    @Nullable
    private Entity nearestStormlight() {
        double range = STATS.get("sense_range");
        Entity best = null;
        double bestD = range * range;
        for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(range), i -> infused(i.getItem()))) {
            double d = item.distanceToSqr(this);
            if (d < bestD) {
                bestD = d;
                best = item;
            }
        }
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(range),
                p -> !p.isSpectator() && (!ownedBy(p) || getHealth() < getMaxHealth()) && p.getInventory().items.stream().anyMatch(this::infused))) {
            double d = p.distanceToSqr(this);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (drinkCooldown > 0) {
            drinkCooldown--;
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!isTame() && infused(held)) {
            if (!level().isClientSide) {
                drink(held, dun -> {
                    if (!player.getInventory().add(dun)) {
                        player.drop(dun, false);
                    }
                });
                if (random.nextDouble() < STATS.get("tame_chance")) {
                    tame(player);
                    navigation.stop();
                    setTarget(null);
                    setOrderedToSit(true);
                    level().broadcastEntityEvent(this, (byte) 7);
                } else {
                    level().broadcastEntityEvent(this, (byte) 6);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isTame() && ownedBy(player) && held.isEmpty()) {
            if (!level().isClientSide) {
                setOrderedToSit(!isOrderedToSit());
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    /** Flies to the nearest Stormlight it can sense and drinks a sphere of it. */
    class SeekStormlightGoal extends Goal {
        @Nullable
        private Entity target;

        SeekStormlightGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (drinkCooldown > 0 || isOrderedToSit() || (tickCount >> 1) % 10 != 0) {
                return false;
            }
            target = nearestStormlight();
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && target.isAlive() && drinkCooldown <= 0 && !isOrderedToSit();
        }

        @Override
        public void tick() {
            getNavigation().moveTo(target.getX(), target.getY() + 0.8, target.getZ(), 1.3);
            if (distanceToSqr(target) < 2.5) {
                if (target instanceof ItemEntity item) {
                    drinkFrom(item);
                } else if (target instanceof Player p) {
                    drinkFrom(p);
                }
                target = null;
            }
        }

        @Override
        public void stop() {
            target = null;
        }
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
    }

    @Override
    public float getVoicePitch() {
        return 1.5f;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return !isTame() && super.removeWhenFarAway(distance);
    }

    public static boolean canSpawn(EntityType<Larkin> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return !level.getBlockState(pos.below()).isAir();
    }
}
