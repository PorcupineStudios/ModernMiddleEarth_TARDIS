package com.porcupinestudios.tardisrb.creature.teselecta;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /teselecta} (operators): {@code spawn [mine|adrift]}, {@code send <player> <arrest|patrol|invite>},
 * {@code board}, {@code inside}, {@code standing <player> [points]}. None of it needs power, a wristband or a record.
 */
final class TeselectaCommand {
    private TeselectaCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> d) {
        var send = Commands.argument("player", EntityArgument.player());
        for (Mission.Kind kind : Mission.Kind.values()) {
            send.then(Commands.literal(kind.name().toLowerCase(Locale.ROOT)).executes(c -> {
                boolean sent = Justice.dispatch(EntityArgument.getPlayer(c, "player"), kind) != null;
                c.getSource().sendSuccess(() -> Component.translatable(
                        sent ? "teselecta.command.sent" : "teselecta.command.not_sent"), true);
                return sent ? 1 : 0;
            }));
        }
        d.register(Commands.literal("teselecta").requires(s -> s.hasPermission(2))
                .then(Commands.literal("spawn").executes(c -> spawn(c.getSource(), false))
                        .then(Commands.literal("mine").executes(c -> spawn(c.getSource(), false)))
                        .then(Commands.literal("adrift").executes(c -> spawn(c.getSource(), true))))
                .then(Commands.literal("send").then(send))
                .then(Commands.literal("board").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    return nearest(p).map(m -> m.board(p) ? 1 : 0).orElse(0);
                }))
                .then(Commands.literal("inside").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    return nearest(p).map(m -> Fleet.get(p.server).enter(p, m.vessel()) ? 1 : 0).orElse(0);
                }))
                .then(Commands.literal("standing").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            double s = Justice.standing(EntityArgument.getPlayer(c, "player"));
                            c.getSource().sendSuccess(() -> Component.translatable("teselecta.command.standing",
                                    Math.round(s)), false);
                            return (int) s;
                        })
                        .then(Commands.argument("points", DoubleArgumentType.doubleArg()).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            double points = DoubleArgumentType.getDouble(c, "points");
                            JusticeRecords.get(p.server).set(p.getUUID(), p.server.overworld().getGameTime(), points);
                            c.getSource().sendSuccess(() -> Component.translatable("teselecta.command.standing",
                                    Math.round(points)), true);
                            return 1;
                        })))));
    }

    private static Optional<Teselecta> nearest(ServerPlayer p) {
        return p.level().getEntitiesOfClass(Teselecta.class, p.getBoundingBox().inflate(32)).stream()
                .min(Comparator.comparingDouble(p::distanceToSqr));
    }

    private static int spawn(CommandSourceStack s, boolean adrift) throws CommandSyntaxException {
        Teselecta m = TeselectaContent.TESELECTA.get().create(s.getLevel());
        if (m == null) {
            return 0;
        }
        // in front of whoever asked, facing them
        Vec3 at = s.getPosition().add(Vec3.directionFromRotation(0, s.getRotation().y).scale(2));
        m.moveTo(at.x, at.y, at.z, s.getRotation().y + 180, 0);
        m.setYHeadRot(m.getYRot());
        m.setYBodyRot(m.getYRot());
        m.tune();
        m.setHealth(m.getMaxHealth());
        s.getLevel().addFreshEntity(m);
        if (adrift) {
            m.shutDown();
            m.setCrew(Teselecta.Crew.ADRIFT);
        } else {
            m.setPower(TeselectaTuning.get().power().max());
            if (s.getPlayer() != null) {
                m.remember(Justice.localShape(m, s.getPlayer()));
            }
            m.claim(s.getPlayer());
        }
        s.sendSuccess(() -> Component.translatable("teselecta.command.spawned"), true);
        return 1;
    }
}
