package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /ood}: read and set the field and a player's standing, talk to the nearest Ood, start a communion (operators). */
final class OodCommand {
    private OodCommand() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("ood")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("field").executes(c -> {
                    var s = c.getSource();
                    BlockPos at = BlockPos.containing(s.getPosition());
                    double pent = OodSong.pent(s.getLevel(), at);
                    s.sendSuccess(() -> Component.translatable("ood.tardis_rb.command.field",
                            Math.round(OodSong.felt(s.getLevel(), at)), Math.round(pent)), false);
                    return (int) Math.round(pent);
                }))
                .then(Commands.literal("grieve").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                        .executes(c -> {
                            OodSong.grieve(c.getSource().getLevel(), BlockPos.containing(c.getSource().getPosition()),
                                    DoubleArgumentType.getDouble(c, "amount"));
                            return 1;
                        })))
                .then(Commands.literal("calm").executes(c -> {
                    OodSong.calm(c.getSource().getLevel());
                    return 1;
                }))
                .then(Commands.literal("standing").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            var p = EntityArgument.getPlayer(c, "player");
                            int score = OodSong.score(c.getSource().getLevel(), p.getUUID());
                            c.getSource().sendSuccess(() -> Component.translatable("ood.tardis_rb.command.standing",
                                    p.getDisplayName(), score), false);
                            return score;
                        })
                        .then(Commands.argument("change", IntegerArgumentType.integer()).executes(c -> {
                            OodSong.change(c.getSource().getLevel(), EntityArgument.getPlayer(c, "player").getUUID(),
                                    IntegerArgumentType.getInteger(c, "change"));
                            return 1;
                        }))))
                .then(Commands.literal("talk").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    var near = p.level().getNearestEntity(Ood.class, net.minecraft.world.entity.ai.targeting.TargetingConditions
                            .forNonCombat().ignoreLineOfSight(), null, p.getX(), p.getY(), p.getZ(),
                            p.getBoundingBox().inflate(8));
                    if (near != null) {
                        OodNet.open(near, p);
                    }
                    return near == null ? 0 : 1;
                }))
                .then(Commands.literal("communion").executes(c -> {
                    var s = c.getSource();
                    var no = Communion.begin(s.getLevel(), BlockPos.containing(s.getPosition()),
                            s.getEntity() == null ? net.minecraft.Util.NIL_UUID : s.getEntity().getUUID());
                    no.ifPresent(s::sendFailure);
                    return no.isEmpty() ? 1 : 0;
                }))));
    }
}
