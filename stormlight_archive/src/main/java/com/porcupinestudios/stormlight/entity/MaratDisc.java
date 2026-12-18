package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.SAContent;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A Marat disc (canon, Coppermind: Marat): a disc-shaped, clawed creature that eats the steppe's grain and leaves the
 * seeds in its droppings to the east, where they grow into polyps that carry the grain back west
 * (block/MaratPolypBlock). Ours: a flat shell on short legs with two claws, that seeks out grain within a few blocks,
 * eats it, and drifts east as it grazes; some while after eating it leaves a polyp where it stands. Numbers in
 * creature/marat_disc.json.
 */
public class MaratDisc extends PathfinderMob {
    private static final CreatureStats STATS = CreatureStats.load("marat_disc");
    private int digest;

    public MaratDisc(EntityType<? extends MaratDisc> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ARMOR, STATS.get("armor"));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, STATS.get("panic_speed")));
        goalSelector.addGoal(3, new EatGrainGoal(this));
        goalSelector.addGoal(5, new EastwardStrollGoal(this));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (digest > 0 && --digest == 0) {
            leaveSeed();
        }
    }

    /** Eaten: the seed comes out some while later. */
    public void ate() {
        digest = (int) STATS.get("digest_ticks");
    }

    public boolean digesting() {
        return digest > 0;
    }

    /** Leave a polyp where it stands, or beside it. True if there was room. */
    public boolean leaveSeed() {
        BlockState polyp = SAContent.MARAT_POLYP.get().defaultBlockState();
        BlockPos base = blockPosition();
        for (BlockPos p : new BlockPos[] {base, base.west(), base.north(), base.south(), base.east()}) {
            BlockState here = level().getBlockState(p);
            if ((here.isAir() || here.canBeReplaced() && !here.is(SAContent.MARAT_GRAIN.get())) && polyp.canSurvive(level(), p)) {
                level().setBlock(p, polyp, 3);
                return true;
            }
        }
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Digest", digest);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        digest = tag.getInt("Digest");
    }

    public static boolean canSpawn(EntityType<MaratDisc> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /**
     * Walk to Marat grain within reach and eat it. A hungry disc looks round at once (new, or done digesting), then
     * again every hunger_interval ticks while it finds none or can't get to it: a timer, not a random roll, so a disc
     * beside grain goes for it before it wanders off (it outranks the stroll).
     */
    static class EatGrainGoal extends Goal {
        private final MaratDisc disc;
        private BlockPos target;
        private int timeout;
        private long nextSearch;

        EatGrainGoal(MaratDisc disc) {
            this.disc = disc;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            long now = disc.level().getGameTime();
            if (disc.digesting() || now < nextSearch) {
                return false;
            }
            nextSearch = now + (long) STATS.get("hunger_interval");
            int r = (int) STATS.get("search_radius");
            BlockPos base = disc.blockPosition();
            double best = Double.MAX_VALUE;
            target = null;
            for (BlockPos p : BlockPos.betweenClosed(base.offset(-r, -1, -r), base.offset(r, 1, r))) {
                if (disc.level().getBlockState(p).is(SAContent.MARAT_GRAIN.get())) {
                    double d = p.distSqr(base);
                    if (d < best) {
                        best = d;
                        target = p.immutable();
                    }
                }
            }
            return target != null;
        }

        @Override
        public void start() {
            timeout = 200;
            disc.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && timeout > 0 && disc.level().getBlockState(target).is(SAContent.MARAT_GRAIN.get());
        }

        @Override
        public void tick() {
            timeout--;
            disc.getLookControl().setLookAt(Vec3.atCenterOf(target));
            if (disc.position().distanceToSqr(Vec3.atBottomCenterOf(target)) < 2.5) {     // within reach of its claws
                disc.level().destroyBlock(target, false, disc);
                disc.level().playSound(null, target, SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.4f, 1.6f);
                disc.ate();
                target = null;
            } else if (disc.getNavigation().isDone()) {
                disc.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
            }
        }

        @Override
        public void stop() {
            target = null;
            disc.getNavigation().stop();
            nextSearch = disc.level().getGameTime() + (long) STATS.get("hunger_interval");
        }
    }

    /** Wander, but mostly east: the seeds go east with the creatures (canon). */
    static class EastwardStrollGoal extends WaterAvoidingRandomStrollGoal {
        EastwardStrollGoal(MaratDisc disc) {
            super(disc, STATS.get("wander_speed"));
        }

        @Override
        protected Vec3 getPosition() {
            if (mob.getRandom().nextDouble() < STATS.get("east_bias")) {
                Vec3 east = mob.position().add(10, 0, 0);
                Vec3 p = DefaultRandomPos.getPosTowards(mob, 8, 3, east, Math.PI / 3);
                if (p != null) {
                    return p;
                }
            }
            return super.getPosition();
        }
    }
}
