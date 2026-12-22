package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.creature.silence.block.ShipConsoleBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.ShipConsoleBlockEntity;
import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import com.porcupinestudios.tardisrb.interior.Interiors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /silence}: status, attention, free, haunt, agents, confessor, aboard, cover, suggest, play, ship and tally, for operators. Commands skip
 * every requirement (grace time, cooldowns, how many suggestions a player can carry).
 */
final class SilenceCommand {
    private SilenceCommand() {}

    /** Tells, or sets ({@code n} from 0), how many hide aboard the TARDIS a player is in, or owns. */
    private static int aboard(CommandContext<CommandSourceStack> c, int n) throws CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        TardisRecord t = Interiors.at(p.serverLevel(), p.blockPosition())
                .or(() -> TardisManager.forPlayer(p.server, p.getUUID())).orElse(null);
        if (t == null) {
            c.getSource().sendFailure(Component.translatable("commands.tardis_rb.silence.no_tardis",
                    p.getDisplayName()));
            return 0;
        }
        if (n >= 0) {
            Stowaways.set(t, n);
        }
        c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.aboard",
                Stowaways.count(t), t.name()), n >= 0);
        return Stowaways.count(t);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("silence").requires(s -> s.hasPermission(2))
                .then(Commands.literal("status").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            SilenceMemory m = Silence.memory(p);
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.status",
                                    p.getDisplayName(), m.encounters, Math.round(m.attention), Silence.tally(p),
                                    m.pending.size(), Perception.witnessing(p)), false);
                            return m.encounters;
                        })))
                .then(Commands.literal("attention").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0, 100)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            float v = FloatArgumentType.getFloat(c, "value");
                            Silence.memory(p).attention = v;
                            c.getSource().sendSuccess(() -> Component.translatable(
                                    "commands.tardis_rb.silence.attention", p.getDisplayName(), v), true);
                            return 1;
                        }))))
                .then(Commands.literal("free").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            SilenceMemory m = Silence.memory(p);
                            int n = m.pending.size();
                            m.pending.clear();
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.free",
                                    p.getDisplayName(), n), true);
                            return n;
                        })))
                .then(Commands.literal("haunt").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 16)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            int count = IntegerArgumentType.getInteger(c, "count");
                            // aboard a TARDIS they step out of hiding: if there were none, there are now
                            int n = Interiors.at(p.serverLevel(), p.blockPosition())
                                    .map(t -> Stowaways.come(p, t, count)).orElseGet(() -> Haunting.come(p, count));
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.haunt",
                                    n, p.getDisplayName()), true);
                            return n;
                        }))))
                .then(Commands.literal("agents").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 16)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            int n = Order.come(p, IntegerArgumentType.getInteger(c, "count"));
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.agents",
                                    n, p.getDisplayName()), true);
                            return n;
                        }))))
                .then(Commands.literal("cover").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            if (Order.cover(p) == null) {
                                c.getSource().sendFailure(Component.translatable(
                                        "commands.tardis_rb.silence.no_cover", p.getDisplayName()));
                                return 0;
                            }
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.cover",
                                    p.getDisplayName()), true);
                            return 1;
                        })))
                .then(Commands.literal("confessor").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            if (Confessor.answer(p.serverLevel(), p.blockPosition()) == null) {
                                c.getSource().sendFailure(Component.translatable(
                                        "commands.tardis_rb.silence.no_room", p.getDisplayName()));
                                return 0;
                            }
                            c.getSource().sendSuccess(() -> Component.translatable(
                                    "commands.tardis_rb.silence.confessor", p.getDisplayName()), true);
                            return 1;
                        })))
                .then(Commands.literal("aboard").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> aboard(c, -1))
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, 64))
                                .executes(c -> aboard(c, IntegerArgumentType.getInteger(c, "count"))))))
                .then(Commands.literal("play").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            // all of the recorder they carry, as if they played it
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            Recordings r = NanoRecorderItem.of(Evidence.find(p, NanoRecorderItem.class));
                            if (r.entries().isEmpty()) {
                                c.getSource().sendFailure(Component.translatable(
                                        "commands.tardis_rb.silence.no_recordings", p.getDisplayName()));
                                return 0;
                            }
                            Playback.play(p, r, true);
                            return r.entries().size();
                        })))
                .then(Commands.literal("ship").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> {
                            // the nearest ship's controls take hold of them, as if they had touched them
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            for (BlockPos at : BlockPos.withinManhattan(p.blockPosition(), 8, 6, 8)) {
                                if (p.level().getBlockState(at).is(Silence.SHIP_CONSOLE.get())
                                        && p.level().getBlockEntity(at) instanceof ShipConsoleBlockEntity be
                                        && p.level().getBlockState(at).getValue(ShipConsoleBlock.LIT)) {
                                    be.touch(p);
                                    return 1;
                                }
                            }
                            c.getSource().sendFailure(Component.translatable("commands.tardis_rb.silence.no_ship",
                                    p.getDisplayName()));
                            return 0;
                        })))
                .then(Commands.literal("tally").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("marks", IntegerArgumentType.integer(0, 1000)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            Silence.setTally(p, IntegerArgumentType.getInteger(c, "marks"));
                            c.getSource().sendSuccess(() -> Component.translatable("commands.tardis_rb.silence.tally",
                                    p.getDisplayName(), Silence.tally(p)), true);
                            return Silence.tally(p);
                        }))))
                .then(Commands.literal("suggest").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("suggestion", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        Suggestion.all().keySet(), b))
                                .executes(c -> {
                                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                    ResourceLocation id = ResourceLocationArgument.getId(c, "suggestion");
                                    if (Suggestion.get(id).isEmpty()) {
                                        c.getSource().sendFailure(Component.translatable(
                                                "commands.tardis_rb.silence.unknown", id.toString()));
                                        return 0;
                                    }
                                    Silence.memory(p).pending.add(new SilenceMemory.Pending(id, GlobalPos.of(
                                            p.level().dimension(), p.blockPosition()), 0, 0));
                                    c.getSource().sendSuccess(() -> Component.translatable(
                                            "commands.tardis_rb.silence.suggest", p.getDisplayName(), id.toString()),
                                            true);
                                    return 1;
                                }))))));
    }
}
