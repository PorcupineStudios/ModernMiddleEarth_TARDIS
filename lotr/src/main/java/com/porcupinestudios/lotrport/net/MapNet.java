package com.porcupinestudios.lotrport.net;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.social.Social;
import com.porcupinestudios.lotrport.travel.CustomWaypoint;
import com.porcupinestudios.lotrport.travel.CustomWaypoints;
import com.porcupinestudios.lotrport.travel.FastTravel;
import com.porcupinestudios.lotrport.travel.Waypoint;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The map screen's packets: the client asks for the map ({@link OpenMap}), the server answers with the waypoints and
 * what the player may do ({@link MapData}), a click on a waypoint asks to travel ({@link Travel}), and the custom
 * waypoint widgets make, rename, delete, share and hide custom waypoints ({@link CustomAction}). The client
 * side handler is set by client setup ({@link #clientHandler}), so common code never names a screen.
 */
public final class MapNet {
    /** Opens the map screen; set by the client. Does nothing on a dedicated server. */
    public static BiConsumer<MapData, IPayloadContext> clientHandler = (data, ctx) -> { };

    private MapNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(MapNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("2"); // 2: custom waypoints in the map data
        r.playToServer(OpenMap.TYPE, OpenMap.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                ctx.reply(data(sp));
            }
        }));
        r.playToServer(Travel.TYPE, Travel.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Optional<Map.Entry<UUID, Integer>> custom = CustomWaypoints.parse(p.waypoint());
                if (custom.isPresent()) {
                    CustomWaypoints.get(sp.server).travel(sp, custom.get().getKey(), custom.get().getValue());
                } else {
                    FastTravel.travel(sp, p.waypoint());
                }
            }
        }));
        r.playToServer(CustomAction.TYPE, CustomAction.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                CustomWaypoints.Result result = custom(sp, p);
                if (!result.message().getString().isEmpty()) {
                    sp.displayClientMessage(result.message(), false);
                }
                ctx.reply(data(sp)); // the open map refreshes in place
            }
        }));
        r.playToServer(Teleport.TYPE, Teleport.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                teleport(sp, p.x(), p.z());
            }
        }));
        r.playToClient(MapData.TYPE, MapData.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p, ctx)));
    }

    /**
     * Whether a player may teleport by the map, as LOTR's map lets operators do: in Middle-earth, and an operator or
     * in creative.
     */
    public static boolean canTeleport(ServerPlayer player) {
        return LotrDimensions.isMiddleEarth(player.serverLevel())
                && (player.hasPermissions(2) || player.isCreative());
    }

    /** The map's teleport: to the top of the column at block x, z (the chunk is made if needed). */
    static void teleport(ServerPlayer player, int x, int z) {
        if (!canTeleport(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos at = LotrDimensions.surface(level, x, z);
        com.porcupinestudios.lotrport.travel.Companions.teleport(player, x + 0.5, at.getY(), z + 0.5);
    }

    /** Applies a custom waypoint request from the map. */
    static CustomWaypoints.Result custom(ServerPlayer sp, CustomAction p) {
        CustomWaypoints cwp = CustomWaypoints.get(sp.server);
        if (p.action() == CustomAction.CREATE) {
            return cwp.create(sp, p.arg());
        }
        Optional<Map.Entry<UUID, Integer>> target = CustomWaypoints.parse(p.target());
        if (target.isEmpty()) {
            return new CustomWaypoints.Result(false, Component.empty());
        }
        UUID owner = target.get().getKey();
        int id = target.get().getValue();
        boolean mine = owner.equals(sp.getUUID());
        Optional<UUID> fs = parseUuid(p.arg());
        return switch (p.action()) {
            case CustomAction.DELETE -> mine ? cwp.delete(sp, id) : refused();
            case CustomAction.RENAME -> mine ? cwp.rename(sp, id, p.arg()) : refused();
            case CustomAction.SHARE, CustomAction.UNSHARE -> mine && fs.isPresent()
                    ? cwp.share(sp, id, fs.get(), p.action() == CustomAction.SHARE) : refused();
            case CustomAction.HIDE, CustomAction.UNHIDE -> cwp.hide(sp, owner, id, p.action() == CustomAction.HIDE);
            default -> refused();
        };
    }

    private static CustomWaypoints.Result refused() {
        return new CustomWaypoints.Result(false, Component.empty());
    }

    private static Optional<UUID> parseUuid(String s) {
        try {
            return Optional.of(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** The custom waypoint part of the map: the player's own and those shared with them, and what they may do. */
    static CustomInfo customInfo(ServerPlayer player, List<Mark> marks) {
        MiddleEarthMap map = MiddleEarthMap.get();
        CustomWaypoints cwp = CustomWaypoints.get(player.server);
        UUID me = player.getUUID();
        List<Custom> customs = new ArrayList<>();
        for (CustomWaypoint w : cwp.own(me)) {
            ResourceLocation id = CustomWaypoints.markId(me, w.id());
            Optional<Component> problem = cwp.problem(player, me, w.id());
            marks.add(customMark(player, map, id, w, problem.isPresent() ? Mark.BLOCKED : Mark.READY,
                    problem.orElse(Component.empty())));
            customs.add(new Custom(id, w.name(), "", false, false,
                    CustomWaypoints.liveShares(player.server, me, w)));
        }
        for (CustomWaypoints.Seen s : cwp.seenBy(player.server, me)) {
            CustomWaypoint w = s.waypoint();
            ResourceLocation id = CustomWaypoints.markId(s.owner(), w.id());
            Optional<Component> problem = s.unlocked() ? cwp.problem(player, s.owner(), w.id()) : Optional.empty();
            int state = !s.unlocked() ? Mark.LOCKED : problem.isPresent() ? Mark.BLOCKED : Mark.READY;
            marks.add(customMark(player, map, id, w, state, problem.orElse(Component.empty())));
            String owner = Optional.ofNullable(player.server.getProfileCache()).flatMap(pc -> pc.get(s.owner()))
                    .map(com.mojang.authlib.GameProfile::getName).orElse("?");
            customs.add(new Custom(id, w.name(), owner, true, s.hidden(),
                    CustomWaypoints.liveShares(player.server, s.owner(), w)));
        }
        List<Fellowship> fellowships = Social.get(player.server).groupsOf(me).stream()
                .map(g -> new Fellowship(g.id(), g.name())).toList();
        return new CustomInfo(cwp.own(me).size(), CustomWaypoints.max(player),
                cwp.createProblem(player).orElse(Component.empty()), fellowships, customs);
    }

    private static Mark customMark(ServerPlayer player, MiddleEarthMap map, ResourceLocation id, CustomWaypoint w,
            int state, Component problem) {
        int distance = (int) Math.round(Math.hypot(w.pos().getX() - player.getX(), w.pos().getZ() - player.getZ()));
        return new Mark(id, (float) map.pixelX(w.pos().getX()), (float) map.pixelZ(w.pos().getZ()), state, distance,
                problem);
    }

    /** What the map screen shows this player. */
    public static MapData data(ServerPlayer player) {
        MiddleEarthMap map = MiddleEarthMap.get();
        List<Mark> marks = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Waypoint> e : FastTravel.waypoints().entrySet()) {
            Waypoint w = e.getValue();
            boolean unlocked = FastTravel.data(player).regions().contains(w.region());
            if (w.hidden() && !unlocked) {
                continue;
            }
            Optional<Component> problem = unlocked ? FastTravel.problem(player, e.getKey()) : Optional.empty();
            int state = !unlocked ? Mark.LOCKED : problem.isPresent() ? Mark.BLOCKED : Mark.READY;
            int distance = (int) Math.round(Math.hypot(w.x() - player.getX(), w.z() - player.getZ()));
            // from the block position like LOTR's (and the roads, which run through it): the data's map_x/map_z is
            // the pixel's corner, half a map pixel off
            marks.add(new Mark(e.getKey(), (float) map.pixelX(w.x()), (float) map.pixelZ(w.z()), state, distance,
                    problem.orElse(Component.empty())));
        }
        CustomInfo custom = customInfo(player, marks);
        return new MapData(marks, (float) map.pixelX(player.getX()), (float) map.pixelZ(player.getZ()),
                (int) FastTravel.waitTicks(player), canTeleport(player), custom);
    }

    /** One waypoint on the map: where, whether the player may travel there, how far it is, and why not. */
    public record Mark(ResourceLocation id, float mapX, float mapZ, int state, int distance, Component problem) {
        public static final int LOCKED = 0;
        public static final int BLOCKED = 1;
        public static final int READY = 2;

        public static final StreamCodec<RegistryFriendlyByteBuf, Mark> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Mark::id,
                ByteBufCodecs.FLOAT, Mark::mapX,
                ByteBufCodecs.FLOAT, Mark::mapZ,
                ByteBufCodecs.VAR_INT, Mark::state,
                ByteBufCodecs.VAR_INT, Mark::distance,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Mark::problem,
                Mark::new);
    }

    /**
     * A custom waypoint as the map shows it.
     *
     * @param id its map id (the mark with this id is its dot)
     * @param name the name its owner gave it
     * @param owner who shared it (empty for the player's own)
     * @param shared shared with the player by someone else
     * @param hidden a shared waypoint the player has hidden
     * @param sharedWith the fellowships it is shared with
     */
    public record Custom(ResourceLocation id, String name, String owner, boolean shared, boolean hidden,
            List<UUID> sharedWith) {
        public static final StreamCodec<ByteBuf, Custom> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Custom::id,
                ByteBufCodecs.STRING_UTF8, Custom::name,
                ByteBufCodecs.STRING_UTF8, Custom::owner,
                ByteBufCodecs.BOOL, Custom::shared,
                ByteBufCodecs.BOOL, Custom::hidden,
                UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), Custom::sharedWith,
                Custom::new);
    }

    /** A fellowship the player is in (to share waypoints with). */
    public record Fellowship(UUID id, String name) {
        public static final StreamCodec<ByteBuf, Fellowship> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Fellowship::id, ByteBufCodecs.STRING_UTF8, Fellowship::name, Fellowship::new);
    }

    /**
     * Custom waypoints on the map: how many the player has and may have, why they can't make one here (empty if
     * they can), their fellowships, and the waypoints.
     */
    public record CustomInfo(int used, int max, Component createProblem, List<Fellowship> fellowships,
            List<Custom> customs) {
        public static final StreamCodec<RegistryFriendlyByteBuf, CustomInfo> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CustomInfo::used,
                ByteBufCodecs.VAR_INT, CustomInfo::max,
                ComponentSerialization.TRUSTED_STREAM_CODEC, CustomInfo::createProblem,
                Fellowship.CODEC.apply(ByteBufCodecs.list()), CustomInfo::fellowships,
                Custom.CODEC.apply(ByteBufCodecs.list()), CustomInfo::customs,
                CustomInfo::new);

        public Optional<Custom> custom(ResourceLocation id) {
            return customs.stream().filter(c -> c.id().equals(id)).findFirst();
        }
    }

    /**
     * Client asks to change custom waypoints: create (arg = name, target unused), delete, rename (arg = name),
     * share / unshare (arg = fellowship id), hide / unhide a shared one. The server answers with fresh map data.
     */
    public record CustomAction(int action, ResourceLocation target, String arg) implements CustomPacketPayload {
        public static final int CREATE = 0;
        public static final int DELETE = 1;
        public static final int RENAME = 2;
        public static final int SHARE = 3;
        public static final int UNSHARE = 4;
        public static final int HIDE = 5;
        public static final int UNHIDE = 6;
        public static final ResourceLocation NONE = LotrPort.id("none");
        public static final Type<CustomAction> TYPE = new Type<>(LotrPort.id("custom_waypoint"));
        public static final StreamCodec<ByteBuf, CustomAction> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CustomAction::action,
                ResourceLocation.STREAM_CODEC, CustomAction::target,
                ByteBufCodecs.stringUtf8(256), CustomAction::arg,
                CustomAction::new);

        @Override
        public Type<CustomAction> type() {
            return TYPE;
        }
    }

    /** Client asks for the map. */
    public record OpenMap() implements CustomPacketPayload {
        public static final Type<OpenMap> TYPE = new Type<>(LotrPort.id("open_map"));
        public static final StreamCodec<ByteBuf, OpenMap> CODEC = StreamCodec.unit(new OpenMap());

        @Override
        public Type<OpenMap> type() {
            return TYPE;
        }
    }

    /** Client asks to travel to a waypoint. */
    public record Travel(ResourceLocation waypoint) implements CustomPacketPayload {
        public static final Type<Travel> TYPE = new Type<>(LotrPort.id("travel"));
        public static final StreamCodec<ByteBuf, Travel> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Travel::waypoint, Travel::new);

        @Override
        public Type<Travel> type() {
            return TYPE;
        }
    }

    /** Client asks to teleport to a block column picked on the map (operators and creative players only). */
    public record Teleport(int x, int z) implements CustomPacketPayload {
        public static final Type<Teleport> TYPE = new Type<>(LotrPort.id("map_teleport"));
        public static final StreamCodec<ByteBuf, Teleport> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Teleport::x, ByteBufCodecs.VAR_INT, Teleport::z, Teleport::new);

        @Override
        public Type<Teleport> type() {
            return TYPE;
        }
    }

    /**
     * The map for one player: waypoints (custom ones included), where they are (map pixels), how long until they may
     * travel, whether they may teleport, and their custom waypoints.
     */
    public record MapData(List<Mark> marks, float playerX, float playerZ, int waitTicks, boolean canTeleport,
            CustomInfo custom) implements CustomPacketPayload {
        public static final Type<MapData> TYPE = new Type<>(LotrPort.id("map_data"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MapData> CODEC = StreamCodec.composite(
                Mark.CODEC.apply(ByteBufCodecs.list()), MapData::marks,
                ByteBufCodecs.FLOAT, MapData::playerX,
                ByteBufCodecs.FLOAT, MapData::playerZ,
                ByteBufCodecs.VAR_INT, MapData::waitTicks,
                ByteBufCodecs.BOOL, MapData::canTeleport,
                CustomInfo.CODEC, MapData::custom,
                MapData::new);

        @Override
        public Type<MapData> type() {
            return TYPE;
        }
    }
}
