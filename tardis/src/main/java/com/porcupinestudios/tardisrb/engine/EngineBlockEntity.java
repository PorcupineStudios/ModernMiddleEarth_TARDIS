package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * The engine's working part, in its firebox block (docs/engine.md). Fuel from the fuel hatch burns and heats the
 * firebox; above the boiling point water from the water inlet turns to steam in the drum; steam charges the TARDIS
 * first and what is left waits for the steam outlet. Numbers: tuning {@code engine}. Saved with a {@code dataVersion}.
 */
public final class EngineBlockEntity extends BlockEntity {
    private static final int DATA_VERSION = 1;

    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getBurnTime(RecipeType.SMELTING) > 0;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final FluidTank water = new FluidTank(8000, f -> f.getFluid().is(FluidTags.WATER)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private final FluidTank steam = new FluidTank(8000, f -> f.getFluid().isSame(EngineFluids.STEAM.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private int burn;
    private double heat;
    private double steamBuffer;
    private double chargeBuffer;
    private UUID linked;

    public EngineBlockEntity(BlockPos pos, BlockState state) {
        super(TardisBlocks.ENGINE_BE.get(), pos, state);
    }

    public double heat() {
        return heat;
    }

    public int water() {
        return water.getFluidAmount();
    }

    public int steam() {
        return steam.getFluidAmount();
    }

    /** Ties the engine to a TARDIS (game tests; inside an interior it finds its own by plot). */
    public void link(TardisRecord tardis) {
        linked = tardis.id();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, EngineBlockEntity be) {
        if (level instanceof ServerLevel server) {
            be.serverTick(server);
        }
    }

    private void serverTick(ServerLevel server) {
        Tuning.EngineTuning t = TardisContent.tuning().engine();
        if (!t.enabled()) {
            return;
        }
        water.setCapacity(t.waterCapacity());
        steam.setCapacity(t.steamCapacity());
        if (burn <= 0 && heat < t.maxHeat()) {
            ItemStack f = fuel.getStackInSlot(0);
            int time = f.isEmpty() ? 0 : f.getBurnTime(RecipeType.SMELTING);
            if (time > 0) {
                burn = (int) Math.max(1, time * t.burnTime());
                ItemStack left = f.getCraftingRemainingItem();
                fuel.extractItem(0, 1, false);
                if (!left.isEmpty() && fuel.getStackInSlot(0).isEmpty()) {
                    fuel.setStackInSlot(0, left);
                }
            }
        }
        double before = heat;
        if (burn > 0) {
            burn--;
            heat = Math.min(t.maxHeat(), heat + t.heatPerTick());
        } else {
            heat = Math.max(0, heat - t.coolPerTick());
        }
        if (heat > t.boilHeat() && water.getFluidAmount() > 0) {
            steamBuffer += (heat - t.boilHeat()) * t.steamPerHeat();
            int make = Math.min((int) steamBuffer, Math.min(water.getFluidAmount(),
                    steam.getCapacity() - steam.getFluidAmount()));
            if (make > 0) {
                steamBuffer -= make;
                water.drain(make, IFluidHandler.FluidAction.EXECUTE);
                steam.fill(new FluidStack(EngineFluids.STEAM.get(), make), IFluidHandler.FluidAction.EXECUTE);
            }
            steamBuffer = Math.min(steamBuffer, 1000);
        }
        int use = Math.min(t.chargeSteamPerTick(), steam.getFluidAmount());
        if (use > 0) {
            Optional<TardisRecord> tardis = tardis(server);
            if (tardis.isPresent()) {
                chargeBuffer += use * t.chargePerBucket() / 1000.0;
                long whole = (long) chargeBuffer;
                long took = whole > 0 ? tardis.get().addCharge(whole) : 0;
                if (whole > 0 && took <= 0) {
                    chargeBuffer = Math.min(chargeBuffer, 1);         // the TARDIS is full: keep the steam
                } else {
                    chargeBuffer -= took;
                    steam.drain(use, IFluidHandler.FluidAction.EXECUTE);
                }
            }
        }
        if (heat != before || burn > 0) {
            setChanged();
        }
    }

    /** Takes up to {@code amount} mB of steam from the drum (the drive output); returns how much it got. */
    public int takeSteam(int amount, boolean simulate) {
        return steam.drain(amount, simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE)
                .getAmount();
    }

    /** The TARDIS this engine powers: the one it is linked to, else the interior it stands in. */
    public Optional<TardisRecord> tardis(ServerLevel server) {
        if (linked != null) {
            Optional<TardisRecord> t = TardisManager.get(server.getServer()).get(linked);
            if (t.isPresent()) {
                return t;
            }
        }
        return Interiors.at(server, worldPosition);
    }

    // ---- what the ports hand out: each only the way its port goes

    /** The fuel hatch: fuel in, nothing out. */
    public IItemHandler fuelIn() {
        return new IItemHandler() {
            @Override
            public int getSlots() {
                return 1;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return fuel.getStackInSlot(slot);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return fuel.insertItem(slot, stack, simulate);
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return fuel.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return fuel.isItemValid(slot, stack);
            }
        };
    }

    /** The water inlet: water in. */
    public IFluidHandler waterIn() {
        return new OneWay(water, true);
    }

    /** The steam outlet: steam out. */
    public IFluidHandler steamOut() {
        return new OneWay(steam, false);
    }

    private record OneWay(FluidTank tank, boolean in) implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int i) {
            return tank.getFluid();
        }

        @Override
        public int getTankCapacity(int i) {
            return tank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int i, FluidStack stack) {
            return in && tank.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!in) {
                return 0;
            }
            // any water counts as water (c:water): the drum keeps plain water
            FluidStack w = resource.getFluid().is(FluidTags.WATER) ? new FluidStack(Fluids.WATER, resource.getAmount())
                    : FluidStack.EMPTY;
            return w.isEmpty() ? 0 : tank.fill(w, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return in ? FluidStack.EMPTY : tank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int max, FluidAction action) {
            return in ? FluidStack.EMPTY : tank.drain(max, action);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("dataVersion", DATA_VERSION);
        tag.put("fuel", fuel.serializeNBT(registries));
        tag.put("water", water.writeToNBT(registries, new CompoundTag()));
        tag.put("steam", steam.writeToNBT(registries, new CompoundTag()));
        tag.putInt("burn", burn);
        tag.putDouble("heat", heat);
        tag.putDouble("steam_buffer", steamBuffer);
        tag.putDouble("charge_buffer", chargeBuffer);
        if (linked != null) {
            tag.putUUID("linked", linked);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuel.deserializeNBT(registries, tag.getCompound("fuel"));
        water.readFromNBT(registries, tag.getCompound("water"));
        steam.readFromNBT(registries, tag.getCompound("steam"));
        burn = tag.getInt("burn");
        heat = tag.getDouble("heat");
        steamBuffer = tag.getDouble("steam_buffer");
        chargeBuffer = tag.getDouble("charge_buffer");
        linked = tag.hasUUID("linked") ? tag.getUUID("linked") : null;
    }
}
