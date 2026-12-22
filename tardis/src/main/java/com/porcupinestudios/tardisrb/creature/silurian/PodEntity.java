package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A hibernation pod's lower half (who sleeps in it, only the caste), or a restraint slab in a cell. */
public final class PodEntity extends BlockEntity {
    private Optional<ResourceLocation> occupant = Optional.empty();

    public PodEntity(BlockPos pos, BlockState state) {
        super(Silurians.POD_BE.get(), pos, state);
    }

    boolean cell() {
        return getBlockState().is(Silurians.RESTRAINT.get());
    }

    public Optional<ResourceLocation> occupant() {
        return occupant;
    }

    /** Puts a sleeper in (or takes them out) and shows it. */
    public void setOccupant(Optional<ResourceLocation> caste) {
        occupant = caste;
        setChanged();
        if (level != null && !level.isClientSide && getBlockState().getBlock() instanceof PodBlock) {
            PodBlock.show(level, worldPosition, caste.isPresent());
        }
    }

    /** The sleeper gets up and steps out in front. */
    public Optional<Silurian> wake(ServerLevel server, BlockPos home) {
        if (occupant.isEmpty()) {
            return Optional.empty();
        }
        Silurian s = Silurians.SILURIAN.get().create(server);
        if (s == null) {
            return Optional.empty();
        }
        BlockState state = getBlockState();
        Vec3 out = Vec3.atBottomCenterOf(worldPosition.relative(state.getValue(PodBlock.FACING)));
        s.moveTo(out.x, out.y, out.z, state.getValue(PodBlock.FACING).toYRot(), 0);
        s.setCaste(occupant.get());
        s.setHome(home);
        setOccupant(Optional.empty());
        server.addFreshEntity(s);
        server.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.7F, 0.6F);
        server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, out.x, out.y + 1, out.z, 14, 0.3, 0.6, 0.3, 0.02);
        return Optional.of(s);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        occupant.ifPresent(o -> tag.putString("occupant", o.toString()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        occupant = tag.contains("occupant") ? Optional.ofNullable(ResourceLocation.tryParse(tag.getString("occupant")))
                : Optional.empty();
    }
}
