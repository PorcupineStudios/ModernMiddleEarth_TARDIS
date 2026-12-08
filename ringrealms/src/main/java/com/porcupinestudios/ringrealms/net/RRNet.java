package com.porcupinestudios.ringrealms.net;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.sim.Events;
import com.porcupinestudios.ringrealms.sim.Policies;
import com.porcupinestudios.ringrealms.sim.RuleCheck;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The colony screen's payloads: the view to the client, actions back. */
public final class RRNet {
    /** Set by the client entry: opens or refreshes the colony screen. Common code never names client classes. */
    public static Consumer<ColonyView> clientView = v -> { };
    /** Set by the client entry: opens or refreshes a Building Plaque's screen. */
    public static Consumer<PlaqueView> clientPlaque = v -> { };

    /** Set by the client entry: opens or refreshes a market's screen. */
    public static Consumer<MarketView> clientMarket = v -> { };
    public static Consumer<PlaqueLabels.Payload> clientLabels = v -> { };
    /** A line over a colonist's head (set by the client). */
    public static Consumer<com.porcupinestudios.ringrealms.sim.Barks.Payload> clientBark = v -> { };

    public record MarketViewPayload(MarketView view) implements CustomPacketPayload {
        public static final Type<MarketViewPayload> TYPE = new Type<>(RingRealms.id("market_view"));
        public static final StreamCodec<FriendlyByteBuf, MarketViewPayload> CODEC = ByteBufCodecs
                .fromCodec(MarketView.CODEC).<FriendlyByteBuf>cast().map(MarketViewPayload::new, MarketViewPayload::view);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A trade on a market's screen: {@code action} refresh, buy, sell, donate or take, {@code count} of {@code item}. */
    public record MarketActionPayload(UUID colony, BlockPos plaque, String action, ResourceLocation item, int count)
            implements CustomPacketPayload {
        public static final Type<MarketActionPayload> TYPE = new Type<>(RingRealms.id("market_action"));
        public static final StreamCodec<FriendlyByteBuf, MarketActionPayload> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, MarketActionPayload::colony,
                BlockPos.STREAM_CODEC, MarketActionPayload::plaque,
                ByteBufCodecs.stringUtf8(16), MarketActionPayload::action,
                ResourceLocation.STREAM_CODEC, MarketActionPayload::item,
                ByteBufCodecs.VAR_INT, MarketActionPayload::count,
                MarketActionPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PlaqueViewPayload(PlaqueView view) implements CustomPacketPayload {
        public static final Type<PlaqueViewPayload> TYPE = new Type<>(RingRealms.id("plaque_view"));
        public static final StreamCodec<FriendlyByteBuf, PlaqueViewPayload> CODEC = ByteBufCodecs
                .fromCodec(PlaqueView.CODEC).<FriendlyByteBuf>cast().map(PlaqueViewPayload::new, PlaqueViewPayload::view);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A change on a plaque's screen; see {@link Plaques#apply}. */
    public record PlaqueActionPayload(UUID colony, BlockPos plaque, String action, String arg)
            implements CustomPacketPayload {
        public static final Type<PlaqueActionPayload> TYPE = new Type<>(RingRealms.id("plaque_action"));
        public static final StreamCodec<FriendlyByteBuf, PlaqueActionPayload> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, PlaqueActionPayload::colony,
                BlockPos.STREAM_CODEC, PlaqueActionPayload::plaque,
                ByteBufCodecs.stringUtf8(32), PlaqueActionPayload::action,
                ByteBufCodecs.stringUtf8(256), PlaqueActionPayload::arg,
                PlaqueActionPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A colonist's screen's data, refreshed while it is open (see {@code menu/ColonistMenu}). */
    public record ColonistViewPayload(int containerId, ColonistView view) implements CustomPacketPayload {
        public static final Type<ColonistViewPayload> TYPE = new Type<>(RingRealms.id("colonist_view"));
        public static final StreamCodec<FriendlyByteBuf, ColonistViewPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ColonistViewPayload::containerId,
                ColonistView.STREAM_CODEC, ColonistViewPayload::view,
                ColonistViewPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ViewPayload(ColonyView view) implements CustomPacketPayload {
        public static final Type<ViewPayload> TYPE = new Type<>(RingRealms.id("colony_view"));
        public static final StreamCodec<FriendlyByteBuf, ViewPayload> CODEC = ByteBufCodecs.fromCodec(ColonyView.CODEC)
                .<FriendlyByteBuf>cast().map(ViewPayload::new, ViewPayload::view);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * {@code action}: refresh, policy (arg: id), rules (arg: JSON), research (arg: id), rename (arg: name), verdict
     * (arg: case id:guilty|innocent), free (arg: colonist id).
     */
    public record ActionPayload(UUID colony, String action, String arg) implements CustomPacketPayload {
        public static final Type<ActionPayload> TYPE = new Type<>(RingRealms.id("colony_action"));
        public static final StreamCodec<FriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, ActionPayload::colony,
                ByteBufCodecs.stringUtf8(64), ActionPayload::action,
                ByteBufCodecs.stringUtf8(1 << 18), ActionPayload::arg,
                ActionPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The colony key: open the colony the player stands in, or their own nearest ({@code sim/ColonyAccess}). */
    public record OpenColonyPayload() implements CustomPacketPayload {
        public static final OpenColonyPayload INSTANCE = new OpenColonyPayload();
        public static final Type<OpenColonyPayload> TYPE = new Type<>(RingRealms.id("open_colony"));
        public static final StreamCodec<FriendlyByteBuf, OpenColonyPayload> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private RRNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToClient(ViewPayload.TYPE, ViewPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> clientView.accept(p.view())));
            r.playToServer(ActionPayload.TYPE, ActionPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> act((ServerPlayer) ctx.player(), p)));
            r.playToClient(PlaqueViewPayload.TYPE, PlaqueViewPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> clientPlaque.accept(p.view())));
            r.playToClient(ColonistViewPayload.TYPE, ColonistViewPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof com.porcupinestudios.ringrealms.menu.ColonistMenu m
                        && m.containerId == p.containerId()) {
                    m.view = p.view();
                }
            }));
            r.playToClient(MarketViewPayload.TYPE, MarketViewPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> clientMarket.accept(p.view())));
            r.playToServer(MarketActionPayload.TYPE, MarketActionPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> market((ServerPlayer) ctx.player(), p)));
            r.playToServer(OpenColonyPayload.TYPE, OpenColonyPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() ->
                    com.porcupinestudios.ringrealms.sim.ColonyAccess.open((ServerPlayer) ctx.player())));
            r.playToClient(PlaqueLabels.Payload.TYPE, PlaqueLabels.Payload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> clientLabels.accept(p)));
            r.playToServer(PlaqueActionPayload.TYPE, PlaqueActionPayload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> plaque((ServerPlayer) ctx.player(), p)));
            r.playToClient(com.porcupinestudios.ringrealms.sim.Barks.Payload.TYPE,
                    com.porcupinestudios.ringrealms.sim.Barks.Payload.CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> clientBark.accept(p)));
        });
    }

    private static com.google.gson.JsonObject withType(com.google.gson.JsonObject o, String type) {
        o.addProperty("type", type);
        return o;
    }

    public static boolean mayManage(ServerPlayer player, Colony colony) {
        return colony.charter.owner().equals(player.getUUID()) || player.hasPermissions(2);
    }

    public static void open(ServerPlayer player, Colony colony) {
        send(player, colony, null);
    }

    public static void openPlaque(ServerPlayer player, Colony colony, BlockPos plaque, String problem) {
        PacketDistributor.sendToPlayer(player, new PlaqueViewPayload(Plaques.view(player.serverLevel(), colony, plaque,
                mayManage(player, colony), problem)));
    }

    private static void plaque(ServerPlayer player, PlaqueActionPayload p) {
        Colonies all = Colonies.get(player.getServer());
        Colony colony = all.get(p.colony()).orElse(null);
        // the plaque must be loaded, in the colony's world and within reach
        if (colony == null || !colony.charter.dimension().equals(player.level().dimension())
                || player.distanceToSqr(p.plaque().getCenter()) > 64 * 64) {
            return;
        }
        String problem = null;
        if (p.action().equals("open_colony")) {
            open(player, colony);
            return;
        }
        if (p.action().equals("open_market")) {
            openMarket(player, colony, p.plaque(), null);
            return;
        }
        if (!p.action().equals("refresh")) {
            if (!mayManage(player, colony)) {
                problem = "Only the colony's owner can change it.";
            } else {
                problem = Plaques.apply(player.serverLevel(), colony, p.plaque(), p.action(), p.arg());
                all.setDirty();
            }
        }
        openPlaque(player, colony, p.plaque(), problem);
    }

    public static void openMarket(ServerPlayer player, Colony colony, BlockPos plaque,
            com.porcupinestudios.ringrealms.sim.Market.Result last) {
        PacketDistributor.sendToPlayer(player, new MarketViewPayload(MarketView.of(colony, plaque, player, last,
                player.server.overworld().getGameTime())));
    }

    private static void market(ServerPlayer player, MarketActionPayload p) {
        Colonies all = Colonies.get(player.getServer());
        Colony colony = all.get(p.colony()).orElse(null);
        if (colony == null || !colony.charter.dimension().equals(player.level().dimension())
                || player.distanceToSqr(p.plaque().getCenter()) > 16 * 16) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = player.server.overworld().getGameTime();
        int n = Math.max(0, Math.min(64 * 36, p.count()));
        com.porcupinestudios.ringrealms.sim.Market.Result r = switch (p.action()) {
            case "buy" -> com.porcupinestudios.ringrealms.sim.Market.buy(level, colony, player, p.item(), n);
            case "sell" -> com.porcupinestudios.ringrealms.sim.Market.sell(level, colony, player, p.item(), n);
            case "donate" -> com.porcupinestudios.ringrealms.sim.Market.donate(level, colony, player, p.item(), n,
                    now);
            case "take" -> com.porcupinestudios.ringrealms.sim.Market.take(level, colony, player, p.item(), n, now);
            default -> null;
        };
        if (r != null && r.ok()) {
            all.setDirty();
        }
        openMarket(player, colony, p.plaque(), r);
    }

    private static void send(ServerPlayer player, Colony colony, String problem) {
        ServerLevel level = player.serverLevel();
        PacketDistributor.sendToPlayer(player, new ViewPayload(Views.of(level, colony, mayManage(player, colony),
                problem)));
    }

    private static void act(ServerPlayer player, ActionPayload p) {
        Colonies all = Colonies.get(player.getServer());
        Colony colony = all.get(p.colony()).orElse(null);
        if (colony == null) {
            return;
        }
        String problem = null;
        if (!p.action().equals("refresh")) {
            if (!mayManage(player, colony)) {
                problem = "Only the colony's owner can change it.";
            } else {
                problem = apply(player, colony, p);
                all.setDirty();
            }
        }
        send(player, colony, problem);
    }

    private static String apply(ServerPlayer player, Colony colony, ActionPayload p) {
        switch (p.action()) {
            case "policy" -> {
                ResourceLocation id = ResourceLocation.tryParse(p.arg());
                if (id == null) {
                    return "No such policy.";
                }
                String why = Policies.toggle(colony, id);
                if (why == null) {
                    Events.log(player.getServer(), colony, Events.POLICY, null, p.arg());
                }
                return why;
            }
            case "rules" -> {
                var parsed = RuleProgram.fromJson(p.arg());
                if (parsed.error().isPresent()) {
                    return "Rules not saved: " + parsed.error().get().message();
                }
                List<RuleProgram> programs = parsed.getOrThrow();
                if (programs.size() > RuleCheck.MAX_PROGRAMS) {
                    return "At most " + RuleCheck.MAX_PROGRAMS + " programs.";
                }
                for (RuleProgram prog : programs) {
                    String why = RuleCheck.allowed(colony, prog);
                    if (why != null) {
                        return prog.name() + ": " + why;
                    }
                }
                colony.programs.clear();
                colony.programs.addAll(programs);
                return null;
            }
            case "research" -> {
                ResourceLocation id = ResourceLocation.tryParse(p.arg());
                if (id == null || !Defs.RESEARCH.entries().containsKey(id)) {
                    return "No such research.";
                }
                if (colony.research.queue.contains(id)) {
                    com.porcupinestudios.ringrealms.sim.Research.unqueue(colony, id);
                    return null;
                }
                return com.porcupinestudios.ringrealms.sim.Research.queue(player.serverLevel(), colony, id);
            }
            case "verdict" -> {
                // arg: "<case id>:guilty" or "<case id>:innocent"; only while the owner judges by hand
                String[] parts = p.arg().split(":");
                if (parts.length != 2 || !com.porcupinestudios.ringrealms.sim.Society.mode(colony)
                        .equals(com.porcupinestudios.ringrealms.sim.Society.OWNER)) {
                    return "Cases are judged by policy now.";
                }
                int id;
                try {
                    id = Integer.parseInt(parts[0]);
                } catch (NumberFormatException e) {
                    return "No such case.";
                }
                var k = colony.justice.open().stream().filter(c -> c.id == id).findFirst().orElse(null);
                if (k == null) {
                    return "That case is closed.";
                }
                ServerLevel level = player.server.getLevel(colony.charter.dimension());
                if (level == null) {
                    return "The colony's world isn't loaded.";
                }
                com.porcupinestudios.ringrealms.sim.Society.verdict(level, colony, k, parts[1].equals("guilty"), null,
                        level.getServer().overworld().getGameTime(), Defs.settings());
                return null;
            }
            case "free" -> {
                java.util.UUID id;
                try {
                    id = java.util.UUID.fromString(p.arg());
                } catch (IllegalArgumentException e) {
                    return "No such colonist.";
                }
                return com.porcupinestudios.ringrealms.sim.Society.free(colony, id) ? null : "Nobody to free.";
            }
            case "caravan_form" -> {
                // arg: {"name": "...", "members": {"<colonist id>": "merchant|guard|drover"}, "animals": n}
                try {
                    var o = com.google.gson.JsonParser.parseString(p.arg()).getAsJsonObject();
                    java.util.Map<UUID, String> members = new java.util.LinkedHashMap<>();
                    o.getAsJsonObject("members").entrySet().forEach(e -> members.put(UUID.fromString(e.getKey()),
                            e.getValue().getAsString()));
                    return com.porcupinestudios.ringrealms.sim.Caravans.form(player.serverLevel(), colony,
                            o.get("name").getAsString(), members, o.has("animals") ? o.get("animals").getAsInt() : 0);
                } catch (RuntimeException e) {
                    return "Bad caravan.";
                }
            }
            case "caravan_disband" -> {
                return com.porcupinestudios.ringrealms.sim.Caravans.disband(colony, p.arg()) ? null
                        : "Only a caravan at home can be disbanded.";
            }
            case "caravan_send" -> {
                // arg: "Name > Colony | sell item>keep, ... | buy item*count, ..."
                var o = new com.google.gson.JsonObject();
                String why = com.porcupinestudios.ringrealms.rules.block.CaravanOrders.parse(p.arg(), o);
                if (why != null) {
                    return why;
                }
                var cmd = com.porcupinestudios.ringrealms.rules.block.Stmt.CODEC.parse(
                        com.mojang.serialization.JsonOps.INSTANCE, withType(o, "send_caravan")).result().orElse(null);
                if (!(cmd instanceof com.porcupinestudios.ringrealms.rules.block.Stmt.SendCaravan s)) {
                    return "Bad orders.";
                }
                return com.porcupinestudios.ringrealms.sim.Caravans.send(player.serverLevel(), colony, s.name(),
                        s.to(), s.sell(), s.buy(), player.server.overworld().getGameTime());
            }
            case "rename" -> {
                String name = p.arg().strip();
                if (name.isEmpty() || name.length() > 48) {
                    return "A name is 1 to 48 letters.";
                }
                colony.name = name;
                return null;
            }
            default -> {
                return "Unknown action.";
            }
        }
    }
}
