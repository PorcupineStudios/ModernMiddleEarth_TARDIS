package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * One of a Teselecta's crew. Rank 0 is the captain, who reads you your record and hands out commissions. Each has a
 * wristband, which can be lifted from behind while sneaking; caught, or struck, they call you an intruder.
 */
public class JusticeOfficer extends PathfinderMob {
    private static final EntityDataAccessor<Integer> RANK =
            SynchedEntityData.defineId(JusticeOfficer.class, EntityDataSerializers.INT);
    private static final int LINES = 6;

    private boolean robbed;

    public JusticeOfficer(EntityType<? extends JusticeOfficer> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.28);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RANK, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new PanicGoal(this, 1.4));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 7));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    public int rank() {
        return entityData.get(RANK);
    }

    public void setRank(int rank) {
        entityData.set(RANK, rank);
    }

    public boolean captain() {
        return rank() == 0;
    }

    @Override
    protected Component getTypeName() {
        return captain() ? Component.translatable("entity.tardis_rb.justice_officer.captain") : super.getTypeName();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer p) {
            if (p.isSecondaryUseActive()) {
                pickpocket(p);
            } else if (captain()) {
                audience(p);
            } else {
                say(p, "teselecta.officer." + random.nextInt(LINES));
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void say(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("teselecta.speech", getDisplayName(),
                Component.translatable(key, args)), false);
    }

    /** The captain on your record: a commission for the commended, the charges for the wanted. */
    private void audience(ServerPlayer p) {
        double standing = Justice.standing(p);
        TeselectaTuning.Law law = TeselectaTuning.get().law();
        JusticeRecords records = JusticeRecords.get(p.server);
        if (standing <= -law.commendedAt() && !records.of(p.getUUID()).commissioned()) {
            records.commission(p.getUUID());
            say(p, "teselecta.captain.commission");
            give(p, new ItemStack(TeselectaContent.CORE.get()));
            give(p, new ItemStack(TeselectaContent.WRISTBAND.get()));
        } else if (standing >= law.wantedAt()) {
            say(p, "teselecta.captain.guilty");
            Justice.charges(p).forEach(c -> p.displayClientMessage(c, false));
        } else {
            say(p, standing > 0 ? "teselecta.captain.offender" : "teselecta.captain.clean");
        }
    }

    private static void give(Player p, ItemStack stack) {
        if (!p.getInventory().add(stack)) {
            p.drop(stack, false);
        }
    }

    /** From behind, sneaking: the band comes off quietly. From in front it never does. */
    private void pickpocket(ServerPlayer p) {
        if (robbed) {
            say(p, "teselecta.officer.no_band");
            return;
        }
        Vec3 facing = Vec3.directionFromRotation(0, yBodyRot);
        Vec3 to = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        if (facing.dot(to) < -0.2) {
            robbed = true;
            give(p, new ItemStack(TeselectaContent.WRISTBAND.get()));
            p.displayClientMessage(Component.translatable("teselecta.lifted_band"), true);
        } else {
            alarm(p);
        }
    }

    /** Calls the antibodies on someone: they lose the ship's trust, though a wristband still works. */
    private void alarm(ServerPlayer p) {
        say(p, "teselecta.officer.alarm");
        playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5F, 0.6F);
        Optional<Fleet.Vessel> v = Fleet.at(level(), blockPosition());
        v.ifPresent(x -> x.setAntibodies(true));
        getNavigation().stop();
        setLastHurtByMob(p); // runs
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && source.getEntity() instanceof ServerPlayer p) {
            alarm(p);
        }
        return hurt;
    }

    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level, DamageSource source,
            boolean byPlayer) {
        super.dropCustomDeathLoot(level, source, byPlayer);
        if (!robbed) {
            spawnAtLocation(TeselectaContent.WRISTBAND.get());
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("rank", rank());
        tag.putBoolean("robbed", robbed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setRank(tag.contains("rank") ? tag.getInt("rank") : 1);
        robbed = tag.getBoolean("robbed");
    }

    /** Whether any officer is still aboard {@code v}. */
    static boolean aboard(LivingEntity who, Fleet.Vessel v) {
        return Fleet.get(who.getServer()).aboard(who.getServer(), v).stream()
                .anyMatch(e -> e instanceof JusticeOfficer);
    }
}
