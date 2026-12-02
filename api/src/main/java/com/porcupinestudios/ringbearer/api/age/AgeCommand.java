package com.porcupinestudios.ringbearer.api.age;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /ages} (ops): {@code list} (every timeline and its ages), {@code where} (the age here, now), {@code at <tick>},
 * {@code begin <age>} and {@code close <age>} (story events by hand, for testing and pack makers).
 */
public final class AgeCommand {
    private AgeCommand() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("ages")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").executes(AgeCommand::list))
                .then(Commands.literal("where").executes(c -> where(c, c.getSource().getServer().overworld()
                        .getGameTime())))
                .then(Commands.literal("at").then(Commands.argument("tick", LongArgumentType.longArg())
                        .executes(c -> where(c, LongArgumentType.getLong(c, "tick")))))
                .then(Commands.literal("begin").then(age().executes(c -> mark(c, true))))
                .then(Commands.literal("close").then(age().executes(c -> mark(c, false))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> age() {
        return Commands.argument("age", ResourceLocationArgument.id())
                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(Ages.ages().keySet(), b));
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        if (Ages.timelines().isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("No timelines (data ringbearer/timelines/)"), false);
            return 0;
        }
        Ages.timelines().forEach((id, t) -> {
            c.getSource().sendSuccess(() -> Component.literal(id + ": ").append(Timeline.name(id, t))
                    .append(" " + t.dimensions()), false);
            for (ResourceLocation a : Ages.agesOf(id)) {
                Age age = Ages.age(a).orElseThrow();
                String when = age.start().isPresent() ? "from " + age.start().getAsLong() : "by story event";
                c.getSource().sendSuccess(() -> Component.literal("  " + a + ": ").append(Age.name(a, age))
                        .append(" (" + when + age.parent().map(p -> ", part of " + p).orElse("") + ")"), false);
            }
        });
        return Ages.timelines().size();
    }

    private static int where(CommandContext<CommandSourceStack> c, long tick) {
        MinecraftServer server = c.getSource().getServer();
        Optional<ResourceLocation> age = c.getSource().getPlayer() != null && tick == server.overworld().getGameTime()
                ? Ages.of(c.getSource().getPlayer()) : Ages.at(server, c.getSource().getLevel().dimension(), tick);
        c.getSource().sendSuccess(() -> age.map(a -> Ages.describe(server, a, tick))
                .orElse(Component.literal("No age")), false);
        return age.isPresent() ? 1 : 0;
    }

    private static int mark(CommandContext<CommandSourceStack> c, boolean begin) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "age");
        if (Ages.age(id).isEmpty()) {
            c.getSource().sendFailure(Component.literal("No age " + id));
            return 0;
        }
        if (begin) {
            Ages.begin(c.getSource().getServer(), id);
        } else {
            Ages.close(c.getSource().getServer(), id);
        }
        c.getSource().sendSuccess(() -> Component.literal((begin ? "Began " : "Closed ") + id), true);
        return 1;
    }
}
