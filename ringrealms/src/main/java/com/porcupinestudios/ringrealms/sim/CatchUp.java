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
 * world: tended crops stand at the growth the crop clock gives (harvested and replanted on time), builders' earned
 * blocks are placed, and bodies then appear where their schedules put them ({@link Bodies}).
 */
public final class CatchUp {
    private CatchUp() {}

    public static void arrive(ServerLevel level, Colony colony, long now) {
        ColonySim.advance(level, colony, now);
        if (colony.lastSeen >= 0 || colony.steps > 0) {
            for (Site site : colony.sites) {
                crops(level, site);
            }
            Building.placeOwed(level, colony);
        }
        colony.lastSeen = now;
    }

    /** Sets the tended cells' crops to the stage their unseen crop clock reached. */
    static void crops(ServerLevel level, Site site) {
        SiteTypeDef def = Defs.SITES.entries().get(site.type);
        if (def == null || !def.cropFromCells() || site.crop == null || site.workedCells <= 0) {
            return;
        }
        Block crop = BuiltInRegistries.BLOCK.get(site.crop);
        if (!(crop instanceof CropBlock cropBlock)) {
            return;
        }
        double cycle = Math.max(0.05, def.cycleDays());
        double phase = (site.progress % cycle) / cycle;
        int age = (int) Math.round(phase * cropBlock.getMaxAge());
        int done = 0;
        for (int i = 0; i < site.cells.size() && done < site.workedCells; i++) {
            BlockPos floor = site.cell(i);
            if (!level.isLoaded(floor)) {
                continue;
            }
            BlockState ground = level.getBlockState(floor);
            if (!(ground.getBlock() instanceof FarmBlock)) {
                continue;
            }
            BlockPos at = floor.above();
            BlockState above = level.getBlockState(at);
            if (above.getBlock() == crop || above.isAir()) {
                level.setBlock(at, cropBlock.getStateForAge(age), 2);
                if (ground.getValue(FarmBlock.MOISTURE) < FarmBlock.MAX_MOISTURE) {
                    level.setBlock(floor, ground.setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE), 2);
                }
                done++;
            }
        }
        site.progress = site.progress % cycle;
    }
}
