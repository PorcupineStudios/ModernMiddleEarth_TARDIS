package com.porcupinestudios.ringbearer.api.record;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /recorder} (operators): {@code stats} (changes kept in memory and sealed, and the loops: running, waiting to
 * be sealed, blocks watched, found since the server started), {@code sweep} (runs the quiet-time loop sweep now,
 * for up to a second).
 */
public final class RecorderCommand {
    private RecorderCommand() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("recorder")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("stats").executes(c -> {
                    BlockLog log = BlockLog.get(c.getSource().getServer());
                    int[] n = log.counts();
                    BlockLog.LoopStats l = log.loopStats();
                    c.getSource().sendSuccess(() -> Component.literal("Block changes: " + n[0] + " in memory, " + n[1]
                            + " sealed in " + n[2] + " files"), false);
                    c.getSource().sendSuccess(() -> Component.literal("Loops: " + l.open() + " running, " + l.waiting()
                            + " waiting to be sealed, " + l.watched() + " blocks watched; since start " + l.found()
                            + " found as they ran, " + l.folded() + " folded by the sweep, " + l.beats()
                            + " changes kept as beats"), false);
                    return l.open();
                }))
                .then(Commands.literal("sweep").executes(c -> {
                    BlockLog log = BlockLog.get(c.getSource().getServer());
                    long before = log.loopStats().folded();
                    log.settleAll();
                    log.sweep(c.getSource().getServer().overworld().getGameTime(), System.nanoTime() + 1_000_000_000L);
                    long folded = log.loopStats().folded() - before;
                    c.getSource().sendSuccess(() -> Component.literal("Swept: " + folded + " loops folded"), true);
                    return (int) folded;
                }))));
    }
}
