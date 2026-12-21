package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Roshar's tree foliage, which is never a cube of leaves (Aaron 2026-12-21: standard leaves aren't viable on Roshar).
 * Each kind grows in one of three storm-proof forms, drawn by its own model (docs/plans/roshar-regions/foliage.md):
 * <ul>
 *   <li>{@link Form#FROND}: a few stiff blades out of a stony knob, angled away from the trunk;</li>
 *   <li>{@link Form#PAD}: flat shell-rimmed plates in tiers, like bracket fungus, that a player can stand on;</li>
 *   <li>{@link Form#TENDRIL}: a tuft of thin banded stalks with bulbed tips, which nothing bumps into;</li>
 *   <li>{@link Form#BANNER}: long leaves in ladder rows on one side of a rib (stumpweight).</li>
 * </ul>
 * Still a {@link LeavesBlock}, so it keeps the vanilla leaves tag, the decay rules and the persistent flag that
 * features place.
 */
public class FoliageBlock extends LeavesBlock {
    public enum Form implements StringRepresentable {
        FROND, PAD, TENDRIL, BANNER;

        public static final Codec<Form> CODEC = StringRepresentable.fromEnum(Form::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final MapCodec<FoliageBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Form.CODEC.fieldOf("form").forGetter(FoliageBlock::form), propertiesCodec()).apply(i, FoliageBlock::new));

    private static final VoxelShape FROND_SHAPE = Block.box(1, 0, 1, 15, 13, 15);
    private static final VoxelShape FROND_KNOB = Block.box(5, 0, 5, 11, 5, 11);
    private static final VoxelShape PAD_SHAPE = Shapes.or(Block.box(1, 3, 1, 15, 5, 15), Block.box(3, 9, 3, 13, 11, 13));
    private static final VoxelShape TENDRIL_SHAPE = Block.box(2, 0, 2, 14, 14, 14);
    private static final VoxelShape BANNER_RIB = Block.box(7, 0, 6, 9, 16, 8);
    private static final VoxelShape FOLDED_SHAPE = Block.box(4, 0, 4, 12, 7, 12);

    private final Form form;

    public FoliageBlock(Form form, Properties properties) {
        super(properties);
        this.form = form;
    }

    public Form form() {
        return form;
    }

    @Override
    public MapCodec<? extends LeavesBlock> codec() {
        return CODEC;
    }

    /** Whether this state is drawn in (only storm-folding foliage folds). */
    protected boolean folded(BlockState state) {
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (folded(state)) {
            return FOLDED_SHAPE;
        }
        return switch (form) {
            case FROND -> FROND_SHAPE;
            case PAD -> PAD_SHAPE;
            case TENDRIL -> TENDRIL_SHAPE;
            case BANNER -> FROND_SHAPE;
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (folded(state)) {
            return FOLDED_SHAPE;
        }
        return switch (form) {
            case FROND -> FROND_KNOB;
            case PAD -> PAD_SHAPE;
            case TENDRIL -> Shapes.empty();
            case BANNER -> BANNER_RIB;
        };
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }
}
