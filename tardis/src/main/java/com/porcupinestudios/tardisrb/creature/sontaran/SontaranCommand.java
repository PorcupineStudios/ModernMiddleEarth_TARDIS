package com.porcupinestudios.tardisrb.creature.sontaran;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.war.Campaign;
import com.porcupinestudios.tardisrb.creature.sontaran.war.ScoutSphere;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /sontaran squad <size>} (a commander, a medic and a mixed rest), {@code spawn <rank> [loyal]},
 * {@code honour <player> [value]}, {@code sphere} (one lands here), {@code campaign [start [stage] | stop]}. Permission 2.
 */
final class SontaranCommand {
    private SontaranCommand() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal(
                "sontaran").requires(s -> s.hasPermission(2))
                .then(Commands.literal("squad").then(Commands.argument("size", IntegerArgumentType.integer(1, 24))
                        .executes(SontaranCommand::squad)))
                .then(Commands.literal("spawn").then(Commands.argument("rank", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(SontaranData.ranks().keySet(), b))
                        .executes(c -> spawn(c, false))
                        .then(Commands.literal("loyal").executes(c -> spawn(c, true)))))
                .then(Commands.literal("sphere").executes(c -> {
                    ScoutSphere.drop(c.getSource().getLevel(), BlockPos.containing(c.getSource().getPosition()),
                            List.of(TardisRB.id("commander"), TardisRB.id("trooper"), TardisRB.id("trooper"),
                                    TardisRB.id("medic")));
                    return 1;
                }))
                .then(Commands.literal("campaign").executes(SontaranCommand::campaign)
                        .then(Commands.literal("start").executes(c -> start(c, 0))
                                .then(Commands.argument("stage", IntegerArgumentType.integer(0))
                                        .executes(c -> start(c, IntegerArgumentType.getInteger(c, "stage")))))
                        .then(Commands.literal("stop").executes(c -> {
                            Campaign.of(c.getSource().getLevel()).end(c.getSource().getLevel());
                            return campaign(c);
                        })))
                .then(Commands.literal("honour").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> honour(c, EntityArgument.getPlayer(c, "player")))
                        .then(Commands.argument("value", IntegerArgumentType.integer()).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            Honour.set(p, IntegerArgumentType.getInteger(c, "value"));
                            return honour(c, p);
                        }))))));
    }

    private static int squad(CommandContext<CommandSourceStack> c) {
        int size = IntegerArgumentType.getInteger(c, "size");
        var made = Mustering.squad(c.getSource().getLevel(), c.getSource().getPosition(), size, UUID.randomUUID());
        c.getSource().sendSuccess(() -> Component.translatable("tardis_rb.sontaran.command.squad", made.size()), true);
        return made.size();
    }

    private static int spawn(CommandContext<CommandSourceStack> c, boolean loyal) throws CommandSyntaxException {
        ResourceLocation rank = ResourceLocationArgument.getId(c, "rank");
        if (SontaranData.rank(rank).isEmpty()) {
            c.getSource().sendFailure(Component.translatable("tardis_rb.sontaran.command.no_rank", rank.toString()));
            return 0;
        }
        UUID owner = loyal ? c.getSource().getPlayerOrException().getUUID() : null;
        Vec3 at = c.getSource().getPosition();
        Sontaran made = Mustering.soldier(c.getSource().getLevel(), at, rank, UUID.randomUUID());
        if (made == null) {
            return 0;
        }
        if (owner != null) {
            made.setOwner(owner);
        }
        return 1;
    }

    /** Starts a stage. */
    private static int start(CommandContext<CommandSourceStack> c, int stage) {
        Campaign.of(c.getSource().getLevel()).begin(c.getSource().getLevel(), stage,
                BlockPos.containing(c.getSource().getPosition()));
        return campaign(c);
    }

    private static int campaign(CommandContext<CommandSourceStack> c) {
        Campaign now = Campaign.of(c.getSource().getLevel());
        c.getSource().sendSuccess(() -> now.running() ? Component.translatable("tardis_rb.sontaran.command.campaign",
                now.stage(), now.landsIn(c.getSource().getLevel()) / 20)
                : Component.translatable("tardis_rb.sontaran.command.peace"), false);
        return now.stage() + 1;
    }

    private static int honour(CommandContext<CommandSourceStack> c, ServerPlayer p) {
        int value = Honour.of(p);
        c.getSource().sendSuccess(() -> Component.translatable("tardis_rb.sontaran.command.honour", p.getDisplayName(),
                value), false);
        return value;
    }
}
