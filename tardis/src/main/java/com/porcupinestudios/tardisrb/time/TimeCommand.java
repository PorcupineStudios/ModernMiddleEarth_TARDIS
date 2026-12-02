package com.porcupinestudios.tardisrb.time;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.porcupinestudios.ringbearer.api.time.TimeLayers;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /tardis time} (ops): {@code ago <ticks> [player]}, {@code days <days> [player]} (on the world's clock),
 * {@code at <tick> [player]}, {@code home [player]}, {@code where [player]} (every time layer's line about the
 * player's moment).
 */
public final class TimeCommand {
    private TimeCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("time")
                .then(Commands.literal("ago").then(Commands.argument("ticks", LongArgumentType.longArg(0))
                        .executes(ctx -> ago(ctx, self(ctx)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> ago(ctx, EntityArgument.getPlayer(ctx, "player"))))))
                .then(Commands.literal("days").then(Commands.argument("days", LongArgumentType.longArg(0))
                        .executes(ctx -> days(ctx, self(ctx)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> days(ctx, EntityArgument.getPlayer(ctx, "player"))))))
                .then(Commands.literal("at").then(Commands.argument("tick", LongArgumentType.longArg(0))
                        .executes(ctx -> at(ctx, self(ctx), LongArgumentType.getLong(ctx, "tick")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> at(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "tick"))))))
                .then(Commands.literal("home").executes(ctx -> home(ctx, self(ctx)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> home(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("where").executes(ctx -> where(ctx, self(ctx)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> where(ctx, EntityArgument.getPlayer(ctx, "player")))));
    }

    private static ServerPlayer self(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return ctx.getSource().getPlayerOrException();
    }

    private static int ago(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        long now = TimeTravel.now(ctx.getSource().getServer());
        return at(ctx, p, now - LongArgumentType.getLong(ctx, "ticks"));
    }

    private static int days(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        MinecraftServer server = ctx.getSource().getServer();
        long dayTime = server.overworld().getDayTime() - LongArgumentType.getLong(ctx, "days") * 24000L;
        return at(ctx, p, WorldClock.gameTimeAt(server, dayTime));
    }

    private static int at(CommandContext<CommandSourceStack> ctx, ServerPlayer p, long tick) {
        TimeTravel.send(p, tick, Optional.empty());
        return where(ctx, p);
    }

    private static int home(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        TimeTravel.home(p);
        return where(ctx, p);
    }

    private static int where(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        MinecraftServer server = ctx.getSource().getServer();
        OptionalLong t = TimeTravel.timeOf(p);
        long now = TimeTravel.now(server);
        long moment = t.orElse(now);
        ctx.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + ": "
                + (t.isPresent() ? "tick " + moment + " (" + (now - moment) + " ticks ago)" : "the present")), false);
        for (Component line : TimeLayers.describe(server, moment, p)) {
            ctx.getSource().sendSuccess(() -> Component.literal("  ").append(line), false);
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, now - moment));
    }
}
