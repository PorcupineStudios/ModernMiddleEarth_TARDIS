package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The drive input (the planned Kinetic Port's first tier, folded into the engine): rotation fed in charges the
 * engine's TARDIS, |RPM| x {@code engine.drive_in_charge_per_rpm_second} a second, and costs
 * {@code engine.drive_in_stress} SU per RPM of the network (CreateCompat).
 */
public final class DriveInputBlockEntity extends KineticBlockEntity {
    private double buffer;

    public DriveInputBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server) || !TardisContent.tuning().engine().enabled() || getSpeed() == 0) {
            return;
        }
        buffer += Math.abs(getSpeed()) * TardisContent.tuning().engine().driveInChargePerRpmSecond() / 20.0;
        if (buffer < 1) {
            return;
        }
        EngineBlockEntity engine = EnginePorts.engine(server, worldPosition);
        if (engine == null) {
            return;
        }
        long whole = (long) buffer;
        buffer -= whole;
        engine.tardis(server).ifPresent(t -> t.addCharge(whole));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("charge_buffer", buffer);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        buffer = tag.getDouble("charge_buffer");
    }
}
