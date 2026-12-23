package com.porcupinestudios.tardisrb.creature.angel;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.AABB;

/** How a statue stands and is worn, and the time energy in it. Full of that, and unseen, it is an angel. */
public class AngelStatueBlockEntity extends BlockEntity {
    /** Which stone it is drawn in, as an angel's hunger wears it. */
    public enum Wear {
        WHOLE, WEATHERED, ERODED;

        static Wear of(int i) {
            return values()[Math.floorMod(i, values().length)];
        }

        /** As an angel looks that is this share of its best (0-1). */
        public static Wear at(float whole) {
            return whole < 0.2F ? ERODED : whole < 0.55F ? WEATHERED : WHOLE;
        }

        public String file() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private AngelPose pose = AngelPose.WEEPING;
    private Wear wear = Wear.WHOLE;
    /** In units of a tier 1 cell's energy. */
    private double energy;

    public AngelStatueBlockEntity(BlockPos pos, BlockState state) {
        super(AngelContent.STATUE_ENTITY.get(), pos, state);
    }

    public AngelPose angelPose() {
        return pose;
    }

    public Wear wear() {
        return wear;
    }

    public double energy() {
        return energy;
    }

    /** What it takes until it wakes. */
    double wants() {
        return Math.max(0, AngelTuning.get().statue().energy() - energy);
    }

    void carve(AngelPose pose, Wear wear) {
        this.pose = pose;
        this.wear = wear;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Puts time energy in. */
    void feed(double units) {
        energy += units;
        setChanged();
        if (level != null) {
            level.updateNeighbourForOutputSignal(worldPosition.above(), getBlockState().getBlock());
        }
    }

    /** Time energy going in: seen and heard. */
    void shiver(ServerLevel level) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1,
                worldPosition.getZ() + 0.5, 16, 0.3, 0.6, 0.3, 0.02);
        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.7F,
                0.5F + (float) Math.min(1, energy / AngelTuning.get().statue().energy()));
    }

    static void tick(Level level, BlockPos pos, BlockState state, AngelStatueBlockEntity s) {
        if (!(level instanceof ServerLevel l) || (level.getGameTime() + pos.asLong()) % 20 != 0) {
            return;
        }
        if (s.wants() > 0) {
            // it soaks up what leaks from a TARDIS beside it
            double got = AngelTricks.soak(l, pos, AngelTuning.get());
            if (got > 0) {
                s.feed(got);
            }
        } else if (l.getDifficulty() != Difficulty.PEACEFUL && !s.seen(l)) {
            s.wake(l, (float) (s.energy / AngelTuning.get().hunger().cellFull()));
        }
    }

    boolean seen(ServerLevel level) {
        AABB body = new AABB(worldPosition).setMaxY(worldPosition.getY() + 2);
        double range = AngelTuning.get().sight().range();
        return level.players().stream().anyMatch(p -> AngelSight.sees(p, body, range));
    }

    /** The blocks are gone; an angel stands there as they did. */
    void wake(ServerLevel level, float fed) {
        WeepingAngel a = AngelContent.ANGEL.get().create(level);
        if (a == null) {
            return;
        }
        float yaw = RotationSegment.convertToDegrees(getBlockState().getValue(AngelStatueBlock.ROTATION));
        // both halves at once, without either breaking the other
        level.setBlock(worldPosition.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS
                | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        a.moveTo(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5, yaw, 0);
        a.setFed(fed);
        a.setAngelPose(pose);
        a.wake();
        level.addFreshEntity(a);
        level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 0.6F, 0.5F);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putByte("Pose", (byte) pose.ordinal());
        tag.putByte("Wear", (byte) wear.ordinal());
        tag.putDouble("Energy", energy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pose = AngelPose.of(tag.getByte("Pose"));
        wear = Wear.of(tag.getByte("Wear"));
        energy = tag.getDouble("Energy");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
