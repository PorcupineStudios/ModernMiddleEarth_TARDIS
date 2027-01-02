package com.porcupinestudios.tardisengine.world;

import com.mojang.brigadier.CommandDispatcher;
import com.porcupinestudios.tardisengine.sim.Node;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * {@code /engine look}: for testing, everything about the tank or pipe you look at. In play, you need sensors for that.
 * {@code /engine example}: the guide's first engine, built beside you.
 */
public final class EngineCommand {
    private EngineCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("engine").requires(s -> s.hasPermission(2)).then(Commands.literal("look").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            HitResult hit = p.pick(8, 1, false);
            Node n = hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
                    ? EngineWorld.get(p.serverLevel()).nodeAt(b.getBlockPos(), b.getDirection().getOpposite()) : null;
            if (n == null) {
                c.getSource().sendFailure(Component.translatable("tardis_engine.look.nothing"));
                return 0;
            }
            c.getSource().sendSuccess(() -> Component.literal(describe(n)), false);
            return 1;
        })).then(Commands.literal("example").executes(c -> {
            FirstEngine.build(c.getSource().getLevel(), net.minecraft.core.BlockPos.containing(c.getSource().getPosition()).offset(2, 0, 2));
            return 1;
        })));
    }

    public static String describe(Node n) {
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%.1f C, %.2f of %.1f bar, %.2f of %.0f buckets, gunk %.3f loose %.3f caked",
                n.temperature, n.pressure, n.limit(), n.liquid(), n.volume, n.loose, n.crust));
        n.fluids.forEach((id, a) -> b.append(String.format(Locale.ROOT, "%n  %s: %.3f liquid, %.3f vapour, %.2f", id, a.liquid, a.gas, a.mark)));
        return b.toString();
    }
}
