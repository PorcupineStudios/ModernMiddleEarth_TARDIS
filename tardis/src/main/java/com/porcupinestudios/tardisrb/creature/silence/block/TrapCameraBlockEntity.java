package com.porcupinestudios.tardisrb.creature.silence.block;

import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceTuning;
import com.porcupinestudios.tardisrb.creature.silence.SilentEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** What a trap camera holds (paper, and one picture that waits to be taken out) and what it sees. */
public class TrapCameraBlockEntity extends BlockEntity {
    private static final int FLASH_TICKS = 4;
    private int film;
    private ItemStack print = ItemStack.EMPTY;
    private int ticks;
    private int flash;

    public TrapCameraBlockEntity(BlockPos pos, BlockState state) {
        super(Silence.TRAP_CAMERA_BE.get(), pos, state);
    }

    public int film() {
        return film;
    }

    /** Puts paper in. Gives how many sheets fit. */
    public int load(int sheets) {
        int n = Math.clamp(SilenceTuning.get().camera().film() - film, 0, sheets);
        film += n;
        setChanged();
        return n;
    }

    public ItemStack print() {
        return print;
    }

    /** Takes the picture out. */
    public ItemStack take() {
        ItemStack s = print;
        print = ItemStack.EMPTY;
        setChanged();
        if (level != null && getBlockState().getValue(TrapCameraBlock.PRINT)) {
            level.setBlock(worldPosition, getBlockState().setValue(TrapCameraBlock.PRINT, false), Block.UPDATE_ALL);
        }
        return s;
    }

    void tick(ServerLevel level) {
        if (flash > 0 && --flash == 0 || flash == 0 && getBlockState().getValue(TrapCameraBlock.FLASH)) {
            level.setBlock(worldPosition, getBlockState().setValue(TrapCameraBlock.FLASH, false), Block.UPDATE_ALL);
        }
        if (++ticks % 4 != 0 || film == 0 || !print.isEmpty()) {
            return;
        }
        for (SilentEntity s : SilentEntity.in(level)) {
            if (s.isAlive() && sees(level, s)) {
                shoot(level, s);
                return;
            }
        }
    }

    private boolean sees(ServerLevel level, SilentEntity s) {
        SilenceTuning.Camera t = SilenceTuning.get().camera();
        Vec3 face = Vec3.atLowerCornerOf(getBlockState().getValue(TrapCameraBlock.FACING).getNormal());
        Vec3 lens = Vec3.atCenterOf(worldPosition).add(0, 0.2, 0).add(face.scale(0.51));
        Vec3 to = s.position().add(0, s.getBbHeight() * 0.7, 0);
        Vec3 off = to.subtract(lens);
        return off.lengthSqr() < t.range() * t.range()
                && off.normalize().dot(face) > Math.cos(Math.toRadians(t.angle()))
                && level.clip(new ClipContext(lens, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                        CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }

    private void shoot(ServerLevel level, SilentEntity s) {
        film--;
        flash = FLASH_TICKS;
        print = new ItemStack(Silence.PHOTOGRAPH.get());
        print.set(Silence.TAKEN.get(), level.getServer().overworld().getDayTime());
        setChanged();
        level.setBlock(worldPosition, getBlockState().setValue(TrapCameraBlock.FLASH, true)
                .setValue(TrapCameraBlock.PRINT, true), Block.UPDATE_ALL);
        Vec3 at = Vec3.atCenterOf(worldPosition).add(Vec3.atLowerCornerOf(getBlockState().getValue(
                TrapCameraBlock.FACING).getNormal()).scale(0.7));
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, worldPosition, SoundEvents.SPYGLASS_USE, SoundSource.BLOCKS, 1.4F, 1.5F);
        s.startle(at);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("film", film);
        if (!print.isEmpty()) {
            tag.put("print", print.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        film = tag.getInt("film");
        print = tag.contains("print") ? ItemStack.parseOptional(registries, tag.getCompound("print")) : ItemStack.EMPTY;
    }
}
