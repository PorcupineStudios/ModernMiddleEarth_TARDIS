package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.weather.Highstorms;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Leaves that fold in ahead of a highstorm and open again once it has passed (jellas drawing in their leaves,
 * hinge trees, stumpweight and scalespray; docs/plans/roshar-regions). Real block state, so it is the same for every
 * player and works with shader packs; set on random ticks, so a grove closes leaf by leaf in the minutes before the
 * wall. How long before and how strong a storm keeps them shut: {@code fold_lead_ticks}, {@code fold_intensity} in
 * {@code data/stormlight_archive/stormlight/highstorms.json}.
 */
public class StormFoldingLeavesBlock extends FoliageBlock {
    public static final MapCodec<StormFoldingLeavesBlock> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
            Form.CODEC.fieldOf("form").forGetter(FoliageBlock::form), propertiesCodec()).apply(i, StormFoldingLeavesBlock::new));
    public static final BooleanProperty FOLDED = BooleanProperty.create("folded");
    /** Per chunk: game tick it was last asked (high 1 bit = folded), so a grove asks the weather once a second. */
    private static final Long2LongOpenHashMap ASKED = new Long2LongOpenHashMap();

    public StormFoldingLeavesBlock(Form form, Properties properties) {
        super(form, properties);
        registerDefaultState(defaultBlockState().setValue(FOLDED, false));
    }

    @Override
    public MapCodec<? extends LeavesBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean folded(BlockState state) {
        return state.getValue(FOLDED);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FOLDED);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (decaying(state)) {
            super.randomTick(state, level, pos, random);
            return;
        }
        boolean fold = shouldFold(level, pos);
        if (fold != state.getValue(FOLDED)) {
            level.setBlock(pos, state.setValue(FOLDED, fold), Block.UPDATE_CLIENTS);
        }
    }

    /** Whether leaves here should be folded now: a highstorm on, or due within the lead time. */
    public static boolean shouldFold(ServerLevel level, BlockPos pos) {
        long now = level.getGameTime();
        long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        synchronized (ASKED) {
            if (ASKED.containsKey(key)) {
                long v = ASKED.get(key);
                if (now - (v & Long.MAX_VALUE) < 20 && now >= (v & Long.MAX_VALUE)) {
                    return v < 0;
                }
            }
        }
        boolean fold = foldFor(Weathers.stormWalls(level, pos.getX(), pos.getZ(), now), Highstorms.settings());
        synchronized (ASKED) {
            if (ASKED.size() > 4096) {
                ASKED.clear();
            }
            ASKED.put(key, fold ? now | Long.MIN_VALUE : now);
        }
        return fold;
    }

    /** Pure: whether leaves fold under these storm walls (a storm on and strong enough, or one due soon). */
    public static boolean foldFor(java.util.List<StormWalls.Passage> walls, Highstorms.Settings s) {
        for (StormWalls.Passage p : walls) {
            if (p.intensity() >= s.foldIntensity() || (p.since() < 0 && -p.since() <= s.foldLeadTicks())) {
                return true;
            }
        }
        return false;
    }
}
