package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /dream} (ops): {@code sleep}, {@code night} (as if caught in bed), {@code wake}, {@code lucid}, {@code where} and {@code think <0..1>}, each
 * {@code [player]}. They skip every requirement.
 */
final class DreamCommand {
    private DreamCommand() {}

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dream").requires(s -> s.hasPermission(2))
                .then(node("sleep", p -> Dreams.get(p.server).fallAsleep(p, true, null)
                        ? Component.translatable("tardis_rb.dream.command.sleep", p.getName())
                        : Component.translatable("tardis_rb.dream.command.cannot", p.getName())))
                .then(node("night", p -> Dreams.get(p.server).caughtInBed(p)
                        ? Component.translatable("tardis_rb.dream.command.sleep", p.getName())
                        : Component.translatable("tardis_rb.dream.command.cannot", p.getName())))
                .then(node("wake", p -> {
                    Dreams.get(p.server).rescue(p);
                    return Dreams.get(p.server).describe(p);
                }))
                .then(node("lucid", p -> {
                    Dreams.get(p.server).makeLucid(p);
                    return Dreams.get(p.server).describe(p);
                }))
                .then(node("where", p -> Dreams.get(p.server).describe(p)))
                .then(Commands.literal("think").then(Commands.argument("amount", DoubleArgumentType.doubleArg(-1, 1))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Thoughts.add(p, DoubleArgumentType.getDouble(c, "amount"));
                            c.getSource().sendSuccess(() -> Component.translatable("tardis_rb.dream.command.think",
                                    p.getName(), Math.round(Thoughts.of(p) * 100)), false);
                            return 1;
                        }))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> node(String name, Function<ServerPlayer, Component> run) {
        return Commands.literal(name).executes(c -> run(c.getSource(), c.getSource().getPlayerOrException(), run))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> run(c.getSource(), EntityArgument.getPlayer(c, "player"), run)));
    }

    private static int run(CommandSourceStack source, ServerPlayer p, Function<ServerPlayer, Component> run) {
        Component said = run.apply(p);
        source.sendSuccess(() -> said, true);
        return 1;
    }
}
