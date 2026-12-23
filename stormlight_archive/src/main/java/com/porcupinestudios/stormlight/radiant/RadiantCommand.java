package com.porcupinestudios.stormlight.radiant;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * {@code /stormlight radiant}: the bond without the screen. For everyone: {@code accept}, {@code speak}, {@code swear},
 * {@code squire <who>}, {@code follow}. For operators, to try things out: {@code court <order>}, {@code bond <order>
 * [ideal]}, {@code deed <name>}, {@code fill}, {@code trial <name>}, {@code reset}.
 */
public final class RadiantCommand {
    private RadiantCommand() {}

    private interface Act {
        boolean on(ServerPlayer player) throws CommandSyntaxException;
    }

    private static int run(CommandContext<CommandSourceStack> c, Act act) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (act.on(p)) {
            return 1;
        }
        c.getSource().sendFailure(Component.translatable("commands.stormlight_archive.radiant.nothing"));
        return 0;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        Predicate<CommandSourceStack> op = s -> s.hasPermission(2);
        return Commands.literal("radiant")
                .then(Commands.literal("accept").executes(c -> run(c, Bond::accept)))
                .then(Commands.literal("swear").executes(c -> run(c, Bond::swear)))
                .then(Commands.literal("speak").executes(c -> run(c, p -> {
                    Bond.speak(p);
                    return Radiant.order(p) != null;
                })))
                .then(Commands.literal("follow").executes(c -> run(c, Squires::agree)))
                .then(Commands.literal("squire").then(Commands.argument("who", EntityArgument.entity())
                        .executes(c -> run(c, p -> EntityArgument.getEntity(c, "who") instanceof LivingEntity e
                                && e.level() == p.level() && e.distanceTo(p) <= 16 && Squires.offer(p, e)))))
                .then(Commands.literal("court").requires(op).then(order().executes(c -> run(c, p -> {
                    ResourceLocation id = ResourceLocationArgument.getId(c, "order");
                    if (RadiantDefs.order(id) == null || Radiant.order(p) != null) {
                        return false;
                    }
                    Bond.court(p, id);
                    return true;
                }))))
                .then(Commands.literal("bond").requires(op).then(order().executes(c -> run(c, p -> bond(c, p, 0)))
                        .then(Commands.argument("ideal", IntegerArgumentType.integer(0, 5)).executes(c -> run(c,
                                p -> bond(c, p, IntegerArgumentType.getInteger(c, "ideal")))))))
                .then(Commands.literal("deed").requires(op).then(Commands.argument("deed", StringArgumentType.word())
                        .executes(c -> run(c, p -> {
                            Deeds.done(p, StringArgumentType.getString(c, "deed"), UUID.randomUUID());
                            return true;
                        }))))
                .then(Commands.literal("fill").requires(op).executes(c -> run(c,
                        p -> Radiant.add(p, Radiant.capacity(p)) > 0)))
                .then(Commands.literal("trial").requires(op).then(Commands.argument("trial", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(RadiantDefs.trials().keySet(), b))
                        .executes(c -> run(c, p -> {
                            var t = RadiantDefs.trials().get(ResourceLocationArgument.getId(c, "trial"));
                            return t != null && Trials.place(p.serverLevel(), p.blockPosition().offset(3, 0, 3), t) != null;
                        }))))
                .then(Commands.literal("reset").requires(op).executes(c -> run(c, p -> {
                    Blade.dismiss(p);
                    Plate.dismiss(p);
                    p.setData(Radiant.DATA, new RadiantData());
                    Bond.refresh(p);
                    return true;
                })));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> order() {
        return Commands.argument("order", ResourceLocationArgument.id())
                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(RadiantDefs.orders().keySet(), b));
    }

    private static boolean bond(CommandContext<CommandSourceStack> c, ServerPlayer p, int ideal) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "order");
        if (RadiantDefs.order(id) == null) {
            return false;
        }
        Bond.bond(p, id);
        Radiant.data(p).sworn = ideal;
        Bond.refresh(p);
        return true;
    }
}
