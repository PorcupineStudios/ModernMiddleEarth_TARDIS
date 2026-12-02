package com.porcupinestudios.lotrport.world.delve;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.behaviour.ThroneBehaviour;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/**
 * {@code /lotr_throne} (operators), for kings on their thrones ({@link ThroneKings}): {@code seat} seats every
 * throne's king now if his seat is empty (no waiting out his respawn time; the throne must be loaded), {@code walk}
 * gets every seated king within 64 blocks up for a walk round his court, {@code info} says what each one near is doing.
 */
public final class ThroneCommand {
    private ThroneCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("lotr_throne").requires(s -> s.hasPermission(2))
                .then(Commands.literal("seat").executes(ThroneCommand::seat))
                .then(Commands.literal("walk").executes(ThroneCommand::walk))
                .then(Commands.literal("info").executes(ThroneCommand::info)));
    }

    private static int seat(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        int[] n = {0};
        ThroneKings.defs().forEach((id, def) -> {
            Optional<ThroneBehaviour.Home> home = ThroneKings.home(level, id.toString(), def);
            if (home.isEmpty() || !level.hasChunkAt(net.minecraft.core.BlockPos.containing(home.get().seat()))) {
                ctx.getSource().sendFailure(Component.literal(id + ": no throne here, or it isn't loaded"));
                return;
            }
            LotrNpc king = ThroneKings.seat(level, id.toString(), def, home.get(), true);
            if (king != null) {
                n[0]++;
                ctx.getSource().sendSuccess(() -> Component.literal(id + ": " + king.getName().getString() + " at "
                        + king.blockPosition().toShortString()), true);
            }
        });
        return n[0];
    }

    private static List<LotrNpc> near(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getLevel().getEntitiesOfClass(LotrNpc.class,
                new AABB(ctx.getSource().getPosition(), ctx.getSource().getPosition()).inflate(64),
                n -> n.isAlive() && ThroneBehaviour.home(n).isPresent());
    }

    private static int walk(CommandContext<CommandSourceStack> ctx) {
        List<LotrNpc> kings = near(ctx);
        kings.forEach(ThroneBehaviour::walkNow);
        ctx.getSource().sendSuccess(() -> Component.literal(kings.size() + " king(s) get up for a walk"), true);
        return kings.size();
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        List<LotrNpc> kings = near(ctx);
        for (LotrNpc k : kings) {
            ctx.getSource().sendSuccess(() -> Component.literal(k.getName().getString() + " at "
                    + k.blockPosition().toShortString() + ": " + ThroneBehaviour.phase(k).orElse("-") + ", seated "
                    + String.format("%.2f", ThroneBehaviour.sitProgress(k))), false);
        }
        if (kings.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("no king within 64 blocks"), false);
        }
        return kings.size();
    }
}
