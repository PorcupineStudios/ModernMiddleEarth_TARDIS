package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** What every engine part has in common. */
public final class Parts {
    /** Broken parts stay in place, leak, and are mended with iron: nothing is ever destroyed. */
    public static final BooleanProperty BROKEN = BooleanProperty.create("broken");
    /** How red the heat has turned it, 0 to 3. */
    public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, 3);

    private Parts() {
    }

    public static BooleanProperty side(Direction d) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(d);
    }

    public static void changed(LevelAccessor level) {
        if (level instanceof ServerLevel s) {
            EngineWorld.get(s).changed();
        }
    }

    public static int light(BlockState s) {
        return s.getValue(GLOW) * 4;
    }

    /** Iron mends a broken part. Null: it wasn't a repair. */
    public static ItemInteractionResult mend(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (!state.getValue(BROKEN) || !stack.is(EngineRegistry.REPAIRS)) {
            return null;
        }
        if (!level.isClientSide) {
            stack.consume(1, player);
            level.setBlockAndUpdate(pos, state.setValue(BROKEN, false));
            level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.4f);
            changed(level);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
