package com.porcupinestudios.lotrport.npc.chase;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /lotr_chase} (operators), for the player running it: {@code start [reason]} (the chase of the town they
 * stand in, with the players near), {@code stop}, {@code wave} (a wave now), {@code cut} (hack down a bridge ahead of
 * them), {@code mend} (put back every cut bridge in this world now) and {@code info}. The same hooks as
 * {@link Chases#start}; for testing, filming and a pack's own triggers.
 */
public final class ChaseCommand {
    private ChaseCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("lotr_chase").requires(s -> s.hasPermission(2))
                .then(Commands.literal("start").executes(c -> start(c, "command"))
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> start(c, StringArgumentType.getString(c, "reason")))))
                .then(Commands.literal("stop").executes(c -> withChase(c, ch -> {
                    Chases.stop(ch, Chase.Outcome.STOPPED);
                    return "chase stopped";
                })))
                .then(Commands.literal("wave").executes(c -> withChase(c, ch -> ch.wave() + " goblin(s) coming out")))
                .then(Commands.literal("cut").executes(c -> withChase(c, ch -> ch.cutBridge(
                        c.getSource().getPlayerOrException()) ? "a bridge ahead is being cut" : null)))
                .then(Commands.literal("mend").executes(c -> {
                    int n = BridgeCuts.mendAll(c.getSource().getLevel());
                    c.getSource().sendSuccess(() -> Component.literal(n + " bridge(s) put back"), true);
                    return n;
                }))
                .then(Commands.literal("info").executes(ChaseCommand::info)));
    }

    private static int start(CommandContext<CommandSourceStack> ctx, String reason) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Optional<Chase> c = Chases.start(p, reason);
        if (c.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(
                    "not in a chase's town here (or creative/spectator, or a listener cancelled it)"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("chase in " + c.get().area().key() + ": "
                + c.get().running().size() + " runner(s), " + c.get().area().exits().size() + " way(s) out"), true);
        return 1;
    }

    @FunctionalInterface
    private interface Action {
        String apply(Chase chase) throws CommandSyntaxException;
    }

    private static int withChase(CommandContext<CommandSourceStack> ctx, Action action)
            throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Optional<Chase> c = Chases.of(p);
        if (c.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("you aren't being chased (start one: /lotr_chase start)"));
            return 0;
        }
        String done = action.apply(c.get());
        if (done == null) {
            ctx.getSource().sendFailure(Component.literal("no bridge to cut ahead"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(done), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        String line = Chases.of(p).map(c -> String.format("%s (%s): %ds in, wave %d, %d runner(s), %d hunting, %d"
                        + " bridge(s) down", c.area().key(), c.reason(), c.ticks() / 20, c.waves(), c.running().size(),
                c.pursuers().size(), BridgeCuts.count(c.level(), c.area().key())))
                .orElse("not being chased; " + Chases.all().size() + " chase(s) running");
        ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        return 1;
    }
}
