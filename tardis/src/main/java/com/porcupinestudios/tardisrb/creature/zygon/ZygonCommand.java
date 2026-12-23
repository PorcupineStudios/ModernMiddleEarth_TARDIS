package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * {@code /zygon spawn <caste>}, {@code /zygon replace <who>} (a Zygon takes them there and then, pod and all),
 * {@code /zygon ship}, {@code /zygon status}, {@code /zygon treaty|unmask|reset}. For operators.
 */
final class ZygonCommand {
    private ZygonCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("zygon").requires(s -> s.hasPermission(2))
                .then(Commands.literal("spawn").then(Commands.argument("caste", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(ZygonCaste.all().keySet(), b))
                        .executes(ZygonCommand::spawn)))
                .then(Commands.literal("replace").then(Commands.argument("who", EntityArgument.entity())
                        .executes(ZygonCommand::replace)))
                .then(Commands.literal("ship").executes(ZygonCommand::ship))
                .then(Commands.literal("status").executes(ZygonCommand::status))
                .then(Commands.argument("change", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[] {"treaty", "unmask", "reset"}, b))
                        .executes(ZygonCommand::change)));
    }

    private static int spawn(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        Zygon z = Zygons.ZYGON.get().spawn(level, BlockPos.containing(c.getSource().getPosition()), MobSpawnType.COMMAND);
        if (z == null) {
            return 0;
        }
        z.setCaste(ResourceLocationArgument.getId(c, "caste"));
        z.setHealth(z.getMaxHealth());
        c.getSource().sendSuccess(() -> Component.translatable("commands.summon.success", z.getDisplayName()), true);
        return 1;
    }

    private static int replace(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (!(EntityArgument.getEntity(c, "who") instanceof LivingEntity who)) {
            return 0;
        }
        ServerLevel level = (ServerLevel) who.level();
        BlockPos at = who.blockPosition();
        var pod = SpecimenPodBlock.emptyPodNear(level, at, 16).or(() -> SpecimenPodBlock.grow(level, at));
        if (pod.isEmpty() || !pod.get().seal(who, true)) {
            c.getSource().sendFailure(Component.translatable("zygon.command.cannot_replace"));
            return 0;
        }
        Zygon z = Zygons.ZYGON.get().spawn(level, at, MobSpawnType.COMMAND);
        if (z == null) {
            return 0;
        }
        z.setHome(pod.get().getBlockPos());
        pod.get().print(level).ifPresent(p -> z.wear(p, at));
        c.getSource().sendSuccess(() -> Component.translatable("zygon.command.replaced",
                pod.get().occupantName(), pod.get().getBlockPos().toShortString()), true);
        return 1;
    }

    private static int ship(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        boolean ok = Zygons.SHIP.get().place(FeatureConfiguration.NONE, level, level.getChunkSource().getGenerator(),
                level.random, at);
        return ok ? 1 : 0;
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        var server = c.getSource().getServer();
        ZygonWorld w = ZygonWorld.get(server);
        c.getSource().sendSuccess(() -> Component.translatable("zygon.command.status", w.podCount(),
                Component.translatable(w.treaty() ? "gui.yes" : "gui.no"),
                Component.translatable(w.formsPermanent() ? "gui.yes" : "gui.no"),
                Component.translatable(w.formsBlocked(ZygonWorld.now(server)) ? "gui.yes" : "gui.no")), false);
        return w.podCount();
    }

    private static int change(CommandContext<CommandSourceStack> c) {
        var server = c.getSource().getServer();
        ZygonWorld w = ZygonWorld.get(server);
        String what = StringArgumentType.getString(c, "change");
        switch (what) {
            case "treaty" -> w.sign();
            case "unmask" -> w.unmaskAll(ZygonWorld.now(server));
            case "reset" -> w.reset();
            default -> {
                return 0;
            }
        }
        return status(c);
    }
}
