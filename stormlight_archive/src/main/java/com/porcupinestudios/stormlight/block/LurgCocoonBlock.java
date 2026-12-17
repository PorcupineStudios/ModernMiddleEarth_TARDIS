package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.entity.Lurg;
import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A lurg's silk cocoon, stuck to rock like lichen. Canon: watertight from inside but dissolved by rainwater; so when rain
 * falls on it (open sky, raining there) it may dissolve on a random tick and the lurg comes out ({@code lurg_hatch_chance}
 * in stormlight/plants.json). Lurgs spin new ones in the dry (entity/Lurg).
 */
public class LurgCocoonBlock extends GlowLichenBlock {
    public LurgCocoonBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.isRainingAt(pos) && random.nextDouble() < PlantSettings.get().lurgHatchChance()) {
            dissolve(level, pos);
        }
    }

    public static void dissolve(ServerLevel level, BlockPos pos) {
        level.removeBlock(pos, false);
        level.playSound(null, pos, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.BLOCKS, 0.7f, 1.2f);
        Lurg.hatch(level, pos);
    }
}
