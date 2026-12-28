package com.porcupinestudios.tardisrb.wiring;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Puts a plate over the wires on a surface ({@link CoverBlock}). It looks like the block it is put on, or like one the
 * player chose by sneak-clicking it. A click on a plate makes it stand further off, or closer.
 */
public final class CoverItem extends BlockItem {
    public CoverItem(Block block, Properties p) {
        super(block, p);
    }

    /** Whether a plate can look like this block: a plain full cube. */
    private static boolean fits(Level level, BlockPos pos, BlockState s) {
        return s.getRenderShape() == RenderShape.MODEL && s.isCollisionShapeFullBlock(level, pos) && !s.hasBlockEntity();
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Level level = c.getLevel();
        Player player = c.getPlayer();
        BlockPos on = c.getClickedPos();
        BlockState behind = level.getBlockState(on);
        if (player == null || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            Component problem = put(server, player, c.getItemInHand(), on, behind, c.getClickedFace());
            if (problem != null) {
                WireSpoolItem.say(player, problem);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private Component put(ServerLevel level, Player player, ItemStack stack, BlockPos on, BlockState behind,
            Direction face) {
        BlockState look = stack.get(Wiring.COVER_LOOK.get());
        if (behind.is(getBlock())) {
            level.setBlock(on, behind.cycle(CoverBlock.THICK), Block.UPDATE_ALL);
            WireSpoolItem.sound(level, player, behind.getValue(CoverBlock.THICK) ? 1.2F : 0.9F);
            return null;
        }
        if (player.isSecondaryUseActive()) {
            if (!fits(level, on, behind)) {
                return Component.translatable("tardis_rb.cover.no_look").withStyle(ChatFormatting.RED);
            }
            if (behind.equals(look)) {
                stack.remove(Wiring.COVER_LOOK.get());
                return Component.translatable("tardis_rb.cover.any");
            }
            stack.set(Wiring.COVER_LOOK.get(), behind);
            WireSpoolItem.sound(level, player, 1.4F);
            return Component.translatable("tardis_rb.cover.look", behind.getBlock().getName());
        }
        BlockPos cell = on.relative(face);
        Direction side = face.getOpposite();
        BlockState there = level.getBlockState(cell);
        boolean more = there.is(getBlock());
        if (look == null && !fits(level, on, behind)) {
            return Component.translatable("tardis_rb.cover.no_look").withStyle(ChatFormatting.RED);
        }
        if (!WirePath.holds(level, cell, side) || !more && !there.canBeReplaced()
                || more && there.getValue(CoverBlock.on(side))) {
            return Component.translatable("tardis_rb.cover.no_room").withStyle(ChatFormatting.RED);
        }
        BlockState s = (more ? there : getBlock().defaultBlockState()).setValue(CoverBlock.on(side), true);
        if (WireNet.get(level).high(cell) > 3.5 * WirePath.PX) {
            s = s.setValue(CoverBlock.THICK, true);
        }
        level.setBlock(cell, s, Block.UPDATE_ALL);
        if (level.getBlockEntity(cell) instanceof CoverBlockEntity be) {
            be.cover(side, look == null ? behind : look);
            var sound = (look == null ? behind : look).getSoundType(level, cell, player);
            level.playSound(null, cell, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS,
                    (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        }
        stack.consume(1, player);
        return null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> lines, TooltipFlag flag) {
        BlockState look = stack.get(Wiring.COVER_LOOK.get());
        lines.add((look == null ? Component.translatable("tardis_rb.cover.any")
                : Component.translatable("tardis_rb.cover.look", look.getBlock().getName()))
                .withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= 3; i++) {
            lines.add(Component.translatable("tardis_rb.cover.tip" + i).withStyle(ChatFormatting.GRAY));
        }
    }
}
