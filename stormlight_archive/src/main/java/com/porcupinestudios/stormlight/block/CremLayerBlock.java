package com.porcupinestudios.stormlight.block;

import net.minecraft.world.level.block.SnowLayerBlock;

/**
 * Crem: the sediment highstorms carry, built like snow. One to eight layers stack in place (using the item on a
 * layer adds one, as with snow); a full stack is replaced by the {@code crem} block when highstorms lay more on it
 * (deposition comes with the highstorms, docs/plans/stormlight-archive.md). It never melts.
 */
public class CremLayerBlock extends SnowLayerBlock {
    public CremLayerBlock(Properties properties) {
        super(properties);
    }
}
