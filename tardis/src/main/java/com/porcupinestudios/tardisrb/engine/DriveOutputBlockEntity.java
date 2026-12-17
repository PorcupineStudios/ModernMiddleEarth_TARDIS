package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The drive output: a steam engine on the end of the engine's run. While the engine's drum can give it
 * {@code engine.drive_out_steam_per_tick} mB of steam a tick it turns at {@code engine.drive_out_rpm} with
 * {@code engine.drive_out_capacity} SU per RPM (CreateCompat); without steam it stops.
 */
public final class DriveOutputBlockEntity extends GeneratingKineticBlockEntity {
    private boolean running;

    public DriveOutputBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Tuning.EngineTuning t = TardisContent.tuning().engine();
        EngineBlockEntity engine = t.enabled() ? EnginePorts.engine(server, worldPosition) : null;
        boolean can = engine != null && t.driveOutRpm() > 0
                && engine.takeSteam(t.driveOutSteamPerTick(), true) >= t.driveOutSteamPerTick();
        if (can) {
            engine.takeSteam(t.driveOutSteamPerTick(), false);
        }
        if (can != running) {
            running = can;
            updateGeneratedRotation();
            setChanged();
        }
    }

    @Override
    public float getGeneratedSpeed() {
        return running ? TardisContent.tuning().engine().driveOutRpm() : 0;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putBoolean("running", running);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        running = tag.getBoolean("running");
    }
}
