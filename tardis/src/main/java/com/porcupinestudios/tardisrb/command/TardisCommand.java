package com.porcupinestudios.tardisrb.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.console.Chameleon;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.Flight;
import com.porcupinestudios.tardisrb.flight.Landing;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.net.ArchitectNet;
import com.porcupinestudios.tardisrb.progression.Health;
import com.porcupinestudios.tardisrb.progression.Overrides;
import com.porcupinestudios.tardisrb.progression.Progression;
import com.porcupinestudios.tardisrb.progression.Subsystem;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import com.porcupinestudios.tardisrb.repair.Repairs;
import com.porcupinestudios.tardisrb.research.Researching;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Admin and testing commands (permission 2), acting on the TARDIS the player owns or crews: {@code /tardis create
 * [name]} (in front of you), {@code info}, {@code enter}, {@code hop <x y z>}, {@code jump <destination> [x y z]}, {@code repair <id>}, {@code damage <subsystem> <levels>}, {@code charge <amount>},
 * {@code study <node>} (paid, takes time), {@code room <room>} (paid), {@code research <node>} (done at once), {@code milestone <id>}, {@code check <feature>}, {@code data}.
 */
public final class TardisCommand {
    private static final SimpleCommandExceptionType NO_TARDIS = new SimpleCommandExceptionType(
            Component.translatableWithFallback("tardis_rb.command.none", "You have no TARDIS"));

    private TardisCommand() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> register(e.getDispatcher()));
    }

    private static SuggestionProvider<CommandSourceStack> ids(
            Function<TardisContent.Snapshot, Collection<ResourceLocation>> of) {
        return (ctx, builder) -> SharedSuggestionProvider.suggestResource(of.apply(TardisContent.get()), builder);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tardis").requires(s -> s.hasPermission(2))
                .then(com.porcupinestudios.tardisrb.time.TimeCommand.node())
                .then(Commands.literal("create")
                        .executes(ctx -> create(ctx, "TARDIS"))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> create(ctx, StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("info").executes(TardisCommand::info))
                // the blind flight screen (docs/blind-flight.md), without walking to the console
                .then(Commands.literal("chart").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    if (Interiors.at(player.serverLevel(), player.blockPosition()).isEmpty()) {
                        ctx.getSource().sendFailure(Component.literal("Go aboard the TARDIS first"));
                        return 0;
                    }
                    com.porcupinestudios.tardisrb.net.BlindNet.open(player, mine(ctx));
                    return 1;
                }))
                .then(Commands.literal("enter").executes(ctx -> {
                    if (Interiors.enter(ctx.getSource().getPlayerOrException(), mine(ctx))) {
                        return 1;
                    }
                    ctx.getSource().sendFailure(Component.translatableWithFallback("tardis_rb.command.no_interior",
                            "Its interior isn't ready yet"));
                    return 0;
                }))
                // a fresh plot with the console room and rooms built on the current layout (old interiors); in another
                // mod's interior (The Cyberman Mod's) our rooms are rebuilt in place by the Regenerator instead
                .then(Commands.literal("rebuild_interior").executes(ctx -> {
                    TardisRecord t = mine(ctx);
                    if (Interiors.foreign(ctx.getSource().getServer(), t)) {
                        return rebuildInPlace(ctx, t);
                    }
                    boolean ok = Interiors.rebuild(ctx.getSource().getServer(), t);
                    if (ok) {
                        ctx.getSource().sendSuccess(() -> Component.literal("Interior rebuilt"), true);
                    } else {
                        ctx.getSource().sendFailure(Component.literal("The interior couldn't be built"));
                    }
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("hop").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(ctx -> {
                            var out = Flight.hop(ctx.getSource().getServer(), mine(ctx),
                                    BlockPosArgument.getBlockPos(ctx, "pos"),
                                    Optional.ofNullable(ctx.getSource().getPlayer()));
                            if (!out.done()) {
                                ctx.getSource().sendFailure(out.problem().get());
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Landed at "
                                    + out.landed().get().pos().toShortString()), true);
                            return 1;
                        })))
                // /tardis summon: your TARDIS lands next to you, wherever you are (free)
                .then(Commands.literal("summon").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var out = Flight.summon(ctx.getSource().getServer(), mine(ctx), p.serverLevel(),
                            p.blockPosition().relative(p.getDirection(), 2));
                    if (!out.done()) {
                        ctx.getSource().sendFailure(out.problem().get());
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Your TARDIS landed at "
                            + out.landed().get().pos().toShortString()), true);
                    return 1;
                }))
                // /tardis door: opens or shuts your TARDIS's doors from anywhere, and says where the inside doorway is
                .then(Commands.literal("door").executes(ctx -> {
                    TardisRecord t = mine(ctx);
                    boolean done = com.porcupinestudios.tardisrb.door.Doors.toggle(ctx.getSource().getServer(), t);
                    var in = com.porcupinestudios.tardisrb.door.Doors.inside(t);
                    ctx.getSource().sendSuccess(() -> Component.literal((done ? "Doors used" : "The doors won't move")
                            + "; inside doorway " + in.center() + " facing " + in.facing()), true);
                    return done ? 1 : 0;
                }))
                // /tardis disguise <exterior>: your TARDIS wears that exterior now (free, as every command is)
                .then(Commands.literal("disguise").then(Commands.argument("exterior", ResourceLocationArgument.id())
                        .suggests((ctx, builder) -> {
                            var server = ctx.getSource().getServer();
                            var t = ctx.getSource().getPlayer() == null ? Optional.<TardisRecord>empty()
                                    : TardisManager.forPlayer(server, ctx.getSource().getPlayer().getUUID());
                            return SharedSuggestionProvider.suggestResource(t.flatMap(r -> Chameleon.circuit(server, r)
                                    .map(c -> c.disguises(server, r, Optional.empty()).stream()
                                            .map(Chameleon.Disguise::id).toList())).orElse(List.of()), builder);
                        })
                        .executes(ctx -> {
                            TardisRecord t = mine(ctx);
                            var server = ctx.getSource().getServer();
                            var circuit = Chameleon.circuit(server, t);
                            if (circuit.isEmpty()) {
                                ctx.getSource().sendFailure(Component.literal("No chameleon circuit is fitted"));
                                return 0;
                            }
                            ResourceLocation id = ResourceLocationArgument.getId(ctx, "exterior");
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Component said = Overrides.asCommand(() -> circuit.get().wear(server, t, id,
                                    Optional.of(player)));
                            ctx.getSource().sendSuccess(() -> said, true);
                            return circuit.get().worn(server, t).map(id::equals).orElse(false) ? 1 : 0;
                        })))
                // /tardis fullRestore: every repair and research done, full health and charge, restored look
                .then(Commands.literal("fullRestore").executes(ctx -> fullRestore(ctx, mine(ctx))))
                .then(Commands.literal("data").executes(ctx -> {
                    var data = TardisContent.get();
                    ctx.getSource().sendSuccess(() -> Component.literal(data.subsystems().size() + " subsystems, "
                            + data.stages().size() + " stages, " + data.repairs().size() + " repairs, "
                            + data.research().size() + " research, " + data.features().size() + " features, "
                            + data.problems().size() + " problems"), false);
                    data.problems().forEach(p -> ctx.getSource().sendFailure(Component.literal(p)));
                    return data.problems().size();
                }))
                .then(Commands.literal("repair").then(Commands.argument("repair", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.repairs().keySet())).executes(ctx -> {
                            TardisRecord t = mine(ctx);
                            var out = Repairs.attempt(ctx.getSource().getServer(), t,
                                    ResourceLocationArgument.getId(ctx, "repair"),
                                    Optional.ofNullable(ctx.getSource().getPlayer()));
                            if (!out.done()) {
                                ctx.getSource().sendFailure(out.problem().get());
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Repaired."), true);
                            return 1;
                        })))
                .then(Commands.literal("damage").then(Commands.argument("subsystem", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.subsystems().keySet()))
                        .then(Commands.argument("levels", IntegerArgumentType.integer(1)).executes(ctx -> {
                            TardisRecord t = mine(ctx);
                            int lost = t.damage(ResourceLocationArgument.getId(ctx, "subsystem"),
                                    IntegerArgumentType.getInteger(ctx, "levels"));
                            Progression.update(ctx.getSource().getServer(), t);
                            ctx.getSource().sendSuccess(() -> Component.literal("Lost " + lost + " levels."), true);
                            return lost;
                        }))))
                .then(Commands.literal("health").executes(ctx -> health(ctx, mine(ctx)))
                        .then(Commands.literal("set").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                                .executes(ctx -> {
                                    TardisRecord t = mine(ctx);
                                    Health.set(t, DoubleArgumentType.getDouble(ctx, "amount"));
                                    return health(ctx, t);
                                })))
                        .then(Commands.literal("repair").executes(ctx -> {
                            TardisRecord t = mine(ctx);
                            Health.set(t, Health.max(t));
                            return health(ctx, t);
                        }).then(Commands.argument("amount", DoubleArgumentType.doubleArg(0)).executes(ctx -> {
                            TardisRecord t = mine(ctx);
                            Health.add(t, DoubleArgumentType.getDouble(ctx, "amount"));
                            return health(ctx, t);
                        })))
                        .then(Commands.literal("damage").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                                .executes(ctx -> {
                                    TardisRecord t = mine(ctx);
                                    Health.add(t, -DoubleArgumentType.getDouble(ctx, "amount"));
                                    return health(ctx, t);
                                }))))
                .then(Commands.literal("charge").then(Commands.argument("amount", LongArgumentType.longArg(1))
                        .executes(ctx -> {
                            long added = mine(ctx).addCharge(LongArgumentType.getLong(ctx, "amount"));
                            ctx.getSource().sendSuccess(() -> Component.literal("Stored " + added + " charge."), true);
                            return (int) Math.min(Integer.MAX_VALUE, added);
                        })))
                .then(Commands.literal("study").then(Commands.argument("node", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.research().keySet())).executes(ctx -> {
                            var out = Researching.start(ctx.getSource().getServer(), mine(ctx),
                                    ResourceLocationArgument.getId(ctx, "node"),
                                    Optional.ofNullable(ctx.getSource().getPlayer()));
                            if (!out.done()) {
                                ctx.getSource().sendFailure(out.problem().get());
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Research started."), true);
                            return 1;
                        })))
                .then(Commands.literal("jump").then(Commands.argument("destination", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.destinations().keySet()))
                        .executes(ctx -> jump(ctx, Optional.empty()))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(ctx -> jump(ctx, Optional.of(BlockPosArgument.getBlockPos(ctx, "pos")))))))
                .then(Commands.literal("room").then(Commands.argument("room", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.rooms().keySet())).executes(ctx -> {
                            var out = Rooms.add(ctx.getSource().getServer(), mine(ctx),
                                    ResourceLocationArgument.getId(ctx, "room"),
                                    Optional.ofNullable(ctx.getSource().getPlayer()));
                            if (!out.done()) {
                                ctx.getSource().sendFailure(out.problem().get());
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Room added."), true);
                            return 1;
                        })))
                // the Regenerator (docs/regenerator.md): rebuild the rooms in place; check, or force over blocks in the way
                .then(Commands.literal("regenerate").then(Commands.argument("version",
                                com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((c, sb) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                com.porcupinestudios.tardisrb.interior.Interiors.versions().stream()
                                        .map(com.porcupinestudios.tardisrb.progression.InteriorVersion::id), sb))
                        .executes(ctx -> regenerate(ctx, com.porcupinestudios.tardisrb.interior.Regenerator.Mode.REGENERATE))
                        .then(Commands.literal("check").executes(ctx -> regenerate(ctx,
                                com.porcupinestudios.tardisrb.interior.Regenerator.Mode.SCAN)))
                        .then(Commands.literal("force").executes(ctx -> regenerate(ctx,
                                com.porcupinestudios.tardisrb.interior.Regenerator.Mode.FORCE)))))
                .then(Commands.literal("architect").executes(ctx -> {
                    var problem = ArchitectNet.open(ctx.getSource().getPlayerOrException());
                    problem.ifPresent(ctx.getSource()::sendFailure);
                    return problem.isPresent() ? 0 : 1;
                }))
                // builds rooms round a console room at pos without a TARDIS or a cost, to see how they lay out
                .then(Commands.literal("room_preview").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("room", ResourceLocationArgument.id())
                                .suggests(ids(d -> d.rooms().keySet())).executes(ctx -> {
                                    var problem = Rooms.preview(ctx.getSource().getLevel(),
                                            BlockPosArgument.getBlockPos(ctx, "pos"),
                                            ResourceLocationArgument.getId(ctx, "room"));
                                    if (problem.isPresent()) {
                                        ctx.getSource().sendFailure(problem.get());
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal("Room built."), true);
                                    return 1;
                                }))))
                .then(Commands.literal("research").then(Commands.argument("node", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.research().keySet())).executes(ctx -> {
                            Researching.finish(ctx.getSource().getServer(), mine(ctx),
                                    ResourceLocationArgument.getId(ctx, "node"));
                            return 1;
                        })))
                .then(Commands.literal("milestone").then(Commands.argument("milestone", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.milestones().keySet())).executes(ctx -> {
                            TardisRecord t = mine(ctx);
                            t.passMilestone(ResourceLocationArgument.getId(ctx, "milestone"));
                            Progression.update(ctx.getSource().getServer(), t);
                            return 1;
                        })))
                .then(Commands.literal("check").then(Commands.argument("feature", ResourceLocationArgument.id())
                        .suggests(ids(d -> d.features().keySet())).executes(ctx -> {
                            var r = Unlocks.check(ctx.getSource().getServer(), mine(ctx),
                                    ResourceLocationArgument.getId(ctx, "feature"),
                                    Optional.ofNullable(ctx.getSource().getPlayer()));
                            ctx.getSource().sendSuccess(() -> r.allowed() ? Component.literal("Allowed")
                                    : Component.literal("Locked: ").append(r.reason()), false);
                            return r.allowed() ? 1 : 0;
                        }))));
    }

    private static int jump(CommandContext<CommandSourceStack> ctx, Optional<BlockPos> pos)
            throws CommandSyntaxException {
        var out = Flight.jump(ctx.getSource().getServer(), mine(ctx),
                ResourceLocationArgument.getId(ctx, "destination"), pos,
                Optional.ofNullable(ctx.getSource().getPlayer()));
        if (!out.done()) {
            ctx.getSource().sendFailure(out.problem().get());
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Landed in "
                + out.landed().get().dimension().location() + " at " + out.landed().get().pos().toShortString()), true);
        return 1;
    }

    private static int fullRestore(CommandContext<CommandSourceStack> ctx, TardisRecord t) {
        MinecraftServer server = ctx.getSource().getServer();
        var data = TardisContent.get();
        // lowest levels first, so each subsystem ends on its highest repair with no damage left
        data.repairs().entrySet().stream()
                .sorted(java.util.Comparator.comparingInt(e -> e.getValue().level()))
                .forEach(e -> t.applyRepair(e.getKey(), e.getValue()));
        data.subsystems().keySet().forEach(sub -> {
            if (t.damage(sub) > 0) {
                data.repairs().entrySet().stream().filter(e -> e.getValue().subsystem().equals(sub))
                        .max(java.util.Comparator.comparingInt(e -> e.getValue().level()))
                        .ifPresent(e -> t.applyRepair(e.getKey(), e.getValue()));
            }
        });
        data.research().keySet().forEach(t::completeResearch);
        data.milestones().keySet().forEach(t::passMilestone);
        Progression.update(server, t);
        Health.set(t, Health.max(t));
        t.addCharge(Long.MAX_VALUE);
        com.porcupinestudios.tardisrb.look.Looks.update(server, t);
        ctx.getSource().sendSuccess(() -> Component.literal(t.name() + " fully restored: "
                + data.repairs().size() + " repairs, " + data.research().size() + " research, full health and charge"),
                true);
        return 1;
    }

    /** Says the TARDIS's health (see {@link Health}); gives it, rounded up. */
    private static int health(CommandContext<CommandSourceStack> ctx, TardisRecord t) {
        int now = (int) Math.ceil(Health.get(t));
        ctx.getSource().sendSuccess(() -> Component.literal(t.name() + " health: " + now + "/"
                + (int) Math.ceil(Health.max(t))), true);
        return now;
    }

    /**
     * The TARDIS a command acts on: the one whose interior the player stands in (any TARDIS: commands are for
     * operators), else the one they own or crew, The Cyberman Mod's boxes included before anyone has stepped inside.
     */
    private static TardisRecord mine(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<TardisRecord> inside = Interiors.at(player.serverLevel(), player.blockPosition());
        return inside.or(() -> TardisManager.forPlayer(ctx.getSource().getServer(), player.getUUID()))
                .orElseThrow(NO_TARDIS::create);
    }

    private static int create(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        TardisManager manager = TardisManager.get(ctx.getSource().getServer());
        if (!manager.mayOwnAnother(player.getUUID())) {
            ctx.getSource().sendFailure(Component.translatableWithFallback("tardis_rb.command.one_each",
                    "You already own a TARDIS (allowMultipleTardisPerPlayer is off)"));
            return 0;
        }
        TardisRecord t = manager.create(ctx.getSource().getServer(), name, Optional.of(player.getUUID()));
        ServerLevel level = player.serverLevel();
        Direction facing = player.getDirection();
        BlockPos near = player.blockPosition().relative(facing, 2);
        Landing.find(level, near, 4, 4).ifPresent(spot -> {
            Exteriors.place(level, spot, facing.getOpposite(), t.id());
            t.setLocation(Optional.of(GlobalPos.of(level.dimension(), spot)));
        });
        ctx.getSource().sendSuccess(() -> Component.literal("Made " + t.name() + " (" + t.id() + ")"), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        TardisRecord t = mine(ctx);
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.literal(t.name() + ": stage " + t.stage().map(Object::toString).orElse("-")
                + ", charge " + t.charge() + "/" + Unlocks.chargeCap(t) + ", range "
                + (long) Unlocks.stat(t, "range")), false);
        Map<ResourceLocation, Subsystem> subs = new TreeMap<>(TardisContent.get().subsystems());
        subs.forEach((id, s) -> src.sendSuccess(() -> Component.literal("  " + id + ": " + Unlocks.level(t, id) + "/"
                + s.maxLevel() + " (repaired " + t.repairedLevel(id) + ", damage " + t.damage(id) + ", cap "
                + Unlocks.cap(t, id) + ")"), false));
        if (!t.milestones().isEmpty()) {
            src.sendSuccess(() -> Component.literal("  milestones: " + t.milestones()), false);
        }
        return 1;
    }

    /** {@code rebuild_interior} for a TARDIS in another mod's interior: the Regenerator, forced, to its own version. */
    private static int rebuildInPlace(CommandContext<CommandSourceStack> ctx, TardisRecord t) {
        var server = ctx.getSource().getServer();
        Optional<Interiors.Home> home = Interiors.home(server, t);
        var version = Interiors.version(t);
        if (home.isEmpty() || version.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatableWithFallback("tardis_rb.command.not_our_interior",
                    "This TARDIS has one of The Cyberman Mod's own interiors (or isn't grown yet); our rooms can't be"
                            + " rebuilt in it"));
            return 0;
        }
        CommandSourceStack src = ctx.getSource();
        Optional<Component> problem = com.porcupinestudios.tardisrb.interior.Regenerator.start(home.get().level(),
                home.get().origin(), t, com.porcupinestudios.tardisrb.interior.Regenerator.Mode.FORCE, version.get(),
                report -> src.sendSuccess(() -> Component.literal(report.applied()
                        ? "Interior rebuilt in place (" + report.changes() + " blocks)"
                        : "The interior wasn't rebuilt"), true));
        problem.ifPresent(src::sendFailure);
        return problem.isPresent() ? 0 : 1;
    }

    private static int regenerate(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
            com.porcupinestudios.tardisrb.interior.Regenerator.Mode mode)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var problem = com.porcupinestudios.tardisrb.net.RegenNet.run(ctx.getSource().getPlayerOrException(), mode,
                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "version"));
        problem.ifPresent(ctx.getSource()::sendFailure);
        return problem.isPresent() ? 0 : 1;
    }
}
