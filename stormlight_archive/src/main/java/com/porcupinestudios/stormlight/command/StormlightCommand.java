package com.porcupinestudios.stormlight.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.porcupinestudios.stormlight.SAConfig;
import com.porcupinestudios.stormlight.entity.fauna.ShalebuckHerd;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.porcupinestudios.stormlight.weather.shelter.StormShelter;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /stormlight realm}: cross between Roshar and Shadesmar at the matching place (until perpendicularities and
 * Oathgates exist). {@code /stormlight where}: the map position and biome under you. {@code /stormlight lee [show|rebuild]}:
 * the storm shadow map where you stand. {@code /stormlight herd [tame|go <to>]}: the nearest shalebuck herd.
 */
public final class StormlightCommand {
    private StormlightCommand() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stormlight")
                .then(Commands.literal("realm")
                        .requires(s -> s.hasPermission(SAConfig.REALM_COMMAND_LEVEL.get()))
                        .executes(StormlightCommand::realm))
                .then(Commands.literal("where").executes(StormlightCommand::where))
                .then(Commands.literal("herd").requires(s -> s.hasPermission(2)).executes(StormlightCommand::herd)
                        .then(Commands.literal("tame").executes(StormlightCommand::tameHerd))
                        .then(Commands.literal("go").then(Commands.argument("to", Vec3Argument.vec3())
                                .executes(StormlightCommand::driveHerd))))
                .then(Commands.literal("lee").executes(StormlightCommand::lee)
                        .then(Commands.literal("show").requires(s -> s.hasPermission(2))
                                .executes(c -> showLee(c, 12))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 48))
                                        .executes(c -> showLee(c, IntegerArgumentType.getInteger(c, "radius")))))
                        .then(Commands.literal("rebuild").requires(s -> s.hasPermission(2))
                                .executes(c -> rebuildLee(c, 4))
                                .then(Commands.argument("chunks", IntegerArgumentType.integer(0, 16))
                                        .executes(c -> rebuildLee(c, IntegerArgumentType.getInteger(c, "chunks")))))));
    }

    private static int realm(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            return 0;
        }
        Realms.CrossResult result = Realms.cross(player);
        if (result == Realms.CrossResult.NOTHING_MATCHES) {
            ctx.getSource().sendFailure(Component.translatableWithFallback("commands.stormlight_archive.realm.beyond",
                    "Could not cross: nothing in the Physical Realm matches this place, past Roshar's Shadesmar"));
            return 0;
        }
        if (result != Realms.CrossResult.CROSSED) {
            ctx.getSource().sendFailure(Component.translatable("commands.stormlight_archive.realm.failed"));
            return 0;
        }
        return 1;
    }

    /** {@code /stormlight herd}: how the nearest shalebuck herd is (entity/fauna/ShalebuckHerd). */
    private static int herd(CommandContext<CommandSourceStack> ctx) {
        ShalebuckHerd h = ShalebuckHerd.nearest(ctx.getSource().getLevel(), ctx.getSource().getPosition());
        if (h == null) {
            ctx.getSource().sendFailure(Component.translatable("commands.stormlight_archive.herd.none"));
            return 0;
        }
        String text = String.format("%d shalebucks at %s · %s · %s · storms %d · wary %.2f · locked %d · spread %.1f",
                h.members().size(), net.minecraft.core.BlockPos.containing(h.middle()).toShortString(), h.state(),
                h.tame() ? "tame" : "wild", h.storms(), h.wariness(), h.lockedTogether(), h.spread());
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return h.members().size();
    }

    private static int tameHerd(CommandContext<CommandSourceStack> ctx) {
        ShalebuckHerd h = ShalebuckHerd.nearest(ctx.getSource().getLevel(), ctx.getSource().getPosition());
        if (h == null) {
            ctx.getSource().sendFailure(Component.translatable("commands.stormlight_archive.herd.none"));
            return 0;
        }
        h.setTame(true);
        return 1;
    }

    /** {@code /stormlight herd go <to>}: sends the nearest herd there, after anywhere else it was sent. */
    private static int driveHerd(CommandContext<CommandSourceStack> ctx) {
        ShalebuckHerd h = ShalebuckHerd.nearest(ctx.getSource().getLevel(), ctx.getSource().getPosition());
        if (h == null) {
            ctx.getSource().sendFailure(Component.translatable("commands.stormlight_archive.herd.none"));
            return 0;
        }
        h.drive(java.util.List.of(Vec3Argument.getVec3(ctx, "to")));
        return 1;
    }

    /** {@code /stormlight lee}: the storm shadow map where you stand (weather/shelter/StormShelter). */
    private static int lee(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        int x = Mth.floor(src.getPosition().x);
        int z = Mth.floor(src.getPosition().z);
        double lee = StormShelter.lee(src.getLevel(), x, z);
        double top = StormShelter.top(src.getLevel(), x, z);
        String exposure = src.getEntity() == null ? "-" : String.format("%.2f", StormShelter.exposure(src.getLevel(), src.getEntity()));
        String text = String.format("Lee line %.2f · top %.0f · you at %.1f · exposure %s", lee, top, src.getPosition().y, exposure);
        src.sendSuccess(() -> Component.literal(text), false);
        src.sendSuccess(() -> Component.literal(StormShelter.stats(src.getLevel())), false);
        return 1;
    }

    /** {@code /stormlight lee show [radius]}: the lee line drawn with particles where it stands above the ground. */
    private static int showLee(CommandContext<CommandSourceStack> ctx, int radius) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        int x0 = Mth.floor(src.getPosition().x);
        int z0 = Mth.floor(src.getPosition().z);
        int shown = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double lee = StormShelter.lee(level, x0 + dx, z0 + dz);
                double top = StormShelter.top(level, x0 + dx, z0 + dz);
                if (lee > top + 0.05) {
                    level.sendParticles(src.getPlayer(), net.minecraft.core.particles.ParticleTypes.END_ROD, true,
                            x0 + dx + 0.5, lee, z0 + dz + 0.5, 1, 0, 0, 0, 0);
                    shown++;
                }
            }
        }
        int n = shown;
        src.sendSuccess(() -> Component.literal(n + " columns in a lee"), false);
        return n;
    }

    /** {@code /stormlight lee rebuild [chunks]}: reads the map again from the blocks round you. */
    private static int rebuildLee(CommandContext<CommandSourceStack> ctx, int chunks) {
        CommandSourceStack src = ctx.getSource();
        int n = StormShelter.rebuild(src.getLevel(), Mth.floor(src.getPosition().x), Mth.floor(src.getPosition().z), chunks);
        src.sendSuccess(() -> Component.literal("Rebuilt the storm shadow map over " + n + " chunks"), true);
        return n;
    }

    private static int where(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        double x = src.getPosition().x;
        double z = src.getPosition().z;
        String text;
        if (Realms.isShadesmar(src.getLevel())) {
            ShadesmarMap sm = ShadesmarMap.get();
            int i = sm.biomeIndexAt(Mth.floor(x), Mth.floor(z));
            text = String.format("Shadesmar map %.1f, %.1f · %s%s", sm.mapX(x), sm.mapZ(z),
                    sm.entries().get(i).biome(), sm.onPatch(x, z) ? "" : " · past Roshar's Shadesmar");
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
