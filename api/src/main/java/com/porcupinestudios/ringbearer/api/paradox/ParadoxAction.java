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
    /** A creature killed; {@code subject} is {@link #killSubject}: {@code <entity type>|<uuid>[|named]}. */
    public static final ResourceLocation KILL = RingBearerApi.id("kill");
    /** Alignment (or any standing) moved; {@code amount} is the change, {@code subject} the faction. */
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

    /**
     * The subject of a {@link #KILL}: {@code <entity type>|<uuid>}, then {@code |named} for a creature with a name. A
     * rule may look the entity up by its uuid in {@link #level()} while the death is judged (it is still there).
     */
    public static String killSubject(net.minecraft.world.entity.Entity entity) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()) + "|"
                + entity.getUUID() + (entity.hasCustomName() ? "|named" : "");
    }

    /** The entity type part of a {@link #KILL} subject. */
    public static String killedType(String subject) {
        int bar = subject.indexOf('|');
        return bar < 0 ? subject : subject.substring(0, bar);
    }

    /** The uuid part of a {@link #KILL} subject, if it has one. */
    public static java.util.Optional<java.util.UUID> killedId(String subject) {
        String[] parts = subject.split("\\|");
        try {
            return parts.length > 1 ? java.util.Optional.of(java.util.UUID.fromString(parts[1]))
                    : java.util.Optional.empty();
        } catch (IllegalArgumentException e) {
            return java.util.Optional.empty();
        }
    }
}
