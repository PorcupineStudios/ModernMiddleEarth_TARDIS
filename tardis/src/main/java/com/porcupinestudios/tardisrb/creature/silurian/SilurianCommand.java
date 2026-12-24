package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /silurian}: the nearest shelter's state, and ways to change it. For operators; asks nothing of standing. */
final class SilurianCommand {
    private static final SimpleCommandExceptionType NONE =
            new SimpleCommandExceptionType(Component.translatable("tardis_rb.silurian.command.none"));

    private SilurianCommand() {}

    private interface Act {
        void run(CommandSourceStack source, ShelterCoreEntity core) throws CommandSyntaxException;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("silurian").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("status").executes(c -> on(c.getSource(), (s, core) -> status(s, core))))
                        .then(Commands.literal("noise").then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                .executes(c -> on(c.getSource(), (s, core) -> {
                                    core.rouse();
                                    core.disturb(FloatArgumentType.getFloat(c, "amount"));
                                    status(s, core);
                                }))))
                        .then(Commands.literal("sleep").executes(c -> on(c.getSource(), (s, core) -> {
                            core.sleep();
                            status(s, core);
                        })))
                        .then(Commands.literal("standing").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("change", IntegerArgumentType.integer(-200, 200))
                                        .executes(c -> on(c.getSource(), (s, core) -> {
                                            var p = EntityArgument.getPlayer(c, "player");
                                            core.change(p, IntegerArgumentType.getInteger(c, "change"));
                                            s.sendSuccess(() -> Component.translatable("tardis_rb.silurian.command.standing",
                                                    p.getDisplayName(), core.standing(p)), true);
                                        })))))
                        .then(Commands.literal("treaty").then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> on(c.getSource(), (s, core) -> {
                                    var p = EntityArgument.getPlayer(c, "player");
                                    core.change(p, Math.max(0, SilurianData.settings().trust().treaty() - core.standing(p)));
                                    core.sign(p);
                                    s.sendSuccess(() -> Component.translatable("tardis_rb.silurian.command.treaty",
                                            p.getDisplayName()), true);
                                }))))
                        .then(Commands.literal("talk").then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> {
                                    var p = EntityArgument.getPlayer(c, "player");
                                    p.serverLevel().getEntitiesOfClass(Silurian.class, p.getBoundingBox().inflate(16),
                                                    e -> e.caste().speaks() && !e.torpid()).stream()
                                            .min(java.util.Comparator.comparingDouble(p::distanceToSqr))
                                            .ifPresent(e -> SilurianTalk.open(p, e));
                                    return 1;
                                })))
                        .then(Commands.literal("snare").then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> on(c.getSource(), (s, core) ->
                                        core.take(s.getLevel(), EntityArgument.getPlayer(c, "player"))))))));
    }

    private static int on(CommandSourceStack source, Act act) throws CommandSyntaxException {
        ShelterCoreEntity core = Shelters.near(source.getLevel(), BlockPos.containing(source.getPosition()), 200)
                .orElseThrow(NONE::create);
        act.run(source, core);
        return 1;
    }

    private static void status(CommandSourceStack source, ShelterCoreEntity core) {
        source.sendSuccess(() -> Component.translatable("tardis_rb.silurian.command.status",
                core.getBlockPos().toShortString(), Component.translatable("tardis_rb.silurian.phase."
                        + core.phase().getSerializedName()), Math.round(core.noise()), core.pods().size(), core.cells().size()), false);
    }
}
