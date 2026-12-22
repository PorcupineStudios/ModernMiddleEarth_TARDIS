package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /silence}: status, attention, free, haunt, suggest and tally, for operators. Commands skip every requirement
 * (grace time, cooldowns, how many suggestions a player can carry).
 */
final class SilenceCommand {
    private SilenceCommand() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("silence").requires(s -> s.hasPermission(2))
                .then(Commands.literal("status").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            SilenceMemory m = Silence.memory(p);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.status",
                                    p.getDisplayName(), m.encounters, Math.round(m.attention), Silence.tally(p),
                                    m.pending.size(), Perception.witnessing(p)), false);
                            return m.encounters;
                        })))
                .then(Commands.literal("attention").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0, 100)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            float v = FloatArgumentType.getFloat(c, "value");
                            Silence.memory(p).attention = v;
                            c.getSource().sendSuccess(() -> Component.translatable(
                                    "commands.tardis_rb.silence.attention", p.getDisplayName(), v), true);
                            return 1;
                        }))))
                .then(Commands.literal("free").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            SilenceMemory m = Silence.memory(p);
                            int n = m.pending.size();
                            m.pending.clear();
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.free",
                                    p.getDisplayName(), n), true);
                            return n;
                        })))
                .then(Commands.literal("haunt").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 16)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            int n = Haunting.come(p, IntegerArgumentType.getInteger(c, "count"));
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.haunt",
                                    n, p.getDisplayName()), true);
                            return n;
                        }))))
                .then(Commands.literal("tally").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("marks", IntegerArgumentType.integer(0, 1000)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            Silence.setTally(p, IntegerArgumentType.getInteger(c, "marks"));
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.tally",
                                    p.getDisplayName(), Silence.tally(p)), true);
                            return Silence.tally(p);
                        }))))
                .then(Commands.literal("suggest").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("suggestion", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        Suggestion.all().keySet(), b))
                                .executes(c -> {
                                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                    ResourceLocation id = ResourceLocationArgument.getId(c, "suggestion");
                                    if (Suggestion.get(id).isEmpty()) {
                                        c.getSource().sendFailure(Component.translatable(
                                                "commands.tardis_rb.silence.unknown", id.toString()));
                                        return 0;
                                    }
                                    Silence.memory(p).pending.add(new SilenceMemory.Pending(id, GlobalPos.of(
                                            p.level().dimension(), p.blockPosition()), 0, 0));
                                    c.getSource().sendSuccess(() -> Component.translatable(
                                            "commands.tardis_rb.silence.suggest", p.getDisplayName(), id.toString()),
                                            true);
                                    return 1;
                                }))))));
    }
}
