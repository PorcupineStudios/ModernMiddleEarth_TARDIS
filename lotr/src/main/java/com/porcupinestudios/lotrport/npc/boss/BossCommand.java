package com.porcupinestudios.lotrport.npc.boss;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /lotr_boss} (operators), on the nearest boss with fight data within 64 blocks: {@code start [reason]},
 * {@code stop}, {@code phase <n>}, {@code attack <name>} (make one now), {@code wave} (a horde wave now) and
 * {@code info}. The same hooks as {@link BossFights#start}; for testing, filming and a pack's own triggers.
 */
public final class BossCommand {
    private BossCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("lotr_boss").requires(s -> s.hasPermission(2))
                .then(Commands.literal("start").executes(c -> start(c, "command"))
                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                .executes(c -> start(c, StringArgumentType.getString(c, "reason")))))
                .then(Commands.literal("stop").executes(BossCommand::stop))
                .then(Commands.literal("phase").then(Commands.argument("n", IntegerArgumentType.integer(1, 9))
                        .executes(c -> withFight(c, f -> {
                            f.setPhase(IntegerArgumentType.getInteger(c, "n"));
                            return "phase " + f.phase();
                        }))))
                .then(Commands.literal("attack").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(BossFights.all().stream()
                                .flatMap(f -> f.def().attacks().stream()).map(BossFightDef.Attack::name).distinct(), b))
                        .executes(c -> withFight(c, f -> {
                            String name = StringArgumentType.getString(c, "name");
                            return f.forceAttack(name) ? name : null;
                        }))))
                .then(Commands.literal("wave").executes(c -> withFight(c, f -> f.wave() + " goblin(s) climbing in")))
                .then(Commands.literal("info").executes(BossCommand::info)));
    }

    private static Optional<LotrNpc> nearest(CommandContext<CommandSourceStack> ctx) {
        Vec3 at = ctx.getSource().getPosition();
        return ctx.getSource().getLevel().getEntitiesOfClass(LotrNpc.class, new AABB(at, at).inflate(64),
                n -> n.isAlive() && BossFights.defFor(n).isPresent()).stream()
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(at)));
    }

    private static int start(CommandContext<CommandSourceStack> ctx, String reason) {
        Optional<LotrNpc> boss = nearest(ctx);
        if (boss.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("no boss with fight data within 64 blocks"));
            return 0;
        }
        Optional<BossFight> f = BossFights.start(boss.get(), reason);
        if (f.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(boss.get().getName().getString()
                    + ": couldn't start (already fighting, no boss_fight behaviour, or a listener cancelled it)"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("fight started: " + boss.get().getName().getString()
                + ", " + f.get().players().size() + " player(s), " + f.get().climbPoints() + " climb point(s)"), true);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> ctx) {
        Optional<LotrNpc> boss = nearest(ctx);
        if (boss.isEmpty() || !BossFights.stop(boss.get(), BossFight.Outcome.STOPPED)) {
            ctx.getSource().sendFailure(Component.literal("no fight running near"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("fight stopped"), true);
        return 1;
    }

    private static int withFight(CommandContext<CommandSourceStack> ctx,
            java.util.function.Function<BossFight, String> action) {
        Optional<BossFight> f = nearest(ctx).flatMap(BossFights::get);
        if (f.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("no fight running near (start one: /lotr_boss start)"));
            return 0;
        }
        String done = action.apply(f.get());
        if (done == null) {
            ctx.getSource().sendFailure(Component.literal("he has no such attack"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(done), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        Optional<LotrNpc> boss = nearest(ctx);
        if (boss.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("no boss with fight data within 64 blocks"));
            return 0;
        }
        LotrNpc b = boss.get();
        String line = BossFights.get(b).map(f -> String.format(
                "%s: phase %d, %s%s, %.0f/%.0f health, %d player(s), %d of the horde, %d climb point(s)",
                b.getName().getString(), f.phase(), f.mode(), f.attackName() == null ? "" : " " + f.attackName(),
                b.getHealth(), b.getMaxHealth(), f.players().size(), f.horde().size(), f.climbPoints()))
                .orElse(b.getName().getString() + ": not fighting");
        ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        return 1;
    }
}
