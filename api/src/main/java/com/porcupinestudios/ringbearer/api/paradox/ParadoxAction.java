package com.porcupinestudios.ringbearer.api.paradox;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Something a player does in the past that may change what is to come, for the {@link ParadoxRule}s to price.
 *
 * @param kind what was done ({@link #BREAK}, {@link #PLACE}, {@link #TAKE}, {@link #DRAIN}, {@link #KILL},
 *     {@link #ALIGNMENT}, {@link #CARRY}, or a mod's own)
 * @param level the past level it happened in
 * @param pos the block, when there is one
 * @param state the block (before, for a break; after, for a place)
 * @param items what came of it (the drops, the items taken, the items carried home)
 * @param amount a size the kind gives meaning to (energy drained, alignment moved)
 * @param subject a mod's own detail (the NPC killed, the faction)
 */
public record ParadoxAction(ServerPlayer player, Past past, ResourceLocation kind, ServerLevel level,
        Optional<BlockPos> pos, BlockState state, List<ItemStack> items, double amount, String subject) {
    public static final ResourceLocation BREAK = RingBearerApi.id("break");
    public static final ResourceLocation PLACE = RingBearerApi.id("place");
    /** Items taken from (or left in) a container. */
    public static final ResourceLocation TAKE = RingBearerApi.id("take");
    /** Energy drained from a fading block (half-life ore); {@code amount} is the energy. */
    public static final ResourceLocation DRAIN = RingBearerApi.id("drain");
    public static final ResourceLocation KILL = RingBearerApi.id("kill");
    public static final ResourceLocation ALIGNMENT = RingBearerApi.id("alignment");
    /** Items carried home to the present. */
    public static final ResourceLocation CARRY = RingBearerApi.id("carry");

    public static ParadoxAction block(ServerPlayer player, Past past, ResourceLocation kind, ServerLevel level,
            BlockPos pos, BlockState state, List<ItemStack> items) {
        return new ParadoxAction(player, past, kind, level, Optional.of(pos.immutable()), state, items, 0, "");
    }

    public static ParadoxAction other(ServerPlayer player, Past past, ResourceLocation kind, double amount,
            String subject) {
        return new ParadoxAction(player, past, kind, player.serverLevel(), Optional.empty(),
                Blocks.AIR.defaultBlockState(), List.of(), amount, subject);
    }
}
