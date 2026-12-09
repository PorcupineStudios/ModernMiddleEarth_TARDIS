package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Making the world agree with the simulation when a player arrives (Aaron, 2026-12-02: "smart techniques to make it
 * feel like things have moved since you last looked"). The simulation already ran; this puts its results in the
 * world: builders' earned blocks are placed (farms, forestries and quarries were already worked in the world at each
 * step, see {@link Fields} and {@link Quarry}), and bodies then appear where their schedules put them ({@link Bodies}).
 */
public final class CatchUp {
    private CatchUp() {}

    public static void arrive(ServerLevel level, Colony colony, long now) {
        ColonySim.advance(level, colony, now);
        if (colony.lastSeen >= 0 || colony.steps > 0) {
            Building.placeOwed(level, colony);
        }
        colony.lastSeen = now;
    }
}
