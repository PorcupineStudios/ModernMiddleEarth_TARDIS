package com.porcupinestudios.stormlight.entity;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * A santhid (canon, TWoK 3, WoR 1 and 7: a rare sea creature that sailors take for good luck; a great shell crusted
 * with weed and small crystals rides above the water like a little moving island, thick blue tendrils trail deep
 * below, it has mighty fins and two huge eyes in folds of skin, arrow-shaped luckspren swim round it; it follows ships,
 * waits off a harbour until its ship sails again, and one carried a shipwrecked Shallan to a beach). How it does those
 * things is our guess: it keeps alongside the nearest boat with someone in it, lingers where that boat left the water,
 * and takes a player who is drowning near it onto its back (their breath back) and swims them to the nearest shore.
 * Whoever kills one is followed by bad luck. Numbers: creature/santhid.json.
 */
public class Santhid extends WaterAnimal {
    private static final CreatureStats STATS = CreatureStats.load("santhid");
    @Nullable
    private Vec3 lingerAt;
    private int lingerTicks;
    @Nullable
    private BlockPos shore;

    public Santhid(EntityType<? extends Santhid> type, Level level) {
        super(type, level);
        moveControl = new SmoothSwimmingMoveControl(this, 20, 6, 0.02f, 0.1f, false);
        lookControl = new SmoothSwimmingLookControl(this, 6);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ARMOR, STATS.get("armor"))
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, STATS.get("follow_range"));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(5, new RandomSwimmingGoal(this, 0.6, 120));
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return getPassengers().isEmpty() && super.removeWhenFarAway(distance);
    }

    /** Where it is carrying a rescued player, if it is. */
    @Nullable
    public BlockPos shore() {
        return shore;
    }

    /** Takes a drowning player onto its back and sets off for the nearest shore; whether it could. */
    public boolean rescue(Player player) {
        BlockPos land = findShore(blockPosition(), (int) STATS.get("shore_search"));
        if (land == null || !player.startRiding(this, true)) {
            return false;
        }
        shore = land;
        player.setAirSupply(player.getMaxAirSupply());
        return true;
    }

    /** The nearest column within {@code radius} whose top is dry land, searched in rings outward. */
    @Nullable
    public BlockPos findShore(BlockPos from, int radius) {
        for (int r = 4; r <= radius; r += 4) {
            BlockPos best = null;
            double bestD = Double.MAX_VALUE;
            for (int i = 0; i < r * 8; i++) {
                double a = i * Math.PI * 2 / (r * 8);
                int x = from.getX() + Mth.floor(Math.cos(a) * r), z = from.getZ() + Mth.floor(Math.sin(a) * r);
                if (!level().hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                BlockPos top = level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
                if (level().getFluidState(top.below()).isEmpty() && level().getFluidState(top).isEmpty()) {
                    double d = top.distSqr(from);
                    if (d < bestD) {
                        bestD = d;
                        best = top;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof ServerLevel sl) {
            serverTick(sl);
        } else if (isInWater() && random.nextInt(4) == 0) {
            // luckspren darting round it (canon; drawn as glints)
            double a = random.nextDouble() * Math.PI * 2, r = getBbWidth() * (0.6 + random.nextDouble() * 0.5);
            level().addParticle(ParticleTypes.GLOW, getX() + Math.cos(a) * r, getY() + random.nextDouble() * 0.8,
                    getZ() + Math.sin(a) * r, -Math.sin(a) * 0.1, 0, Math.cos(a) * 0.1);
        }
    }

    private void serverTick(ServerLevel level) {
        // rides high: the shell stands out of the water like a little island
        if (isInWater() && level.getFluidState(BlockPos.containing(getX(), getY() + getBbHeight() * 0.7, getZ())).is(FluidTags.WATER)) {
            setDeltaMovement(getDeltaMovement().add(0, 0.015, 0));
        }
        if (shore != null) {
            carry();
            return;
        }
        if ((tickCount >> 1) % 10 != 0) {
            return;
        }
        double reach = STATS.get("rescue_range");
        for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach), Player::isAlive)) {
            if (!p.isSpectator() && !p.getAbilities().invulnerable && p.isUnderWater()
                    && p.getAirSupply() < p.getMaxAirSupply() * STATS.get("rescue_air_share")) {
                if (distanceToSqr(p) < 9 + getBbWidth() * getBbWidth()) {
                    rescue(p);
                } else {
                    getNavigation().moveTo(p, 1.5);
                }
                return;
            }
        }
        Boat boat = nearestCrewedBoat(STATS.get("follow_range"));
        if (boat != null) {
            lingerAt = boat.position();
            lingerTicks = (int) STATS.get("linger_ticks");
            double off = STATS.get("follow_distance");
            Vec3 side = Vec3.directionFromRotation(0, boat.getYRot() + 90).scale(off);
            Vec3 want = boat.position().add(side);
            if (want.distanceToSqr(position()) > 4) {
                getNavigation().moveTo(want.x, Math.min(want.y - 1, getY()), want.z, 1.2);
            }
        } else if (lingerAt != null && lingerTicks > 0) {
            lingerTicks -= 20;
            if (position().distanceToSqr(lingerAt) > STATS.get("linger_radius") * STATS.get("linger_radius")) {
                getNavigation().moveTo(lingerAt.x, getY(), lingerAt.z, 0.8);
            }
        } else {
            lingerAt = null;
        }
    }

    @Nullable
    private Boat nearestCrewedBoat(double range) {
        List<Boat> boats = level().getEntitiesOfClass(Boat.class, getBoundingBox().inflate(range),
                b -> b.isInWater() && b.getPassengers().stream().anyMatch(e -> e instanceof Player));
        Boat best = null;
        for (Boat b : boats) {
            if (best == null || b.distanceToSqr(this) < best.distanceToSqr(this)) {
                best = b;
            }
        }
        return best;
    }

    /** Swims its rider to the shore, keeping them breathing, and sets them down on the land. */
    private void carry() {
        Entity rider = getFirstPassenger();
        if (rider == null) {
            shore = null;
            return;
        }
        if (rider instanceof Player p) {
            p.setAirSupply(p.getMaxAirSupply());
        }
        Vec3 to = Vec3.atBottomCenterOf(shore);
        Vec3 flat = to.subtract(position()).multiply(1, 0, 1);
        if (flat.lengthSqr() < STATS.get("set_down_distance") * STATS.get("set_down_distance")
                || !isInWater() && tickCount % 20 == 0) {
            rider.stopRiding();
            rider.teleportTo(to.x, to.y, to.z);
            shore = null;
            return;
        }
        // straight for the shore near the surface, so the rider rides above the water
        Vec3 dir = flat.normalize().scale(STATS.get("carry_speed"));
        double up = level().getFluidState(blockPosition().above()).is(FluidTags.WATER) ? 0.04 : -0.01;
        setDeltaMovement(dir.x, up, dir.z);
        setYRot((float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90);
        yBodyRot = yHeadRot = getYRot();
        getNavigation().stop();
    }

    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9));
        } else {
            super.travel(input);
        }
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty() && passenger instanceof Player;
    }

    @Override
    public void die(DamageSource source) {
        // sailors' luck runs the other way for whoever kills one (our guess)
        if (source.getEntity() instanceof Player p) {
            p.addEffect(new MobEffectInstance(MobEffects.UNLUCK, (int) STATS.get("unluck_ticks")));
        }
        super.die(source);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public int getMaxHeadYRot() {
        return 10;
    }

    public static boolean canSpawn(EntityType<Santhid> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        for (int dy = 0; dy < 4; dy++) {
            if (!level.getFluidState(pos.below(dy)).is(FluidTags.WATER)) {
                return false;
            }
        }
        return true;
    }
}
