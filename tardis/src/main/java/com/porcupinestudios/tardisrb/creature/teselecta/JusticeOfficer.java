package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.people.People;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * One of a Teselecta's crew: at work at their post most of the time (what the work does is the post's, in the tuning
 * file), about the ship when resting. The captain reads you your record and hands out commissions. Each has a
 * wristband, which can be lifted from behind while sneaking, best while they work; caught, seen by another of them, or
 * struck, they call you an intruder. A player's own hired hands are these too, looking like who they were.
 */
public class JusticeOfficer extends PathfinderMob {
    private static final EntityDataAccessor<String> POST =
            SynchedEntityData.defineId(JusticeOfficer.class, EntityDataSerializers.STRING);
    static final String CAPTAIN = "captain";
    /** The post of someone who has none. */
    static final String CAPTIVE = "captive";
    private static final int LINES = 6;

    private boolean robbed;

    public JusticeOfficer(EntityType<? extends JusticeOfficer> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new DeckNavigation(this, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.28);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POST, "");
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new PanicGoal(this, 1.4));
        goalSelector.addGoal(4, new WorkGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 7));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    public String post() {
        return entityData.get(POST);
    }

    public void setPost(String post) {
        entityData.set(POST, post);
    }

    /** Taken aboard, not one of the crew: a person whose own life waits for them. */
    public boolean captive() {
        return post().equals(CAPTIVE);
    }

    public boolean captain() {
        return post().equals(CAPTAIN);
    }

    /** Working, by the clock: officers rest at different times. */
    private boolean onDuty() {
        TeselectaTuning.Crewing t = TeselectaTuning.get().crew();
        return intoRound(getUUID(), level().getGameTime()) < Math.max(1, t.breakEvery()) - t.breakTicks();
    }

    /** How many ticks into its round of work and rest an officer is. */
    static long intoRound(UUID officer, long time) {
        int round = Math.max(1, TeselectaTuning.get().crew().breakEvery());
        return Math.floorMod(time + officer.hashCode() % round, (long) round);
    }

    /** To the post, and at it: facing the desk, busy. */
    private final class WorkGoal extends Goal {
        private int retry;

        WorkGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Nullable
        private BlockPos place(boolean desk) {
            TeselectaTuning.Post p = TeselectaTuning.get().crew().post(post());
            Fleet.Vessel v = p == null ? null : Fleet.at(level(), blockPosition()).orElse(null);
            return v == null ? null : v.corner().offset(desk ? p.desk() : p.at());
        }

        @Override
        public boolean canUse() {
            return onDuty() && place(false) != null && !relieved();
        }

        /** A player has the levers: out of their way. */
        private boolean relieved() {
            TeselectaTuning.Post p = TeselectaTuning.get().crew().post(post());
            return p != null && Fleet.at(level(), blockPosition()).filter(v -> Stations.relieved(getServer(), v, p))
                    .isPresent();
        }

        @Override
        public void start() {
            retry = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            BlockPos at = place(false);
            BlockPos desk = place(true);
            if (at == null || desk == null) {
                return;
            }
            Vec3 spot = Vec3.atBottomCenterOf(at);
            if (position().distanceToSqr(spot) > 0.6) {
                if (--retry <= 0) {
                    retry = 20;
                    getNavigation().moveTo(getNavigation().createPath(at, 0), 0.8);
                }
                return;
            }
            getNavigation().stop();
            Vec3 to = Vec3.atCenterOf(desk);
            getLookControl().setLookAt(to.x, to.y, to.z, 20, 40);
            setYBodyRot(Mth.approachDegrees(yBodyRot, (float) (Mth.atan2(to.z - getZ(), to.x - getX())
                    * Mth.RAD_TO_DEG) - 90, 8));
            if (random.nextInt(30) == 0) {
                swing(random.nextBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
                if (random.nextInt(3) == 0) {
                    playSound(TeselectaSounds.STATION.get(), 0.25F, 0.9F + random.nextFloat() * 0.3F);
                }
            }
        }
    }

    /** Whether this officer, awake and facing the right way, sees {@code p}. */
    private boolean sees(ServerPlayer p) {
        Vec3 to = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        return distanceTo(p) <= TeselectaTuning.get().crew().noticeRange()
                && Vec3.directionFromRotation(0, getYHeadRot()).dot(to) > 0.3 && hasLineOfSight(p);
    }

    /** Raises the alarm if any officer but {@code victim} sees what {@code p} is doing. */
    static boolean caught(ServerPlayer p, Fleet.Vessel v, @Nullable JusticeOfficer victim) {
        for (LivingEntity e : Fleet.get(p.server).aboard(p.server, v)) {
            if (e instanceof JusticeOfficer o && o != victim && !o.captive() && o.sees(p)) {
                o.alarm(p);
                return true;
            }
        }
        return false;
    }

    @Override
    protected Component getTypeName() {
        return post().isEmpty() ? super.getTypeName() : Component.translatable("teselecta.post." + post());
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer p) {
            Fleet.Vessel v = Fleet.at(level(), blockPosition()).orElse(null);
            if (captive()) {
                captive(p, v);
            } else if (v != null && v.allows(p.getUUID()) && hired(v)) {
                orders(p, v);
            } else if (p.isSecondaryUseActive()) {
                pickpocket(p);
            } else if (captain()) {
                audience(p);
            } else {
                String any = "teselecta.officer." + random.nextInt(LINES);
                say(p, post().isEmpty() || random.nextBoolean() ? any : "teselecta.post." + post() + ".line");
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private boolean hired(Fleet.Vessel v) {
        String post = v.postOf(getUUID());
        return post != null && v.crew().get(post).hired();
    }

    /** Whoever's ship it is lets them go (sneaking), or gives one of their own people a post, with a wristband. */
    private void captive(ServerPlayer p, @Nullable Fleet.Vessel v) {
        UUID person = v == null ? null : v.captives().get(getUUID());
        if (person == null || !p.isCreative() && !v.allows(p.getUUID())) {
            say(p, "teselecta.captive.help");
        } else if (p.isSecondaryUseActive()) {
            Fleet.get(p.server).dismiss(v, this);
            p.displayClientMessage(Component.translatable("teselecta.captive.freed"), true);
        } else if (!p.getMainHandItem().is(TeselectaContent.WRISTBAND.get())) {
            say(p, "teselecta.captive.help");
        } else if (!Fleet.follows(People.of(p.server, person), p)) {
            say(p, "teselecta.captive.no");
        } else if (Fleet.get(p.server).enlist(v, this)) {
            p.getMainHandItem().consume(1, p);
            p.displayClientMessage(Component.translatable("teselecta.hired",
                    Component.translatable("teselecta.post." + post())), true);
        } else {
            p.displayClientMessage(Component.translatable("teselecta.no_post"), true);
        }
    }

    /** From whoever's ship it is: another post, or (sneaking) the way home. */
    private void orders(ServerPlayer p, Fleet.Vessel v) {
        Fleet fleet = Fleet.get(p.server);
        if (p.isSecondaryUseActive()) {
            fleet.dismiss(v, this);
            give(p, new ItemStack(TeselectaContent.WRISTBAND.get()));
            p.displayClientMessage(Component.translatable("teselecta.dismissed"), true);
        } else {
            fleet.reassign(v, this);
            p.displayClientMessage(Component.translatable("teselecta.reassigned",
                    Component.translatable("teselecta.post." + post())), true);
        }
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
            Fleet.at(level(), blockPosition()).ifPresent(v -> caught(p, v, this));
        } else {
            alarm(p);
        }
    }

    /** Calls the antibodies on someone: they lose the ship's trust, though a wristband still works. */
    private void alarm(ServerPlayer p) {
        say(p, "teselecta.officer.alarm");
        playSound(TeselectaSounds.ALARM.get(), 1.5F, 1);
        Optional<Fleet.Vessel> v = Fleet.at(level(), blockPosition());
        v.ifPresent(x -> x.setAntibodies(true));
        getNavigation().stop();
        setLastHurtByMob(p); // runs
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && !captive() && source.getEntity() instanceof ServerPlayer p) {
            alarm(p);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide) {
            Fleet.get(getServer()).lost(this, "killed: " + source.getLocalizedDeathMessage(this).getString());
        }
    }

    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level, DamageSource source,
            boolean byPlayer) {
        super.dropCustomDeathLoot(level, source, byPlayer);
        if (!robbed && !captive()) {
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
        tag.putString("post", post());
        tag.putBoolean("robbed", robbed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPost(tag.getString("post"));
        robbed = tag.getBoolean("robbed");
    }

    /** Whether any officer is still aboard {@code v}. */
    static boolean aboard(LivingEntity who, Fleet.Vessel v) {
        return Fleet.get(who.getServer()).aboard(who.getServer(), v).stream()
                .anyMatch(e -> e instanceof JusticeOfficer o && !o.captive());
    }
}
