package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.SAContent;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Purelake's tiny fish (canon: the warm, shallow lake teems with them, TWoK Interlude 1, and Purelakers fish them;
 * schools scatter at a walker's steps, OB 92). Their colours and the way a scare runs through a
 * school are our guesses: four colours, and a fish startled by someone wading near alarms the rest of its school, which
 * bolts in a spray of directions and comes back together after. Sneaking through the water startles nothing.
 * Numbers: creature/purelake_fish.json.
 */
public class PurelakeFish extends AbstractSchoolingFish {
    private static final CreatureStats STATS = CreatureStats.load("purelake_fish");
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(PurelakeFish.class, EntityDataSerializers.INT);
    /** The common school colours (0-3), then the two named fish: kolgril (4) and stumpy cort (5). */
    public static final int COLOURS = 4, KOLGRIL = 4, STUMPY_CORT = 5, VARIANTS = 6;
    private int scatterTicks;
    private Vec3 scatterDir = Vec3.ZERO;

    public PurelakeFish(EntityType<? extends PurelakeFish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
    }

    public int variant() {
        return entityData.get(VARIANT);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, Mth.positiveModulo(v, VARIANTS));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data) {
        // a school shares a colour: the first fish of a spawn group picks it
        if (data instanceof Group g) {
            setVariant(g.variant);
        } else {
            // now and then a school is of the named fish (canon, TWoK Interlude 1: kolgril, lucky; stumpy cort, elusive)
            double r = random.nextDouble();
            setVariant(r < STATS.get("stumpy_cort_chance") ? STUMPY_CORT
                    : r < STATS.get("stumpy_cort_chance") + STATS.get("kolgril_chance") ? KOLGRIL : random.nextInt(COLOURS));
            data = new Group(variant());
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    public int getMaxSchoolSize() {
        return (int) STATS.get("school_max");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Variant", variant());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVariant(tag.getInt("Variant"));
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> tag.putInt("Variant", variant()));
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        if (tag.contains("Variant")) {
            setVariant(tag.getInt("Variant"));
        }
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(SAContent.PURELAKE_FISH_BUCKET.get());
    }

    @Override
    protected SoundEvent getFlopSound() {
        return SoundEvents.TROPICAL_FISH_FLOP;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TROPICAL_FISH_DEATH;
    }

    @Override
    protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return SoundEvents.TROPICAL_FISH_HURT;
    }

    public boolean scattering() {
        return scatterTicks > 0;
    }

    /** Startled by something at {@code from}: this fish bolts away, and if {@code alarm} so does the rest of its school. */
    public void startle(Vec3 from, boolean alarm) {
        if (scatterTicks <= 0) {
            Vec3 away = position().subtract(from).multiply(1, 0, 1);
            double angle = (away.lengthSqr() < 1.0E-4 ? random.nextDouble() * Math.PI * 2 : Math.atan2(away.z, away.x))
                    + (random.nextDouble() - 0.5) * Math.toRadians(STATS.get("spray_degrees"));
            scatterDir = new Vec3(Math.cos(angle), (random.nextDouble() - 0.5) * 0.3, Math.sin(angle));
            scatterTicks = (int) STATS.get("scatter_ticks");
            getNavigation().stop();
        }
        if (alarm) {
            double r = STATS.get("alarm_radius");
            for (PurelakeFish other : level().getEntitiesOfClass(PurelakeFish.class, getBoundingBox().inflate(r))) {
                if (other != this) {
                    other.startle(from, false);
                }
            }
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            return;
        }
        if (scatterTicks > 0) {
            scatterTicks--;
            if (isInWater()) {
                double burst = STATS.get("scatter_speed") * (0.4 + 0.6 * scatterTicks / STATS.get("scatter_ticks"));
                setDeltaMovement(getDeltaMovement().scale(0.5).add(scatterDir.scale(burst)));
                setYRot((float) (Mth.atan2(scatterDir.z, scatterDir.x) * Mth.RAD_TO_DEG) - 90);
                yBodyRot = getYRot();
            }
        } else if ((tickCount >> 1) % 3 == 0) {
            // footsteps: someone wading (not sneaking) within reach; the elusive stumpy cort flees from farther, and from
            // a sneaking wader too
            boolean cort = variant() == STUMPY_CORT;
            Player wader = level().getNearestPlayer(getX(), getY(), getZ(),
                    STATS.get("startle_radius") * (cort ? STATS.get("stumpy_cort_wariness") : 1),
                    p -> !p.isSpectator() && p.isInWater() && (cort || !p.isShiftKeyDown()));
            if (wader != null) {
                startle(wader.position(), true);
            }
        }
    }

    /** The named fish give their own catch besides the common one. */
    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level,
            net.minecraft.world.damagesource.DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (variant() == KOLGRIL) {
            spawnAtLocation(SAContent.KOLGRIL.get());
        } else if (variant() == STUMPY_CORT) {
            spawnAtLocation(SAContent.STUMPY_CORT.get());
        }
    }

    private record Group(int variant) implements SpawnGroupData {
    }

    public static boolean canSpawn(EntityType<PurelakeFish> type, net.minecraft.world.level.LevelAccessor level,
                                   MobSpawnType reason, BlockPos pos, net.minecraft.util.RandomSource random) {
        return level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER);
    }
}
