package com.porcupinestudios.ringrealms.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.sim.Building;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Founding;
import com.porcupinestudios.ringrealms.sim.Prestige;
import com.porcupinestudios.ringrealms.sim.Recruit;
import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /ringrealms}: {@code colony info|open} for anyone; operators also {@code colony found|advance|settle|give},
 * {@code build structure|file} and {@code prestige add}.
 */
public final class RRCommand {
    private RRCommand() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> build(e.getDispatcher()));
    }

    private static Optional<Colony> nearest(CommandSourceStack src) {
        return Colonies.get(src.getServer()).near(src.getLevel().dimension(), BlockPos.containing(src.getPosition()),
                Defs.settings().sim().colonyRadius() * 2);
    }

    private static int noColony(CommandSourceStack src) {
        src.sendFailure(Component.translatable("ringrealms.command.no_colony"));
        return 0;
    }

    private static void build(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("ringrealms")
                .then(Commands.literal("colony")
                        .then(Commands.literal("info").executes(RRCommand::info))
                        .then(Commands.literal("open").executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            return nearest(c.getSource()).map(col -> {
                                RRNet.open(p, col);
                                return 1;
                            }).orElseGet(() -> noColony(c.getSource()));
                        }))
                        .then(Commands.literal("found").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                    CommandSourceStack s = c.getSource();
                                    ServerPlayer p = s.getPlayerOrException();
                                    var r = Founding.found(s.getLevel(), p.blockPosition(), p.getUUID(),
                                            StringArgumentType.getString(c, "name"), true);
                                    if (!r.ok()) {
                                        s.sendFailure(r.problem());
                                        return 0;
                                    }
                                    s.getLevel().setBlock(p.blockPosition(),
                                            com.porcupinestudios.ringrealms.RRContent.TOWN_HALL.get()
                                                    .defaultBlockState(), 3);
                                    s.sendSuccess(() -> Component.translatable("ringrealms.found.ok", r.colony().name,
                                            r.colony().colonists.size()), true);
                                    return 1;
                                })))
                        .then(Commands.literal("advance").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("days", IntegerArgumentType.integer(1, 400)).executes(c -> {
                                    CommandSourceStack s = c.getSource();
                                    return nearest(s).map(col -> {
                                        int days = IntegerArgumentType.getInteger(c, "days");
                                        ServerLevel level = s.getServer().getLevel(col.charter.dimension());
                                        ColonySim.advance(level, col, col.lastStep + days * ColonySim.DAY);
                                        Colonies.get(s.getServer()).setDirty();
                                        s.sendSuccess(() -> Component.translatable("ringrealms.command.advanced",
                                                col.name, days), true);
                                        return 1;
                                    }).orElseGet(() -> noColony(s));
                                })))
                        .then(Commands.literal("settle").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 200)).executes(c -> {
                                    CommandSourceStack s = c.getSource();
                                    return nearest(s).map(col -> {
                                        int n = IntegerArgumentType.getInteger(c, "count");
                                        var rnd = s.getLevel().random;
                                        for (int i = 0; i < n; i++) {
                                            Recruit.roll(s.getLevel(), col, s.getServer().overworld().getGameTime(),
                                                    rnd).ifPresent(col.colonists::add);
                                        }
                                        Colonies.get(s.getServer()).setDirty();
                                        s.sendSuccess(() -> Component.translatable("ringrealms.command.settled", n,
                                                col.name), true);
                                        return n;
                                    }).orElseGet(() -> noColony(s));
                                })))
                        .then(Commands.literal("give").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("item", ResourceLocationArgument.id())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider
                                                .suggestResource(BuiltInRegistries.ITEM.keySet(), b))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1))
                                                .executes(RRCommand::give)))))
                .then(Commands.literal("build").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("structure").then(Commands.argument("id", ResourceLocationArgument.id())
                                .executes(c -> order(c, "structure:" + ResourceLocationArgument.getId(c, "id")))))
                        .then(Commands.literal("file").then(Commands.argument("path", StringArgumentType.greedyString())
                                .executes(c -> order(c, "file:" + StringArgumentType.getString(c, "path"))))))
                .then(Commands.literal("research")
                        .then(Commands.literal("queue").then(Commands.argument("id", ResourceLocationArgument.id())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider
                                        .suggestResource(Defs.RESEARCH.entries().keySet(), b))
                                .executes(c -> research(c, "queue"))))
                        .then(Commands.literal("finish").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("id", ResourceLocationArgument.id())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider
                                                .suggestResource(Defs.RESEARCH.entries().keySet(), b))
                                        .executes(c -> research(c, "finish"))))
                        .then(Commands.literal("points").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("points", IntegerArgumentType.integer(1)).executes(c -> {
                                    CommandSourceStack s = c.getSource();
                                    int n = IntegerArgumentType.getInteger(c, "points");
                                    return nearest(s).map(col -> {
                                        double put = com.porcupinestudios.ringrealms.sim.Research.addPoints(
                                                s.getLevel(), col, n, s.getServer().overworld().getGameTime());
                                        Colonies.get(s.getServer()).setDirty();
                                        s.sendSuccess(() -> Component.translatable(
                                                "ringrealms.command.research_points", Math.round(put)), true);
                                        return 1;
                                    }).orElseGet(() -> noColony(s));
                                }))))
                .then(Commands.literal("justice")
                        .then(Commands.literal("cases").executes(c -> {
                            CommandSourceStack s = c.getSource();
                            return nearest(s).map(col -> {
                                s.sendSuccess(() -> Component.literal(col.name + ": judged by "
                                        + com.porcupinestudios.ringrealms.sim.Society.mode(col)), false);
                                for (var k : col.justice.cases) {
                                    String who = col.colonist(k.accused).map(x -> x.name()).orElse("someone");
                                    s.sendSuccess(() -> Component.literal("#" + k.id + " " + k.crime + ": " + who
                                            + " (" + k.evidence + ") " + k.status
                                            + (k.punishment.isEmpty() ? "" : ", " + k.punishment)), false);
                                }
                                return col.justice.cases.size();
                            }).orElseGet(() -> noColony(s));
                        })))
                .then(Commands.literal("prestige").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("points", IntegerArgumentType.integer()).executes(c -> {
                                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                    int n = IntegerArgumentType.getInteger(c, "points");
                                    Prestige pr = Prestige.get(c.getSource().getServer());
                                    pr.add(p.getUUID(), n);
                                    c.getSource().sendSuccess(() -> Component.translatable("ringrealms.command.prestige",
                                            p.getName(), pr.of(p.getUUID())), true);
                                    return 1;
                                }))))));
    }

    private static int research(CommandContext<CommandSourceStack> c, String what) {
        CommandSourceStack s = c.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        var def = Defs.RESEARCH.entries().get(id);
        if (def == null) {
            s.sendFailure(Component.translatable("ringrealms.command.research_none", id.toString()));
            return 0;
        }
        return nearest(s).map(col -> {
            boolean mayManage = s.hasPermission(2) || s.getPlayer() != null
                    && col.charter.owner().equals(s.getPlayer().getUUID());
            if (!mayManage) {
                return noColony(s);
            }
            if (what.equals("finish")) {
                com.porcupinestudios.ringrealms.sim.Research.finish(s.getLevel(), col, id, def);
                s.sendSuccess(() -> Component.translatable("ringrealms.command.research_done", def.name()), true);
            } else {
                String why = com.porcupinestudios.ringrealms.sim.Research.queue(s.getLevel(), col, id);
                if (why != null) {
                    s.sendFailure(Component.literal(why));
                    return 0;
                }
                s.sendSuccess(() -> Component.translatable("ringrealms.command.research_queued", def.name()), true);
            }
            Colonies.get(s.getServer()).setDirty();
            return 1;
        }).orElseGet(() -> noColony(s));
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        return nearest(s).map(col -> {
            long now = s.getServer().overworld().getGameTime();
            double mood = col.living().stream().mapToDouble(x -> x.mood).average().orElse(0);
            double food = ColonySim.foodPoints(col) / Math.max(1, ColonySim.foodPerDay(col));
            s.sendSuccess(() -> Component.translatable("ringrealms.command.info", col.name, col.level,
                    col.living().size(), Math.round(mood), String.format("%.1f", food), col.rooms.size(),
                    col.sites.size(), (now - col.charter.founded()) / ColonySim.DAY), false);
            return 1;
        }).orElseGet(() -> noColony(s));
    }

    private static int give(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        ResourceLocation item = ResourceLocationArgument.getId(c, "item");
        int n = IntegerArgumentType.getInteger(c, "count");
        return nearest(s).map(col -> {
            col.stock.add(item, n);
            Colonies.get(s.getServer()).setDirty();
            s.sendSuccess(() -> Component.translatable("ringrealms.command.gave", n, item.toString(), col.name), true);
            return 1;
        }).orElseGet(() -> noColony(s));
    }

    private static int order(CommandContext<CommandSourceStack> c, String source) {
        CommandSourceStack s = c.getSource();
        return nearest(s).map(col -> {
            BuildOrder b = new BuildOrder(source, BlockPos.containing(s.getPosition()), "none", "none", 0, 0, 0);
            int n = Building.pieces(s.getLevel(), b).size();
            if (n == 0) {
                s.sendFailure(Component.translatable("ringrealms.build.no_file", source));
                return 0;
            }
            col.builds.add(b);
            Colonies.get(s.getServer()).setDirty();
            s.sendSuccess(() -> Component.translatable("ringrealms.build.ordered", source, n), true);
            return 1;
        }).orElseGet(() -> noColony(s));
    }
}
