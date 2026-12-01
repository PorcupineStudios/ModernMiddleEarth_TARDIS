package com.porcupinestudios.lotrport.compat.jade;

import com.porcupinestudios.lotrport.content.goblin.GoblinBlocks;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade (the 1.21 WAILA, optional): a set-down drink shows what it holds, and the Front Porch's trap floor shows as the
 * stone (or gravel...) it looks like, so the tooltip doesn't give the trap away (Aaron 2026-12-01). Jade finds this
 * class by its annotation and only loads it when Jade is installed. Client side only ({@link JadeVessel}).
 */
@WailaPlugin
public final class LotrJadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(JadeVessel.INSTANCE, com.porcupinestudios.lotrport.drink.VesselBlock.class);
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (accessor instanceof BlockAccessor block) {
                BlockState look = GoblinBlocks.PorchFloorBlock.disguise(block.getBlockState());
                if (look != null) {
                    return registration.blockAccessor().from(block).blockState(look).build();
                }
            }
            return accessor;
        });
    }
}
