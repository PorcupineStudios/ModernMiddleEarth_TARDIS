package com.porcupinestudios.stormlight.command;

import com.mojang.brigadier.context.CommandContext;
import com.porcupinestudios.stormlight.SAConfig;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /stormlight realm}: cross between Roshar and Shadesmar at the matching place (until perpendicularities and
 * Oathgates exist). {@code /stormlight where}: the map position and biome under you.
 */
public final class StormlightCommand {
    private StormlightCommand() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stormlight")
                .then(Commands.literal("realm")
                        .requires(s -> s.hasPermission(SAConfig.REALM_COMMAND_LEVEL.get()))
                        .executes(StormlightCommand::realm))
                .then(Commands.literal("where").executes(StormlightCommand::where)));
    }

    private static int realm(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            return 0;
        }
        if (!Realms.cross(player)) {
            ctx.getSource().sendFailure(Component.translatable("commands.stormlight_archive.realm.failed"));
            return 0;
        }
        return 1;
    }

    private static int where(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        double x = src.getPosition().x;
        double z = src.getPosition().z;
        String text;
        if (Realms.isShadesmar(src.getLevel())) {
            ShadesmarMap sm = ShadesmarMap.get();
            int i = sm.biomeIndexAt(Mth.floor(x), Mth.floor(z));
            text = String.format("Shadesmar map %.1f, %.1f · %s", sm.mapX(x) % sm.width(), sm.mapZ(z),
                    sm.entries().get(i).biome());
        } else if (Realms.isRoshar(src.getLevel())) {
            RosharMap m = RosharMap.get();
            text = String.format("Roshar map %.1f, %.1f · %s · ground %.0f", Math.floorMod((long) m.mapX(x), m.width())
                    + (m.mapX(x) - Math.floor(m.mapX(x))), m.mapZ(z), m.biomeAt(Mth.floor(x), Mth.floor(z)),
                    m.groundAt(x, z));
        } else {
            text = "Not in Roshar or Shadesmar";
        }
        src.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
