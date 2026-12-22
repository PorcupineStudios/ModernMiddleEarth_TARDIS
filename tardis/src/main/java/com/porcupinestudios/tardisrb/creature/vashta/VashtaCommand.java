package com.porcupinestudios.tardisrb.creature.vashta;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;

/** {@code /vashta}: look at the hive you stand on, let swarms out, put a shadow on someone or take it off. */
final class VashtaCommand {
    private VashtaCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("vashta").requires(s -> s.hasPermission(2))
                .then(Commands.literal("hive").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    HiveMemory m = HiveMemory.get(p.server);
                    var hive = HiveDirector.hive(p);
                    c.getSource().sendSuccess(() -> hive.map(h -> Component.translatableWithFallback(
                            "tardis_rb.vashta.command.hive", "%s hive at %s, strength %s, anger %s, burned by you: %s",
                            h.library() ? "Library" : "Forest", h.centre().toShortString(),
                            String.format("%.2f", h.strength()), Math.round(m.anger(h.id())),
                            Math.round(m.burned(p.getUUID())))).orElse(Component.translatableWithFallback(
                            "tardis_rb.vashta.command.none", "No hive reaches here")), false);
                    return hive.isPresent() ? 1 : 0;
                }).then(Commands.literal("anger").then(Commands.argument("amount", FloatArgumentType.floatArg(-100, 100))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            var hive = HiveDirector.hive(p);
                            hive.ifPresent(h -> HiveMemory.get(p.server).addAnger(h.id(),
                                    FloatArgumentType.getFloat(c, "amount")));
                            return hive.isPresent() ? 1 : 0;
                        }))))
                .then(Commands.literal("swarm").then(Commands.argument("mass", FloatArgumentType.floatArg(1, 1000))
                        .executes(c -> {
                            long hive = c.getSource().getPlayer() == null ? 0
                                    : HiveDirector.hive(c.getSource().getPlayer()).map(Hives.Hive::id).orElse(0L);
                            VashtaSwarm.release(c.getSource().getLevel(), c.getSource().getPosition(),
                                    FloatArgumentType.getFloat(c, "mass"), hive);
                            return 1;
                        })))
                .then(Commands.literal("shadow").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> Shadowed.latch(EntityArgument.getPlayer(c, "player"),
                                VashtaTuning.get().latch().mass(), 0) ? 1 : 0)
                        .then(Commands.literal("off").executes(c ->
                                Shadowed.remove(EntityArgument.getPlayer(c, "player")) > 0 ? 1 : 0))))
                .then(Commands.literal("suit").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    var gear = new java.util.EnumMap<EquipmentSlot, SwarmSuit.Worn>(EquipmentSlot.class);
                    for (var item : java.util.List.of(VashtaContent.HELMET, VashtaContent.CHEST, VashtaContent.LEGS,
                            VashtaContent.BOOTS)) {
                        gear.put(item.get().getEquipmentSlot(), new SwarmSuit.Worn(item.toStack(), 0));
                    }
                    SwarmSuit.raise(p.serverLevel(), p, gear, VashtaTuning.get().swarm().mass(),
                            HiveDirector.hive(p).map(Hives.Hive::id).orElse(0L)).speak();
                    return 1;
                })));
    }
}
